package dev.dsmnh.horizon.fix.sampling;

import java.lang.management.ManagementFactory;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.server.MinecraftServer;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * 生产服镜像上实际具备的采样器读取器。
 *
 * <p>Opis 与 Spark 通过反射读取其运行状态，Crucible 的 Timings 通过反射探测，
 * JFR 走 {@code javax.management} 的标准查询接口，均不引入编译期依赖。</p>
 */
public final class SamplingAdapters {

    private static final Logger LOG = LogManager.getLogger("HorizonFix");

    private SamplingAdapters() {}

    /** Opis：服务端共享采样与实时统计。 */
    public static SamplingStatusService.Adapter opis() {
        return new SamplingStatusService.Adapter() {

            @Override
            public String name() {
                return "Opis";
            }

            @Override
            public List<SamplingStatusService.Entry> read(long nowMs) throws Exception {
                List<SamplingStatusService.Entry> result = new ArrayList<SamplingStatusService.Entry>(2);
                Class<?> modClass = Class.forName("mcp.mobius.opis.modOpis");
                boolean running = modClass.getField("profilerRun").getBoolean(null);
                if (running) {
                    Class<?> tickClass = Class.forName("mcp.mobius.opis.events.OpisServerTickHandler");
                    Object handler = tickClass.getField("INSTANCE").get(null);
                    long startedAt = dev.dsmnh.horizon.fix.opis.OpisBroadcastService.samplingStartedAtMs();
                    if (startedAt <= 0L) {
                        long elapsedTicks = tickClass.getField("profilerUpdateTickCounter").getLong(handler);
                        startedAt = elapsedTicks > 0 ? nowMs - elapsedTicks * 50L : 0L;
                    }
                    String source = dev.dsmnh.horizon.fix.opis.OpisBroadcastService.describeSamplingOwner();
                    result.add(new SamplingStatusService.Entry(
                            SamplingStatusService.Tool.OPIS,
                            "服务端采样",
                            source,
                            startedAt,
                            true));
                }
                return result;
            }
        };
    }

    /** Spark：活动采样与自动后台采样。 */
    public static SamplingStatusService.Adapter spark() {
        return new SamplingStatusService.Adapter() {

            @Override
            public String name() {
                return "Spark";
            }

            @Override
            public List<SamplingStatusService.Entry> read(long nowMs) throws Exception {
                Object platform = dev.dsmnh.horizon.fix.opis.OpisBroadcastService.sparkPlatform();
                if (platform == null) return Collections.emptyList();
                Object container = platform.getClass().getMethod("getSamplerContainer").invoke(platform);
                Object sampler = container.getClass().getMethod("getActiveSampler").invoke(container);
                if (sampler == null) return Collections.emptyList();
                Class<?> samplerType = Class.forName("me.lucko.spark.common.sampler.Sampler");
                boolean background = (Boolean) samplerType.getMethod("isRunningInBackground").invoke(sampler);
                Object type = samplerType.getMethod("getType").invoke(sampler);
                Object mode = samplerType.getMethod("getMode").invoke(sampler);
                long startedAt = 0L;
                try {
                    Object start = samplerType.getMethod("getStartTime").invoke(sampler);
                    if (start instanceof Long && ((Long) start).longValue() > 0L) {
                        startedAt = ((Long) start).longValue();
                    }
                } catch (Throwable ignored) {
                    // 采样器尚未写入起始时刻时读到一个异常标记，按「时长未知」显示。
                }
                String activity = describeSampler(type, mode);
                List<SamplingStatusService.Entry> result = new ArrayList<SamplingStatusService.Entry>(1);
                result.add(new SamplingStatusService.Entry(
                        SamplingStatusService.Tool.SPARK,
                        activity,
                        background ? "自动后台" : "玩家或控制台",
                        startedAt,
                        true));
                return result;
            }
        };
    }

