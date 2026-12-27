package dev.extinction.client.strike;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.extinction.Extinction;
import dev.extinction.client.model.RigLoader;
import dev.extinction.strike.StrikeTimeline;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

import static dev.extinction.client.strike.ClientStrike.smooth;

/** World-space geometry: runes, beam, sky rift, the asteroid, fireball and shockwave. All additive except the rock. */
public final class StrikeVisuals {
	private static final Identifier ROCK = Extinction.id("textures/entity/meteor.png"), ROCK_GLOW = Extinction.id("textures/entity/meteor_glow.png"), SMOKE = Extinction.id("textures/entity/smoke.png");
	private static ModelPart meteor;

	/** Colored quad sink with a cheap double-sided emit. */
	record Pen(PoseStack.Pose pose, VertexConsumer out, boolean additive) {
		void quad(float[] a, float[] b, float[] c, float[] d, float[] ca, float[] cb) {
			this.v(a, ca); this.v(b, ca); this.v(c, cb); this.v(d, cb);
			// The additive pipeline culls back faces, the blended one does not.
			if (this.additive) {
				this.v(d, cb); this.v(c, cb); this.v(b, ca); this.v(a, ca);
			}
		}

		private void v(float[] p, float[] c) {
			this.out.addVertex(this.pose, p[0], p[1], p[2]).setColor(c[0], c[1], c[2], Mth.clamp(c[3], 0, 1));
		}

		/** Band between two circles (r0,y0) and (r1,y1). */
		void band(float r0, float y0, float r1, float y1, int n, float spin, float[] c0, float[] c1) {
			for (int i = 0; i < n; i++) {
				float a = spin + Mth.TWO_PI * i / n, b = spin + Mth.TWO_PI * (i + 1) / n;
				float ca = Mth.cos(a), sa = Mth.sin(a), cb = Mth.cos(b), sb = Mth.sin(b);
				this.quad(new float[] {ca * r0, y0, sa * r0}, new float[] {cb * r0, y0, sb * r0}, new float[] {cb * r1, y1, sb * r1}, new float[] {ca * r1, y1, sa * r1}, c0, c1);
			}
		}

		void line(float x0, float z0, float x1, float z1, float y, float width, float[] c) {
			float dx = x1 - x0, dz = z1 - z0, l = Mth.sqrt(dx * dx + dz * dz), nx = -dz / l * width, nz = dx / l * width;
			this.quad(new float[] {x0 - nx, y, z0 - nz}, new float[] {x0 + nx, y, z0 + nz}, new float[] {x1 + nx, y, z1 + nz}, new float[] {x1 - nx, y, z1 - nz}, c, c);
		}

		/** Star polygon inscribed in a circle. */
		void star(float r, int points, int step, float spin, float y, float width, float[] c) {
			for (int i = 0; i < points; i++) {
				float a = spin + Mth.TWO_PI * i / points, b = spin + Mth.TWO_PI * (i + step) / points;
				this.line(Mth.cos(a) * r, Mth.sin(a) * r, Mth.cos(b) * r, Mth.sin(b) * r, y, width, c);
			}
		}

		void dome(float r, float squash, int n, float[] low, float[] high) {
			int rows = 8;
			for (int i = 0; i < rows; i++) {
				float e0 = Mth.HALF_PI * i / rows, e1 = Mth.HALF_PI * (i + 1) / rows, k0 = i / (float) rows, k1 = (i + 1) / (float) rows;
				this.band(Mth.cos(e0) * r, Mth.sin(e0) * r * squash, Mth.cos(e1) * r, Mth.sin(e1) * r * squash, n, 0, mix(low, high, k0), mix(low, high, k1));
			}
		}
	}

	static float[] rgba(float r, float g, float b, float a) {
		return new float[] {r, g, b, a};
	}

	static float[] mix(float[] a, float[] b, float k) {
		return new float[] {Mth.lerp(k, a[0], b[0]), Mth.lerp(k, a[1], b[1]), Mth.lerp(k, a[2], b[2]), Mth.lerp(k, a[3], b[3])};
	}

	interface Paint {
		void draw(Pen pen);
	}

