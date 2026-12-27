package dev.extinction.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.extinction.client.render.DinoRenderState;
import dev.extinction.entity.Anim;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.client.animation.KeyframeAnimation;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/** One model class for every creature: procedural idle, look, gait and flight, with keyframed attacks layered on top. */
public class RigModel extends EntityModel<DinoRenderState> {
	private final Function<String, ModelPart> parts;
	private final RigAnims.Plan plan;
	private final Map<Anim, KeyframeAnimation> clips = new EnumMap<>(Anim.class);

	public RigModel(ModelPart root) {
		super(root);
		this.parts = root.createPartLookup();
		this.plan = this.has("fist_l") ? RigAnims.Plan.GIANT : this.has("wing_l") ? RigAnims.Plan.FLYER : this.has("leg_fl") ? RigAnims.Plan.QUADRUPED : RigAnims.Plan.BIPED;
		RigAnims.build(this.plan, this::has).forEach((anim, def) -> this.clips.put(anim, def.bake(root)));
	}

	private boolean has(String name) {
		return this.parts.apply(name) != null;
	}

	private void turn(String name, float x, float y, float z) {
		ModelPart p = this.parts.apply(name);
		if (p == null) return;
		p.xRot += x;
		p.yRot += y;
		p.zRot += z;
	}

	/** Moves the pose stack onto a bone, as posed by the last setupAnim. */
	public void moveTo(PoseStack pose, String... chain) {
		for (String name : chain) this.parts.apply(name).translateAndRotate(pose);
	}

	private void set(String name, double x, double y, double z) {
		this.parts.apply(name).setRotation((float) x * Mth.DEG_TO_RAD, (float) y * Mth.DEG_TO_RAD, (float) z * Mth.DEG_TO_RAD);
	}

