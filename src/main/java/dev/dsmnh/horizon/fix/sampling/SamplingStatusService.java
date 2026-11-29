package dev.dsmnh.horizon.fix.sampling;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 汇总各采样器的运行状态，供 {@code /horizonfix opis} 只读查询。
 *
 * <p>本类不引用 Minecraft 类型：每个采样器由独立适配器读取，适配器抛错时只记录覆盖缺项，
 * 不影响其余工具。查询结果是一次快照，不做缓存。</p>
 */
public final class SamplingStatusService {

    /** 查询条目的采样类别。 */
    public enum Tool {
        OPIS("Opis"),
        SPARK("Spark"),
        TIMINGS("Timings"),
        VANILLA_DEBUG("原版 debug"),
        JFR("JFR");

        private final String label;

        Tool(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    /** 一条采样记录。 */
    public static final class Entry {

        private final Tool tool;
        private final String activity;
        private final String source;
        private final long startedAtMs;
        private final boolean running;

        public Entry(Tool tool, String activity, String source, long startedAtMs, boolean running) {
            this.tool = tool;
            this.activity = activity;
            this.source = source;
            this.startedAtMs = startedAtMs;
            this.running = running;
        }

        public Tool tool() {
            return tool;
        }

        public String activity() {
            return activity;
        }

        public String source() {
            return source;
        }

        public long startedAtMs() {
            return startedAtMs;
        }

        public boolean running() {
            return running;
        }

        /** 距快照时刻的时长说明；起点未知时返回「时长未知」。 */
        public String duration(long nowMs) {
            if (startedAtMs <= 0L || nowMs < startedAtMs) return "时长未知";
            long seconds = (nowMs - startedAtMs) / 1000L;
            if (seconds < 60L) return seconds + " 秒";
            long minutes = seconds / 60L;
            if (minutes < 60L) return minutes + " 分钟";
            return (minutes / 60L) + " 小时 " + (minutes % 60L) + " 分钟";
        }
    }

    /** 单个采样器的状态读取器。 */
    public interface Adapter {

        String name();

        /** 读取当前运行中的条目；无法读取时抛出异常，由本类记为覆盖缺项。 */
        List<Entry> read(long nowMs) throws Exception;
    }

    /** 一次查询结果。 */
    public static final class Snapshot {

        private final List<Entry> entries;
        private final List<String> gaps;
        private final long takenAtMs;

        Snapshot(List<Entry> entries, List<String> gaps, long takenAtMs) {
            this.entries = Collections.unmodifiableList(entries);
            this.gaps = Collections.unmodifiableList(gaps);
            this.takenAtMs = takenAtMs;
        }

        public List<Entry> entries() {
            return entries;
        }

        public List<String> gaps() {
            return gaps;
        }

        public boolean complete() {
            return gaps.isEmpty();
        }

        public long takenAtMs() {
            return takenAtMs;
        }
    }

    private final List<Adapter> adapters = new ArrayList<Adapter>();

    public SamplingStatusService add(Adapter adapter) {
        if (adapter != null) adapters.add(adapter);
        return this;
    }

    /** 逐个读取适配器，异常记入覆盖缺项。 */
    public Snapshot collect(long nowMs) {
        List<Entry> entries = new ArrayList<Entry>();
        List<String> gaps = new ArrayList<String>();
        for (Adapter adapter : adapters) {
            try {
                List<Entry> read = adapter.read(nowMs);
                if (read != null) {
                    for (Entry entry : read) {
                        if (entry != null && entry.running()) entries.add(entry);
                    }
                }
            } catch (Throwable t) {
                gaps.add(adapter.name() + "：" + describe(t));
            }
        }
        return new Snapshot(entries, gaps, nowMs);
    }

    /** 覆盖缺项说明：优先使用异常消息，缺失时退回类型名。 */
    static String describe(Throwable t) {
        if (t == null) return "未知错误";
        String message = t.getMessage();
        if (message == null || message.isEmpty()) return t.getClass().getSimpleName();
        return message;
    }
}
