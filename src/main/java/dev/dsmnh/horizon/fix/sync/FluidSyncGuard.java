package dev.dsmnh.horizon.fix.sync;

import java.lang.reflect.Field;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fluids.Fluid;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import appeng.api.storage.data.IAEFluidStack;

import com.glodblock.github.network.SPacketFluidUpdate;

import dev.dsmnh.horizon.fix.FixConfig;

/**
 * AE2FC 容器流体同步的发包守卫。
 *
 * <p>流体接口、流体配置容器与原料缓冲容器每 tick 都重建一份完整的流体表，并逐个观察者
 * 发送整表。表内容绝大多数 tick 完全相同，重复发送只占用带宽与主线程；而发送本身是
 * {@code writeAndFlush}，在网络线程与主线程互相等待时该调用不会返回，主线程就此停住，
 * 最终由看门狗结束进程。</p>
 *
 * <p>守卫在发包处提供三项控制：内容摘要相同的连续发送被跳过；同一玩家两次发送之间至少
 * 间隔 {@code minTicks}；单次发送耗时超过 {@code stallMs} 时判定为阻塞，向该玩家停发
 * {@code cooldownTicks}。</p>
 *
 * <p>所有方法都可以在任意线程调用，状态按玩家保存并随玩家对象回收。任何一环出现异常
 * 都按「应当发送」处理，即退化为上行原本的行为，不会导致容器不同步。</p>
 */
public final class FluidSyncGuard {

    private static final Logger LOG = LogManager.getLogger("HorizonFix");

    /** 摘要相同时允许跳过的最大连续 tick 数，超过后强制放行一次，避免状态长期不同步。 */
    private static final long DUPLICATE_WINDOW_TICKS = 100L;

    /** 反射读取失败后不再重试，去重随之关闭。 */
    private static boolean reflectiveBroken = false;

    private static boolean loggedSkip = false;

    private static boolean loggedCooldown = false;

    private static Field listField = null;

    private static boolean listFieldResolved = false;

    /** 单个玩家的发送状态。 */
    private static final class PlayerState {

        /** 上一次判定为允许发送的 tick。 */
        long lastSendTick = Long.MIN_VALUE;

        /** 上一次发送的流体表摘要，0 表示未知。 */
        long lastDigest = 0L;

        /** 该 tick 之前不再向此玩家发送。 */
        long cooldownUntilTick = Long.MIN_VALUE;

        /** 已被熔断的次数。 */
        int failCount = 0;
    }

    private static final Map<EntityPlayerMP, PlayerState> STATES =
            Collections.synchronizedMap(new WeakHashMap<EntityPlayerMP, PlayerState>());

    private static int minTicks = 2;

    private static int stallMs = 200;

    private static int cooldownTicks = 100;

    private static long serverTick = 0L;

    private static long skippedTotal = 0L;

    private static long sentTotal = 0L;

    private static long cooldownTotal = 0L;

    private static long failureTotal = 0L;

    private FluidSyncGuard() {}

    /** 由配置调用一次，参数越界时收敛到合法区间。 */
    public static synchronized void configure(int minTicksValue, int stallMsValue, int cooldownTicksValue) {
        minTicks = Math.max(0, minTicksValue);
        stallMs = Math.max(50, stallMsValue);
        cooldownTicks = Math.max(10, cooldownTicksValue);
    }

    /** 主线程每 tick 调用一次，推进会与时间基准。 */
    public static synchronized void tick() {
        serverTick++;
    }

    /** 服务端停止时清零，避免下一局沿用上一局的 tick 序号。 */
    public static synchronized void reset() {
        serverTick = 0L;
        STATES.clear();
    }

    /** 返回当前 tick 序号，供调试输出。 */
    public static long currentTick() {
        return serverTick;
    }

    /**
     * 判定本次发送是否可以放过。
     *
     * @param player 接收者
     * @param packet 待发送的流体同步包
     * @return true 表示照常发送，false 表示本次跳过
     */
    public static synchronized boolean shouldSend(EntityPlayerMP player, SPacketFluidUpdate packet) {
        if (player == null) {
            return true;
        }
        long now = serverTick;
        PlayerState state = stateOf(player);
        if (now < state.cooldownUntilTick) {
            skippedTotal++;
            if (!loggedCooldown) {
                loggedCooldown = true;
                LOG.info("[HorizonFix] 流体同步已熔断玩家 {}，停止发送至 tick {}", player.getCommandSenderName(), state.cooldownUntilTick);
            }
            return false;
        }
        if (minTicks > 0 && state.lastSendTick != Long.MIN_VALUE && now - state.lastSendTick < minTicks) {
            skippedTotal++;
            return false;
        }
        long digest = digestOf(packet);
        if (digest != 0L && digest == state.lastDigest && now - state.lastSendTick < DUPLICATE_WINDOW_TICKS) {
            if (!loggedSkip) {
                loggedSkip = true;
                LOG.info("[HorizonFix] 流体同步内容未变化，跳过重复发送（此后同类跳过不再逐个记录）");
            }
            skippedTotal++;
            return false;
        }
        state.lastDigest = digest;
        state.lastSendTick = now;
        sentTotal++;
        return true;
    }

