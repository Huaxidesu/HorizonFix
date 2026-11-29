package dev.dsmnh.horizon.fix.opis;

/**
 * 供 Opis 适配 Mixin 调用的入口。
 *
 * <p>本类不引用 Opis 类型：Mixin 注入点可能在任何 Opis 类初始化阶段触发，
 * 保持这里只做数据记录，可以避免类加载顺序问题。</p>
 */
public final class OpisHooks {

    private OpisHooks() {}

    /** Opis 请求进入时调用，message 为 {@code Message} 枚举常量的名称。 */
    public static void onRequest(String message, String playerId, String playerName) {
        if (message == null) return;
        if ("COMMAND_START".equals(message)) {
            OpisActivityRegistry.noteSamplingStarted(playerId, playerName);
        }
    }

    /**
     * 非玩家来源通过 {@code /opis_start} 启动采样时调用。
     *
     * <p>控制台与 RCON 都没有玩家档案，按执行者类型记为不同来源，便于查询区分。</p>
     */
    public static void onConsoleSamplingStart(Object sender) {
        OpisActivityRegistry.noteSamplingStarted(null, null);
        OpisActivityRegistry.noteSamplingSource(sourceOf(sender));
    }

    /** 按执行者类型给出非玩家来源名称。 */
    private static String sourceOf(Object sender) {
        if (sender == null) return "程序调用";
        String type = sender.getClass().getName();
        if (type.contains("RemoteConsole") || type.contains("RCon")) return "Minecraft RCON";
        if (type.contains("Console")) return "服务端控制台";
        if (type.contains("CommandBlock")) return "命令方块";
        if (type.contains("MinecraftServer") || type.contains("DedicatedServer")) return "服务端控制台";
        return "程序调用";
    }

    /** 图层请求实际执行时调用。 */
    public static void onLayerRequest(String playerId, String playerName) {
        OpisActivityRegistry.noteLayer(playerId, playerName);
    }

    /** 服务器 tick 是否可以执行 Opis 的周期工作。 */
    public static boolean isOpisTickAllowed() {
        return OpisBroadcastService.isOpisWorkNeeded();
    }
}
