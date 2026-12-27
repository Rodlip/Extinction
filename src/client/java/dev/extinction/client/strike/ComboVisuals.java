package dev.extinction.client.strike;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.extinction.Extinction;
import dev.extinction.bloodmoon.ComboTimeline;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import static dev.extinction.client.strike.ClientStrike.smooth;
import static dev.extinction.client.strike.StrikeVisuals.glow;
import static dev.extinction.client.strike.StrikeVisuals.mix;
import static dev.extinction.client.strike.StrikeVisuals.paint;
import static dev.extinction.client.strike.StrikeVisuals.rgba;

/** Cuts in the air for everyone, and for the wielder a blank page with nothing on it but the two of them in ink. */
final class ComboVisuals {
	private static final Identifier BLANK = Extinction.id("textures/entity/smoke.png");
	/** The page hangs this close to the camera; everything on it is shrunk to fit in front, which looks the same but hides the world. */
	private static final float PAGE = 0.62F, FRONT = 0.52F;

	static void render(SubmitNodeCollector out, PoseStack pose, CameraRenderState camera, Vec3 eye, float partial) {
		for (ClientCombo.Combo c : ClientCombo.active()) {
			float t = c.age + partial;
			if (c == ClientCombo.film() && ClientCombo.isInk(t)) ink(out, pose, camera, eye, c, t, partial);
			else {
				pose.pushPose();
				pose.translate(-eye.x, -eye.y, -eye.z);
				cuts(out, pose, eye, c, t, false);
				pose.popPose();
			}
		}
	}

	// ---- cuts -------------------------------------------------------------------------------------
	/** World coordinates; the pose takes care of the rest. */
	private static void cuts(SubmitNodeCollector out, PoseStack pose, Vec3 eye, ClientCombo.Combo c, float t, boolean ink) {
		// Big coordinates lose precision as floats, so work around the target.
		Vec3 m = c.middle(), from = eye.subtract(m);
		pose.pushPose();
		pose.translate(m.x, m.y, m.z);
		for (int i = 0; i < ComboTimeline.SLASHES.length; i++) {
			float q = t - ComboTimeline.SLASHES[i] + 0.8F;
			if (q < 0 || q > (ink ? 6.5F : 8)) continue;
			int n = i;
			paint(out, pose, pen -> crescent(pen, c, n, q, from, ink));
		}
		float click = t - ComboTimeline.CLICK, end = t - ComboTimeline.FINISH;
		if (click >= 0 && end < 14) {
			float thin = click < 4 ? smooth(click / 2) * 0.35F : 1 - smooth((end - 3) / 11), reach = c.reach();
			if (thin > 0) {
				paint(out, pose, pen -> {
					for (int i = 0; i < c.lines.length; i++) {
						Vec3 d = c.lines[i], off = c.lines[(i + 5) % c.lines.length].scale(reach * 0.16);
						float width = reach * (0.02F + 0.05F * (i % 3)) * thin, length = reach * (1.35F + 0.5F * (i % 4) * 0.4F) * (end > 0 ? 1.25F : 1);
						if (ink) {
							boolean onRed = end >= 2;
							sliver(pen, off.subtract(d.scale(length)), off.add(d.scale(length)), from, width * (end < 0 ? 1.3F : 0.55F), end < 0 ? rgba(1, 1, 1, 1) : onRed ? rgba(1, 1, 1, 1) : rgba(0, 0, 0, 1));
						} else {
							sliver(pen, off.subtract(d.scale(length)), off.add(d.scale(length)), from, width * 0.8F, rgba(0.62F, 0.01F, 0.05F, 0.9F));
						}
					}
				});
				if (!ink) glow(out, pose, pen -> {
					for (int i = 0; i < c.lines.length; i++) {
						Vec3 d = c.lines[i], off = c.lines[(i + 5) % c.lines.length].scale(reach * 0.16);
						sliver(pen, off.subtract(d.scale(reach * 1.3)), off.add(d.scale(reach * 1.3)), from, reach * 0.016F * thin, rgba(1, 0.75F, 0.75F, 0.9F));
					}
				});
			}
		}
		pose.popPose();
	}

