package dev.extinction.client.strike;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.extinction.Extinction;
import dev.extinction.client.model.RigLoader;
import dev.extinction.gleep.GleepTimeline;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

import static dev.extinction.client.strike.ClientStrike.smooth;
import static dev.extinction.client.strike.StrikeVisuals.at;
import static dev.extinction.client.strike.StrikeVisuals.glow;
import static dev.extinction.client.strike.StrikeVisuals.mix;
import static dev.extinction.client.strike.StrikeVisuals.paint;
import static dev.extinction.client.strike.StrikeVisuals.rgba;

/** Everything the red button puts on screen: space, John Gleep and his ship, two galaxies, and what is left of the target. */
final class GleepVisuals {
	private static final int STARS = 520, SUNS = 760;
	private static final Identifier BLANK = Extinction.id("textures/entity/smoke.png");
	private static final Map<String, ModelPart> MODELS = new HashMap<>();
	/** Per sun: arm, distance, angle offset, height, size, tint. */
	private static final float[][] GALAXY = new float[SUNS][];
	private static final float[][] SKY = new float[STARS][];

	static {
		RandomSource r = RandomSource.create(1974);
		for (int i = 0; i < SUNS; i++) {
			float u = (float) Math.pow(r.nextFloat(), 0.62), core = i < SUNS / 5 ? 0.22F : 1;
			GALAXY[i] = new float[] {i % 2 * Mth.PI, 0.03F + u * 0.97F * core, (float) r.nextGaussian() * (0.24F + 0.25F * (1 - u)) + (core < 1 ? r.nextFloat() * 6.3F : 0), (float) r.nextGaussian() * 0.045F * (1.6F - u), 0.5F + r.nextFloat() * r.nextFloat() * 1.4F, r.nextFloat()};
		}
		for (int i = 0; i < STARS; i++) {
			Vec3 d = new Vec3(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).normalize();
			SKY[i] = new float[] {(float) d.x, (float) d.y, (float) d.z, 0.16F + 0.5F * r.nextFloat() * r.nextFloat(), r.nextFloat()};
		}
	}

	static void render(SubmitNodeCollector out, PoseStack pose, Vec3 eye, float partial) {
		for (ClientGleep.Press p : ClientGleep.active()) {
			float t = p.age + partial;
			if (ClientGleep.inSpace(p, t)) space(out, pose, eye, p, t);
			else ground(out, pose, eye, p, t);
		}
	}

	// ---- space -----------------------------------------------------------------------------------
	private static void space(SubmitNodeCollector out, PoseStack pose, Vec3 eye, ClientGleep.Press p, float t) {
		at(pose, eye, eye, () -> backdrop(out, pose, t));
		Vec3 s = p.space();
		if (t < GleepTimeline.JOHN) {
			at(pose, s.add(-13, -15, -44), eye, () -> planet(out, pose, t, 1.05F));
			at(pose, s.add(26, 17, -78), eye, () -> moon(out, pose, t));
			at(pose, s.add(saucer(t)), eye, () -> {
				pose.pushPose();
				pose.rotateDegrees(Axis.ZP, 16 * Mth.cos(t * 0.09F) - 10);
				ship(out, pose, t, 0.9F, true);
				pose.popPose();
			});
		} else if (t < GleepTimeline.GALAXIES) {
			at(pose, s.add(-30, -26, -62), eye, () -> planet(out, pose, t, 1.6F));
			at(pose, s, eye, () -> office(out, pose, t));
		} else at(pose, s, eye, () -> collision(out, pose, t, 34, eye.subtract(s), true));
	}

	/** Where the ship is while it swoops in, relative to the scene. */
	static Vec3 saucer(float t) {
		float q = smooth((t - GleepTimeline.SPACE - 6) / 46);
		return new Vec3(Mth.lerp(q, 70, 2.5F), Mth.lerp(q, 26, 1.2F) + 5 * Mth.sin(q * Mth.PI), Mth.lerp(q, -95, -10));
	}

