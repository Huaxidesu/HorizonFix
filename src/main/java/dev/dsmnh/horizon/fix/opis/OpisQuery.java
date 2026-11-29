package dev.dsmnh.horizon.fix.opis;

import java.util.ArrayList;
import java.util.List;

import dev.dsmnh.horizon.fix.FixConfig;
import dev.dsmnh.horizon.fix.sampling.SamplingAdapters;
import dev.dsmnh.horizon.fix.sampling.SamplingStatusService;

/**
 * 生成 {@code /horizonfix opis} 的只读查询结果。
 *
 * <p>结果由已接入的采样器状态与 Opis 自身活动组成，仅回复执行者；读取失败时在末尾列出覆盖缺项。
 * 查询不触发任何采集，也不唤醒处于休眠的 Opis。</p>
 */
public final class OpisQuery {

    private OpisQuery() {}

    /** 生成查询正文；每行都不带前缀，由调用方统一着色发送。 */
    public static List<String> lines(long nowMs) {
        List<String> lines = new ArrayList<String>();

        SamplingStatusService service = new SamplingStatusService()
                .add(SamplingAdapters.opis())
                .add(SamplingAdapters.spark())
                .add(SamplingAdapters.timings())
                .add(SamplingAdapters.vanillaDebug())
                .add(SamplingAdapters.jfr());
        SamplingStatusService.Snapshot snapshot = service.collect(nowMs);

        lines.add("当前采样或录制 " + snapshot.entries().size() + " 项");
        for (SamplingStatusService.Entry entry : snapshot.entries()) {
            lines.add(" " + entry.tool().label() + " " + entry.activity() + " · " + entry.source() + " · "
                    + entry.duration(nowMs));
        }

        if (!snapshot.complete()) {
            for (String gap : snapshot.gaps()) {
                lines.add(" 覆盖不完整：" + gap);
            }
        }

        List<String> background = new ArrayList<String>();
        if (!OpisReflection.available()) {
            background.add(" Opis 未接入：" + OpisReflection.failureReason());
        } else {
            List<String> sections = OpisReflection.describeRealtimeSections();
            if (!sections.isEmpty()) {
                background.add(" Opis 实时分析段：" + join(sections));
            }
            if (FixConfig.opisOnDemandEnabled) {
                background.add(" Opis 按需采集：" + (isSleeping() ? "休眠中" : "运行中"));
            } else {
                background.add(" Opis 按需采集：已关闭");
            }
        }

        List<OpisSessionTracker.Session> sessions = sessions(nowMs);
        background.add(" Opis 会话 " + sessions.size() + " 项");
        for (OpisSessionTracker.Session session : sessions) {
            background.add(" " + session.playerName() + " · " + describeActivities(session.activities(nowMs)) + " · "
                    + duration(nowMs - session.startMs()));
        }

        lines.addAll(background);
        return lines;
    }

    /** 休眠判定：三个需求同时不存在。 */
    private static boolean isSleeping() {
        return OpisReflection.swingPlayers().isEmpty() && !OpisReflection.profilerRun()
                && !OpisReflection.hasScheduledCalls();
    }

    private static List<OpisSessionTracker.Session> sessions(long nowMs) {
        OpisBroadcastService service = OpisBroadcastService.current();
        if (service == null) return new ArrayList<OpisSessionTracker.Session>();
        return service.sessions(nowMs);
    }

    private static String describeActivities(List<OpisSessionTracker.Activity> activities) {
        StringBuilder builder = new StringBuilder();
        for (OpisSessionTracker.Activity activity : activities) {
            if (builder.length() > 0) builder.append('、');
            if (activity == OpisSessionTracker.Activity.WINDOW) builder.append("窗口订阅");
            else if (activity == OpisSessionTracker.Activity.SAMPLING) builder.append("服务端采样");
            else builder.append("地图图层");
        }
        return builder.length() == 0 ? "无活动" : builder.toString();
    }

    static String duration(long millis) {
        if (millis < 0L) return "时长未知";
        long seconds = millis / 1000L;
        if (seconds < 60L) return seconds + " 秒";
        long minutes = seconds / 60L;
        if (minutes < 60L) return minutes + " 分钟";
        return (minutes / 60L) + " 小时 " + (minutes % 60L) + " 分钟";
    }

    private static String join(List<String> values) {
        StringBuilder builder = new StringBuilder();
        for (String value : values) {
            if (builder.length() > 0) builder.append('，');
            builder.append(value);
        }
        return builder.toString();
    }
}