	/** Blended colour: keeps its hue against a bright sky. */
	static void paint(SubmitNodeCollector out, PoseStack pose, Paint paint) {
		out.order(2).submitCustomGeometry(pose, RenderTypes.debugQuads(), (p, buffer) -> paint.draw(new Pen(p, buffer, false)));
	}

	/** Additive light for white-hot cores. */
	static void glow(SubmitNodeCollector out, PoseStack pose, Paint paint) {
		out.order(3).submitCustomGeometry(pose, RenderTypes.lightning(), (p, buffer) -> paint.draw(new Pen(p, buffer, true)));
	}

	private static float dread(Vec3 eye, float partial) {
		float dread = ClientDawn.dread(eye, partial);
		for (ClientStrike s : ClientStrikes.active()) {
			float t = s.age + partial, near = (float) Math.min(eye.distanceTo(s.target), eye.distanceTo(s.origin));
			dread = Math.max(dread, Mth.clamp(1.6F - near / 200, 0, 1) * smooth((t - 30) / 50) * (1 - smooth((t - StrikeTimeline.IMPACT - 60) / 100)));
		}
		return dread;
	}

	/** The daylight drains out of the sky while the rock comes down. */
	public static void darkenSky(LevelExtractionContext context) {
		var state = context.levelState();
		float k = 0.93F * dread(state.cameraRenderState.pos, context.deltaTracker().getGameTimeDeltaPartialTick(false));
		float partial = context.deltaTracker().getGameTimeDeltaPartialTick(false), black = Math.max(ClientRace.black(partial), Math.max(ClientGleep.black(partial), ClientClash.black(partial))), cosmic = 0.95F * Math.max(ClientGleep.dread(state.cameraRenderState.pos, partial), ClientClash.dread(state.cameraRenderState.pos, partial));
		tint(state, cosmic, 0.045F, 0.0F, 0.11F, 0x1C0A38);
		tint(state, black, 0, 0, 0.012F, 0x000004);
		if (k <= 0) return;
		if (state.skyRenderState.skyColor != null) state.skyRenderState.skyColor = new org.joml.Vector3f(state.skyRenderState.skyColor).lerp(new org.joml.Vector3f(0.085F, 0.012F, 0.015F), k);
		state.skyRenderState.starBrightness = Math.max(state.skyRenderState.starBrightness, 0.6F * k);
		state.cloudColor = ARGB.srgbLerp(k, state.cloudColor, ARGB.color(ARGB.alpha(state.cloudColor), 0x3A1210));
		state.cameraRenderState.fogData.color.lerp(new org.joml.Vector4f(0.20F, 0.035F, 0.02F, 1), k);
	}

	private static void tint(net.minecraft.client.renderer.state.level.LevelRenderState state, float k, float r, float g, float b, int cloud) {
		if (k <= 0) return;
		if (state.skyRenderState.skyColor != null) state.skyRenderState.skyColor = new org.joml.Vector3f(state.skyRenderState.skyColor).lerp(new org.joml.Vector3f(r, g, b), k);
		state.skyRenderState.starBrightness = Math.max(state.skyRenderState.starBrightness, 0.8F * k);
		state.cloudColor = ARGB.srgbLerp(k, state.cloudColor, ARGB.color((int) (ARGB.alpha(state.cloudColor) * (1 - 0.8F * k)), cloud));
		state.cameraRenderState.fogData.color.lerp(new org.joml.Vector4f(r, g, b, 1), k);
	}

	public static void render(LevelRenderContext context) {
		Vec3 eye = context.levelState().cameraRenderState.pos;
		float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
		PoseStack pose = context.poseStack();
		SubmitNodeCollector out = context.submitNodeCollector();
		DawnVisuals.render(out, pose, eye, partial);
		GleepVisuals.render(out, pose, eye, partial);
		ClashVisuals.render(out, pose, eye, partial);
		RaceVisuals.render(out, pose, eye, partial);
		ClientBlade.render(out, pose, eye, partial);
		ComboVisuals.render(out, pose, context.levelState().cameraRenderState, eye, partial);
		for (ClientStrike s : ClientStrikes.active()) {
			float t = s.age + partial;
			at(pose, s.origin, eye, () -> caster(out, pose, t));
			at(pose, s.target, eye, () -> target(out, pose, t));
			at(pose, s.rift(), eye, () -> rift(out, pose, t));
			if (t >= StrikeTimeline.FALL && t < StrikeTimeline.IMPACT + 1) at(pose, s.meteor(t), eye, () -> rock(out, pose, s.rift().subtract(s.target).normalize(), smooth((t - StrikeTimeline.FALL) / 8), 6.2F, t));
		}
	}

