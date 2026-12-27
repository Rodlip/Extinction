package dev.extinction.client.mixin;

import dev.extinction.client.strike.StrikePose;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HumanoidModel.class)
abstract class HumanoidModelMixin {
	@Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("TAIL"))
	private void extinction$castPose(HumanoidRenderState state, CallbackInfo info) {
		if (state instanceof AvatarRenderState avatar) StrikePose.apply((HumanoidModel<?>) (Object) this, avatar);
	}

	@Inject(method = "setupAttackAnimation", at = @At("HEAD"), cancellable = true)
	private void extinction$flatSwing(HumanoidRenderState state, CallbackInfo info) {
		if (dev.extinction.client.strike.ClientBlade.replacesSwing(state)) info.cancel();
	}
}
