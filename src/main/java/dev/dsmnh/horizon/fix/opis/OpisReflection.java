package dev.dsmnh.horizon.fix.opis;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * 以反射读取并切换 Opis 的采集状态，不引入编译期依赖。
 *
 * <p>Opis 属可选模组：未安装或内部结构变化时全部方法安全返回默认值，调用方据此停用相关功能。
 * 读取的字段名取自 Opis 源码，这类类不参与 Minecraft 名称重映射，运行期名称与源码一致。</p>
 */
public final class OpisReflection {

    private static final Logger LOG = LogManager.getLogger("HorizonFix");

    /** Opis 中按实时统计执行的四个分析段，空闲时替换为空实现。 */
    private static final String[] REALTIME_SECTIONS = { "DIMENSION_TICK", "TICK", "PACKET_INBOUND", "PACKET_OUTBOUND" };

    private static boolean resolved;
    private static boolean available;
    private static String failure;

    private static Field trackerInstanceField;
    private static Field swingPlayersField;
    private static Field profilerRunField;
    private static Field scheduledCallsField;
    private static Method sectionValuesMethod;
    private static Method sectionNameMethod;
    private static Field sectionActiveProfilerField;
    private static Field sectionSuspendedProfilerField;

    private static Object emptyProfiler;
    private static boolean degraded;

    private OpisReflection() {}

    /** 解析 Opis 内部结构，失败时记录原因并返回 false。 */
    public static synchronized boolean resolve() {
        if (resolved) return available;
        resolved = true;
        try {
            Class<?> trackerClass = Class.forName("mcp.mobius.opis.events.PlayerTracker");
            trackerInstanceField = trackerClass.getField("INSTANCE");
            swingPlayersField = trackerClass.getField("playersSwing");

            Class<?> modClass = Class.forName("mcp.mobius.opis.modOpis");
            profilerRunField = modClass.getField("profilerRun");

            Class<?> tickHandlerClass = Class.forName("mcp.mobius.opis.events.OpisServerTickHandler");
            scheduledCallsField = tickHandlerClass.getDeclaredField("scheduledCalls");
            scheduledCallsField.setAccessible(true);

            Class<?> sectionClass = Class.forName("mcp.mobius.mobiuscore.profiler.ProfilerSection");
            sectionValuesMethod = sectionClass.getMethod("values");
            sectionNameMethod = sectionClass.getMethod("name");
            sectionActiveProfilerField = sectionClass.getDeclaredField("profiler");
            sectionActiveProfilerField.setAccessible(true);
            sectionSuspendedProfilerField = sectionClass.getDeclaredField("profilerSuspended");
            sectionSuspendedProfilerField.setAccessible(true);
            available = true;
        } catch (Throwable t) {
            available = false;
            failure = t.toString();
            LOG.info("[HorizonFix] 未找到可用的 Opis 内部结构，Opis 相关功能停用: {}", failure);
        }
        return available;
    }

    public static boolean available() {
        return resolve();
    }

    public static String failureReason() {
        return failure;
    }

    /** 当前打开 Opis 窗口的玩家集合，解析失败时为空。 */
    public static Set<?> swingPlayers() {
        if (!resolve()) return Collections.emptySet();
        try {
            Object tracker = trackerInstanceField.get(null);
            Object value = swingPlayersField.get(tracker);
            if (value instanceof Set) return (Set<?>) value;
        } catch (Throwable t) {
            degrade("读取 Opis 窗口订阅失败", t);
        }
        return Collections.emptySet();
    }

    /** Opis 服务端共享采样是否在运行。 */
    public static boolean profilerRun() {
        if (!resolve()) return false;
        try {
            return profilerRunField.getBoolean(null);
        } catch (Throwable t) {
            degrade("读取 Opis 采样状态失败", t);
            return false;
        }
    }

    /** Opis 是否还有排队的服务器任务；有排队任务的 tick 不能跳过。 */
    public static boolean hasScheduledCalls() {
        if (!resolve()) return false;
        try {
            Object handler = Class.forName("mcp.mobius.opis.events.OpisServerTickHandler").getField("INSTANCE")
                    .get(null);
            Object queue = scheduledCallsField.get(handler);
            return queue instanceof Collection && !((Collection<?>) queue).isEmpty();
        } catch (Throwable t) {
            degrade("读取 Opis 任务队列失败", t);
            return true;
        }
    }

    /**
     * 冻结或恢复四个实时分析段。
     *
     * <p>只替换实际执行的采集器，保留挂起引用：Opis 读取历史数据时一律取挂起引用并强制类型转换，
     * 一并替换会让图层与采样历史查询抛出类型转换异常。</p>
     *
     * @param frozen true 表示把实时采集替换为空实现
     * @return 是否成功切换
     */
    public static synchronized boolean setRealtimeFrozen(boolean frozen) {
        if (!resolve()) return false;
        try {
            for (Object section : (Object[]) sectionValuesMethod.invoke(null)) {
                String name = (String) sectionNameMethod.invoke(section);
                if (!isRealtimeSection(name)) continue;
                Object suspended = sectionSuspendedProfilerField.get(section);
                sectionActiveProfilerField.set(section, frozen ? emptyProfiler() : suspended);
            }
            return true;
        } catch (Throwable t) {
            degrade("切换 Opis 实时采集失败", t);
            return false;
        }
    }

    /** 读取各实时分析段的采集器描述，供查询显示实际状态。 */
    public static List<String> describeRealtimeSections() {
        List<String> result = new ArrayList<String>();
        if (!resolve()) return result;
        try {
            for (Object section : (Object[]) sectionValuesMethod.invoke(null)) {
                String name = (String) sectionNameMethod.invoke(section);
                if (!isRealtimeSection(name)) continue;
                Object active = sectionActiveProfilerField.get(section);
                boolean real = active != null && !"DummyProfiler".equals(active.getClass().getSimpleName());
                result.add(name + (real ? "=采集" : "=空转"));
            }
        } catch (Throwable t) {
            degrade("读取 Opis 实时分析段失败", t);
        }
        return result;
    }

    private static boolean isRealtimeSection(String name) {
        for (String candidate : REALTIME_SECTIONS) {
            if (candidate.equals(name)) return true;
        }
        return false;
    }

    private static Object emptyProfiler() throws Exception {
        if (emptyProfiler == null) {
            Class<?> dummy = Class.forName("mcp.mobius.mobiuscore.profiler.DummyProfiler");
            emptyProfiler = dummy.getConstructor().newInstance();
        }
        return emptyProfiler;
    }

    private static void degrade(String message, Throwable t) {
        if (degraded) return;
        degraded = true;
        LOG.warn("[HorizonFix] {}，Opis 相关功能改由原逻辑继续运行: {}", message, t.toString());
    }
}