package dev.extinction.client.render;

import net.minecraft.resources.Identifier;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.extinction.Extinction;
import dev.extinction.client.model.RigLoader;
import dev.extinction.client.model.RigModel;
import dev.extinction.entity.boss.OmegaRex;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.ARGB;

/** The Omega Rex with the Red Giant in his saddle. The giant hangs on the rig, so he rears, stomps and charges along with it. */
public class OmegaRenderer extends DinoRenderer<OmegaRex> {
	/** Beast and rider share one scale, so he does not change size when he jumps off. */
	public static final float SIZE = 1.2F;

	public OmegaRenderer(EntityRendererProvider.Context context) {
		super(context, "omega_rex", 2.6F, SIZE, true);
		this.addLayer(new Rider(this, new RigModel(context.bakeLayer(RigLoader.layer("red_giant")))));
		this.addLayer(new Hide(this));
	}

	@Override
	public void extractRenderState(OmegaRex rex, DinoRenderState state, float partial) {
		super.extractRenderState(rex, state, partial);
		state.hardened = rex.isHardened();
		if (!rex.isRidden()) {
			state.rider = null;
			return;
		}
		DinoRenderState rider = new DinoRenderState();
		rider.riding = true;
		rider.ageInTicks = state.ageInTicks + 37;
		rider.boundingBoxHeight = 6.2F;
		rider.yRot = state.yRot;
		rider.xRot = state.xRot + 12;
		rider.phase = state.phase;
		rider.anim = rex.riderAnim();
		rider.animTicks = Math.max(0, rex.tickCount - rex.riderAnimStart() + partial);
		state.rider = rider;
	}

	/** The wither's shimmer, from half health on. */
	private static class Hide extends RenderLayer<DinoRenderState, RigModel> {
		private static final Identifier ARMOR = Extinction.id("textures/entity/omega_hide.png");

		Hide(OmegaRenderer parent) {
			super(parent);
		}

		@Override
		public void submit(PoseStack pose, SubmitNodeCollector out, int light, DinoRenderState state, float yRot, float xRot) {
			if (!state.hardened || state.isInvisible) return;
			float t = state.ageInTicks;
			pose.pushPose();
			pose.scale(1.03F, 1.02F, 1.03F);
			out.order(1).submitModel(this.getParentModel(), state, pose, RenderTypes.energySwirl(ARMOR, net.minecraft.util.Mth.cos(t * 0.02F) * 3 % 1, t * 0.01F % 1), light, OverlayTexture.NO_OVERLAY, 0xFFC8C8C8, null, 0);
			pose.popPose();
		}
	}

	private static class Rider extends RenderLayer<DinoRenderState, RigModel> {
		private static final RenderType SKIN = RenderTypes.entityCutout(Extinction.id("textures/entity/red_giant.png")), GLOW = RenderTypes.eyes(Extinction.id("textures/entity/red_giant_glow.png"));
		private final RigModel giant;

		Rider(OmegaRenderer parent, RigModel giant) {
			super(parent);
			this.giant = giant;
		}

		@Override
		public void submit(PoseStack pose, SubmitNodeCollector out, int light, DinoRenderState state, float yRot, float xRot) {
			DinoRenderState rider = state.rider;
			if (rider == null || state.isInvisible) return;
			pose.pushPose();
			// Models are posed late, so work out where the saddle is right now.
			this.getParentModel().setupAnim(state);
			this.getParentModel().moveTo(pose, "main", "body", "seat");
			pose.translate(0, 4 / 16F, 0);
			out.submitModel(this.giant, rider, pose, SKIN, light, OverlayTexture.NO_OVERLAY, -1, null, state.outlineColor);
			float pulse = pulse(rider);
			out.order(1).submitModel(this.giant, rider, pose, GLOW, light, OverlayTexture.NO_OVERLAY, ARGB.colorFromFloat(1, pulse, pulse, pulse), null, state.outlineColor);
			pose.popPose();
		}
	}
}