	/** One sweep of the blade: a sickle that opens in a tick or two, then thins out from its tail. */
	private static void crescent(StrikeVisuals.Pen pen, ClientCombo.Combo c, int i, float q, Vec3 from, boolean ink) {
		Vec3 u = c.heading(i), side = new Vec3(-u.z, 0, u.x), up = new Vec3(0, 1, 0), v = up.scale(Math.cos(c.roll[i])).add(side.scale(Math.sin(c.roll[i])));
		float r = c.reach() * (1.05F + 0.12F * (i % 3)), open = smooth(q / 1.9F), close = smooth((q - 2.4F) / 4), way = i % 2 == 0 ? 1 : -1;
		float a0 = -2.0F + 4.0F * close, a1 = -2.0F + 4.0F * open;
		if (a1 - a0 < 0.03F) return;
		int n = 30;
		float fat = r * 0.36F * (1 - 0.55F * close);
		float[] outer = ink ? rgba(0, 0, 0, 1) : rgba(0.07F, 0, 0.015F, 0.92F), inner = ink ? outer : rgba(0.80F, 0.02F, 0.07F, 0.95F);
		Vec3 nearer = from.normalize().scale(0.05);
		for (int k = 0; k < n; k++) {
			float b0 = Mth.lerp(k / (float) n, a0, a1), b1 = Mth.lerp((k + 1) / (float) n, a0, a1);
			Vec3[] p = new Vec3[8];
			for (int e = 0; e < 2; e++) {
				float b = e == 0 ? b0 : b1, thick = fat * Mth.cos(b * 0.785F) * Mth.clamp(1.25F - (a1 - b) * 0.16F, 0.3F, 1);
				Vec3 rim = u.scale(Math.cos(b)).add(v.scale(Math.sin(b) * way * 0.86));
				p[e * 4] = rim.scale(r);
				p[e * 4 + 1] = rim.scale(r - thick);
				p[e * 4 + 2] = rim.scale(r - thick * 0.30).add(nearer);
				p[e * 4 + 3] = rim.scale(r - thick * 0.62).add(nearer);
			}
			pen.quad(point(p[0]), point(p[4]), point(p[5]), point(p[1]), outer, inner);
			// The bright heart of the cut, so it still reads across a black shape.
			float[] heart = ink ? rgba(1, 1, 1, 1) : rgba(1, 0.42F, 0.42F, 0.9F);
			pen.quad(point(p[2]), point(p[6]), point(p[7]), point(p[3]), heart, heart);
		}
	}

	/** A line that tapers to nothing at both ends and always faces the viewer. */
	private static void sliver(StrikeVisuals.Pen pen, Vec3 a, Vec3 b, Vec3 eye, float width, float[] c) {
		Vec3 mid = a.lerp(b, 0.5), wide = b.subtract(a).cross(eye.subtract(mid));
		if (wide.lengthSqr() < 1.0E-8) return;
		wide = wide.normalize().scale(width);
		pen.quad(point(a), point(mid.add(wide)), point(mid.subtract(wide)), point(a), c, c);
		pen.quad(point(mid.add(wide)), point(b), point(b), point(mid.subtract(wide)), c, c);
	}

	private static float[] point(Vec3 v) {
		return new float[] {(float) v.x, (float) v.y, (float) v.z};
	}

	// ---- the page ---------------------------------------------------------------------------------
	private static void ink(SubmitNodeCollector out, PoseStack pose, CameraRenderState camera, Vec3 eye, ClientCombo.Combo c, float t, float partial) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return;
		// The camera as it really is this frame, shake and all; working it out again can land on the other side of a cut.
		var real = mc.gameRenderer.mainCamera();
		Vec3 f = Vec3.directionFromRotation(real.xRot(), real.yRot()), right = f.cross(new Vec3(0, 1, 0)).normalize(), up = right.cross(f).normalize();
		boolean hush = t >= ComboTimeline.HUSH - 3 && t < ComboTimeline.FINISH, red = t >= ComboTimeline.FINISH + 2;
		int paper = hush ? 0xFF050507 : red ? 0xFFB00012 : 0xFFF6F4F0;
		out.submitCustomGeometry(pose, RenderTypes.entityCutout(BLANK), (p, b) -> {
			Vec3 m = f.scale(PAGE);
			float s = 3.4F;
			for (int way = 0; way < 2; way++) for (int i = 0; i < 4; i++) {
				int k = way == 0 ? i : 3 - i;
				Vec3 v = m.add(right.scale(k == 1 || k == 2 ? s : -s)).add(up.scale(k < 2 ? -s : s));
				b.addVertex(p, (float) v.x, (float) v.y, (float) v.z).setColor(paper).setUv(k == 1 || k == 2 ? 1 : 0, k < 2 ? 0 : 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(p, 0, 1, 0);
			}
		});
		// The sheet above hides the world but gets shaded; this one on top of it is flat colour.
		float[] sheet = rgba((paper >> 16 & 255) / 255F, (paper >> 8 & 255) / 255F, (paper & 255) / 255F, 1);
		// Flat colour leaves no depth behind, so it has to come before the moon and the lines, in an order of its own.
		out.order(1).submitCustomGeometry(pose, RenderTypes.debugQuads(), (p, b) -> {
			Vec3 m = f.scale(PAGE - 0.006), r = right.scale(3.3), u = up.scale(3.3);
			new StrikeVisuals.Pen(p, b, false).quad(point(m.subtract(r).subtract(u)), point(m.add(r).subtract(u)), point(m.add(r).add(u)), point(m.subtract(r).add(u)), sheet, sheet);
		});
		if (hush) moon(out, pose, eye, f, right, up, c, t);
		else if (!red) speed(out, pose, f, right, up, t);

		// Shrunk towards the eye: same picture, but in front of the page.
		double far = eye.distanceTo(c.middle()) + c.reach() * 2.2 + 2;
		float k = (float) (FRONT / far);
		pose.pushPose();
		pose.scale(k, k, k);
		InkCollector black = new InkCollector(out, out);
		EntityRenderDispatcher dispatcher = mc.getEntityRenderDispatcher();
		Entity victim = mc.level.getEntity(c.targetId), wielder = mc.level.getEntity(c.casterId);
		for (Entity e : new Entity[] {victim, wielder}) {
			if (e == null) continue;
			EntityRenderState state = dispatcher.extractEntity(e, partial);
			// Frozen means frozen: not even breathing.
			if (e == victim) state.ageInTicks = c.id * 17 % 40;
			state.isInvisible = false;
			dispatcher.submit(state, camera, state.x - eye.x, state.y - eye.y, state.z - eye.z, pose, black);
		}
		pose.translate(-eye.x, -eye.y, -eye.z);
		ground(out, pose, c, hush, red);
		cuts(out, pose, eye, c, t, true);
		pose.popPose();
	}

