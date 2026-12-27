package dev.extinction.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.extinction.Extinction;
import dev.extinction.client.model.RigLoader;
import dev.extinction.entity.Boulder;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;

/** Tumbling projectile with a glowing overlay. */
public class RockRenderer<T extends Entity> extends EntityRenderer<T, RockRenderer.State> {
	public static class State extends EntityRenderState {
		float size = 1;
	}

	private final ModelPart model;
	private final Identifier texture, glow;

	public RockRenderer(EntityRendererProvider.Context context, String name) {
		super(context);
		this.model = context.bakeLayer(RigLoader.layer(name));
		this.texture = Extinction.id("textures/entity/" + name + ".png");
		this.glow = Extinction.id("textures/entity/" + name + "_glow.png");
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(T entity, State state, float partial) {
		super.extractRenderState(entity, state, partial);
		state.size = entity instanceof Boulder b ? b.size() : 1;
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera) {
		pose.pushPose();
		pose.translate(0, state.boundingBoxHeight * 0.5F, 0);
		pose.scale(state.size, state.size, state.size);
		pose.rotateDegrees(Axis.YP, state.ageInTicks * 17);
		pose.rotateDegrees(Axis.XP, state.ageInTicks * 23);
		out.submitModelPart(this.model, pose, RenderTypes.entityCutout(this.texture), 0xF000F0, OverlayTexture.NO_OVERLAY, null);
		out.order(1).submitModelPart(this.model, pose, RenderTypes.eyes(this.glow), 0xF000F0, OverlayTexture.NO_OVERLAY, null);
		pose.popPose();
		super.submit(state, pose, out, camera);
	}
}