    /** 发送返回后记录耗时，达到阈值则熔断该玩家。 */
    public static synchronized void recordSendTime(EntityPlayerMP player, long elapsedMs) {
        if (player == null || elapsedMs < stallMs) {
            return;
        }
        PlayerState state = stateOf(player);
        state.cooldownUntilTick = serverTick + cooldownTicks;
        state.failCount++;
        cooldownTotal++;
        LOG.warn(
                "[HorizonFix] 流体同步发送耗时 {} ms，超过阈值 {} ms，玩家 {} 停发 {} tick",
                elapsedMs,
                stallMs,
                player.getCommandSenderName(),
                cooldownTicks);
    }

    /** 发送抛出异常时记录，异常本身由调用方吞掉。 */
    public static synchronized void recordSendFailure(EntityPlayerMP player, long elapsedMs, Throwable cause) {
        failureTotal++;
        if (player == null) {
            return;
        }
        PlayerState state = stateOf(player);
        state.failCount++;
        LOG.warn(
                "[HorizonFix] 流体同步发送失败（耗时 {} ms，累计 {} 次），玩家 {}：{}",
                elapsedMs,
                state.failCount,
                player.getCommandSenderName(),
                String.valueOf(cause));
    }

    /** 守卫自身出错时记录一次，不再重复刷屏。 */
    public static synchronized void recordFailure(EntityPlayerMP player, Throwable cause) {
        failureTotal++;
        LOG.warn("[HorizonFix] 流体同步守卫异常，本次按放行处理：{}", String.valueOf(cause));
    }

    /** 玩家离开时清理状态。 */
    public static synchronized void forget(EntityPlayerMP player) {
        if (player != null) {
            STATES.remove(player);
        }
    }

    /** 供调试命令输出的一行摘要。 */
    public static synchronized String summary() {
        return "守卫" + (FixConfig.ae2fcFluidSyncGuard ? "开启" : "关闭")
                + "，跟踪玩家 "
                + STATES.size()
                + "，已放行 "
                + sentTotal
                + "，已跳过 "
                + skippedTotal
                + "，熔断 "
                + cooldownTotal
                + "，异常 "
                + failureTotal
                + "，间隔 "
                + minTicks
                + " tick，阻塞阈值 "
                + stallMs
                + " ms，停发 "
                + cooldownTicks
                + " tick";
    }

    private static PlayerState stateOf(EntityPlayerMP player) {
        PlayerState state = STATES.get(player);
        if (state == null) {
            state = new PlayerState();
            STATES.put(player, state);
        }
        return state;
    }

    /**
     * 计算流体表的内容摘要。
     *
     * <p>包没有公开访问器，只能反射读取字段；读取失败时返回 0，调用方据此关闭去重。</p>
     */
    private static long digestOf(SPacketFluidUpdate packet) {
        if (reflectiveBroken || packet == null) {
            return 0L;
        }
        Map<Integer, IAEFluidStack> map;
        try {
            if (!listFieldResolved) {
                Field field = SPacketFluidUpdate.class.getDeclaredField("list");
                field.setAccessible(true);
                listField = field;
                listFieldResolved = true;
            }
            Object value = listField.get(packet);
            if (!(value instanceof Map)) {
                return 0L;
            }
            @SuppressWarnings("unchecked")
            Map<Integer, IAEFluidStack> typed = (Map<Integer, IAEFluidStack>) value;
            map = typed;
        } catch (Throwable t) {
            reflectiveBroken = true;
            LOG.warn("[HorizonFix] 无法读取流体同步包内容，重复发送判定已关闭：{}", String.valueOf(t));
            return 0L;
        }
        long hash = 1125899906842597L;
        hash = hash * 31L + map.size();
        for (Map.Entry<Integer, IAEFluidStack> entry : map.entrySet()) {
            hash = hash * 31L + (entry.getKey() == null ? 0 : entry.getKey().hashCode());
            IAEFluidStack stack = entry.getValue();
            if (stack == null) {
                hash = hash * 31L;
                continue;
            }
            Fluid fluid = stack.getFluid();
            if (fluid != null) {
                hash = hash * 31L + fluid.hashCode();
            }
            hash = hash * 31L + stack.getStackSize();
        }
        return hash == 0L ? 1L : hash;
    }
}