	@Override
	public void setupAnim(DinoRenderState s) {
		super.setupAnim(s);
		ModelPart saddle = this.parts.apply("saddle");
		if (saddle != null) saddle.visible = s.saddled;
		// Back plates that would poke through the rider.
		for (int i = 0; i < 9; i++) {
			ModelPart plate = this.parts.apply("hide" + i);
			if (plate != null) plate.visible = !s.saddled;
		}
		float age = s.ageInTicks, heavy = Mth.clamp(s.boundingBoxHeight / 4, 0.35F, 1.6F);
		ModelPart body = this.parts.apply("body"), main = this.parts.apply("main");
		float breath = Mth.sin(age * 0.09F / heavy);
		boolean dead = s.anim == Anim.DEATH;
		if (dead) breath = 0;

		body.y += breath * 0.35F * heavy;
		this.turn("neck", breath * 0.03F, 0, 0);
		this.turn("jaw", 0.04F + breath * 0.03F, 0, 0);
		for (int i = 1; i <= 4; i++) this.turn("tail" + i, Mth.sin(age * 0.05F - i * 0.6F) * 0.025F, dead ? 0 : Mth.sin(age * 0.06F / heavy - i * 0.7F) * 0.075F, 0);

		if (!dead) {
			float yaw = Mth.clamp(s.yRot, -55, 55) * Mth.DEG_TO_RAD, pitch = Mth.clamp(s.xRot, -40, 40) * Mth.DEG_TO_RAD;
			this.turn("neck", pitch * 0.35F, yaw * 0.5F, 0);
			this.turn("head", pitch * 0.45F, yaw * 0.4F, 0);
			this.turn("tail1", 0, -yaw * 0.25F, 0);
		}

		float amount = Math.min(s.walkAnimationSpeed, 1.0F), pos = s.walkAnimationPos * 0.62F / Mth.sqrt(heavy);
		switch (this.plan) {
			case BIPED -> {
				for (int side = 0; side < 2; side++) {
					String n = side == 0 ? "_l" : "_r";
					float phase = pos + side * Mth.PI, swing = Mth.cos(phase), lift = Math.max(0, -Mth.sin(phase));
					this.turn("leg" + n, swing * 0.62F * amount - lift * 0.35F * amount, 0, 0);
					this.turn("shin" + n, lift * 0.75F * amount, 0, 0);
					this.turn("foot" + n, -lift * 0.5F * amount - swing * 0.18F * amount, 0, 0);
					this.turn("toes" + n, lift * 0.5F * amount - swing * 0.3F * amount, 0, 0);
					this.turn("arm" + n, Mth.sin(age * 0.07F + side) * 0.06F - swing * 0.2F * amount, 0, 0);
				}
				main.y += Mth.cos(pos * 2) * 1.1F * amount * heavy;
				body.zRot += Mth.cos(pos) * 0.045F * amount;
				body.yRot += Mth.cos(pos) * 0.05F * amount;
				this.turn("neck", Mth.cos(pos * 2 + 0.6F) * 0.07F * amount, -Mth.cos(pos) * 0.05F * amount, 0);
				for (int i = 1; i <= 4; i++) this.turn("tail" + i, 0, Mth.cos(pos - i * 0.55F) * 0.1F * amount, 0);
				if (s.resting) {
					main.y += s.boundingBoxHeight * 4.5F;
					for (String n : new String[] {"_l", "_r"}) {
						this.turn("leg" + n, -0.75F, 0, 0);
						this.turn("shin" + n, 1.05F, 0, 0);
						this.turn("foot" + n, -0.6F, 0, 0);
					}
				}
			}
			case QUADRUPED -> {
				String[] legs = {"fl", "br", "fr", "bl"};
				for (int i = 0; i < 4; i++) {
					float phase = pos + (i < 2 ? 0 : Mth.PI), lift = Math.max(0, -Mth.sin(phase));
					this.turn("leg_" + legs[i], Mth.cos(phase) * 0.5F * amount - lift * 0.2F * amount, 0, 0);
					this.turn("shin_" + legs[i], lift * 0.6F * amount, 0, 0);
				}
				main.y += Mth.cos(pos * 2) * 0.7F * amount * heavy;
				body.zRot += Mth.cos(pos) * 0.04F * amount;
				this.turn("neck", Mth.cos(pos * 2) * 0.05F * amount, 0, 0);
				for (int i = 1; i <= 4; i++) this.turn("tail" + i, 0, Mth.cos(pos - i * 0.5F) * 0.09F * amount, 0);
				if (s.resting) {
					main.y += s.boundingBoxHeight * 3.6F;
					for (String n : legs) {
						this.turn("leg_" + n, n.charAt(0) == 'f' ? -1.35F : 1.2F, 0, 0);
						this.turn("shin_" + n, n.charAt(0) == 'f' ? 0.3F : -0.2F, 0, 0);
					}
				}
			}
			case GIANT -> {
				this.turn("chest", breath * 0.05F, 0, 0);
				float rage = s.phase * 0.02F;
				for (int side = 0; side < 2; side++) {
					String n = side == 0 ? "_l" : "_r";
					float out = side == 0 ? -1 : 1, phase = pos * 1.15F + side * Mth.PI, swing = Mth.cos(phase), lift = Math.max(0, -Mth.sin(phase));
					this.turn("leg" + n, swing * 0.7F * amount - lift * 0.35F * amount, 0, 0);
					this.turn("shin" + n, lift * 0.9F * amount, 0, 0);
					this.turn("foot" + n, -lift * 0.35F * amount, 0, 0);
					this.turn("arm" + n, -swing * 0.65F * amount + Mth.sin(age * 0.06F + side) * 0.04F, 0, out * (0.06F + breath * 0.04F));
					this.turn("fore" + n, -0.35F * amount - rage * 3, 0, 0);
				}
				main.y += Mth.cos(pos * 2.3F) * 1.4F * amount;
				this.turn("chest", 0.12F * amount, Mth.cos(pos * 1.15F) * 0.16F * amount, 0);
				if (s.phase > 1) this.turn("head", 0, Mth.sin(age * 2.3F) * rage, Mth.cos(age * 2.9F) * rage);
				if (s.airborne && !dead) {
					this.turn("leg_l", -0.7F, 0, 0);
					this.turn("shin_l", 0.9F, 0, 0);
					this.turn("leg_r", -0.2F, 0, 0);
					this.turn("shin_r", 0.7F, 0, 0);
				}
				ModelPart rock = this.parts.apply("rock");
				rock.visible = s.anim == Anim.THROW && s.animTicks >= 10 && s.animTicks < 26;
			}
			case FLYER -> {
				if (s.airborne) {
					float speed = heavy > 0.6F ? 0.24F : 0.42F, flap = Mth.sin(age * speed), tip = Mth.sin(age * speed - 0.9F);
					// Glide a little between bursts of flapping.
					float effort = 0.45F + 0.55F * Mth.clamp(Mth.sin(age * 0.045F) * 1.6F + 0.5F, 0, 1);
					this.turn("wing_l", 0, 0, -0.12F - flap * 0.6F * effort);
					this.turn("wing_r", 0, 0, 0.12F + flap * 0.6F * effort);
					this.turn("wingtip_l", 0, 0, -tip * 0.5F * effort);
					this.turn("wingtip_r", 0, 0, tip * 0.5F * effort);
					main.y -= -flap * 1.8F * heavy * effort;
					body.xRot += 0.12F;
					for (String n : new String[] {"_l", "_r"}) {
						this.turn("leg" + n, 1.15F, 0, 0);
						this.turn("shin" + n, 0.35F, 0, 0);
					}
				} else {
					// Folded wings double as front legs.
					this.turn("wing_l", 0, -0.55F, 0.75F);
					this.turn("wing_r", 0, 0.55F, -0.75F);
					this.turn("wingtip_l", 0, -2.1F, -0.35F);
					this.turn("wingtip_r", 0, 2.1F, 0.35F);
					body.xRot -= 0.22F;
					this.turn("neck", 0.2F, 0, 0);
					for (int side = 0; side < 2; side++) {
						float phase = pos * 1.6F + side * Mth.PI;
						this.turn(side == 0 ? "leg_l" : "leg_r", 0.22F + Mth.cos(phase) * 0.6F * amount, 0, 0);
						this.turn(side == 0 ? "wing_l" : "wing_r", 0, Mth.cos(phase + Mth.PI) * 0.25F * amount, 0);
					}
				}
			}
		}

		KeyframeAnimation clip = this.clips.get(s.anim);
		if (clip != null) clip.apply((long) (s.animTicks * 50), 1.0F);
		if (s.riding) {
			// Astride the beast, one fist on the saddle horn.
			main.y = 24;
			main.x = main.z = main.xRot = main.yRot = main.zRot = 0;
			for (int q = 1; q >= -1; q -= 2) {
				String n = q > 0 ? "_l" : "_r";
				this.set("leg" + n, -72, q * -52, 0);
				this.set("shin" + n, 78, 0, 0);
				this.set("foot" + n, -4, 0, 0);
			}
			if (s.anim != Anim.THROW || s.animTicks > 44) this.turn("arm_l", -0.75F, 0.3F, 0);
		}
	}
}
