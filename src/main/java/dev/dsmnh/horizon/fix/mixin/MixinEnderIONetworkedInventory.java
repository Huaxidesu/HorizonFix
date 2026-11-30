package dev.dsmnh.horizon.fix.mixin;

import net.minecraft.inventory.ISidedInventory;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.dsmnh.horizon.fix.conduit.ConduitGuard;

/**
 * 修复 EnderIO 物品导管在外部容器失效后每 tick 抛出空指针异常的问题。
 *
 * <p>{@code NetworkedInventory.updateInventory()} 每次都会重算 {@code inv}，
 * 位置上的方块被替换为非容器后该字段被置为 {@code null}；而 {@code isInvalid()}
 * 只比较 {@code connectedTileEntity}，位置未变时恒为 {@code false}，
 * 于是 {@code onTick()} 的重查守卫永不触发，此后每 tick 进入
 * {@code transferItems()} 首行即解引用空值，整个服务器 tick 循环中断。</p>
 *
 * <p>在 {@code transferItems()} 入口整体返回 {@code false}，与 EnderIO 自身
 * 「没有可抽容器」的语义一致，同时覆盖该方法内全部容器解引用。</p>
 */
@Mixin(targets = "crazypants.enderio.conduit.item.NetworkedInventory", remap = false)
public abstract class MixinEnderIONetworkedInventory {

    private static final Logger LOG = LogManager.getLogger("HorizonFix");

    private static boolean loggedSkip = false;
    private static boolean loggedFailure = false;


    @Shadow
    public abstract ISidedInventory getInventory();

    @Inject(method = "transferItems", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void horizonfix$guardNullInventory(CallbackInfoReturnable<Boolean> cir) {
        final ConduitGuard.Decision decision;
        try {
            decision = ConduitGuard.decide(this::getInventory);
        } catch (Throwable t) {
            if (!loggedFailure) {
                loggedFailure = true;
                LOG.warn("[HorizonFix] EnderIO 导管容器判定异常，本次沿用原有抽取逻辑", t);
            }
            return;
        }
        if (ConduitGuard.skips(decision)) {
            if (!loggedSkip) {
                loggedSkip = true;
                LOG.info("[HorizonFix] EnderIO 物品导管的外部容器已失效，本条连接已跳过抽取。");
            }
            cir.setReturnValue(Boolean.FALSE);
        }
    }
}
