package dev.extinction.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.extinction.Extinction;
import dev.extinction.client.model.RigLoader;
import dev.extinction.client.model.RigModel;
import dev.extinction.entity.Anim;
import dev.extinction.entity.AnimHost;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;

public class DinoRenderer<T extends Mob & AnimHost> extends MobRenderer<T, DinoRenderState, RigModel> {
	private final Identifier texture;
	private final float size;

	public DinoRenderer(EntityRendererProvider.Context context, String name, float shadow, float size, boolean glowing) {
		super(context, new RigModel(context.bakeLayer(RigLoader.layer(name))), shadow);
		this.texture = Extinction.id("textures/entity/" + name + ".png");
		this.size = size;
		if (glowing) this.addLayer(new Glow(this, RenderTypes.eyes(Extinction.id("textures/entity/" + name + "_glow.png"))));
	}

	@Override
	public Identifier getTextureLocation(DinoRenderState state) {
		return this.texture;
	}

	@Override
	public DinoRenderState createRenderState() {
		return new DinoRenderState();
	}

	@Override
	public void extractRenderState(T entity, DinoRenderState state, float partial) {
		super.extractRenderState(entity, state, partial);
		state.anim = entity.currentAnim();
		state.animTicks = Math.max(0, entity.tickCount - entity.animStart() + partial);
		state.airborne = entity.isAirborne();
		state.resting = entity.isResting();
		state.saddled = entity.isSaddled();
		state.phase = entity.phase();
		// Bosses have their own death clip instead of the vanilla topple.
		if (state.anim == Anim.DEATH) {
			state.deathTime = 0;
			state.hasRedOverlay = false;
		}
	}

	@Override
	protected void scale(DinoRenderState state, PoseStack pose) {
		float k = this.size * (state.isBaby ? 0.45F : 1);
		pose.scale(k, k, k);
	}

	/** Tails and wings reach well past the hitbox. */
	@Override
	protected AABB getBoundingBoxForCulling(T entity, float partial) {
		return super.getBoundingBoxForCulling(entity, partial).inflate(entity.getBbWidth() * 1.6 + 1);
	}

	/** The cracks pulse faster as the fight goes on. */
	static float pulse(DinoRenderState state) {
		float pulse = 0.72F + 0.28F * Mth.sin(state.ageInTicks * (0.05F + 0.07F * state.phase));
		return state.anim == Anim.DEATH ? pulse * Mth.clamp(1.6F - state.animTicks / 55F, 0.05F, 1) : pulse;
	}

	private static class Glow extends RenderLayer<DinoRenderState, RigModel> {
		private final RenderType type;

		Glow(DinoRenderer<?> parent, RenderType type) {
			super(parent);
			this.type = type;
		}

		@Override
		public void submit(PoseStack pose, SubmitNodeCollector out, int light, DinoRenderState state, float yRot, float xRot) {
			if (state.isInvisible) return;
			float pulse = pulse(state);
			out.order(1).submitModel(this.getParentModel(), state, pose, this.type, light, OverlayTexture.NO_OVERLAY, ARGB.colorFromFloat(1, pulse, pulse, pulse), null, state.outlineColor);
		}
	}
}
