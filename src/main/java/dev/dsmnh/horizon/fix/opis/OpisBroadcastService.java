package dev.dsmnh.horizon.fix.opis;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ChatComponentText;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

import dev.dsmnh.horizon.fix.FixConfig;

/**
 * Opis 使用计时、公屏播报与按需采集的统一入口。
 *
 * <p>每个服务器 tick 结束时读取一次 Opis 的实际状态：有窗口订阅或服务端采样的玩家进入会话，
 * 会话满 5 分钟刻度时向全服播报；没有任何需求时把 Opis 的实时分析段交回空实现。
 * 本类只做状态聚合，不启动额外线程，也不遍历无关玩家。</p>
 */
public final class OpisBroadcastService {

    private static final Logger LOG = LogManager.getLogger("HorizonFix");

    private static volatile OpisBroadcastService instance;

    private final OpisSessionTracker tracker;
    private final OpisDemandGate gate = new OpisDemandGate();

    private boolean frozen;
    private boolean ownerMissingNoted;
    private boolean unavailableLogged;

    private OpisBroadcastService() {
        this.tracker = new OpisSessionTracker(new OpisSessionTracker.Listener() {

            @Override
            public void announce(String message) {
                broadcast(message);
            }

            @Override
            public void log(String message) {
                LOG.info(message);
            }
        });
    }

    /** 注册到 FML 总线的监听器；不注册时不产生任何开销。 */
    public static OpisBroadcastService create() {
        return new OpisBroadcastService();
    }

    public static void start() {
        instance = new OpisBroadcastService();
        FMLCommonHandler.instance().bus().register(instance);
        LOG.info("[HorizonFix] Opis 播报与按需采集已启动：播报={}，按需采集={}",
                FixConfig.opisBroadcastEnabled, FixConfig.opisOnDemandEnabled);
    }

    public static void stop() {
        OpisBroadcastService service = instance;
        instance = null;
        if (service != null) {
            service.reset();
            LOG.info("[HorizonFix] Opis 播报与按需采集已停止");
        }
    }

    /** 服务器 tick 是否允许执行 Opis 的周期工作；空闲时为 false。 */
    public static boolean isOpisWorkNeeded() {
        OpisBroadcastService service = instance;
        if (service == null) return true;
        return service.needed();
    }

    /**
     * 反射取得 Spark 的平台实例。
     *
     * <p>Spark 的服务器插件把平台存在受保护字段里，这里按 FML 的模组实例取宿主对象再读字段；
     * 未安装 Spark 或结构不符时返回空值。</p>
     */
    public static Object sparkPlatform() {
        try {
            Class<?> loaderClass = Class.forName("cpw.mods.fml.common.Loader");
            Object loader = loaderClass.getMethod("instance").invoke(null);
            Object indexed = loaderClass.getMethod("getIndexedModList").invoke(loader);
            if (!(indexed instanceof java.util.Map)) return null;
            Object container = ((java.util.Map<?, ?>) indexed).get("spark");
            if (container == null) return null;
            Object mod = container.getClass().getMethod("getMod").invoke(container);
            if (mod == null) return null;
            java.lang.reflect.Field active = mod.getClass().getDeclaredField("activeServerPlugin");
            active.setAccessible(true);
            Object plugin = active.get(mod);
            if (plugin == null) return null;
            java.lang.reflect.Field platform = plugin.getClass().getSuperclass().getDeclaredField("platform");
            platform.setAccessible(true);
            return platform.get(plugin);
        } catch (Throwable t) {
            return null;
        }
    }

    /** 当前服务端采样的发起者描述，供查询显示。 */
    public static String describeSamplingOwner() {
        String name = OpisActivityRegistry.samplingOwnerName();
        if (name != null) return name;
        String source = OpisActivityRegistry.samplingSource();
        return source != null ? source : "来源未知";
    }

    /** 本轮服务端采样的起始时刻；0 表示尚未观测到。 */
    public static long samplingStartedAtMs() {
        return OpisActivityRegistry.samplingStartedMs();
    }

    /** 当前服务器上的服务实例，未启动时为空。 */
    public static OpisBroadcastService current() {
        return instance;
    }

    /** 当前仍计时的会话，供命令行查询。 */
    public List<OpisSessionTracker.Session> sessions(long nowMs) {
        long now = nowMs > 0L ? nowMs : System.currentTimeMillis();
        for (Map.Entry<String, Long> entry : OpisActivityRegistry.layerTimes().entrySet()) {
            if (now - entry.getValue() >= OpisSessionTracker.LAYER_ACTIVE_MS) continue;
            tracker.touchLayer(entry.getKey(), OpisActivityRegistry.layerName(entry.getKey()), entry.getValue());
        }
        return tracker.sessions();
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        try {
            tick();
        } catch (Throwable t) {
            LOG.warn("[HorizonFix] Opis 状态聚合失败，本轮跳过", t);
        }
    }

