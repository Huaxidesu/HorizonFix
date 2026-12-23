package dev.dsmnh.horizon.fix.randomthings;

import java.lang.reflect.Field;

import net.minecraft.tileentity.TileEntity;

/**
 * RandomThings 能量分配器渲染器的空值判定。
 *
 * <p>区块网格重建期间 {@code IBlockAccess.getTileEntity} 可能返回 {@code null}，
 * 或返回的方块实体尚未完成朝向初始化。原版 {@code BlockEnergyDistributor.getIcon}
 * 直接读取 {@code te.facing}，会抛出空指针并终止客户端的区块构建线程。</p>
 *
 * <p>通过反射读取 {@code facing}，避免把 RandomThings 变成编译期依赖；
 * 目标类或字段缺失时同样回退到安全分支。</p>
 */
public final class RandomThingsRenderGuard {

    private static volatile Field facingField;

    private RandomThingsRenderGuard() {
    }

    /**
     * 判断方块实体是否具备可安全读取的朝向。
     *
     * @param tileEntity 目标位置的方块实体，可为 {@code null}
     * @return 方块实体存在且 {@code facing} 字段非空时为 {@code true}
     */
    public static boolean hasUsableFacing(TileEntity tileEntity) {
        if (tileEntity == null) {
            return false;
        }
        try {
            Field field = facingField;
            if (field == null || field.getDeclaringClass() != tileEntity.getClass()) {
                field = tileEntity.getClass().getField("facing");
                facingField = field;
            }
            return field.get(tileEntity) != null;
        } catch (ReflectiveOperationException | SecurityException e) {
            return false;
        }
    }
}
