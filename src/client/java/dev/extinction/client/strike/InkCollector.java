package dev.extinction.client.strike;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.gizmos.DrawableGizmoPrimitives;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.QuadParticleRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.UvMapping;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Quaternionf;

/** Passes on the shapes a creature is made of, painted solid black, and drops everything else: names, shadows, flames, glowing eyes. */
record InkCollector(SubmitNodeCollector root, OrderedSubmitNodeCollector out) implements SubmitNodeCollector {
	private static final int INK = 0xFF000000;

	@Override
	public OrderedSubmitNodeCollector order(int order) {
		return new InkCollector(this.root, this.root.order(order));
	}

	private static boolean isLight(RenderType type) {
		String name = type.toString();
		return name.contains("eyes") || name.contains("glint") || name.contains("swirl") || name.contains("emissive");
	}

	@Override
	public <S> void submitModel(Model<? super S> model, S state, PoseStack pose, RenderType type, int light, int overlay, int tint, UvMapping uv, int outline) {
		if (!isLight(type)) this.out.submitModel(model, state, pose, type, 0, OverlayTexture.NO_OVERLAY, INK, uv, 0);
	}

	@Override
	public void submitItem(PoseStack pose, ItemDisplayContext context, int light, int overlay, int outline, int[] tints, ItemQuads quads, ItemStackRenderState.FoilType foil) {
		this.out.submitItem(pose, context, 0, OverlayTexture.NO_OVERLAY, 0, tints, quads, ItemStackRenderState.FoilType.NONE);
	}

	@Override
	public void submitBlockModel(PoseStack pose, RenderType type, List<BlockStateModelPart> parts, int[] tints, int light, int overlay, int outline) {
		this.out.submitBlockModel(pose, type, parts, tints, 0, OverlayTexture.NO_OVERLAY, 0);
	}

	@Override
	public void submitShadow(PoseStack pose, float radius, List<EntityRenderState.ShadowPiece> pieces) {}

	@Override
	public void submitNameTag(PoseStack pose, Vec3 at, int offset, Component name, boolean seeThrough, int light, CameraRenderState camera) {}

	@Override
	public void submitText(PoseStack pose, float x, float y, FormattedCharSequence text, boolean shadow, Font.DisplayMode mode, int light, int color, int background, int outline) {}

	@Override
	public void submitTextBackground(PoseStack pose, float x0, float y0, float x1, float y1, int color, Font.DisplayMode mode, int light) {}

	@Override
	public void submitFlame(PoseStack pose, EntityRenderState state, Quaternionf rotation) {}

	@Override
	public void submitLeash(PoseStack pose, EntityRenderState.LeashState leash) {}

	@Override
	public <S> void submitCrumblingOverlay(Model<? super S> model, S state, PoseStack pose, RenderType type, int light, int overlay, int tint, ModelFeatureRenderer.CrumblingOverlay crumbling) {}

	@Override
	public void submitMovingBlock(PoseStack pose, MovingBlockRenderState state, int outline) {}

	@Override
	public void submitBreakingBlockModel(PoseStack pose, List<BlockStateModelPart> parts, int progress, boolean flag) {}

	@Override
	public void submitShapeOutline(PoseStack pose, VoxelShape shape, RenderType type, int color, float width, boolean flag) {}

	@Override
	public void submitCustomGeometry(PoseStack pose, RenderType type, SubmitNodeCollector.CustomGeometryRenderer renderer) {}

	@Override
	public void submitQuadParticleGroup(QuadParticleRenderState particles) {}

	@Override
	public void submitGizmoPrimitives(DrawableGizmoPrimitives.Group group, CameraRenderState camera, boolean flag) {}
}
