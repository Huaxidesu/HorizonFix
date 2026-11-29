package dev.dsmnh.horizon.fix.mixin.opis;

import net.minecraft.command.ICommandSender;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.dsmnh.horizon.fix.opis.OpisHooks;

/**
 * 记录控制台或远程控制台通过 {@code /opis_start} 启动共享采样。
 *
 * <p>玩家执行该命令时 Opis 自身会拒绝并提示改用 {@code /opis}，此处只在真正启动时记一次来源。</p>
 */
@Mixin(targets = "mcp.mobius.opis.commands.server.CommandStart", remap = false)
public class MixinOpisCommandStart {

    @Inject(method = "func_71515_b", at = @At("HEAD"), remap = false, require = 0)
    private void horizonfix$noteConsoleStart(ICommandSender sender, String[] args, CallbackInfo ci) {
        if (sender instanceof net.minecraft.entity.player.EntityPlayerMP) return;
        OpisHooks.onConsoleSamplingStart(sender);
    }
}
