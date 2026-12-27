package dev.extinction.client.strike;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.extinction.entity.Omen;
import dev.extinction.entity.boss.Dawn;
import dev.extinction.entity.boss.RedGiant;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import static dev.extinction.client.strike.ClientStrike.smooth;
import static dev.extinction.client.strike.StrikeVisuals.at;
import static dev.extinction.client.strike.StrikeVisuals.glow;
import static dev.extinction.client.strike.StrikeVisuals.mix;
import static dev.extinction.client.strike.StrikeVisuals.paint;
import static dev.extinction.client.strike.StrikeVisuals.rgba;

/** World-space geometry of the Last Dawn: the hanging meteor, its tethers, the runes and the ring. */
final class DawnVisuals {
	/** Where the rock comes from: almost straight above. */
	private static final Vec3 BACK = new Vec3(0.18, 1, 0.12).normalize();

	static void render(SubmitNodeCollector out, PoseStack pose, Vec3 eye, float partial) {
		var level = Minecraft.getInstance().level;
		if (level == null) return;
		for (ClientDawn.Blast b : ClientDawn.blasts()) at(pose, b.at, eye, () -> StrikeVisuals.impact(out, pose, b.age + partial, false));
		for (RedGiant g : ClientDawn.giants(level)) {
			int stage = g.dawnStage();
			float t = Math.max(0, g.dawnAge() + partial);
			Vec3 m = ClientDawn.meteor(g, t);
			if (stage == Dawn.SAVED) {
				at(pose, m, eye, () -> shatter(out, pose, t));
				continue;
			}
			if (stage == Dawn.DOOM && t >= Dawn.IMPACT) continue;
			at(pose, m, eye, () -> {
				StrikeVisuals.rock(out, pose, BACK, smooth(stage == Dawn.TRIAL ? t / 30 : 1), Dawn.size(stage, t, g.dawnLimit()), t * (stage == Dawn.TRIAL ? 0.35F : 1));
				halo(out, pose, t, Dawn.size(stage, t, g.dawnLimit()));
			});
			at(pose, g.position(), eye, () -> ring(out, pose, stage, t, g.dawnLimit()));
			for (Omen o : ClientDawn.omens(level)) if (o.distanceToSqr(g) < 60 * 60) at(pose, o.position(), eye, () -> {
				if (o.isRune()) rune(out, pose, o, t);
				else anchor(out, pose, o, t, m.subtract(o.position()));
			});
		}
	}

	private static void halo(SubmitNodeCollector out, PoseStack pose, float t, float size) {
		paint(out, pose, pen -> {
			for (int i = 0; i < 3; i++) {
				float r = size * (1.7F + i * 0.75F + 0.08F * Mth.sin(t * 0.15F + i * 2));
				pen.band(r, 0, r + size * 0.4F, 0, 56, t * 0.02F * (i % 2 == 0 ? 1 : -1), rgba(1, 0.55F - i * 0.13F, 0.12F, 0.7F - i * 0.16F), rgba(1, 0.2F, 0.02F, 0));
			}
			pen.star(size * 2.5F, 7, 3, t * 0.015F, -0.3F, size * 0.035F, rgba(1, 0.4F, 0.08F, 0.6F));
		});
	}

	private static void ring(SubmitNodeCollector out, PoseStack pose, int stage, float t, int limit) {
		float edge = (float) Dawn.ARENA, in = smooth(t / 24), p = stage == Dawn.TRIAL ? Mth.clamp(t / limit, 0, 1) : 1, blink = 0.65F + 0.35F * Mth.sin(t * (0.15F + 0.5F * p * p));
		float[] c = rgba(1, 0.14F, 0.04F, 0.85F * in * blink), none = rgba(1, 0.1F, 0, 0);
		paint(out, pose, pen -> {
			pen.band(edge, 0.25F, edge - 0.5F, 0.25F, 72, 0, c, c);
			pen.band(edge, 0.1F, edge, 5.5F, 72, 0, rgba(1, 0.14F, 0.03F, 0.42F * in * blink), none);
			// Closes in on him as time runs out.
			float r = Math.max(0.5F, edge * (1 - p));
			pen.band(r, 0.3F, r + 1.6F, 0.3F, 64, 0, rgba(1, 0.55F, 0.12F, 0.85F * in), none);
			pen.star(edge * 0.96F, 9, 4, t * 0.004F, 0.22F, 0.12F, rgba(1, 0.2F, 0.05F, 0.5F * in));
			pen.star(4.2F, 3, 1, -t * 0.03F, 0.28F, 0.1F, rgba(1, 0.6F, 0.15F, 0.8F * in));
		});
		// The power pouring out of his fists.
		float k = stage == Dawn.DOOM ? 1.8F : 0.7F + 0.3F * Mth.sin(t * 0.4F);
		pose.pushPose();
		pose.translate(0, 8.5F, 0);
		float top = (float) Dawn.height(stage, t, limit) - 8.5F;
		if (top > 0) {
			paint(out, pose, pen -> pen.band(0.55F * k, 0, 1.4F * k, top, 16, t * 0.1F, rgba(1, 0.35F, 0.06F, 0.5F), rgba(1, 0.2F, 0.02F, 0.3F)));
			glow(out, pose, pen -> pen.band(0.2F * k, 0, 0.45F * k, top, 10, -t * 0.2F, rgba(1, 0.9F, 0.6F, 0.8F), rgba(1, 0.7F, 0.3F, 0.6F)));
		}
		pose.popPose();
	}