    private void tick() {
        if (!FixConfig.opisBroadcastEnabled && !FixConfig.opisOnDemandEnabled) return;
        if (!OpisReflection.available()) {
            if (!unavailableLogged) {
                unavailableLogged = true;
                LOG.info("[HorizonFix] Opis 状态不可读，播报与按需采集未生效：{}", OpisReflection.failureReason());
            }
            return;
        }

        long now = System.currentTimeMillis();
        Set<EntityPlayerMP> swing = swingPlayers();
        boolean sampling = OpisReflection.profilerRun();
        boolean pending = OpisReflection.hasScheduledCalls();

        if (sampling && OpisActivityRegistry.samplingStartedMs() == 0L) {
            OpisActivityRegistry.noteSamplingObserved();
        }
        if (!sampling) {
            OpisActivityRegistry.clearSampling();
            ownerMissingNoted = false;
        }

        if (FixConfig.opisBroadcastEnabled) {
            updateSessions(swing, sampling, now);
        }

        if (FixConfig.opisOnDemandEnabled) {
            applyGate(!swing.isEmpty(), sampling, pending, now);
        }
    }

    private void updateSessions(Set<EntityPlayerMP> swing, boolean sampling, long now) {
        String ownerId = OpisActivityRegistry.samplingOwnerId();

        for (Map.Entry<String, Long> entry : OpisActivityRegistry.layerTimes().entrySet()) {
            long seen = entry.getValue();
            if (now - seen >= OpisSessionTracker.LAYER_ACTIVE_MS) continue;
            tracker.touchLayer(entry.getKey(), OpisActivityRegistry.layerName(entry.getKey()), seen);
        }

        Set<String> ids = new LinkedHashSet<String>();
        for (OpisSessionTracker.Session session : tracker.sessions()) {
            ids.add(session.playerId());
        }
        for (EntityPlayerMP player : swing) {
            if (player != null) ids.add(playerId(player));
        }
        if (ownerId != null) ids.add(ownerId);

        for (String id : ids) {
            EntityPlayerMP player = findPlayer(id);
            String name = player != null ? player.getCommandSenderName() : nameOf(id, swing);
            boolean hasWindow = player != null && swing.contains(player);
            boolean ownsSampling = id.equals(ownerId);
            tracker.update(id, name, hasWindow, ownsSampling, now);
        }

        if (!sampling) {
            for (String id : new LinkedHashSet<String>(layerIds(now))) {
                tracker.update(id, nameOf(id, swing), false, false, now);
            }
        }
    }

    private Set<String> layerIds(long now) {
        Set<String> ids = new LinkedHashSet<String>();
        for (Map.Entry<String, Long> entry : OpisActivityRegistry.layerTimes().entrySet()) {
            if (now - entry.getValue() < OpisSessionTracker.LAYER_ACTIVE_MS) ids.add(entry.getKey());
        }
        return ids;
    }

    private void applyGate(boolean window, boolean sampling, boolean pending, long now) {
        boolean changed = gate.evaluate(window, sampling, pending, (int) (now & 0x7fffffff));
        boolean wantFrozen = !gate.awake();
        if (!changed && wantFrozen == frozen) return;

        boolean ok = OpisReflection.setRealtimeFrozen(wantFrozen);
        if (!ok) return;
        frozen = wantFrozen;
        if (frozen) {
            LOG.info("[HorizonFix] Opis 进入休眠：实时分析段已停用");
        } else {
            LOG.info("[HorizonFix] Opis 按需启用：{}", OpisDemandGate.reasons(window, sampling, pending));
        }
    }

    private Set<EntityPlayerMP> swingPlayers() {
        Set<EntityPlayerMP> result = new LinkedHashSet<EntityPlayerMP>();
        for (Object candidate : OpisReflection.swingPlayers()) {
            if (candidate instanceof EntityPlayerMP) result.add((EntityPlayerMP) candidate);
        }
        return result;
    }

    private boolean needed() {
        if (!FixConfig.opisOnDemandEnabled) return true;
        if (!OpisReflection.available()) return true;
        return !OpisReflection.swingPlayers().isEmpty() || OpisReflection.profilerRun()
                || OpisReflection.hasScheduledCalls();
    }

    private static EntityPlayerMP findPlayer(String playerId) {
        MinecraftServer server = MinecraftServer.getServer();
        if (server == null) return null;
        List<?> players = server.getConfigurationManager().playerEntityList;
        for (Object candidate : players) {
            if (candidate instanceof EntityPlayerMP && playerId.equals(playerId((EntityPlayerMP) candidate))) {
                return (EntityPlayerMP) candidate;
            }
        }
        return null;
    }

    private String nameOf(String playerId, Set<EntityPlayerMP> swing) {
        EntityPlayerMP player = findPlayer(playerId);
        if (player != null) return player.getCommandSenderName();
        for (OpisSessionTracker.Session session : tracker.sessions()) {
            if (session.playerId().equals(playerId)) return session.playerName();
        }
        String layerName = OpisActivityRegistry.layerName(playerId);
        return layerName != null ? layerName : "未知玩家";
    }

    static String playerId(EntityPlayerMP player) {
        return player.getUniqueID().toString();
    }

    private static void broadcast(String message) {
        try {
            MinecraftServer server = MinecraftServer.getServer();
            if (server == null || server.getConfigurationManager() == null) return;
            server.getConfigurationManager().sendChatMsg(new ChatComponentText("[HorizonFix] " + message));
        } catch (Throwable t) {
            LOG.warn("[HorizonFix] 发送 Opis 播报失败: {}", t.toString());
        }
    }

    private void reset() {
        tracker.clear("服务器停止", System.currentTimeMillis());
        gate.reset();
        OpisActivityRegistry.clearLayers();
        OpisActivityRegistry.clearSampling();
        if (frozen) {
            OpisReflection.setRealtimeFrozen(false);
            frozen = false;
        }
    }
}