    /** Crucible 的 Timings：服务器级的计时采集。 */
    public static SamplingStatusService.Adapter timings() {
        return new SamplingStatusService.Adapter() {

            @Override
            public String name() {
                return "Crucible Timings";
            }

            @Override
            public List<SamplingStatusService.Entry> read(long nowMs) throws Exception {
                Class<?> timings;
                try {
                    timings = Class.forName("co.aikar.timings.Timings");
                } catch (ClassNotFoundException e) {
                    return Collections.emptyList();
                }
                boolean enabled = (Boolean) timings.getMethod("isTimingsEnabled").invoke(null);
                if (!enabled) return Collections.emptyList();
                List<SamplingStatusService.Entry> result = new ArrayList<SamplingStatusService.Entry>(1);
                result.add(new SamplingStatusService.Entry(
                        SamplingStatusService.Tool.TIMINGS,
                        "计时采集",
                        "配置或命令",
                        0L,
                        true));
                return result;
            }
        };
    }

    /** 原版 debug：{@code /debug start} 打开的运行时性能分析。 */
    public static SamplingStatusService.Adapter vanillaDebug() {
        return new SamplingStatusService.Adapter() {

            @Override
            public String name() {
                return "原版 debug";
            }

            @Override
            public List<SamplingStatusService.Entry> read(long nowMs) throws Exception {
                MinecraftServer server = MinecraftServer.getServer();
                if (server == null || server.theProfiler == null) return Collections.emptyList();
                Field flag = server.theProfiler.getClass().getField("field_76327_a");
                boolean running = flag.getBoolean(server.theProfiler);
                if (!running) return Collections.emptyList();
                List<SamplingStatusService.Entry> result = new ArrayList<SamplingStatusService.Entry>(1);
                result.add(new SamplingStatusService.Entry(
                        SamplingStatusService.Tool.VANILLA_DEBUG,
                        "运行时性能分析",
                        "命令或程序调用",
                        0L,
                        true));
                return result;
            }
        };
    }

    /** JFR：当前 JVM 中处于运行状态的录制。 */
    public static SamplingStatusService.Adapter jfr() {
        return new SamplingStatusService.Adapter() {

            @Override
            public String name() {
                return "JFR";
            }

            @Override
            public List<SamplingStatusService.Entry> read(long nowMs) throws Exception {
                Class<?> recorderClass;
                try {
                    recorderClass = Class.forName("jdk.jfr.FlightRecorder");
                } catch (ClassNotFoundException e) {
                    return Collections.emptyList();
                }
                List<?> recordings;
                try {
                    recordings = (List<?>) recorderClass.getMethod("getRecordings").invoke(null);
                } catch (Throwable t) {
                    // JFR 未初始化时 HotSpot 内部可能抛空指针，此处按「无录制」处理。
                    return Collections.emptyList();
                }
                if (recordings == null) return Collections.emptyList();
                List<SamplingStatusService.Entry> result = new ArrayList<SamplingStatusService.Entry>(2);
                for (Object recording : recordings) {
                    if (recording == null) continue;
                    Object state;
                    try {
                        state = recording.getClass().getMethod("getState").invoke(recording);
                    } catch (Throwable t) {
                        continue;
                    }
                    if (!"RUNNING".equals(String.valueOf(state))) continue;
                    long startTime = 0L;
                    try {
                        Object start = recording.getClass().getMethod("getStartTime").invoke(recording);
                        if (start instanceof java.time.Instant) {
                            startTime = ((java.time.Instant) start).toEpochMilli();
                        }
                    } catch (Throwable ignored) {
                        // 起点不可读时按「时长未知」显示。
                    }
                    result.add(new SamplingStatusService.Entry(
                            SamplingStatusService.Tool.JFR,
                            "JVM 性能录制",
                            "JVM（来源未知）",
                            startTime,
                            true));
                }
                return result;
            }
        };
    }

    /** 采样引擎与统计模式的说明文字。 */
    private static String describeSampler(Object type, Object mode) {
        String engine = "JAVA".equals(String.valueOf(type)) ? "CPU" : "异步";
        String statistic = "ALLOCATION".equals(String.valueOf(mode)) ? "内存分配" : "执行时间";
        return "采样 " + engine + " · " + statistic;
    }

    static void logFailure(String what, Throwable t) {
        LOG.warn("[HorizonFix] 读取 {} 状态失败: {}", what, t.toString());
    }

    static String threadName() {
        return ManagementFactory.getRuntimeMXBean().getName();
    }
}