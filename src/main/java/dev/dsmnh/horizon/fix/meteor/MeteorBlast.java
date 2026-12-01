package dev.dsmnh.horizon.fix.meteor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import net.minecraft.enchantment.EnchantmentProtection;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.play.server.S27PacketExplosion;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.Explosion;
import net.minecraft.world.World;
import net.minecraftforge.event.ForgeEventFactory;


import dev.dsmnh.horizon.fix.FixConfig;

/**
 * 用「只结算实体伤害」的方式替代原版 {@code World.createExplosion}。
 *
 * <p>原版 {@code Explosion.doExplosionA()} 先用 16×16×16 的壳层发出 1352 条射线，每条走
 * {@code 半径 × 0.7~1.3 / 0.225} 步（陨石半径 22 时威力 88，单次约 37 万至 69 万次方块查询）。
 * 这些射线的产物 {@code affectedBlockPositions} 只在 {@code isSmoking} 为真时被读取，而陨石默认
 * 配置 {@code doMeteorsDestroyBlocks=false} 使其恒为假，射线结果被整体丢弃。</p>
 *
 * <p>这里保留全部对外可见的行为：{@code ExplosionEvent.Start} 与 {@code ExplosionEvent.Detonate}
 * 照常派发，伤害公式、击退、{@code DamageSource.setExplosionSource} 与客户端爆炸包
 * {@code S27PacketExplosion} 均与原版一致，只跳过射线段。遮蔽采样由
 * {@code meteorBlastOcclusion} 控制，默认关闭（大平原场景下密度恒为 1）。</p>
 */
public final class MeteorBlast {

    private MeteorBlast() {
    }

    /**
     * 与原版 {@code World.createExplosion(Entity, double, double, double, float, boolean)} 等价，
     * 但不发射线。
     */
    public static Explosion detonate(World world, double x, double y, double z, float size, boolean flaming,
            boolean smoking) {
        if (world == null || world.isRemote) {
            return null;
        }
        Explosion explosion = new Explosion(world, null, x, y, z, size);
        explosion.isFlaming = flaming;
        explosion.isSmoking = smoking;
        if (ForgeEventFactory.onExplosionStart(world, explosion)) {
            return explosion;
        }
        playFeedback(world, x, y, z, size, smoking);
        Map<EntityPlayer, Vec3> knockback = damageEntities(world, explosion, x, y, z, size);
        syncToClients(world, x, y, z, size, knockback);
        return explosion;
    }

    /** 原版 {@code doExplosionB} 的声音与粒子段。服务端这两个方法本身是空实现，保留只为对齐调用序列。 */
    private static void playFeedback(World world, double x, double y, double z, float size, boolean smoking) {
        Random rand = world.rand;
        world.playSoundEffect(x, y, z, "random.explode", 4.0F,
                (1.0F + (rand.nextFloat() - rand.nextFloat()) * 0.2F) * 0.7F);
        if (size >= 2.0F && smoking) {
            world.spawnParticle("hugeexplosion", x, y, z, 1.0D, 0.0D, 0.0D);
        } else {
            world.spawnParticle("largeexplode", x, y, z, 1.0D, 0.0D, 0.0D);
        }
    }

    /** 原版 {@code doExplosionA} 的实体伤害段，逐条照搬，返回玩家击退向量供客户端包使用。 */
    @SuppressWarnings("unchecked")
    private static Map<EntityPlayer, Vec3> damageEntities(World world, Explosion explosion, double x, double y,
            double z, float size) {
        Map<EntityPlayer, Vec3> knockback = new HashMap<EntityPlayer, Vec3>();
        int minX = MathHelper.floor_double(x - (double) size - 1.0D);
        int minY = MathHelper.floor_double(y - (double) size - 1.0D);
        int minZ = MathHelper.floor_double(z - (double) size - 1.0D);
        int maxX = MathHelper.floor_double(x + (double) size + 1.0D);
        int maxY = MathHelper.floor_double(y + (double) size + 1.0D);
        int maxZ = MathHelper.floor_double(z + (double) size + 1.0D);
        AxisAlignedBB box = AxisAlignedBB.getBoundingBox((double) minX, (double) minY, (double) minZ, (double) maxX,
                (double) maxY, (double) maxZ);
        List<Entity> entities = world.getEntitiesWithinAABBExcludingEntity((Entity) null, box);
        ForgeEventFactory.onExplosionDetonate(world, explosion, entities, (double) size);
        Vec3 origin = Vec3.createVectorHelper(x, y, z);
        for (Entity entity : entities) {
            if (entity == null) {
                continue;
            }
            double ratio = entity.getDistance(x, y, z) / (double) size;
            if (ratio > 1.0D) {
                continue;
            }
            double dx = entity.posX - x;
            double dy = entity.posY + (double) entity.getEyeHeight() - y;
            double dz = entity.posZ - z;
            double length = (double) MathHelper.sqrt_double(dx * dx + dy * dy + dz * dz);
            if (length == 0.0D) {
                continue;
            }
            dx /= length;
            dy /= length;
            dz /= length;
            float density = FixConfig.meteorBlastOcclusion ? world.getBlockDensity(origin, entity.boundingBox) : 1.0F;
            double factor = MeteorMath.knockbackFactor(ratio, density);
            float damage = MeteorMath.explosionDamage(ratio, density, size);
            entity.attackEntityFrom(DamageSource.setExplosionSource(explosion), damage);
            double k = EnchantmentProtection.func_92092_a(entity, factor);
            entity.motionX += dx * k;
            entity.motionY += dy * k;
            entity.motionZ += dz * k;
            if (entity instanceof EntityPlayer) {
                knockback.put((EntityPlayer) entity, Vec3.createVectorHelper(dx * factor, dy * factor, dz * factor));
            }
        }
        return knockback;
    }

    /** 原版 {@code WorldServer.newExplosion} 的收尾：向 64 格内的玩家发爆炸包。 */
    @SuppressWarnings("unchecked")
    private static void syncToClients(World world, double x, double y, double z, float size,
            Map<EntityPlayer, Vec3> knockback) {
        List<EntityPlayer> players = world.playerEntities;
        if (players == null || players.isEmpty()) {
            return;
        }
        List<Object> blocks = new ArrayList<Object>();
        for (EntityPlayer player : players) {
            if (player == null || !(player instanceof EntityPlayerMP)) {
                continue;
            }
            if (player.getDistanceSq(x, y, z) >= 4096.0D) {
                continue;
            }
            EntityPlayerMP mp = (EntityPlayerMP) player;
            mp.playerNetServerHandler.sendPacket(
                    new S27PacketExplosion(x, y, z, size, blocks, knockback.get(mp)));
        }
    }
}