	/** A few brush strokes, so they stand on something. */
	private static void ground(SubmitNodeCollector out, PoseStack pose, ClientCombo.Combo c, boolean hush, boolean red) {
		pose.pushPose();
		pose.translate(c.target.x, c.target.y + 0.01, c.target.z);
		float[] tone = hush ? rgba(0.55F, 0.55F, 0.57F, 1) : rgba(0, 0, 0, 1);
		paint(out, pose, pen -> {
			RandomSource r = RandomSource.create(c.id * 31L + 5);
			double reach = c.width + 7;
			for (int i = 0; i < 34; i++) {
				double a = r.nextDouble() * Math.PI * 2, d = Math.sqrt(r.nextDouble()) * reach, l = 0.4 + r.nextDouble() * 2.2 * (1 - d / reach * 0.6), turn = 0.4 + r.nextGaussian() * 0.12;
				Vec3 p = new Vec3(Math.cos(a) * d, 0, Math.sin(a) * d), way = new Vec3(Math.cos(turn), 0, Math.sin(turn)).scale(l);
				sliver(pen, p.subtract(way), p.add(way), p.add(0, 5, 0), 0.02F + 0.05F * r.nextFloat(), tone);
			}
		});
		pose.popPose();
	}

	/** Wedges of ink rushing at the middle of the picture, redrawn every other tick like a hand would. */
	private static void speed(SubmitNodeCollector out, PoseStack pose, Vec3 f, Vec3 right, Vec3 up, float t) {
		float k = 0;
		for (int s : ComboTimeline.SLASHES) if (t >= s - 1 && t < s + 2.6F) k = Math.max(k, 1 - Math.max(0, t - s) / 2.6F);
		if (t >= ComboTimeline.FINISH) k = 1;
		if (k <= 0) return;
		float strong = k;
		paint(out, pose, pen -> {
			RandomSource r = RandomSource.create((int) (t / 2) * 101L + 3);
			Vec3 m = f.scale(PAGE - 0.016);
			for (int i = 0; i < 64; i++) {
				double a = i * Math.PI * 2 / 64 + r.nextDouble() * 0.09, inner = 0.27 + r.nextDouble() * 0.20 + (1 - strong) * 0.22, wide = 0.008 + r.nextDouble() * 0.032;
				Vec3 tip = m.add(right.scale(Math.cos(a) * inner * 1.45)).add(up.scale(Math.sin(a) * inner)), l = m.add(right.scale(Math.cos(a - wide) * 2.9)).add(up.scale(Math.sin(a - wide) * 2)), q = m.add(right.scale(Math.cos(a + wide) * 2.9)).add(up.scale(Math.sin(a + wide) * 2));
				pen.quad(point(tip), point(l), point(q), point(tip), rgba(0, 0, 0, 1), rgba(0, 0, 0, 1));
			}
		});
	}

	/** White, until the blade clicks home. */
	private static void moon(SubmitNodeCollector out, PoseStack pose, Vec3 eye, Vec3 f, Vec3 right, Vec3 up, ClientCombo.Combo c, float t) {
		float in = smooth((t - ComboTimeline.HUSH + 3) / 8), blood = smooth((t - ComboTimeline.CLICK) / 1.2F);
		float[] tone = mix(rgba(0.95F, 0.94F, 0.90F, 1), rgba(0.78F, 0.02F, 0.06F, 1), blood);
		paint(out, pose, pen -> {
			Vec3 m = f.scale(PAGE - 0.022).add(up.scale(0.045));
			float r = 0.315F * (0.82F + 0.18F * in);
			int n = 56;
			for (int i = 0; i < n; i++) {
				double a = Math.PI * 2 * i / n, b = Math.PI * 2 * (i + 1) / n;
				pen.quad(point(m), point(m), point(m.add(right.scale(Math.cos(b) * r)).add(up.scale(Math.sin(b) * r))), point(m.add(right.scale(Math.cos(a) * r)).add(up.scale(Math.sin(a) * r))), tone, tone);
			}
		});
	}

	private ComboVisuals() {}
}