	static void at(PoseStack pose, Vec3 where, Vec3 eye, Runnable draw) {
		pose.pushPose();
		pose.translate(where.x - eye.x, where.y - eye.y, where.z - eye.z);
		draw.run();
		pose.popPose();
	}

	private static void caster(SubmitNodeCollector out, PoseStack pose, float t) {
		float in = smooth(t / 20), fade = 1 - smooth((t - 185) / 25);
		if (fade <= 0) return;
		float hot = 0.65F + 0.35F * smooth((t - 40) / 24), a = in * fade * 0.8F;
		float[] gold = rgba(1, 0.62F, 0.16F, a), red = rgba(1, 0.2F, 0.05F, a * 0.8F), none = rgba(1, 0.3F, 0.05F, 0);
		paint(out, pose, pen -> {
			float r = 4.6F * in;
			pen.band(r, 0.06F, r - 0.14F, 0.06F, 64, 0, gold, gold);
			pen.band(r * 0.82F, 0.07F, r * 0.82F - 0.07F, 0.07F, 64, 0, red, red);
			pen.band(r * 0.42F, 0.08F, r * 0.42F - 0.09F, 0.08F, 48, 0, gold, gold);
			pen.star(r * 0.82F, 7, 3, t * 0.035F, 0.07F, 0.05F, red);
			pen.star(r * 0.42F, 3, 1, -t * 0.09F, 0.09F, 0.05F, gold);
			for (int i = 0; i < 21; i++) {
				float q = -t * 0.02F + Mth.TWO_PI * i / 21, x = Mth.cos(q), z = Mth.sin(q);
				pen.line(x * r * 0.86F, z * r * 0.86F, x * r * (i % 3 == 0 ? 0.985F : 0.93F), z * r * (i % 3 == 0 ? 0.985F : 0.93F), 0.08F, 0.06F, gold);
			}
			pen.band(r, 0.05F, r + 0.3F, 2.6F * hot, 48, 0, rgba(1, 0.4F, 0.1F, a * 0.35F), none);
		});
		// Gyroscope rings around the floating caster.
		for (int i = 0; i < 3; i++) {
			float grow = smooth((t - 18 - i * 8) / 16) * fade;
			if (grow <= 0) continue;
			pose.pushPose();
			pose.translate(0, 1.2F + ClientStrike.lift(t), 0);
			pose.rotateDegrees(Axis.YP, t * (3 + i * 2.2F) * (i % 2 == 0 ? 1 : -1));
			pose.rotateDegrees(Axis.XP, 58 + i * 34 + t * (1.5F + i));
			float r = (1.7F + i * 0.45F) * grow;
			float[] c = i == 1 ? rgba(1, 0.28F, 0.06F, 0.75F * grow) : rgba(1, 0.75F, 0.3F, 0.75F * grow);
			paint(out, pose, pen -> {
				pen.band(r, -0.07F, r, 0.07F, 48, 0, c, c);
				pen.star(r, 12, 1, 0, 0, 0.03F, c);
			});
			pose.popPose();
		}
		if (t > StrikeTimeline.BEAM && t < StrikeTimeline.FALL + 30) {
			float k = smooth((t - StrikeTimeline.BEAM) / 5) * (1 - smooth((t - StrikeTimeline.FALL) / 30)), top = 260 * smooth((t - StrikeTimeline.BEAM) / 7);
			pose.pushPose();
			pose.translate(0, 2.6F + ClientStrike.lift(t), 0);
			paint(out, pose, pen -> {
				float wob = 1 + 0.12F * Mth.sin(t * 1.9F);
				pen.band(0.7F * k * wob, 0, 1.5F * k, top, 16, -t * 0.12F, rgba(1, 0.55F, 0.12F, 0.5F * k), rgba(1, 0.35F, 0.05F, 0.35F * k));
				pen.band(1.4F * k, 0, 3.2F * k, top, 16, t * 0.05F, rgba(1, 0.2F, 0.03F, 0.22F * k), rgba(1, 0.15F, 0, 0.12F * k));
				for (int i = 0; i < 6; i++) {
					float y = (t * 5 + i * 17) % 100;
					pen.band(1.2F, y, 3.4F, y + 0.5F, 24, 0, rgba(1, 0.7F, 0.25F, 0.5F * k), rgba(1, 0.3F, 0.05F, 0));
				}
			});
			glow(out, pose, pen -> pen.band(0.3F * k, 0, 0.6F * k, top, 12, t * 0.2F, rgba(1, 0.97F, 0.85F, 0.95F * k), rgba(1, 0.9F, 0.6F, 0.8F * k)));
			pose.popPose();
		}
	}

