package dev.dsmnh.horizon.fix.opis;

import java.util.ArrayList;
import java.util.List;

/**
 * 判定 Opis 是否需要保持工作状态。
 *
 * <p>只有存在真实需求时才解除休眠：有窗口订阅、服务端采样在运行，或有已获准的请求排队。
 * 其余时间 Opis 的实时统计交回空实现，日常游戏路径只保留一次状态判断。</p>
 */
public final class OpisDemandGate {

    private boolean awake;
    private int transitions;
    private int lastTransitionMs;

    /**
     * 按本次观测到的需求更新状态。
     *
     * @param window 是否存在窗口订阅
     * @param sampling 服务端采样是否在运行
     * @param pendingRequest 是否有排队或正在执行的请求
     * @return 状态是否发生变化
     */
    public boolean evaluate(boolean window, boolean sampling, boolean pendingRequest, int nowMs) {
        boolean wanted = window || sampling || pendingRequest;
        if (wanted == awake) return false;
        awake = wanted;
        transitions++;
        lastTransitionMs = nowMs;
        return true;
    }

    public boolean awake() {
        return awake;
    }

    /** 自服务器启动以来的状态切换次数，用于验收时确认空闲期没有反复切换。 */
    public int transitions() {
        return transitions;
    }

    public int lastTransitionMs() {
        return lastTransitionMs;
    }

    public void reset() {
        awake = false;
        transitions = 0;
        lastTransitionMs = 0;
    }

    /** 当前需求的文字说明，按固定顺序返回。 */
    public static List<String> reasons(boolean window, boolean sampling, boolean pendingRequest) {
        List<String> result = new ArrayList<String>(3);
        if (window) result.add("窗口订阅");
        if (sampling) result.add("服务端采样");
        if (pendingRequest) result.add("请求处理中");
        return result;
    }
}
