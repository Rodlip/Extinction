package dev.extinction.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.extinction.ModItems;
import dev.extinction.client.strike.ClientBlade;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FirstPersonHandsAndItemsRenderer.class)
abstract class FirstPersonMixin {
	@Inject(method = "submitArmWithItem", at = @At("HEAD"), cancellable = true)
	private void extinction$katana(PlayerRenderState player, FirstPersonHandsAndItemsRenderState hands, float partial, float pitch, InteractionHand hand, float swing, ItemStack stack, float lowered, PoseStack pose, SubmitNodeCollector out, int light, CallbackInfo info) {
		if (hand != InteractionHand.MAIN_HAND || !stack.is(ModItems.BLOODMOON) || Minecraft.getInstance().player == null) return;
		ClientBlade.firstPerson(pose, out, light, lowered, Minecraft.getInstance().player.getMainArm(), partial);
		info.cancel();
	}
}