	private static void rift(SubmitNodeCollector out, PoseStack pose, float t) {
		float k = smooth((t - StrikeTimeline.BEAM - 5) / 16) * (1 - smooth((t - StrikeTimeline.IMPACT) / 40));
		if (k <= 0) return;
		paint(out, pose, pen -> {
			for (int i = 0; i < 5; i++) {
				float r = (16 + i * 11 + 2 * Mth.sin(t * 0.2F + i)) * k, w = 5 - i * 0.6F;
				pen.band(r - w, i * 1.5F, r, i * 1.5F, 48, t * 0.01F * (i + 1), rgba(1, 0.25F, 0.04F, 0), rgba(1, 0.6F - i * 0.09F, 0.15F, (0.62F - i * 0.09F) * k));
				pen.band(r, i * 1.5F, r + w, i * 1.5F, 48, t * 0.01F * (i + 1), rgba(1, 0.6F - i * 0.09F, 0.15F, (0.62F - i * 0.09F) * k), rgba(0.8F, 0.1F, 0, 0));
			}
			pen.band(0, 0, 15 * k, 0, 32, 0, rgba(1, 0.95F, 0.8F, 0.95F * k), rgba(1, 0.45F, 0.1F, 0.3F * k));
			pen.star(42 * k, 9, 4, t * 0.012F, -1, 0.4F, rgba(1, 0.5F, 0.12F, 0.6F * k));
		});
	}

	/** A lump of burning rock of the given size. */
	static void stone(SubmitNodeCollector out, PoseStack pose, float size, float t) {
		if (meteor == null) meteor = Minecraft.getInstance().getEntityModels().bakeLayer(RigLoader.layer("meteor"));
		pose.pushPose();
		pose.scale(size, size, size);
		pose.rotateDegrees(Axis.YP, t * 5);
		pose.rotateDegrees(Axis.XP, t * 8);
		out.submitModelPart(meteor, pose, RenderTypes.entityCutout(ROCK), 0xF000F0, OverlayTexture.NO_OVERLAY, null);
		out.order(1).submitModelPart(meteor, pose, RenderTypes.eyes(ROCK_GLOW), 0xF000F0, OverlayTexture.NO_OVERLAY, null);
		pose.popPose();
	}

	/** The asteroid with its bow shock and tail; back points the way it came. */
	static void rock(SubmitNodeCollector out, PoseStack pose, Vec3 back, float grow, float size, float t) {
		stone(out, pose, size * grow, t);
		// Bow shock and tail, built along +y then tipped along the flight path.
		pose.pushPose();
		pose.scale(size / 6.2F, size / 6.2F, size / 6.2F);
		pose.rotate(new org.joml.Quaternionf().rotationTo(0, 1, 0, (float) back.x, (float) back.y, (float) back.z));
		float f = 1 + 0.06F * Mth.sin(t * 2.3F);
		paint(out, pose, pen -> {
			pen.band(0, -8.4F * grow, 7.4F * grow * f, -2, 24, t * 0.3F, rgba(1, 0.95F, 0.75F, 0.75F), rgba(1, 0.55F, 0.12F, 0.55F));
			pen.band(7.4F * grow * f, -2, 6.6F * grow, 12, 24, t * 0.3F, rgba(1, 0.55F, 0.12F, 0.55F), rgba(1, 0.32F, 0.05F, 0.38F));
			pen.band(6.6F * grow, 12, 1.2F, 78 * grow, 24, t * 0.3F, rgba(1, 0.32F, 0.05F, 0.38F), rgba(0.8F, 0.08F, 0, 0));
			pen.band(10.5F * grow * f, 3, 3, 34 * grow, 24, -t * 0.2F, rgba(1, 0.22F, 0.02F, 0.24F), rgba(0.7F, 0.05F, 0, 0));
		});
		glow(out, pose, pen -> pen.band(4.2F * grow, 4, 0.4F, 46 * grow, 16, -t * 0.5F, rgba(1, 0.8F, 0.4F, 0.6F), rgba(1, 0.3F, 0.02F, 0)));
		pose.popPose();
	}

