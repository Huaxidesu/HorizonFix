package dev.dsmnh.horizon.fix.conduit;

/**
 * EnderIO 物品导管外部容器失效时的抽取拦截判定。
 *
 * <p>判定与混入类分离，便于在不加载 EnderIO 的单元测试中直接验证。此处不写日志，
 * 由调用方按返回的决定记录，保持纯函数便于测试。</p>
 */
public final class ConduitGuard {

    /** 读取外部容器当前引用的回调。 */
    public interface InventoryLookup {

        /** 返回外部容器，容器失效时为 {@code null}。允许抛出任意异常。 */
        Object get() throws Throwable;
    }

    /** 判定结果。 */
    public enum Decision {

        /** 容器可用，沿用原有抽取逻辑。 */
        PROCEED,

        /** 容器已失效，跳过本次抽取。 */
        SKIP_NULL_INVENTORY,

        /** 读取容器时抛出异常，沿用原有抽取逻辑。 */
        PROCEED_LOOKUP_FAILED
    }

    private ConduitGuard() {}

    /**
     * 判断本次抽取是否应当跳过。
     *
     * <p>只有确认容器为 {@code null} 时才拦截。读取失败时不改变原有行为，
     * 避免把可修复的读取问题转成静默失效。</p>
     */
    public static Decision decide(InventoryLookup lookup) {
        if (lookup == null) {
            return Decision.PROCEED_LOOKUP_FAILED;
        }
        final Object inventory;
        try {
            inventory = lookup.get();
        } catch (Throwable t) {
            return Decision.PROCEED_LOOKUP_FAILED;
        }
        return inventory == null ? Decision.SKIP_NULL_INVENTORY : Decision.PROCEED;
    }

    /** 该决定是否要求跳过抽取。 */
    public static boolean skips(Decision decision) {
        return decision == Decision.SKIP_NULL_INVENTORY;
    }
}
