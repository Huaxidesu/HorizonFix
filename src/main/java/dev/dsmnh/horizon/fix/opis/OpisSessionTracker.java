package dev.dsmnh.horizon.fix.opis;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 记录每名玩家的 Opis 使用会话，并在满 5 分钟刻度时生成播报文本。
 *
 * <p>本类不引用任何 Minecraft 或 Opis 类型，便于以可控时钟测试；时间由调用方以毫秒传入，
 * 与游戏 tick 无关，因此主线程停顿或低 TPS 不会改变计时结果。</p>
 */
public final class OpisSessionTracker {

    /** 播报间隔；每满 5 分钟播报一次累计时长。 */
    public static final long MILESTONE_PERIOD_MS = 5L * 60L * 1000L;

    /** 图层请求的有效期，覆盖客户端 250 毫秒至 60 秒的刷新间隔与常规抖动。 */
    public static final long LAYER_ACTIVE_MS = 75L * 1000L;

    /** 会话活动的来源，用于查询时说明玩家当前在用什么。 */
    public enum Activity {
        WINDOW,
        SAMPLING,
        LAYER
    }

    /** 播报与日志出口；实现方负责加前缀并在主线程发送。 */
    public interface Listener {

        void announce(String message);

        void log(String message);
    }

    /** 单个玩家的会话记录。 */
    public static final class Session {

        private final String playerId;
        private String playerName;
        private final long startMs;
        private long nextMilestoneMs;
        private long lastLayerMs = Long.MIN_VALUE;
        private boolean window;
        private boolean sampling;
        private int lastAnnouncedMinutes;

        Session(String playerId, String playerName, long startMs) {
            this.playerId = playerId;
            this.playerName = playerName;
            this.startMs = startMs;
            this.nextMilestoneMs = startMs + MILESTONE_PERIOD_MS;
        }

        public String playerId() {
            return playerId;
        }

        public String playerName() {
            return playerName;
        }

        public long startMs() {
            return startMs;
        }

        public boolean window() {
            return window;
        }

        public boolean sampling() {
            return sampling;
        }

        public long lastLayerMs() {
            return lastLayerMs;
        }

        public int lastAnnouncedMinutes() {
            return lastAnnouncedMinutes;
        }

        public List<Activity> activities(long nowMs) {
            List<Activity> result = new ArrayList<Activity>(3);
            if (window) result.add(Activity.WINDOW);
            if (sampling) result.add(Activity.SAMPLING);
            if (layerFresh(nowMs)) result.add(Activity.LAYER);
            return result;
        }

        boolean layerFresh(long nowMs) {
            return lastLayerMs != Long.MIN_VALUE && nowMs - lastLayerMs < LAYER_ACTIVE_MS;
        }
    }

    private final Listener listener;
    private final Map<String, Session> sessions = new LinkedHashMap<String, Session>();

    public OpisSessionTracker(Listener listener) {
        this.listener = listener;
    }

    /**
     * 应用一次状态采样。
     *
     * @param playerId 玩家唯一标识，与登录连接无关，重连后沿用同一会话键
     * @param swing 是否持有 Opis 窗口订阅
     * @param sampling 该玩家发起的服务端采样是否仍在运行
     * @return 本次调用是否维持了会话
     */
    public boolean update(String playerId, String playerName, boolean swing, boolean sampling, long nowMs) {
        if (playerId == null) return false;

        Session session = sessions.get(playerId);
        boolean activity = swing || sampling || (session != null && session.layerFresh(nowMs));

        if (!activity) {
            if (session != null) {
                end(session, nowMs, swing || sampling ? "活动结束" : "所有 Opis 活动结束");
            }
            return false;
        }

        if (session == null) {
            session = new Session(playerId, playerName, nowMs);
            sessions.put(playerId, session);
            this.listener.announce("玩家 " + playerName + " 开始使用 Opis。");
            this.listener.log("[HorizonFix] Opis 会话开始：玩家=" + playerName);
        }

        session.playerName = playerName;
        session.window = swing;
        session.sampling = sampling;

        if (nowMs >= session.nextMilestoneMs) {
            announceMilestone(session, nowMs);
        }
        return true;
    }

    /** 记录一次已实际执行的图层请求；图层为唯一活动时由它续期会话。 */
    public void touchLayer(String playerId, String playerName, long nowMs) {
        if (playerId == null) return;
        Session session = sessions.get(playerId);
        if (session == null) {
            session = new Session(playerId, playerName, nowMs);
            sessions.put(playerId, session);
            this.listener.announce("玩家 " + playerName + " 开始使用 Opis。");
            this.listener.log("[HorizonFix] Opis 会话开始：玩家=" + playerName);
        }
        session.playerName = playerName;
        session.lastLayerMs = nowMs;
    }

    /** 玩家离线时清理其会话，仍在运行的服务端采样由调用方另行保留。 */
    public void remove(String playerId, String reason, long nowMs) {
        Session session = sessions.get(playerId);
        if (session != null) end(session, nowMs, reason);
    }

    /** 服务端停止时清理全部会话。 */
    public void clear(String reason, long nowMs) {
        for (Session session : new ArrayList<Session>(sessions.values())) {
            end(session, nowMs, reason);
        }
    }

    /** 当前仍计时的会话，按开始时间先后排列。 */
    public List<Session> sessions() {
        return new ArrayList<Session>(sessions.values());
    }

    public Session session(String playerId) {
        return sessions.get(playerId);
    }

    private void announceMilestone(Session session, long nowMs) {
        long elapsed = nowMs - session.startMs;
        long periods = elapsed / MILESTONE_PERIOD_MS;
        if (periods < 1) periods = 1;
        long minutes = elapsed / 60000L;
        if (minutes < 1) minutes = 1;

        session.lastAnnouncedMinutes = (int) minutes;
        session.nextMilestoneMs = session.startMs + (periods + 1) * MILESTONE_PERIOD_MS;
        this.listener.announce("玩家 " + session.playerName + " 已运行 Opis " + minutes + " 分钟。");
    }

    private void end(Session session, long nowMs, String reason) {
        sessions.remove(session.playerId);
        long minutes = Math.max(0L, (nowMs - session.startMs) / 60000L);
        this.listener.log("[HorizonFix] Opis 会话结束：玩家=" + session.playerName + "，用时 " + minutes + " 分钟，原因："
                + reason);
    }
}
