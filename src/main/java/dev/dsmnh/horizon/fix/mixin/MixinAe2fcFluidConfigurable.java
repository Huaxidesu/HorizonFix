package dev.dsmnh.horizon.fix.mixin;

import net.minecraft.entity.player.EntityPlayerMP;

import cpw.mods.fml.common.network.simpleimpl.IMessage;

import com.glodblock.github.network.SPacketFluidUpdate;
import com.glodblock.github.network.wrapper.FCNetworkWrapper;

import dev.dsmnh.horizon.fix.sync.FluidSyncGuard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 流体配置容器（ae2fc）的流体同步发包守卫。
 *
 * <p>目标方法每 tick 重建整份流体表并逐个观察者发送，表的绝大多数内容在相邻 tick 之间没有
 * 变化。守卫挂在发包这一行，重复内容与过密间隔直接跳过；单次发送耗时过长时向该玩家停发
 * 一段时间，避免 {@code writeAndFlush} 阻塞主线程后整服停顿。父类同步与表的构建保持原样，
 * 因此物品槽位与容器状态不受影响。</p>
 */
@Mixin(targets = "com.glodblock.github.client.gui.container.base.FCContainerFluidConfigurable", remap = false)
public abstract class MixinAe2fcFluidConfigurable {

    @Redirect(
            method = "standardDetectAndSendChanges",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/glodblock/github/network/wrapper/FCNetworkWrapper;sendTo(Lcpw/mods/fml/common/network/simpleimpl/IMessage;Lnet/minecraft/entity/player/EntityPlayerMP;)V"),
            remap = false,
            require = 0)
    private void horizonfix$guardedSendTo(FCNetworkWrapper wrapper, IMessage message, EntityPlayerMP player) {
        long startNanos = System.nanoTime();
        boolean allowed = true;
        try {
            allowed = FluidSyncGuard.shouldSend(player, (SPacketFluidUpdate) message);
        } catch (Throwable t) {
            FluidSyncGuard.recordFailure(player, t);
        }
        if (!allowed) {
            return;
        }
        try {
            wrapper.sendTo(message, player);
            FluidSyncGuard.recordSendTime(player, (System.nanoTime() - startNanos) / 1000000L);
        } catch (Throwable t) {
            FluidSyncGuard.recordSendFailure(player, (System.nanoTime() - startNanos) / 1000000L, t);
        }
    }
}
