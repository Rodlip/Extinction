package dev.extinction.client.strike;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.extinction.Extinction;
import dev.extinction.entity.Anim;
import dev.extinction.entity.boss.LastOwner;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;

import static dev.extinction.client.strike.ClientStrike.smooth;

/** The last owner: a person in a straw hat, moving exactly as anyone does who carries Bloodmoon. */
public final class LastOwnerRenderer extends MobRenderer<LastOwner, AvatarRenderState, PlayerModel> {
	private static final Identifier SKIN = Extinction.id("textures/entity/last_owner.png"), EYES = Extinction.id("textures/entity/last_owner_glow.png");
	private final ItemModelResolver items;

	public static final class State extends AvatarRenderState {
		Anim anim = Anim.NONE;
		float ticks, dead;
	}

	private static final class Model extends PlayerModel {
		Model(ModelPart root) {
			super(root, false);
		}

		@Override
		public void setupAnim(AvatarRenderState state) {
			super.setupAnim(state);
			if (!(state instanceof State s) || ClientCombo.busy(state.id)) return;
			// Low, hand on the hilt, before he crosses the ring.
			float low = s.anim == Anim.POUND ? smooth(s.ticks / 12) * (1 - smooth((s.ticks - 44) / 10)) : s.anim == Anim.CHARGE ? 0.55F * smooth(s.ticks / 10) * (1 - smooth((s.ticks - 30) / 8)) : 0;
			float stagger = s.anim == Anim.STUN ? smooth(s.ticks / 3) * (1 - smooth((s.ticks - 38) / 7)) : 0;
			float bow = s.anim == Anim.SUMMON ? smooth((s.ticks - 14) / 10) * (1 - smooth((s.ticks - 44) / 10)) : 0;
			float kneel = s.dead > 0 ? smooth(s.dead / 14) : 0, side = state.mainArm == HumanoidArm.RIGHT ? 1 : -1;
			ModelPart front = side > 0 ? this.leftLeg : this.rightLeg, back = side > 0 ? this.rightLeg : this.leftLeg;
			this.root().y += 4.5F * low + 5.5F * kneel;
			this.root().xRot += 0.38F * low - 0.22F * stagger;
			front.xRot = Mth.lerp(low, front.xRot, -1.15F);
			back.xRot = Mth.lerp(low, back.xRot, 0.75F);
			this.head.xRot = Mth.lerp(low, this.head.xRot, -0.3F) - 0.5F * stagger + 0.55F * bow + 0.75F * kneel;
			front.xRot = Mth.lerp(kneel, front.xRot, -1.45F);
			back.xRot = Mth.lerp(kneel, back.xRot, 0.85F);
			this.root().xRot += 0.42F * bow;
			this.leftLeg.xRot -= 0.42F * bow;
			this.rightLeg.xRot -= 0.42F * bow;
		}
	}

	public LastOwnerRenderer(EntityRendererProvider.Context context) {
		super(context, new Model(context.bakeLayer(ModelLayers.PLAYER)), 0.5F);
		this.items = context.getItemModelResolver();
		this.addLayer(new ClientBlade.Layer(this));
		this.addLayer(new RenderLayer<AvatarRenderState, PlayerModel>(this) {
			@Override
			public void submit(PoseStack pose, SubmitNodeCollector out, int light, AvatarRenderState state, float yRot, float xRot) {
				if (state.isInvisible) return;
				PlayerModel m = this.getParentModel();
				out.order(1).submitModel(m, state, pose, RenderTypes.eyes(EYES), light, OverlayTexture.NO_OVERLAY, -1, null, state.outlineColor);
				m.setupAnim(state);
				pose.pushPose();
				m.root().translateAndRotate(pose);
				m.head.translateAndRotate(pose);
				ClientBlade.part(out, pose, "kasa", light);
				pose.popPose();
			}
		});
	}

	@Override
	public Identifier getTextureLocation(AvatarRenderState state) {
		return SKIN;
	}

	@Override
	public AvatarRenderState createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(LastOwner owner, AvatarRenderState state, float partial) {
		super.extractRenderState(owner, state, partial);
		HumanoidMobRenderer.extractHumanoidRenderState(owner, state, partial, this.items);
		state.id = owner.getId();
		state.showHat = state.showJacket = state.showLeftPants = state.showRightPants = state.showLeftSleeve = state.showRightSleeve = true;
		if (state instanceof State s) {
			s.anim = owner.currentAnim();
			s.ticks = Math.max(0, owner.tickCount - owner.animStart() + partial);
			s.dead = owner.deathTime > 0 ? owner.deathTime + partial : 0;
		}
		// He goes down on one knee, not over sideways.
		state.deathTime = 0;
		ClientCombo.place(owner.getId(), state, partial);
	}
}
