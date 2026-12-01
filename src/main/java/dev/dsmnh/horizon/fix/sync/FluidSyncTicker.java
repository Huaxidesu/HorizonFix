package dev.dsmnh.horizon.fix.sync;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/**
 * 把服务端的 tick 推进传给 {@link FluidSyncGuard}。
 *
 * <p>守卫的去重窗口与停发时长都以 tick 为单位，需要一个单调递增的 tick 序号；这里只做
 * 一次自增，不读世界状态，也不做任何扫描。</p>
 */
public final class FluidSyncTicker {

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        FluidSyncGuard.tick();
    }
}
