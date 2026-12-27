package dev.extinction.client.mixin;

import dev.extinction.client.strike.LastOwnerRenderer;
import java.util.Map;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.EntityType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderDispatcher.class)
abstract class EntityRenderDispatcherMixin {
	@Shadow private Map<EntityType<?>, EntityRenderer<?, ?>> renderers;

	/** Anything built like a player gets drawn as one, skin and all. The last owner has a face of his own. */
	@Inject(method = "getRenderer(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;)Lnet/minecraft/client/renderer/entity/EntityRenderer;", at = @At("HEAD"), cancellable = true)
	private void extinction$lastOwner(EntityRenderState state, CallbackInfoReturnable<EntityRenderer<?, ?>> info) {
		if (state instanceof LastOwnerRenderer.State) info.setReturnValue(this.renderers.get(state.entityType));
	}
}
