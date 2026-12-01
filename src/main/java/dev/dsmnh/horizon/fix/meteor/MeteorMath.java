package dev.dsmnh.horizon.fix.meteor;

/**
 * 陨石爆炸的纯算术部分，独立成类以便在无游戏环境的单元测试里验证。
 *
 * <p>公式与原版 {@code Explosion.doExplosionA()} 的实体伤害段逐字一致：
 * {@code d = 距离 / 爆炸半径}，{@code f = (1 - d) * 遮蔽密度}，
 * 伤害 {@code = (int) ((f * f + f) / 2 * 8 * 半径 + 1)}。</p>
 */
public final class MeteorMath {

    private MeteorMath() {
    }

    /** 原版对单个实体的伤害值，{@code distanceRatio} 为「距离 / 爆炸半径」。 */
    public static float explosionDamage(double distanceRatio, float occlusionDensity, float explosionSize) {
        double f = (1.0D - distanceRatio) * (double) occlusionDensity;
        double raw = (f * f + f) / 2.0D * 8.0D * (double) explosionSize + 1.0D;
        return (float) ((int) raw);
    }

    /** 原版对单个实体的击退系数，{@code EnchantmentProtection.func_92092_a} 的入参。 */
    public static double knockbackFactor(double distanceRatio, float occlusionDensity) {
        return (1.0D - distanceRatio) * (double) occlusionDensity;
    }

    /** 半径内的球体候选格数，与 {@code Meteor.createMeteorImpact} 的剔除条件一致。 */
    public static int sphereBlockCount(int radius) {
        float limit = (radius + 0.5F) * (radius + 0.5F);
        int count = 0;
        for (int i = -radius; i <= radius; i++) {
            for (int j = -radius; j <= radius; j++) {
                for (int k = -radius; k <= radius; k++) {
                    if ((float) (i * i + j * j + k * k) < limit) {
                        count++;
                    }
                }
            }
        }
        return count;
    }
}
