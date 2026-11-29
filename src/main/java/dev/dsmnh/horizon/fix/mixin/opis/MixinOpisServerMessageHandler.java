package dev.dsmnh.horizon.fix.mixin.opis;

import net.minecraft.entity.player.EntityPlayerMP;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.dsmnh.horizon.fix.opis.OpisHooks;
import mcp.mobius.opis.data.holders.ISerializable;
import mcp.mobius.opis.network.enums.Message;

/**
 * 记录 Opis 请求的实际执行，供会话计时使用。
 *
 * <p>只标注两类信息：玩家发起的共享采样，以及已通过限额与合并、实际在服务器线程执行的图层任务。
 * 被拒绝或限频的请求不会经过这两个入口，因此不会延长会话。</p>
 */
@Mixin(targets = "mcp.mobius.opis.network.ServerMessageHandler", remap = false)
public class MixinOpisServerMessageHandler {

    @Inject(method = "handle", at = @At("HEAD"), remap = false, require = 0)
    private void horizonfix$noteSamplingStart(Message type, ISerializable param1, ISerializable param2,
            EntityPlayerMP player, CallbackInfo ci) {
        if (type == null || player == null) return;
        if (!"COMMAND_START".equals(type.name())) return;
        OpisHooks.onRequest(type.name(), player.getUniqueID().toString(), player.getCommandSenderName());
    }

    @Inject(method = "lambda$handle$3", at = @At("HEAD"), remap = false, require = 0)
    private static void horizonfix$noteLoadedChunkLayer(EntityPlayerMP player, int dimension, CallbackInfo ci) {
        if (player == null) return;
        OpisHooks.onLayerRequest(player.getUniqueID().toString(), player.getCommandSenderName());
    }

    @Inject(method = "lambda$handle$5", at = @At("HEAD"), remap = false, require = 0)
    private static void horizonfix$noteTimingChunkLayer(int dimension, EntityPlayerMP player, CallbackInfo ci) {
        if (player == null) return;
        OpisHooks.onLayerRequest(player.getUniqueID().toString(), player.getCommandSenderName());
    }
}