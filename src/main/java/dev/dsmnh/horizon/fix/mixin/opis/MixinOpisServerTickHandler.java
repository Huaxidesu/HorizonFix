package dev.dsmnh.horizon.fix.mixin.opis;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.dsmnh.horizon.fix.opis.OpisHooks;

/**
 * 无人使用 Opis 时跳过它的服务器 tick 汇总。
 *
 * <p>仅在没有窗口订阅、没有服务端采样、也没有排队请求时取消整段回调；取消后排队入口仍然保留，
 * 首个有效请求到达即可照常执行。Opis 未安装或状态不可读时本注入不生效。</p>
 */
@Mixin(targets = "mcp.mobius.opis.events.OpisServerTickHandler", remap = false)
public class MixinOpisServerTickHandler {

    @Inject(method = "tickEnd", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void horizonfix$skipIdleTick(CallbackInfo ci) {
        if (!OpisHooks.isOpisTickAllowed()) {
            ci.cancel();
        }
    }
}