	private static void target(SubmitNodeCollector out, PoseStack pose, float t) {
		float kill = (float) StrikeTimeline.KILL_RADIUS;
		if (t > StrikeTimeline.BEAM && t < StrikeTimeline.IMPACT) {
			// Shows bystanders exactly how far to run.
			float k = smooth((t - StrikeTimeline.BEAM) / 16), p = (t - StrikeTimeline.BEAM) / (StrikeTimeline.IMPACT - StrikeTimeline.BEAM), blink = 0.6F + 0.4F * Mth.sin(t * (0.3F + p));
			float[] c = rgba(1, 0.16F, 0.04F, 0.85F * k * blink), none = rgba(1, 0.1F, 0, 0);
			paint(out, pose, pen -> {
				pen.band(kill, 0.3F, kill - 0.5F, 0.3F, 72, 0, c, c);
				pen.band(kill, 0.2F, kill, 4.5F, 72, 0, rgba(1, 0.16F, 0.04F, 0.4F * k * blink), none);
				float r = kill * (1 - p);
				pen.band(r, 0.35F, r + 1.4F, 0.35F, 64, 0, rgba(1, 0.5F, 0.1F, 0.8F * k), none);
				pen.star(kill * 0.96F, 5, 2, t * 0.012F, 0.32F, 0.16F, c);
			});
		}
		if (t >= StrikeTimeline.IMPACT) impact(out, pose, t - StrikeTimeline.IMPACT, true);
	}

	/** Fireball, shockwave and, if wanted, mushroom cloud, q ticks after contact. */
	static void impact(SubmitNodeCollector out, PoseStack pose, float q, boolean smoke) {
		impact(out, pose, q, smoke, false);
	}

	/** Cold: the same, burning blue. */
	static void impact(SubmitNodeCollector out, PoseStack pose, float q, boolean smoke, boolean cold) {
		if (smoke) out.submitCustomGeometry(pose, RenderTypes.entityCutout(SMOKE), (p, buffer) -> cloud(p, buffer, q, cold));
		float ball = 27 * (1 - (float) Math.exp(-q * 0.16F)), fade = 1 - smooth((q - 8) / 38);
		float wave = 6 + q * 2.6F, wf = 1 - smooth(q / 46);
		paint(out, pose, pen -> {
			if (fade > 0) {
				pen.dome(ball, 0.95F, 36, heat(cold, 1, 0.5F, 0.1F, 0.75F * fade), heat(cold, 1, 0.28F, 0.04F, 0.45F * fade));
				pen.dome(ball * 0.72F, 1.1F, 28, heat(cold, 1, 0.85F, 0.45F, 0.8F * fade), heat(cold, 1, 0.6F, 0.2F, 0.6F * fade));
				pen.band(6 * fade + 1, 0, 13 * fade + 2, 70 * smooth(q / 9), 24, q * 0.1F, heat(cold, 1, 0.9F, 0.6F, 0.8F * fade), heat(cold, 1, 0.3F, 0.05F, 0));
			}
			if (wf > 0) {
				pen.band(wave, 0.4F, wave - 5, 0.4F, 80, 0, heat(cold, 1, 0.9F, 0.7F, 0.9F * wf), heat(cold, 1, 0.4F, 0.1F, 0));
				pen.band(wave, 0.2F, wave + 1.5F, 7 * wf + 1, 80, 0, heat(cold, 1, 0.85F, 0.6F, 0.6F * wf), heat(cold, 1, 0.5F, 0.2F, 0));
				pen.dome(wave * 0.95F, 0.6F, 40, heat(cold, 1, 0.8F, 0.6F, 0.16F * wf), heat(cold, 1, 0.7F, 0.5F, 0.05F * wf));
			}
		});
	}

