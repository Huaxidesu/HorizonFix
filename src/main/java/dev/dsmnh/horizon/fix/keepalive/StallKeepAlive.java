package dev.dsmnh.horizon.fix.keepalive;

import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.LockSupport;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.S00PacketKeepAlive;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.EnumChatFormatting;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import dev.dsmnh.horizon.fix.FixConfig;
import io.netty.channel.Channel;

/**
 * 主线程停顿期间的连接保活。
 *
 * <p>服务端主线程被长时间占用时，在线客户端在连续 20 秒收不到任何下行数据后由自身的
 * 读超时关闭连接（{@code NetworkManager.provideLanClient} 装配的 {@code ReadTimeoutHandler(20)}），
 * 代理与后端随后把这次断开记为玩家退出。本类用一个独立的守护线程监视主线程的时间戳，
 * 判定停滞后按固定间隔向每个在线玩家的 Netty 通道直接写入 {@code S00PacketKeepAlive}，
 * 使客户端、代理、服务端三方的读超时定时器持续被重置。</p>
 *
 * <p>写入走 {@link NetworkManager#channel()} 得到的真实通道，不经过网络管理器的出站队列，
 * 因此不依赖主线程推进；也不使用反射与字节码改写。</p>
 */
public final class StallKeepAlive {

    private static final Logger LOG = LogManager.getLogger("HorizonFix");

    /** 守护线程的轮询间隔，单位纳秒。 */
    private static final long POLL_NANOS = 200L * 1000000L;

    /** 在线玩家快照。登录与登出在主线程上维护，守护线程只读。 */
    private static final CopyOnWriteArrayList<EntityPlayerMP> PLAYERS = new CopyOnWriteArrayList<EntityPlayerMP>();

    private static final AtomicInteger SEQUENCE = new AtomicInteger();

    private static final AtomicLong LAST_TICK_NANOS = new AtomicLong(System.nanoTime());

    private static final AtomicLong LAST_IDLE_MS = new AtomicLong();

    private static final AtomicLong SENT_TOTAL = new AtomicLong();

    private static final AtomicInteger STALL_TOTAL = new AtomicInteger();

    private static volatile boolean running;

    private static volatile Thread worker;

    private static volatile boolean inStall;

    private static volatile long stallStartNanos;

    private static volatile long lastStallMs;

    private static volatile int lastStallPlayers;

    private static volatile long lastStallSent;

    private static volatile boolean resumeNoticePending;

    private static int anomalyBudget = 8;

    /** 供事件总线实例化；状态全部由静态字段承载，多个实例共享同一份数据。 */
    public StallKeepAlive() {}

    /** 服务端世界已就绪：清空上一次运行的残留状态并启动守护线程。 */
    public static void start() {
        if (!FixConfig.keepAliveEnabled) {
            LOG.info("[HorizonFix] 主线程停顿保活已关闭");
            return;
        }
        reset();
        running = true;
        Thread thread = new Thread(new Runnable() {

            @Override
            public void run() {
                loop();
            }
        }, "HorizonFix-StallKeepAlive");
        thread.setDaemon(true);
        worker = thread;
        thread.start();
        LOG.info("[HorizonFix] 主线程停顿保活已启动：判定阈值 {} 毫秒，补发间隔 {} 毫秒",
                Integer.valueOf(FixConfig.keepAliveStallThresholdMs),
                Integer.valueOf(FixConfig.keepAliveIntervalMs));
    }

    /** 服务端停止：中断守护线程。 */
    public static void stop() {
        boolean wasEnabled = FixConfig.keepAliveEnabled;
        running = false;
        Thread thread = worker;
        worker = null;
        if (thread != null) {
            thread.interrupt();
        }
        PLAYERS.clear();
        if (wasEnabled) {
            LOG.info("[HorizonFix] 主线程停顿保活已停止");
        }
    }

    /** 每次服务端启动前把所有统计清零。 */
    public static void reset() {
        PLAYERS.clear();
        LAST_TICK_NANOS.set(System.nanoTime());
        LAST_IDLE_MS.set(0L);
        SENT_TOTAL.set(0L);
        STALL_TOTAL.set(0);
        inStall = false;
        stallStartNanos = 0L;
        lastStallMs = 0L;
        lastStallPlayers = 0;
        lastStallSent = 0L;
        resumeNoticePending = false;
        anomalyBudget = 8;
    }

