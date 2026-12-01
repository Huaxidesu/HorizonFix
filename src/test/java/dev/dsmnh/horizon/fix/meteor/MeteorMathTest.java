package dev.dsmnh.horizon.fix.meteor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class MeteorMathTest {

    @Test
    public void damageMatchesVanillaFormulaAtCentre() {
        // 距离比为 0、遮蔽密度为 1 时，原版伤害为 (1 + 1) / 2 * 8 * 88 + 1 = 705
        assertEquals(705.0F, MeteorMath.explosionDamage(0.0D, 1.0F, 88.0F), 0.001F);
    }

    @Test
    public void damageFallsOffWithDistance() {
        float near = MeteorMath.explosionDamage(0.1D, 1.0F, 88.0F);
        float far = MeteorMath.explosionDamage(0.9D, 1.0F, 88.0F);
        assertTrue("距离越远伤害越低", near > far);
        // 距离比 0.9、无遮蔽时原版伤害为 (0.01 + 0.1) / 2 * 8 * 88 + 1 = 39
        assertEquals(39.0F, far, 0.001F);
    }

    @Test
    public void damageScalesWithOcclusion() {
        float open = MeteorMath.explosionDamage(0.5D, 1.0F, 88.0F);
        float covered = MeteorMath.explosionDamage(0.5D, 0.25F, 88.0F);
        assertTrue("遮蔽越强伤害越低", open > covered);
    }

    @Test
    public void knockbackMatchesDistanceRatio() {
        assertEquals(0.5D, MeteorMath.knockbackFactor(0.5D, 1.0F), 1.0E-9D);
        assertEquals(0.0D, MeteorMath.knockbackFactor(1.0D, 1.0F), 1.0E-9D);
    }

    @Test
    public void sphereCountMatchesImpactLoop() {
        // 半径 22 的球体候选格数为 47833，与 createMeteorImpact 的剔除条件一致
        assertEquals(47833, MeteorMath.sphereBlockCount(22));
        assertEquals(1, MeteorMath.sphereBlockCount(0));
    }
}