	static void backdrop(SubmitNodeCollector out, PoseStack pose, float t) {
		// Solid black in front of the real sky.
		out.submitCustomGeometry(pose, RenderTypes.entityCutout(BLANK), (p, b) -> {
			float h = 118;
			float[][] v = {{-h, -h, -h}, {h, -h, -h}, {h, h, -h}, {-h, h, -h}, {-h, -h, h}, {h, -h, h}, {h, h, h}, {-h, h, h}};
			int[][] faces = {{0, 1, 2, 3}, {5, 4, 7, 6}, {4, 0, 3, 7}, {1, 5, 6, 2}, {3, 2, 6, 7}, {4, 5, 1, 0}};
			for (int[] f : faces) for (int way = 0; way < 2; way++) for (int i = 0; i < 4; i++) {
				int k = way == 0 ? i : 3 - i;
				float[] c = v[f[k]];
				b.addVertex(p, c[0], c[1], c[2]).setColor(0xFF020106).setUv(k == 1 || k == 2 ? 1 : 0, k < 2 ? 0 : 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(p, 0, 1, 0);
			}
		});
		glow(out, pose, pen -> {
			// Gas clouds.
			float[][] gas = {{0.4F, 0.25F, -0.9F, 0.30F, 0.10F, 0.55F}, {-0.8F, 0.1F, -0.5F, 0.08F, 0.20F, 0.50F}, {0.1F, -0.5F, -0.8F, 0.45F, 0.10F, 0.30F}, {0.9F, -0.1F, 0.1F, 0.10F, 0.35F, 0.40F}, {-0.2F, 0.8F, 0.5F, 0.35F, 0.12F, 0.5F}};
			for (float[] g : gas) for (int k = 0; k < 3; k++) {
				Vec3 d = new Vec3(g[0] + k * 0.16, g[1] - k * 0.1, g[2]).normalize().scale(108);
				blob(pen, d, d, 58 - k * 13, rgba(g[3], g[4], g[5], 0.20F), rgba(g[3], g[4], g[5], 0));
			}
			for (float[] s : SKY) {
				Vec3 d = new Vec3(s[0], s[1], s[2]).scale(104);
				float a = 0.55F + 0.45F * Mth.sin(t * 0.13F + s[4] * 40);
				dot(pen, d, d, s[3], s[4] < 0.2F ? rgba(0.7F, 0.8F, 1, a) : s[4] > 0.85F ? rgba(1, 0.8F, 0.6F, a) : rgba(1, 1, 1, a));
			}
		});
	}

	/** A square of light facing the viewer; from is where the viewer stands, seen from the dot, reversed. */
	static void dot(StrikeVisuals.Pen pen, Vec3 at, Vec3 view, float size, float[] c) {
		Vec3 side = view.cross(new Vec3(0.02, 1, 0.01)).normalize().scale(size), up = side.cross(view).normalize().scale(size);
		pen.quad(point(at.subtract(side).subtract(up)), point(at.add(side).subtract(up)), point(at.add(side).add(up)), point(at.subtract(side).add(up)), c, c);
	}

	/** A soft disc facing the viewer. */
	static void blob(StrikeVisuals.Pen pen, Vec3 at, Vec3 view, float size, float[] middle, float[] edge) {
		Vec3 side = view.cross(new Vec3(0.02, 1, 0.01)).normalize().scale(size), up = side.cross(view).normalize().scale(size);
		float[] c = point(at);
		int n = 20;
		for (int i = 0; i < n; i++) {
			float a = Mth.TWO_PI * i / n, b = Mth.TWO_PI * (i + 1) / n;
			pen.quad(c, c, point(at.add(side.scale(Mth.cos(b))).add(up.scale(Mth.sin(b)))), point(at.add(side.scale(Mth.cos(a))).add(up.scale(Mth.sin(a)))), middle, edge);
		}
	}

	static float[] point(Vec3 v) {
		return new float[] {(float) v.x, (float) v.y, (float) v.z};
	}

	private static ModelPart model(String name) {
		return MODELS.computeIfAbsent(name, n -> Minecraft.getInstance().getEntityModels().bakeLayer(RigLoader.layer(n)));
	}

	private static void draw(SubmitNodeCollector out, PoseStack pose, String name, boolean glows) {
		out.submitModelPart(model(name), pose, RenderTypes.entityCutout(Extinction.id("textures/entity/" + name + ".png")), 0xF000F0, OverlayTexture.NO_OVERLAY, null);
		if (glows) out.order(1).submitModelPart(model(name), pose, RenderTypes.eyes(Extinction.id("textures/entity/" + name + "_glow.png")), 0xF000F0, OverlayTexture.NO_OVERLAY, null);
	}

	static void planet(SubmitNodeCollector out, PoseStack pose, float t, float size) {
		pose.pushPose();
		pose.scale(size * 9, size * 9, size * 9);
		// An ocean side towards the camera, not the ice cap.
		pose.rotateDegrees(Axis.XP, 112);
		pose.rotateDegrees(Axis.ZP, 14);
		pose.rotateDegrees(Axis.YP, 24 + t * 0.35F);
		model("gleep_earth").getChild("main").getChild("clouds").yRot = 0;
		draw(out, pose, "gleep_earth", false);
		pose.popPose();
		Vec3 view = new Vec3(0.3, 0.35, 1);
		glow(out, pose, pen -> blob(pen, Vec3.ZERO, view, size * 17, rgba(0.15F, 0.45F, 1, 0.45F), rgba(0.05F, 0.2F, 1, 0)));
	}

	private static void moon(SubmitNodeCollector out, PoseStack pose, float t) {
		out.submitCustomGeometry(pose, RenderTypes.entityCutout(BLANK), (p, b) -> StrikeVisuals.cube(p, b, 0, 0, 0, 4.2F, 0.6F + t * 0.004F, rgba(0.72F, 0.72F, 0.76F, 1)));
	}

	/** Rigs are built upside down, feet at y = 24 pixels. */
	private static void upright(PoseStack pose) {
		pose.scale(-1, -1, 1);
		pose.translate(0, -1.5F, 0);
	}

	private static void ship(SubmitNodeCollector out, PoseStack pose, float t, float size, boolean crew) {
		pose.pushPose();
		pose.scale(size, size, size);
		pose.pushPose();
		upright(pose);
		// The rim turns, the bridge does not.
		for (int i = 0; i < 4; i++) model("gleep_saucer").getChild("main").getChild("ring" + i).yRot = (i * 45 + t * 5) * Mth.DEG_TO_RAD;
		draw(out, pose, "gleep_saucer", true);
		pose.popPose();
		if (crew) {
			pose.pushPose();
			pose.translate(0, 0.36F, 0);
			john(out, pose, t);
			pose.popPose();
		}
		paint(out, pose, pen -> {
			pen.band(1.2F, -0.4F, 2.6F, -9, 24, t * 0.1F, rgba(0.7F, 0.35F, 1, 0.35F), rgba(0.6F, 0.2F, 1, 0));
			if (crew) {
				pose.pushPose();
				pen.dome(1.75F, 1.45F, 28, rgba(0.5F, 1, 0.95F, 0.24F), rgba(0.8F, 1, 1, 0.10F));
				pose.popPose();
			}
		});
		pose.popPose();
	}

	/** The bridge of his ship: Mr. Gleep, his desk, his button. He faces +z. */
	private static void office(SubmitNodeCollector out, PoseStack pose, float t) {
		pose.pushPose();
		pose.translate(0, -0.36F, 0);
		ship(out, pose, t, 1, false);
		pose.popPose();
		john(out, pose, t);
		pose.pushPose();
		pose.translate(0, 0, 0.74F);
		pose.rotateDegrees(Axis.YP, 180);
		upright(pose);
		float down = smooth((t - GleepTimeline.CLICK + 2) / 2) * (1 - smooth((t - GleepTimeline.CLICK - 10) / 5));
		ModelPart button = model("gleep_console").getChild("main").getChild("desk").getChild("button");
		button.y = -11.5F + 2.2F * down;
		draw(out, pose, "gleep_console", true);
		pose.popPose();
		float q = t - GleepTimeline.CLICK, pulse = 0.5F + 0.5F * Mth.sin(t * 0.35F);
		paint(out, pose, pen -> {
			if (q < 0) pen.band(0.32F, 0.86F, 0.5F + 0.1F * pulse, 1.0F, 24, 0, rgba(1, 0.2F, 0.1F, 0.35F * pulse), rgba(1, 0.1F, 0, 0));
		});
		if (q >= 0 && q < 20) glow(out, pose, pen -> pen.band(0.3F + q * 0.35F, 0.95F, 0.9F + q * 0.5F, 0.95F, 40, 0, rgba(1, 0.4F, 0.25F, 1 - q / 20), rgba(1, 0.1F, 0, 0)));
	}

	/** Standing at the origin, facing +z. */
	private static void john(SubmitNodeCollector out, PoseStack pose, float t) {
		ModelPart root = model("john_gleep"), body = root.getChild("main").getChild("body"), head = body.getChild("neck").getChild("head"), left = body.getChild("arm_l"), right = body.getChild("arm_r");
		float q = t - GleepTimeline.JOHN, talk = Math.max(talking(t, GleepTimeline.JOHN + 26), talking(t, GleepTimeline.CLICK - 24));
		float wave = q > 2 && q < 30 ? smooth((q - 2) / 6) * (1 - smooth((q - 24) / 6)) : 0;
		float raise = smooth((t - GleepTimeline.CLICK + 26) / 14) * (1 - smooth((t - GleepTimeline.CLICK + 3) / 3)), slam = smooth((t - GleepTimeline.CLICK + 3) / 3);
		body.y = -6 + 0.25F * Mth.sin(t * 0.14F) + 0.8F * slam;
		body.xRot = 0.03F + 0.07F * slam - 0.12F * raise;
		head.xRot = 0.08F * Mth.sin(t * 0.11F) - 0.16F * talk * Mth.abs(Mth.sin(t * 0.9F)) + 0.25F * raise + 0.1F * slam;
		head.yRot = 0.16F * Mth.sin(t * 0.07F) * (1 - slam);
		// Curious tilt when he sees you.
		head.zRot = 0.3F * smooth((q - 34) / 8) * (1 - smooth((q - 62) / 6));
		for (int i = -1; i <= 1; i += 2) {
			String n = i > 0 ? "_l" : "_r";
			head.getChild("ant" + n).zRot = i * 0.28F + 0.12F * Mth.sin(t * 0.23F + i) + 0.3F * talk * Mth.sin(t * 1.1F);
			head.getChild("ant" + n).xRot = 0.12F * Mth.cos(t * 0.19F + i);
			// Blinks now and then; squeezes them shut when he hits it.
			boolean shut = t % 47 < 3 || q > 40 && q < 43 || t > GleepTimeline.CLICK - 1 && t < GleepTimeline.CLICK + 9;
			head.getChild("eye" + n).getChild("lid" + n).visible = shut;
		}
		left.xRot = -0.25F - 0.1F * Mth.sin(t * 0.12F);
		left.zRot = -0.14F;
		right.xRot = Mth.lerp(slam, Mth.lerp(raise, -0.2F, -2.75F), -1.5F);
		right.zRot = 0.14F + 0.18F * raise - 0.42F * slam;
		if (wave > 0) {
			right.xRot = Mth.lerp(wave, right.xRot, -0.2F);
			right.zRot = Mth.lerp(wave, right.zRot, 2.5F + 0.4F * Mth.sin(t * 0.8F));
		}
		pose.pushPose();
		pose.rotateDegrees(Axis.YP, 180);
		upright(pose);
		draw(out, pose, "john_gleep", true);
		pose.popPose();
	}

	private static float talking(float t, int from) {
		return smooth((t - from) / 3) * (1 - smooth((t - from - 22) / 4));
	}

	// ---- galaxies ----------------------------------------------------------------------------------
	/** Two spirals fall into each other, tear each other apart, and go off. Centred on the pose. */
	private static void collision(SubmitNodeCollector out, PoseStack pose, float t, float size, Vec3 view, boolean close) {
		float q = Mth.clamp((t - GleepTimeline.GALAXIES) / (GleepTimeline.MERGE - GleepTimeline.GALAXIES), 0, 1), after = Math.max(0, t - GleepTimeline.MERGE), in = smooth((t - GleepTimeline.GALAXIES) / 14);
		// Overlapping discs at the same depth cut each other up: halos go behind the stars, cores in front.
		Vec3 front = view.normalize();
		glow(out, pose, pen -> {
			for (int side = -1; side <= 1; side += 2) {
				// Faster and faster round each other.
				double turn = 5.2 * q * q * q + (side < 0 ? Math.PI : 0) + 0.25, apart = size * 1.75 * Math.pow(1 - q, 0.72);
				Vec3 center = new Vec3(Math.cos(turn) * apart, side * size * 0.22 * (1 - q), Math.sin(turn) * apart * 0.8);
				float torn = smooth((q - 0.45F) / 0.55F), squeeze = 1 - 0.9F * smooth((q - 0.8F) / 0.2F), blast = after > 0 ? 1 + after * after * 0.05F + after * 0.5F : 1;
				Vec3 pull = center.scale(-1);
				double tilt = side > 0 ? 0.5 : -0.75, ct = Math.cos(tilt), st = Math.sin(tilt);
				float fade = in * (after > 0 ? 1 - smooth(after / 26) : 1);
				for (float[] s : GALAXY) {
					double r = s[1] * size, a = s[0] + s[2] + s[1] * 4.6 * side - side * t * 0.05 / (0.35 + s[1]);
					double x = Math.cos(a) * r, y = s[3] * size, z = Math.sin(a) * r;
					Vec3 v = new Vec3(x * ct - y * st, x * st + y * ct, z).scale(squeeze);
					// The outer arms are dragged across first.
					double drag = torn * s[1] * (0.35 + 0.9 * s[5]);
					v = v.add(center).add(pull.scale(drag)).add(new Vec3(-pull.z, pull.length() * (s[5] - 0.5), pull.x).scale(drag * 0.45)).scale(blast);
					float hot = 1 - s[1];
					float[] c = side > 0 ? mix(rgba(0.35F, 0.55F, 1, 1), rgba(1, 0.92F, 0.75F, 1), hot * hot) : mix(rgba(1, 0.35F, 0.75F, 1), rgba(1, 0.85F, 0.55F, 1), hot * hot);
					c[3] = fade * (0.55F + 0.45F * s[5]);
					dot(pen, v, view.subtract(v), s[4] * size * 0.0105F * (1 + torn * 0.5F), c);
				}
			}
			// Light last: drawn first it would hide the stars behind it.
			for (int side = -1; side <= 1; side += 2) {
				double turn = 5.2 * q * q * q + (side < 0 ? Math.PI : 0) + 0.25, apart = size * 1.75 * Math.pow(1 - q, 0.72);
				Vec3 center = new Vec3(Math.cos(turn) * apart, side * size * 0.22 * (1 - q), Math.sin(turn) * apart * 0.8);
				float squeeze = 1 - 0.9F * smooth((q - 0.8F) / 0.2F), fade = in * (after > 0 ? 1 - smooth(after / 26) : 1);
				float[] halo = side > 0 ? rgba(0.4F, 0.55F, 1, 0.32F * fade) : rgba(1, 0.4F, 0.7F, 0.32F * fade);
				blob(pen, center.subtract(front.scale(size * 0.8)), view, size * 0.95F * squeeze, halo, rgba(halo[0], halo[1], halo[2], 0));
				blob(pen, center.add(front.scale(size * 0.1)), view, size * 0.24F, rgba(1, 0.93F, 0.8F, 0.95F * fade), rgba(1, 0.7F, 0.4F, 0));
			}
			// First contact lights up the gap.
			float spark = smooth((q - 0.55F) / 0.45F);
			if (spark > 0) {
				blob(pen, front.scale(size * 0.25), view, size * (0.3F + 1.3F * spark + after * 0.14F), rgba(1, 0.9F, 1, 0.8F * spark), rgba(0.6F, 0.3F, 1, 0));
				for (int i = 0; i < 6; i++) {
					double a = i * Math.PI / 3 + t * 0.02;
					Vec3 d = new Vec3(Math.cos(a), Math.sin(a) * 0.8, Math.sin(a * 2 + 1) * 0.5).scale(size * (0.6 + 2.2 * spark * spark + after * 0.3));
					dot(pen, d.scale(0.5), view, size * 0.02F, rgba(1, 1, 1, spark));
				}
			}
		});
		if (after > 0) paint(out, pose, pen -> {
			for (int i = 0; i < 3; i++) {
				float r = after * size * (0.12F + i * 0.05F), a = 0.9F * (1 - smooth(after / 26));
				pen.band(r, 0, r + size * 0.16F, 0, 64, 0, rgba(0.8F, 0.6F, 1, a), rgba(0.4F, 0.2F, 1, 0));
				pen.band(r * 0.8F, -r * 0.2F, r * 0.8F + size * 0.05F, r * 0.2F, 64, 0, rgba(1, 0.7F, 0.9F, a * 0.6F), rgba(0.4F, 0.6F, 1, 0));
			}
		});
	}

	// ---- on the ground -----------------------------------------------------------------------------
	private static void ground(SubmitNodeCollector out, PoseStack pose, Vec3 eye, ClientGleep.Press p, float t) {
		Vec3 heart = p.target.add(0, 190, 0);
		if (t >= GleepTimeline.GALAXIES && t < GleepTimeline.IMPACT + 6) at(pose, heart, eye, () -> {
			collision(out, pose, t, 70, eye.subtract(heart), false);
			// The new-born thing up there, burning until it has emptied itself.
			float k = smooth((t - GleepTimeline.MERGE) / 10) * (1 - smooth((t - GleepTimeline.IMPACT + 4) / 10)), beat = 1 + 0.08F * Mth.sin(t * 1.7F);
			if (k > 0) glow(out, pose, pen -> {
				blob(pen, Vec3.ZERO, eye.subtract(heart), 90 * k * beat, rgba(0.6F, 0.35F, 1, 0.75F * k), rgba(0.3F, 0.2F, 1, 0));
				blob(pen, eye.subtract(heart).normalize().scale(12), eye.subtract(heart), 34 * k * beat, rgba(1, 0.97F, 1, k), rgba(1, 0.7F, 1, 0));
			});
		});
		at(pose, p.target, eye, () -> {
			if (t > GleepTimeline.JOHN && t < GleepTimeline.IMPACT) ring(out, pose, t);
			if (t >= GleepTimeline.BEAM && t < GleepTimeline.IMPACT + 26) beam(out, pose, t);
			if (t >= GleepTimeline.IMPACT) blast(out, pose, t - GleepTimeline.IMPACT, eye.subtract(p.target));
		});
	}

	/** For everyone who did not press it: run. */
	private static void ring(SubmitNodeCollector out, PoseStack pose, float t) {
		float kill = (float) GleepTimeline.KILL_RADIUS, in = smooth((t - GleepTimeline.JOHN) / 24), p = (t - GleepTimeline.JOHN) / (GleepTimeline.IMPACT - GleepTimeline.JOHN), blink = 0.6F + 0.4F * Mth.sin(t * (0.2F + 0.5F * p * p));
		float[] c = rgba(0.75F, 0.25F, 1, 0.85F * in * blink), none = rgba(0.5F, 0.1F, 1, 0);
		paint(out, pose, pen -> {
			pen.band(kill, 0.4F, kill - 1, 0.4F, 110, 0, c, c);
			pen.band(kill, 0.2F, kill, 11, 110, 0, rgba(0.7F, 0.25F, 1, 0.42F * in * blink), none);
			float r = kill * (1 - p);
			pen.band(r, 0.5F, r + 4, 0.5F, 90, 0, rgba(0.4F, 0.9F, 1, 0.8F * in), none);
			pen.star(kill * 0.97F, 7, 3, t * 0.006F, 0.35F, 0.4F, c);
			pen.star(kill * 0.5F, 5, 2, -t * 0.012F, 0.4F, 0.3F, rgba(0.4F, 0.9F, 1, 0.6F * in));
		});
	}

	private static void beam(SubmitNodeCollector out, PoseStack pose, float t) {
		float fall = smooth((t - GleepTimeline.BEAM) / 18), low = 190 * (1 - fall), k = (0.5F + 0.5F * fall) * (1 - smooth((t - GleepTimeline.IMPACT) / 26)), wob = 1 + 0.1F * Mth.sin(t * 2.1F);
		paint(out, pose, pen -> {
			pen.band(9 * k * wob, low, 16 * k, 190, 28, t * 0.1F, rgba(0.65F, 0.3F, 1, 0.55F), rgba(0.9F, 0.5F, 1, 0.45F));
			pen.band(17 * k, low, 30 * k * wob, 190, 28, -t * 0.06F, rgba(0.3F, 0.6F, 1, 0.24F), rgba(0.5F, 0.3F, 1, 0.12F));
			for (int i = 0; i < 9; i++) {
				float y = 190 - (t * 9 + i * 21) % 190;
				if (y > low) pen.band(12 * k, y, 24 * k, y + 1.5F, 36, 0, rgba(0.8F, 0.9F, 1, 0.65F), rgba(0.4F, 0.5F, 1, 0));
			}
		});
		glow(out, pose, pen -> pen.band(4.5F * k, low, 7 * k, 190, 20, t * 0.2F, rgba(1, 0.97F, 1, 0.95F), rgba(1, 0.9F, 1, 0.8F)));
	}

	private static void blast(SubmitNodeCollector out, PoseStack pose, float q, Vec3 eye) {
		// The Chicxulub's fireball and cloud, twenty times the volume and slower for its size.
		pose.pushPose();
		pose.scale(2.71F, 2.71F, 2.71F);
		StrikeVisuals.impact(out, pose, q * 0.62F, true);
		pose.popPose();
		float fade = 1 - smooth((q - 30) / 70), grow = 1 - (float) Math.exp(-q * 0.055F);
		if (fade > 0) paint(out, pose, pen -> {
			pen.dome(96 * grow, 0.8F, 48, rgba(0.45F, 0.15F, 1, 0.34F * fade), rgba(0.2F, 0.7F, 1, 0.12F * fade));
			// Shock rings, one after another, and three standing on edge.
			for (int i = 0; i < 4; i++) {
				float w = (q - i * 9) * 3.4F, a = 0.85F * (1 - smooth((q - i * 9) / 62));
				if (w <= 0 || a <= 0) continue;
				float[] c = i % 2 == 0 ? rgba(0.65F, 0.9F, 1, a) : rgba(0.85F, 0.5F, 1, a);
				pen.band(w, 0.6F, Math.max(0, w - 14), 0.6F, 100, 0, c, rgba(c[0], c[1], c[2], 0));
				pen.band(w, 0.4F, w + 4, 16 * a + 2, 100, 0, rgba(c[0], c[1], c[2], a * 0.6F), rgba(c[0], c[1], c[2], 0));
			}
		});
		if (fade > 0) for (int i = 0; i < 3; i++) {
			float r = 118 * (1 - (float) Math.exp(-Math.max(0, q - 4 - i * 6) * 0.05F));
			if (r < 1) continue;
			pose.pushPose();
			pose.translate(0, 26, 0);
			pose.rotateDegrees(Axis.YP, i * 60 + q * 0.6F);
			pose.rotateDegrees(Axis.XP, 62 + i * 21);
			float a = 0.8F * fade;
			int hue = i;
			paint(out, pose, pen -> pen.band(r, 0, r + 9, 0, 90, 0, hue == 0 ? rgba(1, 0.6F, 0.9F, a) : hue == 1 ? rgba(0.5F, 0.9F, 1, a) : rgba(1, 0.85F, 0.5F, a), rgba(0.5F, 0.2F, 1, 0)));
			pose.popPose();
		}
		// What is left of two galaxies, blown outwards.
		float dust = 1 - smooth((q - 60) / 110);
		if (dust > 0) glow(out, pose, pen -> {
			for (int i = 0; i < SUNS; i += 2) {
				float[] s = GALAXY[i];
				double a = s[0] + s[2] + s[1] * 5 + q * 0.012, r = (0.25 + s[1]) * 150 * grow, y = 8 + 70 * grow * Math.abs(s[3]) * 12 * (0.4 + s[5]) + 40 * grow * (1 - s[1]);
				Vec3 v = new Vec3(Math.cos(a) * r, y, Math.sin(a) * r);
				double far = v.distanceTo(eye);
				// Not in anyone's face.
				if (far < 45) continue;
				dot(pen, v, eye.subtract(v), 0.55F * s[4] + 0.2F, s[5] < 0.4F ? rgba(0.6F, 0.8F, 1, dust) : s[5] < 0.75F ? rgba(1, 0.6F, 0.95F, dust) : rgba(1, 0.9F, 0.6F, dust));
			}
		});
	}

	private GleepVisuals() {}
}
