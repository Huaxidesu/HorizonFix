package dev.dsmnh.horizon.fix.opis;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 记录无法从 Opis 状态直接读到的发起来源：共享采样的发起者与图层请求的时间。
 *
 * <p>写入来自网络线程与命令线程，读取发生在服务器主线程，因此全部使用并发容器与
 * {@code volatile} 字段，不做锁。</p>
 */
final class OpisActivityRegistry {

    /** 发起者记录的存活时间：采样启动与首轮状态观测之间的合理间隔。 */
    private static final long OWNER_TTL_MS = 30000L;

    private static volatile String samplingOwnerId;
    private static volatile String samplingOwnerName;
    private static volatile long samplingOwnerSeenMs;
    private static volatile boolean samplingOwnerUnknown;
    private static volatile String samplingSource;
    private static volatile long samplingStartedMs;

    private static final Map<String, String> LAYER_NAMES = new ConcurrentHashMap<String, String>();
    private static final Map<String, Long> LAYER_SEEN = new ConcurrentHashMap<String, Long>();

    private OpisActivityRegistry() {}

    /** 观测到服务端采样已在运行但无法确认发起者时调用；只在首轮写入起始时刻。 */
    static void noteSamplingObserved() {
        if (samplingStartedMs == 0L) samplingStartedMs = System.currentTimeMillis();
        samplingOwnerId = null;
        samplingOwnerName = null;
        samplingOwnerUnknown = true;
        samplingOwnerSeenMs = System.currentTimeMillis();
    }

    /** 记录无法归属到玩家的发起来源，例如服务端控制台或 RCON。 */
    static void noteSamplingSource(String source) {
        samplingSource = source;
        samplingOwnerUnknown = true;
        samplingOwnerSeenMs = System.currentTimeMillis();
    }

    /** 本次采样的非玩家来源；未记录时为空。 */
    static String samplingSource() {
        return samplingSource;
    }

    /** 记录一次服务端采样的发起者；来源可能是玩家、控制台或远程控制台。 */
    static void noteSamplingStarted(String playerId, String playerName) {
        samplingStartedMs = System.currentTimeMillis();
        samplingSource = null;
        if (playerId == null) {
            samplingOwnerUnknown = true;
            samplingOwnerId = null;
            samplingOwnerName = null;
            samplingOwnerSeenMs = System.currentTimeMillis();
            return;
        }
        samplingOwnerUnknown = false;
        samplingOwnerId = playerId;
        samplingOwnerName = playerName;
        samplingOwnerSeenMs = System.currentTimeMillis();
    }

    /** 取本次采样的发起者；距记录超过 30 秒视为过期，避免采样本轮结束后残留。 */
    static String samplingOwnerId() {
        if (samplingOwnerUnknown) return null;
        if (System.currentTimeMillis() - samplingOwnerSeenMs > OWNER_TTL_MS) return null;
        return samplingOwnerId;
    }

    static String samplingOwnerName() {
        return samplingOwnerId() == null ? null : samplingOwnerName;
    }

    static boolean samplingOwnerUnknown() {
        return samplingOwnerUnknown && System.currentTimeMillis() - samplingOwnerSeenMs <= OWNER_TTL_MS;
    }

    /** 本轮采样的起始时刻；0 表示尚未记录。 */
    static long samplingStartedMs() {
        return samplingStartedMs;
    }

    static void clearSampling() {
        samplingStartedMs = 0L;
        samplingSource = null;
        samplingOwnerId = null;
        samplingOwnerName = null;
        samplingOwnerUnknown = false;
        samplingOwnerSeenMs = 0L;
    }

    /** 记录一次已实际执行的图层请求。 */
    static void noteLayer(String playerId, String playerName) {
        if (playerId == null) return;
        if (playerName != null) LAYER_NAMES.put(playerId, playerName);
        LAYER_SEEN.put(playerId, System.currentTimeMillis());
    }

    static Map<String, Long> layerTimes() {
        return LAYER_SEEN;
    }

    static String layerName(String playerId) {
        return LAYER_NAMES.get(playerId);
    }

    static void clearLayers() {
        LAYER_NAMES.clear();
        LAYER_SEEN.clear();
    }
}
