package dev.dsmnh.horizon.fix.mixin;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.world.Explosion;
import net.minecraft.world.World;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.dsmnh.horizon.fix.FixConfig;
import dev.dsmnh.horizon.fix.meteor.MeteorBlast;
import dev.dsmnh.horizon.fix.meteor.MeteorPlacement;

/**
 * 降低血魔法坠星仪式在服务端的一次性开销。
 *
 * <p>原实现一次性做两件重活：先以「半径 × 4」的威力构造爆炸（半径 22 时威力 88，
 * 射线约 37 万至 69 万次方块查询，产物在默认配置下被整体丢弃），再用
 * {@code placeBlockAt} 逐块落矿（半径 22 的球体约四万八千格，每格一次带邻居通知的
 * 方块写入、一次光照重算与一次客户端刷新）。</p>
 *
 * <p>两处分别改由 {@link MeteorBlast} 与 {@link MeteorPlacement} 承接：
 * 前者只结算实体伤害与击退，后者直写区块段并在收尾统一重光照。
 * 两个开关独立，任一关闭即回到原实现。</p>
 */
@Mixin(targets = "WayofTime.alchemicalWizardry.common.summoning.meteor.Meteor", remap = false)
public class MixinBloodMagicMeteor {

    private static final Logger LOG = LogManager.getLogger("HorizonFix");

    private static boolean loggedBlast = false;
    private static boolean loggedBatch = false;

    @Inject(method = "createMeteorImpact", at = @At("HEAD"), remap = false, require = 0)
    private void horizonfix$beforeImpact(World world, int x, int y, int z, List<?> reagents, CallbackInfo ci) {
        if (!FixConfig.meteorBatchPlacement) {
            return;
        }
        if (!loggedBatch) {
            loggedBatch = true;
            LOG.info("[HorizonFix] 坠星落点已启用区块批量写入。");
        }
        MeteorPlacement.begin();
    }

    @Inject(method = "createMeteorImpact", at = @At("RETURN"), remap = false, require = 0)
    private void horizonfix$afterImpact(World world, int x, int y, int z, List<?> reagents, CallbackInfo ci) {
        if (!MeteorPlacement.collecting()) {
            return;
        }
        int blocks = MeteorPlacement.writtenCount();
        int fallback = MeteorPlacement.fallbackCount();
        int noChunk = MeteorPlacement.droppedChunkCount();
        int range = MeteorPlacement.droppedRangeCount();
        MeteorPlacement.flush(world);
        LOG.info("[HorizonFix] 坠星落点写入完成：批量 {} 块，回落慢路径 {} 块，区块缺失丢弃 {} 块，越界丢弃 {} 块，"
                + "落点 {} {} {} 维度 {}。", Integer.valueOf(blocks), Integer.valueOf(fallback),
                Integer.valueOf(noChunk), Integer.valueOf(range), Integer.valueOf(x), Integer.valueOf(y),
                Integer.valueOf(z), Integer.valueOf(world.provider.dimensionId));
    }

    /** 用只结算实体的爆炸替代原版爆炸。 */
    @Redirect(
            method = "createMeteorImpact",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/World;func_72876_a(Lnet/minecraft/entity/Entity;DDDFZ)Lnet/minecraft/world/Explosion;"),
            remap = false,
            require = 0)
    private Explosion horizonfix$explode(World world, Entity exploder, double x, double y, double z, float size,
            boolean smoking) {
        if (!FixConfig.meteorFastExplosion) {
            return world.createExplosion(exploder, x, y, z, size, smoking);
        }
        if (!loggedBlast) {
            loggedBlast = true;
            LOG.info("[HorizonFix] 坠星爆炸已跳过方块射线，只结算实体伤害。");
        }
        return MeteorBlast.detonate(world, x, y, z, size, false, smoking);
    }

    /** 逐块放置改为写入区块段。 */
    @Redirect(
            method = "setMeteorBlock",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/item/ItemBlock;placeBlockAt(Lnet/minecraft/item/ItemStack;Lnet/minecraft/entity/player/EntityPlayer;Lnet/minecraft/world/World;IIIIFFFI)Z"),
            remap = false,
            require = 0)
    private boolean horizonfix$place(ItemBlock item, ItemStack stack, EntityPlayer player, World world, int x, int y,
            int z, int side, float hitX, float hitY, float hitZ, int meta) {
        if (!MeteorPlacement.collecting()) {
            return item.placeBlockAt(stack, player, world, x, y, z, side, hitX, hitY, hitZ, meta);
        }
        return MeteorPlacement.place(world, stack, x, y, z);
    }

    /** 每块一次的单点刷新由收尾的区块重发替代。 */
    @Redirect(
            method = "setMeteorBlock",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/World;func_147471_g(III)V"),
            remap = false,
            require = 0)
    private void horizonfix$markForUpdate(World world, int x, int y, int z) {
        if (!MeteorPlacement.collecting()) {
            world.markBlockForUpdate(x, y, z);
        }
    }

    /** 补写天然矿石元数据时的方块写入同样并入批次。 */
    @Redirect(
            method = "setGTOresNaturalIfNeeded",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/World;func_147465_d(IIILnet/minecraft/block/Block;II)Z"),
            remap = false,
            require = 0)
    private static boolean horizonfix$setBlock(World world, int x, int y, int z, Block block, int meta, int flags) {
        if (!MeteorPlacement.collecting()) {
            return world.setBlock(x, y, z, block, meta, flags);
        }
        return MeteorPlacement.overwrite(world, x, y, z, block, meta);
    }
}
