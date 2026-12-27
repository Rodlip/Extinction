package dev.extinction.client.mixin;

import dev.extinction.client.strike.CinematicCamera;
import dev.extinction.client.strike.ClientClash;
import dev.extinction.client.strike.ClientRace;
import dev.extinction.client.strike.ClientStrikes;
import net.minecraft.client.Camera;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Camera.class)
abstract class CameraMixin {
	@Shadow private Entity entity;
	@Shadow private float xRot;
	@Shadow private float yRot;

	@Shadow protected abstract void setRotation(float yRot, float xRot);

	@Shadow protected abstract void setPosition(Vec3 position);

	/** A film is shot with the same lens for everyone, whatever their settings and however slow they have become. */
	@Inject(method = "calculateFov", at = @At("RETURN"), cancellable = true)
	private void extinction$lens(float partial, CallbackInfoReturnable<Float> info) {
		info.setReturnValue(ClientRace.lens(ClientClash.lens(info.getReturnValueF(), partial), partial));
	}

	@Inject(method = "alignWithEntity", at = @At("TAIL"))
	private void extinction$cinematic(float partial, CallbackInfo info) {
		CinematicCamera.View view = CinematicCamera.view(this.entity.getEyePosition(partial), this.entity.getViewYRot(partial), this.entity.getViewXRot(partial), partial);
		if (view != null) {
			this.setPosition(view.pos());
			this.setRotation(view.yaw(), view.pitch());
		}
		float shake = ClientStrikes.shake(partial);
		if (shake > 0.004F) {
			float t = this.entity.tickCount + partial;
			this.setRotation(this.yRot + shake * 2.2F * (Mth.sin(t * 2.9F) + 0.5F * Mth.sin(t * 5.3F)), this.xRot + shake * 1.8F * (Mth.cos(t * 3.4F) + 0.5F * Mth.sin(t * 6.1F)));
		}
	}
}
