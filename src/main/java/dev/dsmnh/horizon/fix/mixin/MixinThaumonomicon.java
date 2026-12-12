package dev.dsmnh.horizon.fix.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraftforge.common.util.FakePlayer;

/** ProjectRed 等自动装置可以模拟右键，但假玩家无法接收手册的研究和要素同步包。 */
@Pseudo
@Mixin(targets = "thaumcraft.common.items.relics.ItemThaumonomicon", remap = false)
public abstract class MixinThaumonomicon {

    @Inject(method = { "func_77659_a", "onItemRightClick" }, at = @At("HEAD"), cancellable = true,
            remap = false, require = 1)
    private void horizon$skipFakePlayer(ItemStack stack, World world, EntityPlayer player,
            CallbackInfoReturnable<ItemStack> cir) {
        if (player instanceof FakePlayer) {
            cir.setReturnValue(stack);
        }
    }
}