    /** 主线程每 tick 末刷新时间戳，并在恢复后的第一个 tick 发出提示。 */
    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        LAST_TICK_NANOS.set(System.nanoTime());
        if (resumeNoticePending) {
            resumeNoticePending = false;
            announceResume();
        }
    }

    @SubscribeEvent
    public void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.player instanceof EntityPlayerMP && !PLAYERS.contains(event.player)) {
            PLAYERS.add((EntityPlayerMP) event.player);
        }
    }

    @SubscribeEvent
    public void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        PLAYERS.remove(event.player);
    }

    /** 当前在线玩家快照的人数。 */
    public static int onlineCount() {
        return PLAYERS.size();
    }

    /** 距离最近一次主线程 tick 的毫秒数。 */
    public static long idleMillis() {
        return (System.nanoTime() - LAST_TICK_NANOS.get()) / 1000000L;
    }

    public static boolean isWorkerAlive() {
        Thread thread = worker;
        return thread != null && thread.isAlive();
    }

    public static long sentTotal() {
        return SENT_TOTAL.get();
    }

    public static int stallTotal() {
        return STALL_TOTAL.get();
    }

    public static long lastStallMillis() {
        return lastStallMs;
    }

    public static long lastIdleMillis() {
        return LAST_IDLE_MS.get();
    }

    /** 在主线程上制造一次停顿，只用于验证。 */
    public static void stallNow(int seconds) throws InterruptedException {
        Thread.sleep(seconds * 1000L);
    }

    /** 守护线程主体：任何异常只记录日志，不在循环内退出。 */
    private static void loop() {
        long nextSendNanos = 0L;
        while (running) {
            try {
                LockSupport.parkNanos(POLL_NANOS);
                if (!running) break;
                long now = System.nanoTime();
                long idleMs = (now - LAST_TICK_NANOS.get()) / 1000000L;
                LAST_IDLE_MS.set(idleMs);
                if (idleMs >= FixConfig.keepAliveStallThresholdMs) {
                    if (!inStall) {
                        inStall = true;
                        stallStartNanos = now;
                        nextSendNanos = now;
                        STALL_TOTAL.incrementAndGet();
                    }
                    if (now - nextSendNanos >= 0L) {
                        int sent = broadcast();
                        lastStallPlayers = PLAYERS.size();
                        lastStallSent = sent;
                        nextSendNanos = now + FixConfig.keepAliveIntervalMs * 1000000L;
                    }
                } else if (inStall) {
                    finishStall();
                }
            } catch (Throwable t) {
                reportAnomaly(t);
            }
        }
    }

    /** 停顿结束：结算时长与补发量，按配置决定恢复提示。 */
    private static void finishStall() {
        long elapsedMs = (System.nanoTime() - stallStartNanos) / 1000000L;
        inStall = false;
        lastStallMs = elapsedMs;
        if (FixConfig.keepAliveLogOnStall) {
            LOG.info("[HorizonFix] 主线程停顿 {}.{} 秒结束，在线 {} 人，最后一轮补发心跳 {} 条，累计 {} 条",
                    Long.valueOf(elapsedMs / 1000L),
                    Long.valueOf(elapsedMs % 1000L / 100L),
                    Integer.valueOf(lastStallPlayers),
                    Long.valueOf(lastStallSent),
                    Long.valueOf(SENT_TOTAL.get()));
        }
        if (FixConfig.keepAliveNotifyOnResume && elapsedMs >= FixConfig.keepAliveNotifyResumeMinMs) {
            resumeNoticePending = true;
        }
    }

    /** 向在线玩家补发一轮心跳，返回成功写入的条数。 */
    private static int broadcast() {
        int sent = 0;
        for (EntityPlayerMP player : PLAYERS) {
            try {
                if (player == null) continue;
                NetHandlerPlayServer handler = player.playerNetServerHandler;
                if (handler == null) continue;
                NetworkManager manager = handler.netManager;
                if (manager == null || !manager.isChannelOpen()) continue;
                Channel channel = manager.channel();
                if (channel == null || !channel.isActive()) continue;
                channel.writeAndFlush(new S00PacketKeepAlive(SEQUENCE.incrementAndGet()));
                sent++;
            } catch (Throwable t) {
                reportAnomaly(t);
            }
        }
        SENT_TOTAL.addAndGet(sent);
        return sent;
    }

    /** 恢复提示只在主线程上发送，避免在守护线程触碰世界状态。 */
    private static void announceResume() {
        String text = EnumChatFormatting.YELLOW + "[HorizonFix] " + EnumChatFormatting.RESET
                + "服务器刚刚停顿 " + (lastStallMs / 1000L) + " 秒，停顿期间已自动维持心跳，无需重连。";
        for (EntityPlayerMP player : PLAYERS) {
            try {
                if (player == null) continue;
                player.addChatMessage(new ChatComponentText(text));
            } catch (Throwable t) {
                reportAnomaly(t);
            }
        }
    }

    /** 异常只报告有限次数，避免停顿期间刷屏。 */
    private static void reportAnomaly(Throwable t) {
        if (anomalyBudget <= 0) return;
        anomalyBudget--;
        LOG.warn("[HorizonFix] 保活线程异常，已忽略并继续运行：" + t, t);
    }
}