	private static void anchor(SubmitNodeCollector out, PoseStack pose, Omen o, float t, Vec3 up) {
		float left = o.left() / (float) o.toughness(), bob = 0.18F * Mth.sin(t * 0.1F + o.getId()), in = smooth(t / 16);
		pose.pushPose();
		pose.translate(0, 1.35F + bob, 0);
		pose.pushPose();
		// Shrinks and shivers as it breaks.
		float size = (0.62F + 0.4F * left) * in, shiver = (1 - left) * 0.05F * Mth.sin(t * 3.1F);
		pose.translate(shiver, 0, -shiver);
		StrikeVisuals.stone(out, pose, size, t * 0.6F + o.getId() * 40);
		pose.popPose();
		pose.pushPose();
		float length = (float) up.length();
		pose.rotate(new org.joml.Quaternionf().rotationTo(0, 1, 0, (float) (up.x / length), (float) (up.y / length), (float) (up.z / length)));
		float w = (0.12F + 0.16F * left) * (1 + 0.2F * Mth.sin(t * 0.9F + o.getId()));
		paint(out, pose, pen -> {
			pen.band(w * 2, 0, w * 5, length, 10, t * 0.06F, rgba(1, 0.4F, 0.07F, 0.55F * in), rgba(1, 0.25F, 0.03F, 0.25F * in));
			// Pulses run up the tether.
			for (int i = 0; i < 5; i++) {
				float y = (t * 1.6F + i * length / 5) % length;
				pen.band(w * 3, y, w * 4, y + 1.2F, 10, 0, rgba(1, 0.8F, 0.35F, 0.8F * in), rgba(1, 0.5F, 0.1F, 0));
			}
		});
		glow(out, pose, pen -> pen.band(w * 0.7F, 0, w, length, 8, 0, rgba(1, 0.92F, 0.65F, 0.9F * in), rgba(1, 0.7F, 0.3F, 0.5F * in)));
		pose.popPose();
		pose.popPose();
		paint(out, pose, pen -> pen.band(1.5F, 0.08F, 1.15F, 0.08F, 32, 0, rgba(1, 0.5F, 0.1F, 0.8F * in), rgba(1, 0.3F, 0.05F, 0.2F * in)));
	}

	private static void rune(SubmitNodeCollector out, PoseStack pose, Omen o, float t) {
		float fill = o.fill(), pulse = 0.75F + 0.25F * Mth.sin(t * 0.25F + o.getId());
		float[] cold = rgba(1, 0.2F, 0.08F, 0.9F), warm = rgba(1, 0.85F, 0.25F, 0.95F), c = o.isHeld() ? warm : mix(cold, warm, 0.15F * pulse), none = rgba(c[0], c[1], c[2], 0);
		paint(out, pose, pen -> {
			pen.band(1.9F, 0.09F, 1.72F, 0.09F, 40, 0, c, c);
			pen.star(1.7F, 5, 2, t * 0.03F, 0.1F, 0.05F, c);
			if (fill > 0) pen.band(1.7F * fill, 0.12F, 0, 0.12F, 32, 0, rgba(1, 0.9F, 0.4F, 0.75F), rgba(1, 1, 0.8F, 0.85F));
			// Tall enough to find from across the arena. Once charged it blazes, so the others know this one is waiting for them.
			pen.band(1.9F, 0.05F, 1.9F, o.isHeld() ? 3 + 9 * fill : 16, 32, 0, rgba(c[0], c[1], c[2], 0.5F * pulse), none);
			if (fill >= 1) {
				pen.band(1.2F, 0.05F, 0.8F, 26, 24, t * 0.1F, rgba(1, 0.95F, 0.55F, 0.65F), none);
				pen.band(2.1F + 0.3F * pulse, 0.1F, 2.6F + 0.3F * pulse, 0.1F, 40, 0, warm, none);
			}
		});
		if (!o.isHeld()) {
			pose.pushPose();
			pose.translate(0, 4 + 0.5F * Mth.sin(t * 0.15F), 0);
			pose.rotateDegrees(Axis.YP, t * 4);
			paint(out, pose, pen -> {
				pen.band(0, -1.1F, 0.6F, 0, 4, 0, cold, warm);
				pen.band(0.6F, 0, 0.6F, 0.2F, 4, 0, warm, cold);
			});
			pose.popPose();
		}
	}

	private static void shatter(SubmitNodeCollector out, PoseStack pose, float t) {
		float r = 34 * (1 - (float) Math.exp(-t * 0.14F)), fade = 1 - smooth(t / 46);
		if (fade <= 0) return;
		paint(out, pose, pen -> {
			for (int s = -1; s <= 1; s += 2) pen.dome(r, 0.9F * s, 32, rgba(1, 0.75F, 0.35F, 0.5F * fade), rgba(1, 0.4F, 0.1F, 0.25F * fade));
			pen.band(r * 1.5F, 0, r * 1.5F + 5, 0, 64, 0, rgba(1, 0.9F, 0.6F, 0.8F * fade), rgba(1, 0.4F, 0.1F, 0));
		});
		// Pieces fly apart and gutter out.
		var random = net.minecraft.util.RandomSource.createThreadLocalInstance(41L);
		for (int i = 0; i < 26; i++) {
			Vec3 d = new Vec3(random.nextGaussian(), random.nextGaussian() * 0.7 + 0.2, random.nextGaussian()).normalize().scale(t * (0.35 + random.nextDouble() * 0.5));
			float size = (0.6F + 1.5F * random.nextFloat()) * (1 - smooth((t - 25) / 45));
			if (size <= 0.02F) continue;
			pose.pushPose();
			pose.translate(d.x, d.y - 0.012 * t * t, d.z);
			StrikeVisuals.stone(out, pose, size, t * 3 + i * 50);
			pose.popPose();
		}
	}

	private DawnVisuals() {}
}
