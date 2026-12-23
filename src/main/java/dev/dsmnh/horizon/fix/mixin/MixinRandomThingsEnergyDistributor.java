package dev.dsmnh.horizon.fix.mixin;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.dsmnh.horizon.fix.randomthings.RandomThingsRenderGuard;

/**
 * 修复 RandomThings 能量分配器在区块构建期间的空指针崩溃。
 *
 * <p>目标方法在客户端按世界状态查询图标时直接使用方块实体及其朝向字段。
 * 当目标位置暂无方块实体，或朝向尚未初始化时，返回侧面图标作为安全回退，
 * 不改变正常状态下正面与侧面的原有选择逻辑。</p>
 */
@Pseudo
@Mixin(targets = "lumien.randomthings.Blocks.EnergyDistributors.BlockEnergyDistributor", remap = false)
public abstract class MixinRandomThingsEnergyDistributor {

    @Shadow(remap = false)
    private IIcon sides;

    @Inject(method = { "func_149673_e", "getIcon" }, at = @At("HEAD"), cancellable = true, remap = false, require = 1)
    private void horizonfix$guardMissingFacing(IBlockAccess world, int x, int y, int z, int side,
            CallbackInfoReturnable<IIcon> cir) {
        TileEntity tileEntity = world == null ? null : world.getTileEntity(x, y, z);
        if (!RandomThingsRenderGuard.hasUsableFacing(tileEntity)) {
            cir.setReturnValue(sides);
        }
    }
}