	private static float[] heat(boolean cold, float r, float g, float b, float a) {
		return cold ? rgba(b, Mth.lerp(0.3F, g, r), r, a) : rgba(r, g, b, a);
	}

	/** Mushroom cloud made of tumbling voxels: a hot stem feeding a cap that rolls outward as it climbs. */
	private static void cloud(PoseStack.Pose pose, VertexConsumer out, float q, boolean cold) {
		float rise = 46 * (1 - (float) Math.exp(-q * 0.024F)), life = 1 - smooth((q - 100) / 76);
		if (life <= 0 || q < 3) return;
		RandomSource r = RandomSource.createThreadLocalInstance(66L);
		for (int i = 0; i < 620; i++) {
			boolean cap = i >= 190;
			float a = r.nextFloat() * Mth.TWO_PI, u = r.nextFloat(), w = r.nextFloat(), seed = r.nextFloat();
			float x, y, z, size, heat;
			if (cap) {
				float ring = 4 + 13 * smooth(q / 75), tube = 3.5F + 5.5F * smooth(q / 60), roll = u * Mth.TWO_PI + q * 0.055F;
				float d = ring * (0.35F + 0.65F * Mth.sqrt(w)) + Mth.cos(roll) * tube;
				x = Mth.cos(a) * d;
				z = Mth.sin(a) * d;
				y = rise + Mth.sin(roll) * tube * 0.8F + (1 - w) * 5;
				size = (0.9F + 1.5F * seed * seed) * smooth(q / 18);
				// Glows from underneath, crusts over on top.
				heat = Mth.clamp(1.2F - q / 62 - Mth.sin(roll) * 0.45F - seed * 0.25F, 0, 1);
			} else {
				float climb = (u + q * 0.012F) % 1, flare = (1 - climb) * (1 - climb);
				float d = (2 + 6 * flare * flare + w * 2.6F) * smooth(q / 10);
				x = Mth.cos(a + q * 0.04F) * d;
				z = Mth.sin(a + q * 0.04F) * d;
				y = climb * rise;
				size = (0.8F + 1.2F * seed) * smooth(q / 12);
				heat = Mth.clamp(1.3F - q / 75 - w * 0.55F, 0, 1);
			}
			float grey = 0.16F + 0.20F * seed;
			float[] ash = rgba(grey + 0.03F, grey, grey - 0.015F, 1), ember = heat(cold, 0.86F, 0.20F, 0.03F, 1), fire = heat(cold, 1, 0.66F, 0.18F, 1);
			cube(pose, out, x, y + 0.5F, z, size * life, seed * 6 + q * 0.03F, heat < 0.5F ? mix(ash, ember, heat * 2) : mix(ember, fire, heat * 2 - 1));
		}
	}

	static void cube(PoseStack.Pose pose, VertexConsumer out, float x, float y, float z, float half, float yaw, float[] c) {
		float s = Mth.sin(yaw) * half, k = Mth.cos(yaw) * half;
		float[][] p = {{x - k + s, z - s - k}, {x + k + s, z + s - k}, {x + k - s, z + s + k}, {x - k - s, z - s + k}};
		for (int face = 0; face < 6; face++) {
			float shade = face == 4 ? 1.12F : face == 5 ? 0.5F : face % 2 == 0 ? 0.86F : 0.7F;
			int color = ARGB.colorFromFloat(1, Math.min(1, c[0] * shade), Math.min(1, c[1] * shade), Math.min(1, c[2] * shade));
			for (int v = 0; v < 4; v++) {
				float[] at;
				float vy;
				if (face < 4) {
					at = p[(face + (v == 1 || v == 2 ? 1 : 0)) % 4];
					vy = v < 2 ? y + half : y - half;
				} else {
					at = p[v];
					vy = face == 4 ? y + half : y - half;
				}
				out.addVertex(pose, at[0], vy, at[1]).setColor(color).setUv(v == 1 || v == 2 ? 1 : 0, v < 2 ? 0 : 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0, 1, 0);
			}
		}
	}
}
