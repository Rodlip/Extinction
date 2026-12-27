package dev.extinction.client.strike;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.extinction.Extinction;
import dev.extinction.client.strike.ClientGleep.Press;
import dev.extinction.client.strike.Fighters.Body;
import dev.extinction.gleep.GleepTimeline;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

import static dev.extinction.client.strike.ClientStrike.smooth;
import static dev.extinction.client.strike.Fighters.BLUE;
import static dev.extinction.client.strike.Fighters.GREEN;
import static dev.extinction.client.strike.StrikeVisuals.at;
import static dev.extinction.client.strike.StrikeVisuals.mix;
import static dev.extinction.client.strike.StrikeVisuals.paint;
import static dev.extinction.client.strike.StrikeVisuals.rgba;
import static dev.extinction.gleep.ClashTimeline.*;

/** Everything the Clash Button puts on screen: the fight, the place it happens in, and the way that place breaks. */
final class ClashVisuals {
	/** When another ring of space gives. */
	static final int[] CRACKS = {FISTS + 8, FISTS + 15, FISTS + 21, FISTS + 26, FISTS + 30};
	private static final Identifier BLANK = Extinction.id("textures/entity/smoke.png");
	static final Identifier WHITE = Extinction.id("textures/entity/white.png");
	/** Adds up, and unlike lightning does not hide whatever is drawn behind it later. */
	private static final RenderType SHINE = RenderType.create("extinction_shine", RenderSetup.builder(RenderPipeline.builder(RenderPipelines.DRAGON_RAYS_SNIPPET).withLocation(Extinction.id("pipeline/shine"))
		.withColorTargetState(new ColorTargetState(BlendFunction.LIGHTNING)).withDepthStencilState(new DepthStencilState(DepthStencilState.DEFAULT.depthTest(), false)).build()).setOitPipelines(RenderPipelines.OIT_DRAGON_RAYS).createRenderSetup());
	private static final float[][] AURA = {{0.12F, 0.55F, 1, 1}, {0.35F, 1, 0.10F, 1}}, CORE = {{0.65F, 0.92F, 1, 1}, {0.88F, 1, 0.55F, 1}};
	private static final int SECTORS = 15;
	private static final float[] RINGS = {0, 0.10F, 0.22F, 0.37F, 0.56F, 0.80F, 1.10F, 1.5F};
	/** Corners of the broken pane: ring, sector, xy. */
	private static final float[][][] PANE = new float[RINGS.length][SECTORS][];
	private static final Vec3 ROCK = new Vec3(-33.4, -3.2, -6.6);

	static {
		RandomSource r = RandomSource.create(9001);
		for (int i = 0; i < RINGS.length; i++) for (int j = 0; j < SECTORS; j++) {
			float a = Mth.TWO_PI * (j + (i % 2) * 0.35F + (r.nextFloat() - 0.5F) * 0.6F) / SECTORS, d = RINGS[i] * (0.8F + 0.4F * r.nextFloat());
			PANE[i][j] = new float[] {Mth.cos(a) * d, Mth.sin(a) * d};
		}
	}

	/** Light that adds up and never hides what is behind it. */
	record Light(PoseStack.Pose pose, VertexConsumer out, Vec3 eye) {
		void tri(Vec3 a, Vec3 b, Vec3 c, float[] ca, float[] cb, float[] cc) {
			this.v(a, ca); this.v(b, cb); this.v(c, cc);
			this.v(c, cc); this.v(b, cb); this.v(a, ca);
		}

		private void v(Vec3 p, float[] c) {
			this.out.addVertex(this.pose, (float) p.x, (float) p.y, (float) p.z).setColor(Mth.clamp(c[0], 0, 1), Mth.clamp(c[1], 0, 1), Mth.clamp(c[2], 0, 1), Mth.clamp(c[3], 0, 1));
		}

		void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, float[] near, float[] far) {
			this.tri(a, b, c, near, near, far);
			this.tri(a, c, d, near, far, far);
		}

		/** A soft disc facing the viewer. */
		void blob(Vec3 at, double size, float[] c) {
			if (c[3] <= 0.004F || size <= 0) return;
			Vec3 view = this.eye.subtract(at), side = view.cross(new Vec3(0.02, 1, 0.01)).normalize().scale(size), up = side.cross(view).normalize().scale(size);
			float[] none = clear(c);
			int n = 18;
			for (int i = 0; i < n; i++) {
				float a = Mth.TWO_PI * i / n, b = Mth.TWO_PI * (i + 1) / n;
				this.tri(at, at.add(side.scale(Mth.cos(a))).add(up.scale(Mth.sin(a))), at.add(side.scale(Mth.cos(b))).add(up.scale(Mth.sin(b))), c, none, none);
			}
		}

		/** A ribbon that always turns its broad side to the viewer; bright in the middle, gone at the edges. */
		void ribbon(Vec3 a, Vec3 b, double wa, double wb, float[] ca, float[] cb) {
			Vec3 side = b.subtract(a).cross(this.eye.subtract(a.add(b).scale(0.5)));
			if (side.lengthSqr() < 1.0E-9) return;
			side = side.normalize();
			for (int q = -1; q <= 1; q += 2) {
				Vec3 a1 = a.add(side.scale(q * wa)), b1 = b.add(side.scale(q * wb));
				this.tri(a, b, b1, ca, cb, clear(cb));
				this.tri(a, b1, a1, ca, clear(cb), clear(ca));
			}
		}

		/** A ribbon through many points, without seams where they meet. */
		void strip(Vec3[] at, double[] w, float[][] c) {
			Vec3 last = null;
			for (int i = 0; i < at.length; i++) {
				Vec3 along = at[Math.min(i + 1, at.length - 1)].subtract(at[Math.max(i - 1, 0)]), side = along.cross(this.eye.subtract(at[i]));
				side = side.lengthSqr() < 1.0E-9 ? last == null ? new Vec3(0, 1, 0) : last : side.normalize();
				if (last != null) for (int q = -1; q <= 1; q += 2) {
					Vec3 a = at[i - 1].add(last.scale(q * w[i - 1])), b = at[i].add(side.scale(q * w[i]));
					this.tri(at[i - 1], at[i], b, c[i - 1], c[i], clear(c[i]));
					this.tri(at[i - 1], b, a, c[i - 1], clear(c[i]), clear(c[i - 1]));
				}
				last = side;
			}
		}

		/** Forked, and somewhere else every other tick. */
		void bolt(Vec3 a, Vec3 b, double wild, double width, float[] c, long seed) {
			RandomSource r = RandomSource.create(seed);
			Vec3 last = a;
			int n = 7;
			for (int i = 1; i <= n; i++) {
				double k = i / (double) n, w = wild * Math.sin(Math.PI * k);
				Vec3 next = a.lerp(b, k).add(r.nextGaussian() * w, r.nextGaussian() * w, r.nextGaussian() * w);
				this.ribbon(last, next, width, width, c, c);
				this.ribbon(last, next, width * 0.35, width * 0.35, rgba(1, 1, 1, c[3]), rgba(1, 1, 1, c[3]));
				last = next;
			}
		}

		/** A flat ring round the given axis. */
		void ring(Vec3 at, Vec3 axis, double r, double w, float[] c) {
			if (c[3] <= 0.004F) return;
			Vec3 u = axis.cross(Math.abs(axis.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize(), v = axis.cross(u).normalize();
			int n = 48;
			for (int i = 0; i < n; i++) {
				float a = Mth.TWO_PI * i / n, b = Mth.TWO_PI * (i + 1) / n;
				Vec3 da = u.scale(Mth.cos(a)).add(v.scale(Mth.sin(a))), db = u.scale(Mth.cos(b)).add(v.scale(Mth.sin(b)));
				this.quad(at.add(da.scale(r)), at.add(db.scale(r)), at.add(db.scale(r + w)), at.add(da.scale(r + w)), c, clear(c));
				this.quad(at.add(da.scale(r)), at.add(db.scale(r)), at.add(db.scale(Math.max(0, r - w * 0.5))), at.add(da.scale(Math.max(0, r - w * 0.5))), c, clear(c));
			}
		}

		/** Something landed: a star, a ring and a glow, for six ticks. */
		void hit(Vec3 at, float q, double size, float[] c, long seed) {
			if (q < 0 || q > 7) return;
			float a = 1 - q / 7;
			this.blob(at, size * (0.7 + 0.25 * q), rgba(c[0], c[1], c[2], 0.75F * a));
			this.blob(at, size * 0.45, rgba(1, 1, 1, a));
			RandomSource r = RandomSource.create(seed);
			Vec3 view = this.eye.subtract(at).normalize();
			for (int i = 0; i < 11; i++) {
				Vec3 d = new Vec3(r.nextGaussian(), r.nextGaussian(), r.nextGaussian());
				d = d.subtract(view.scale(d.dot(view))).normalize();
				double l = size * (0.8 + 1.5 * r.nextDouble()) * (0.6 + 0.14 * q);
				this.ribbon(at.add(d.scale(l * 0.12 * q)), at.add(d.scale(l)), size * 0.09 * a, 0.004, rgba(1, 1, 1, a), rgba(c[0], c[1], c[2], a));
			}
			this.ring(at, view, size * (0.3 + 0.32 * q), size * 0.22, rgba(c[0], c[1], c[2], 0.8F * a));
		}
	}

	interface Shine {
		void draw(Light light);
	}

	static void shine(SubmitNodeCollector out, PoseStack pose, Vec3 eye, Shine shine) {
		out.order(3).submitCustomGeometry(pose, SHINE, (p, b) -> shine.draw(new Light(p, b, eye)));
	}

	static float[] clear(float[] c) {
		return rgba(c[0], c[1], c[2], 0);
	}

	static float[] fade(float[] c, float a) {
		return rgba(c[0], c[1], c[2], a);
	}

	/** Every colour there is, one after another. */
	static float[] rainbow(float h, float light, float a) {
		return rgba(light * (0.5F + 0.5F * Mth.cos(Mth.TWO_PI * h)), light * (0.5F + 0.5F * Mth.cos(Mth.TWO_PI * (h + 0.33F))), light * (0.55F + 0.45F * Mth.cos(Mth.TWO_PI * (h + 0.67F))), a);
	}

	static void render(SubmitNodeCollector out, PoseStack pose, Vec3 eye, float partial) {
		for (Press p : ClientClash.active()) {
			float t = p.age + partial;
			if (ClientClash.inSpace(p, t)) {
				Vec3 s = p.space(), e = eye.subtract(s);
				if (ClientClash.isInk(t)) at(pose, s, eye, () -> ink(out, pose, e, t));
				else space(out, pose, eye, s, e, t);
			} else ground(out, pose, eye, p, t);
		}
	}

	// ---- the fight ---------------------------------------------------------------------------------
	private static void space(SubmitNodeCollector out, PoseStack pose, Vec3 eye, Vec3 s, Vec3 e, float t) {
		boolean beyond = t >= SHATTER;
		if (beyond) at(pose, eye, eye, () -> prism(out, pose, t));
		else {
			at(pose, eye, eye, () -> GleepVisuals.backdrop(out, pose, t));
			at(pose, s.add(-26, -40, -74), eye, () -> GleepVisuals.planet(out, pose, t, 2.3F));
			at(pose, s, eye, () -> rocks(out, pose, t));
		}
		at(pose, s, eye, () -> {
			Body[] b = {Fighters.at(BLUE, t), Fighters.at(GREEN, t)};
			if (beyond) reflections(out, pose, b, t);
			for (int who = 0; who < 2; who++) Fighters.draw(out, pose, who, 0, b[who], t, wind(who, t), false);
			shine(out, pose, e, light -> {
				for (int who = 0; who < 2; who++) {
					trail(light, who, t);
					aura(light, who, b[who], t);
				}
				if (t < SHATTER) fight(light, b, t);
				contact(light, t);
				if (beyond && t < LAST) sparks(light, t);
				rushing(light, e, t);
			});
			if (t >= FISTS + 7 && t < SHATTER + 30) pane(out, pose, e, new Vec3(0, 0.33, 2.2), 6.2, t, 1);
		});
	}

	/** How hard they are burning, 0 to 1. */
	private static float wind(int who, float t) {
		float idle = who == BLUE ? 0.35F * smooth((t - SPACE - 8) / 10) : 0.25F + 0.6F * smooth((t - RIVAL - 14) / 4) * (1 - smooth((t - FACE + 4) / 12));
		float charge = smooth((t - (who == BLUE ? CHARGE : CHARGE_RIVAL - 2)) / 6);
		return Math.max(idle, Math.max(0.6F * smooth((t - RUSH) / 6), charge));
	}

	private static void aura(Light light, int who, Body b, float t) {
		if (!b.visible()) return;
		float power = wind(who, t);
		if (power < 0.02F) return;
		Vec3 was = Fighters.place(who, t - 0.7F), move = b.pos().subtract(was);
		double speed = move.length();
		// Flames point up, or back the way they came.
		Vec3 flow = speed > 0.12 && speed < 7 ? new Vec3(0, 1, 0).lerp(move.scale(-1 / speed), Mth.clamp(speed * 1.6, 0, 1)).normalize() : new Vec3(0, 1, 0);
		float big = who == BLUE ? 1 : 1.5F, beat = 1 + 0.07F * Mth.sin(t * 1.9F + who);
		float[] c = AURA[who], core = CORE[who];
		light.blob(b.pos().add(0, 0.25 * big, 0).add(flow.scale(0.2)), 2.1 * big * (0.7 + 0.8 * power) * beat, fade(c, 0.34F * power));
		RandomSource r = RandomSource.create(500 + who);
		int n = 54;
		for (int i = 0; i < n; i++) {
			float seed = r.nextFloat(), life = Mth.frac(t * (0.07F + 0.05F * seed) + seed * 7), a = i * 2.39996F + 0.12F * Mth.sin(t * 0.3F + i), h = r.nextFloat() * 2 - 0.95F;
			double wide = 0.50 * big * Math.sqrt(Math.max(0.12, 1 - h * h * 0.75));
			Vec3 at = b.pos().add(Math.cos(a) * wide, h * 0.95 * big, Math.sin(a) * wide).add(flow.scale(life * 0.9 * big * power));
			Vec3 lean = flow.add(Math.cos(a) * 0.32, 0, Math.sin(a) * 0.32).normalize();
			double l = (0.65 + 0.9 * seed) * big * (0.35 + 0.85 * power) * (1 - 0.35 * life), w = (0.12 + 0.12 * seed) * big * (1 - 0.5 * life);
			float alpha = 0.42F * power * smooth(life * 5) * (1 - life);
			light.ribbon(at, at.add(lean.scale(l)), w, 0.01, fade(mix(c, core, seed * 0.6F), alpha), fade(c, 0));
		}
		if (who == BLUE) for (int i = 0; i < 22; i++) {
			// Glitter.
			float life = Mth.frac(t * 0.05F + i * 0.381F), a = i * 2.4F + t * 0.02F;
			light.blob(b.pos().add(Math.cos(a) * (0.6 + 0.3 * Math.sin(i)), -1 + 2.8 * life, Math.sin(a) * 0.8), 0.045 + 0.03 * Math.sin(t + i), fade(core, power * Mth.sin(Mth.PI * life)));
		}
		if (power > 0.5F) for (int i = 0; i < (who == GREEN ? 4 : 2); i++) {
			long seed = (long) (t / 2) * 31 + i * 7 + who * 101;
			RandomSource z = RandomSource.create(seed);
			if (z.nextFloat() > 0.6F) continue;
			Vec3 from = b.pos().add(z.nextGaussian() * 0.45 * big, z.nextGaussian() * 0.6 * big, z.nextGaussian() * 0.45 * big);
			light.bolt(from, from.add(z.nextGaussian() * 0.9 * big, z.nextGaussian() * 0.9 * big, z.nextGaussian() * 0.9 * big), 0.12 * big, 0.035 * big, fade(core, 0.9F), seed + 5);
		}
	}

	/** Where they just were. */
	private static void trail(Light light, int who, float t) {
		Vec3[] at = new Vec3[15];
		at[0] = Fighters.place(who, t);
		int n = 1;
		for (; n < at.length; n++) {
			float then = t - n * 0.5F;
			if (then < RUSH || t >= FISTS + 7 && then < FISTS + 7) break;
			at[n] = Fighters.place(who, then);
			// Nobody was in between.
			if (at[n].distanceTo(at[n - 1]) > (who == BLUE ? 3.2 : 6)) break;
		}
		if (n < 3) return;
		at = java.util.Arrays.copyOf(at, n);
		double[] wide = new double[n], thin = new double[n];
		float[][] outer = new float[n][], inner = new float[n][];
		for (int i = 0; i < n; i++) {
			float a = 0.6F * (1 - i / (n - 1F)) * (float) Mth.clamp((at[Math.min(i + 1, n - 1)].distanceTo(at[Math.max(i - 1, 0)]) - 0.24) * 1.1, 0, 1);
			wide[i] = (who == BLUE ? 0.55 : 0.85) * (1 - i / 17.0);
			thin[i] = wide[i] * 0.35;
			outer[i] = fade(AURA[who], a);
			inner[i] = fade(CORE[who], a);
		}
		light.strip(at, wide, outer);
		light.strip(at, thin, inner);
	}

	private static void fight(Light light, Body[] b, float t) {
		if (Fighters.flurry(t)) sparks(light, t);
		// A mouthful of green for every punch he throws at nothing.
		for (int i = 0; VOLLEY + i * 3 < BLINK - 3; i++) {
			float born = VOLLEY + 1.5F + i * 3, q = t - born;
			if (q < 0 || q > 13) continue;
			Vec3 from = Fighters.at(GREEN, born).pos().add(-1.2, 0.5, i % 2 == 0 ? 0.6 : -0.6), to = Fighters.place(BLUE, born + 5).add(0, i % 2 == 0 ? -0.9 : 0.8, i % 3 - 1), at = from.lerp(to, q / 5), back = from.subtract(to).normalize();
			light.blob(at, 1.25, fade(AURA[GREEN], 0.8F));
			light.blob(at, 0.55, rgba(1, 1, 0.9F, 1));
			light.ribbon(at, at.add(back.scale(4.5)), 0.5, 0.05, fade(AURA[GREEN], 0.8F), clear(AURA[GREEN]));
			light.hit(from, q, 0.7, CORE[GREEN], i);
		}
		for (int i = 0; i < 3; i++) {
			// Gone, with a ripple.
			float q = t - (i == 0 ? BLINK - 1 : i == 1 ? BLINK + 0.6F : STRUGGLE - 5.5F);
			if (q < 0 || q > 6) continue;
			Vec3 at = i == 0 ? Fighters.place(BLUE, BLINK - 1) : i == 1 ? Fighters.place(BLUE, BLINK + 0.7F) : new Vec3(0, 9, 0.2);
			for (int k = 0; k < 5; k++) light.ribbon(at.add(-0.6 - q * 0.1, -0.8 + k * 0.4, 0), at.add(0.6 + q * 0.1, -0.8 + k * 0.4, 0), 0.05, 0.05, fade(CORE[BLUE], 1 - q / 6), fade(CORE[BLUE], 1 - q / 6));
		}
		struggle(light, b, t);
	}

	/** Blue beam, green beam, and what they make of each other. */
	private static void struggle(Light light, Body[] b, float t) {
		float fire = STRUGGLE + 8;
		if (t < STRUGGLE - 3 || t > BURST + 22) return;
		Vec3 a = Fighters.fist(BLUE, b[BLUE], true).add(0.25, 0, 0), g = Fighters.fist(GREEN, b[GREEN], true).add(-0.35, 0, 0);
		if (t < fire) {
			float k = smooth((t - STRUGGLE + 3) / 10);
			for (int who = 0; who < 2; who++) {
				Vec3 at = who == BLUE ? Fighters.fist(BLUE, b[BLUE], true).lerp(Fighters.fist(BLUE, b[BLUE], false), 0.5) : g;
				light.blob(at, (1.0 + 0.8 * who) * k * (1 + 0.12 * Math.sin(t * 2.6)), fade(AURA[who], 0.9F));
				light.blob(at, (0.4 + 0.3 * who) * k, rgba(1, 1, 1, 1));
				for (int i = 0; i < 12; i++) {
					float in = Mth.frac(t * 0.11F + i * 0.27F);
					Vec3 d = new Vec3(Math.cos(i * 2.4), Math.sin(i * 1.7), Math.sin(i * 2.4)).normalize();
					light.ribbon(at.add(d.scale(2.2 * (1 - in) + 0.25)), at.add(d.scale(2.2 * (1 - in))), 0.03, 0.03, fade(CORE[who], in * k), fade(CORE[who], 0));
				}
			}
			return;
		}
		if (t < BURST) {
			float out = smooth((t - fire) / 5), size = 0.9F + 2.6F * smooth((t - fire - 6) / (BURST - fire - 6));
			double push = -4.5 * smooth((t - fire - 6) / 8) + 5.5 * smooth((t - fire - 16) / 9);
			Vec3 m = new Vec3(push, a.lerp(g, 0.5).y, a.lerp(g, 0.5).z);
			beam(light, a, a.lerp(m, out), BLUE, t);
			beam(light, g, g.lerp(m, out), GREEN, t);
			if (out >= 1) {
				float beat = 1 + 0.10F * Mth.sin(t * 2.9F);
				light.blob(m, size * 2.3 * beat, rgba(0.35F, 0.95F, 0.75F, 0.8F));
				light.blob(m, size * 1.05 * beat, rgba(1, 1, 1, 1));
				light.ring(m, new Vec3(1, 0, 0), size * (1.1 + Mth.frac(t * 0.16F) * 2.4), 0.5, rgba(0.7F, 1, 0.9F, 1 - Mth.frac(t * 0.16F)));
				for (int i = 0; i < 6; i++) {
					long seed = (long) (t / 2) * 17 + i;
					RandomSource r = RandomSource.create(seed);
					light.bolt(m, m.add(new Vec3(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).normalize().scale(size * 2.6)), 0.35, 0.07, fade(CORE[i % 2], 1), seed);
				}
			}
			return;
		}
		float q = t - BURST, f = 1 - smooth(q / 22);
		light.blob(new Vec3(0, 0.4, 0), 6 + q * 1.3, rgba(0.35F, 0.95F, 0.8F, 0.75F * f));
		light.blob(new Vec3(0, 0.4, 0), 3 + q * 0.4, rgba(1, 1, 1, f));
		for (int i = 0; i < 3; i++) light.ring(new Vec3(0, 0.4, 0), new Vec3(i - 1, 1, 0.4 * i).normalize(), 2 + q * (1.6 + 0.3 * i), 2, fade(i == 0 ? AURA[BLUE] : i == 1 ? AURA[GREEN] : CORE[BLUE], 0.8F * f));
	}

	private static void beam(Light light, Vec3 from, Vec3 to, int who, float t) {
		double w = (who == BLUE ? 0.75 : 0.95) * (1 + 0.12 * Math.sin(t * 2.3 + who));
		light.blob(from, w * 2.1, fade(AURA[who], 0.9F));
		light.blob(from, w * 0.9, rgba(1, 1, 1, 1));
		light.ribbon(from, to, w * 2, w * 2.3, fade(AURA[who], 0.6F), fade(AURA[who], 0.6F));
		light.ribbon(from, to, w, w * 1.15, fade(AURA[who], 0.9F), fade(AURA[who], 0.9F));
		light.ribbon(from, to, w * 0.55, w * 0.65, rgba(1, 1, 1, 1), rgba(1, 1, 1, 1));
		// Rings race along it.
		Vec3 d = to.subtract(from);
		double l = d.length();
		if (l > 1) for (double x = (t * 1.3) % 2.6; x < l; x += 2.6) light.ring(from.add(d.scale(x / l)), d.scale(1 / l), w * 1.2, 0.35, fade(CORE[who], 0.6F));
	}

	private static void sparks(Light light, float t) {
		if (!Fighters.flurry(t) && !Fighters.flurry(t - 5)) return;
		Vec3 m = Fighters.place(BLUE, t).lerp(Fighters.place(GREEN, t), 0.5);
		for (int i = 0; i < 4; i++) {
			int n = Mth.floor(t / 2) - i;
			if (!Fighters.flurry(n * 2)) continue;
			RandomSource r = RandomSource.create(n * 991L);
			light.hit(m.add(r.nextGaussian() * 0.3, 0.45 + r.nextGaussian() * 0.45, r.nextGaussian() * 0.35), t - n * 2, 0.55 + 0.4 * r.nextDouble(), n % 2 == 0 ? CORE[BLUE] : CORE[GREEN], n);
		}
	}

	/** Every blow that matters. */
	private static void contact(Light light, float t) {
		float[] both = rgba(0.6F, 1, 0.85F, 1);
		light.hit(new Vec3(0, 0.5, 0), t - MEET, 3.2, both, 1);
		light.hit(new Vec3(-0.6, 2.6, 0), t - SMASH, 2.8, CORE[GREEN], 2);
		light.hit(ROCK, t - ASTEROID, 4.5, rgba(1, 0.8F, 0.5F, 1), 3);
		light.hit(new Vec3(2.4, 2.5, 0), t - KICK_HIT, 2.8, CORE[BLUE], 4);
		for (int at : PINBALL) light.hit(Fighters.place(GREEN, at).add(0, 0.4, 0), t - at, 2.6, CORE[BLUE], at);
		for (int at : new int[] {FISTS, LAST}) {
			float q = t - at;
			if (q < 0 || q > 60 || at == FISTS && t >= SHATTER) continue;
			float beat = 1 + 0.12F * Mth.sin(t * 3.3F), grow = 1 + 0.03F * q;
			light.blob(new Vec3(-3.4, 0.2, -1.5), 5.5 * grow, fade(AURA[BLUE], 0.34F));
			light.blob(new Vec3(3.4, 0.2, -1.5), 5.5 * grow, fade(AURA[GREEN], 0.28F));
			light.blob(Vec3.ZERO, 1.5 * beat, rgba(0.6F, 0.9F, 0.9F, 0.35F));
			light.blob(Vec3.ZERO, 0.30 * beat, rgba(1, 1, 1, 0.95F));
			light.ribbon(new Vec3(0, -14, -0.6), new Vec3(0, 0, -0.6), 0.02, 0.16 * beat, rgba(1, 1, 1, 0), rgba(1, 1, 1, 0.9F));
			light.ribbon(new Vec3(0, 14, -0.6), new Vec3(0, 0, -0.6), 0.02, 0.16 * beat, rgba(1, 1, 1, 0), rgba(1, 1, 1, 0.9F));
			for (int i = 0; i < 4; i++) {
				float w = Mth.frac(q * 0.05F + i * 0.25F);
				light.ring(Vec3.ZERO, new Vec3(1, 0.12 * (i - 1.5), 0).normalize(), 0.4 + 7 * w, 0.45, fade(i % 2 == 0 ? CORE[BLUE] : CORE[GREEN], 0.6F * (1 - w)));
			}
			for (int i = 0; i < 10; i++) {
				long seed = (long) (t / 2) * 13 + i;
				RandomSource r = RandomSource.create(seed);
				double a = r.nextDouble() * Math.PI * 2, l = 1.5 + 3.5 * r.nextDouble();
				light.bolt(Vec3.ZERO, new Vec3((i % 2 == 0 ? -1 : 1) * Math.abs(Math.cos(a)) * l, Math.sin(a) * l, r.nextGaussian() * 0.6), 0.28, 0.03, fade(i % 2 == 0 ? CORE[BLUE] : CORE[GREEN], 1), seed);
			}
		}
	}

	/** Lines of speed round the edge of the picture. */
	private static void rushing(Light light, Vec3 e, float t) {
		float k = Math.max(window(t, RUSH, MEET), Math.max(window(t, SMASH + 3, ASTEROID), Math.max(window(t, DIVE, FISTS), window(t, LAST - 8, LAST))));
		if (k <= 0) return;
		Vec3 f = ClientClash.shot(t)[1].subtract(e).normalize(), u = f.cross(new Vec3(0, 1, 0)).normalize(), v = u.cross(f);
		RandomSource r = RandomSource.create((long) (t * 1.5F));
		for (int i = 0; i < 46; i++) {
			double a = r.nextDouble() * Math.PI * 2, in = 0.62 + 0.45 * r.nextDouble();
			Vec3 d = u.scale(Math.cos(a) * 1.55).add(v.scale(Math.sin(a)));
			light.ribbon(e.add(f).add(d.scale(in)), e.add(f).add(d.scale(1.7)), 0.001, 0.012, rgba(1, 1, 1, 0), rgba(0.8F, 0.95F, 1, 0.75F * k));
		}
	}

	private static float window(float t, int from, int to) {
		return smooth((t - from) / 3F) * (1 - smooth((t - to + 1) / 2F));
	}

	// ---- places --------------------------------------------------------------------------------------
	private static void rocks(SubmitNodeCollector out, PoseStack pose, float t) {
		out.submitCustomGeometry(pose, RenderTypes.entityCutout(BLANK), (p, b) -> {
			RandomSource r = RandomSource.create(77);
			for (int i = 0; i < 26; i++) {
				float a = r.nextFloat() * Mth.TWO_PI, d = 17 + r.nextFloat() * 34, y = (float) r.nextGaussian() * 9, size = 0.5F + 2.2F * r.nextFloat() * r.nextFloat();
				// Nothing between them and the camera.
				float z = -Math.abs(Mth.sin(a) * d) - 5;
				lump(p, b, r, Mth.cos(a) * d, y, z, size, t * 0.012F * (r.nextFloat() - 0.5F), 1);
			}
			float q = t - ASTEROID;
			if (q < 0) lump(p, b, RandomSource.create(5), (float) ROCK.x, (float) ROCK.y, (float) ROCK.z, 2.6F, 0.3F, 1);
			else if (q < 90) for (int i = 0; i < 70; i++) {
				double a = r.nextDouble() * Math.PI * 2, up = r.nextGaussian(), v = 0.10 + 0.32 * r.nextDouble(), far = 1.2 + q * v;
				float grey = 0.26F + 0.22F * r.nextFloat();
				StrikeVisuals.cube(p, b, (float) (ROCK.x + Math.cos(a) * far - q * 0.05), (float) (ROCK.y + up * far * 0.6), (float) (ROCK.z + Math.sin(a) * far), 0.12F + 0.55F * r.nextFloat() * r.nextFloat(), q * 0.1F + i, rgba(grey * 1.1F, grey, grey * 0.95F, 1));
			}
		});
	}

	private static void lump(PoseStack.Pose p, VertexConsumer b, RandomSource r, float x, float y, float z, float size, float spin, float light) {
		for (int k = 0; k < 6; k++) {
			float grey = (0.24F + 0.16F * r.nextFloat()) * light;
			StrikeVisuals.cube(p, b, x + (float) r.nextGaussian() * size * 0.38F, y + (float) r.nextGaussian() * size * 0.38F, z + (float) r.nextGaussian() * size * 0.38F, size * (0.45F + 0.4F * r.nextFloat()), k + spin, rgba(grey * 1.08F, grey, grey * 1.05F, 1));
		}
	}

	private static void vertex(PoseStack.Pose p, VertexConsumer b, Vec3 v, float[] c, int corner) {
		b.addVertex(p, (float) v.x, (float) v.y, (float) v.z).setColor(net.minecraft.util.ARGB.colorFromFloat(1, Mth.clamp(c[0], 0, 1), Mth.clamp(c[1], 0, 1), Mth.clamp(c[2], 0, 1)))
			.setUv(corner == 1 || corner == 2 ? 1 : 0, corner < 2 ? 0 : 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(p, 0, 1, 0);
	}

	/** Solid, with its lit side towards the eye. */
	static void facet(PoseStack.Pose p, VertexConsumer b, Vec3 eye, Vec3[] v, float[][] c) {
		boolean away = v[1].subtract(v[0]).cross(v[2].subtract(v[0])).dot(eye.subtract(v[0])) < 0;
		for (int i = 0; i < 4; i++) {
			int k = away ? 3 - i : i;
			vertex(p, b, v[Math.min(k, v.length - 1)], c[Math.min(k, c.length - 1)], i);
		}
	}

	/** The other place: nothing but coloured glass, turning. */
	private static void prism(SubmitNodeCollector out, PoseStack pose, float t) {
		float q = t - SHATTER;
		out.submitCustomGeometry(pose, RenderTypes.entityCutout(WHITE), (p, b) -> {
			int rows = 14, cols = 22;
			for (int i = 0; i < rows; i++) for (int j = 0; j < cols; j++) for (int half = 0; half < 2; half++) {
				Vec3 a = dome(i, j, rows, cols, q), c = dome(i + 1, j + 1, rows, cols, q), d = half == 0 ? dome(i, j + 1, rows, cols, q) : dome(i + 1, j, rows, cols, q);
				float seed = Mth.frac(Mth.sin(i * 12.99F + j * 78.23F + half * 37.7F) * 43758.5F), hue = i * 0.07F + seed * 0.42F + q * 0.013F, light = 0.62F + 0.5F * Mth.abs(Mth.sin(seed * 9 + q * 0.09F));
				facet(p, b, Vec3.ZERO, new Vec3[] {a, d, c}, new float[][] {rainbow(hue, light, 1), rainbow(hue + 0.10F, light * 0.55F, 1), rainbow(hue + 0.22F, light * 1.15F, 1)});
			}
			// Splinters adrift.
			RandomSource r = RandomSource.create(303);
			for (int i = 0; i < 90; i++) {
				Vec3 at = new Vec3(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).normalize().scale(16 + 40 * r.nextDouble()), u = new Vec3(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).normalize(), v = u.cross(at).normalize();
				double turn = q * 0.05 * (r.nextDouble() - 0.5) + i, size = 0.5 + 2.4 * r.nextDouble() * r.nextDouble();
				Vec3 x = u.scale(Math.cos(turn) * size).add(v.scale(Math.sin(turn) * size)), y = u.scale(-Math.sin(turn) * size * 0.4).add(v.scale(Math.cos(turn) * size * 0.4));
				float hue = r.nextFloat() + q * 0.01F;
				facet(p, b, Vec3.ZERO, new Vec3[] {at.add(x), at.add(y), at.subtract(x.scale(0.7))}, new float[][] {rgba(1, 1, 1, 1), rainbow(hue, 1, 1), rainbow(hue + 0.2F, 0.7F, 1)});
			}
		});
	}

	private static Vec3 dome(int i, int j, int rows, int cols, float q) {
		double e = Math.PI * i / rows, a = Math.PI * 2 * (j + (i % 2) * 0.5) / cols + q * 0.004 * (i % 2 == 0 ? 1 : 1);
		// Lying on its side, so the poles are off to the left and right.
		return new Vec3(Math.cos(e) * 112, Math.sin(e) * Math.cos(a) * 112, Math.sin(e) * Math.sin(a) * 112);
	}

	/** As many of them as there are panes to see them in. */
	private static void reflections(SubmitNodeCollector out, PoseStack pose, Body[] b, float t) {
		for (int i = 0; i < 6; i++) {
			pose.pushPose();
			pose.rotateDegrees(Axis.ZP, i * 60 + 20 + (t - SHATTER) * 0.7F);
			pose.translate(0, 8.5F, -9);
			pose.rotateDegrees(Axis.ZP, i % 2 == 0 ? 0 : 180);
			pose.scale(1.2F, 1.2F, 1.2F);
			for (int who = 0; who < 2; who++) Fighters.draw(out, pose, who, 0, b[who], t, wind(who, t), false);
			pose.popPose();
		}
	}

	// ---- the pane ------------------------------------------------------------------------------------
	/** How far the cracks have run, in jumps. */
	private static float cracked(float t) {
		float k = 0;
		for (int i = 0; i < CRACKS.length; i++) k = Math.max(k, Mth.lerp(smooth((t - CRACKS[i]) / 2.5F), i == 0 ? 0 : i / (float) CRACKS.length, (i + 1F) / CRACKS.length));
		return t < CRACKS[0] ? 0 : k;
	}

	/** The picture itself breaks. Centre and size give the plane, which faces the viewer. */
	private static void pane(SubmitNodeCollector out, PoseStack pose, Vec3 e, Vec3 center, double size, float t, float strength) {
		Vec3 view = e.subtract(center).normalize(), u = new Vec3(0, 1, 0).cross(view).normalize(), v = view.cross(u);
		float reach = cracked(t) * 1.55F, q = t - SHATTER;
		// Seen from the ground they have to carry a lot further.
		double thick = size > 50 ? 5 : 1;
		if (q < 0) {
			shine(out, pose, e, light -> {
				for (int i = 1; i < RINGS.length; i++) for (int j = 0; j < SECTORS; j++) {
					if (RINGS[i - 1] > reach) continue;
					float[] a = PANE[i - 1][j], b = PANE[i][j], c = PANE[i][(j + 1) % SECTORS];
					float part = Mth.clamp((reach - RINGS[i - 1]) / (RINGS[i] - RINGS[i - 1]), 0, 1), seed = Mth.frac(i * 0.37F + j * 0.73F);
					Vec3 pa = on(center, u, v, a, size), pb = on(center, u, v, b, size), pc = on(center, u, v, c, size), tip = pa.lerp(pb, part);
					double w = size * (0.0014 + 0.0014 * seed) * (i == 1 ? 0.35 : 1) * thick;
					float strong = i == 1 ? 0.45F * strength : strength;
					// Colours split where it splits.
					Vec3 off = u.scale(size * 0.0024);
					light.ribbon(pa.add(off), tip.add(off), w * 2.6, w * 1.6, rgba(0.1F, 0.7F, 1, 0.6F * strong), rgba(0.1F, 0.7F, 1, 0.5F * strong));
					light.ribbon(pa.subtract(off), tip.subtract(off), w * 2.6, w * 1.6, rgba(1, 0.2F, 0.9F, 0.5F * strong), rgba(1, 0.2F, 0.9F, 0.4F * strong));
					light.ribbon(pa, tip, w, w * 0.6, rgba(1, 1, 1, strong), rgba(1, 1, 1, strong));
					if (part >= 1 && seed > 0.25F) light.ribbon(pb, pc, w * 0.9, w * 0.9, rgba(1, 1, 1, 0.9F * strength), rgba(0.8F, 0.95F, 1, 0.8F * strength));
					// Some pieces already show the other side.
					if (part >= 1 && seed > 0.62F) {
						float hue = seed * 3 + t * 0.02F;
						light.tri(pa, pb, pc, rainbow(hue, 0.8F, 0.30F * strength), rainbow(hue + 0.15F, 0.8F, 0.06F * strength), rainbow(hue + 0.3F, 0.8F, 0.18F * strength));
					}
				}
			});
			return;
		}
		Vec3[][] pieces = new Vec3[(RINGS.length - 1) * SECTORS][];
		float fall = q + 0.25F;
		for (int i = 1; i < RINGS.length; i++) for (int j = 0; j < SECTORS; j++) {
			int n = (i - 1) * SECTORS + j;
			RandomSource r = RandomSource.create(n * 71L + 3);
			float[] a = PANE[i - 1][j], b = PANE[i][j], c = PANE[i][(j + 1) % SECTORS], d = PANE[i - 1][(j + 1) % SECTORS];
			Vec3[] piece = {on(center, u, v, a, size), on(center, u, v, b, size), on(center, u, v, c, size), on(center, u, v, d, size)};
			Vec3 mid = piece[0].add(piece[1]).add(piece[2]).add(piece[3]).scale(0.25), away = mid.subtract(center);
			away = away.lengthSqr() < 1.0E-6 ? u : away.normalize();
			// The middle goes first; every piece tumbles its own way, past the viewer.
			float go = Math.max(0, fall - 0.6F * (i - 1)), turn = go * (0.05F + 0.16F * r.nextFloat());
			Vec3 axis = new Vec3(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).normalize(), move = away.scale(size * go * (0.012 + 0.022 * r.nextDouble())).add(view.scale(size * go * (0.008 + 0.03 * r.nextDouble()))).add(0, -size * 0.0009 * go * go, 0);
			for (int k = 0; k < 4; k++) piece[k] = mid.add(move).add(turn(piece[k].subtract(mid), axis, turn).scale(1 - 0.012 * go));
			pieces[n] = piece;
		}
		out.submitCustomGeometry(pose, RenderTypes.entityCutout(BLANK), (p, b) -> {
			for (int n = 0; n < pieces.length; n++) {
				float seed = Mth.frac(n * 0.618F), glint = 0.10F + 0.55F * (float) Math.pow(Mth.abs(Mth.sin(seed * 20 + q * 0.35F)), 6);
				float[] dark = rgba(0.02F + glint * 0.6F, 0.02F + glint * 0.8F, 0.08F + glint, 1), deep = rgba(0.01F, 0.01F, 0.05F + 0.1F * seed, 1);
				facet(p, b, e, pieces[n], new float[][] {dark, deep, mix(deep, dark, 0.4F), mix(deep, dark, 0.8F)});
			}
		});
		float left = 1 - smooth((q - 14) / 14);
		shine(out, pose, e, light -> {
			for (int n = 0; n < pieces.length; n++) for (int k = 0; k < 4; k++) {
				float[] c = rainbow(n * 0.13F + k * 0.1F, 1, 0.9F * left * strength);
				light.ribbon(pieces[n][k], pieces[n][(k + 1) % 4], size * 0.0025 * Math.sqrt(thick), size * 0.0025 * Math.sqrt(thick), c, c);
			}
		});
	}

	private static Vec3 on(Vec3 center, Vec3 u, Vec3 v, float[] at, double size) {
		return center.add(u.scale(at[0] * size)).add(v.scale(at[1] * size));
	}

	private static Vec3 turn(Vec3 p, Vec3 axis, float a) {
		return p.scale(Mth.cos(a)).add(axis.cross(p).scale(Mth.sin(a))).add(axis.scale(axis.dot(p) * (1 - Mth.cos(a))));
	}

	// ---- ink -----------------------------------------------------------------------------------------
	/** One drawing: two black figures, a page torn in two, lines flying out of where it landed. */
	private static void ink(SubmitNodeCollector out, PoseStack pose, Vec3 e, float t) {
		int start = t >= LAST ? LAST : t >= FISTS ? FISTS : t >= KICK_HIT ? KICK_HIT : t >= SMASH ? SMASH : MEET, q = (int) (t - start);
		boolean white = q % 4 < 2;
		Vec3 m = start == SMASH ? new Vec3(-0.6, 2.6, 0) : start == KICK_HIT ? new Vec3(2.4, 2.5, 0) : new Vec3(0, start == MEET ? 0.5 : 0, 0), f = m.subtract(e).normalize(), u = f.cross(new Vec3(0, 1, 0)).normalize(), v = u.cross(f);
		// Left is his side, right is the other's.
		float[] left = white ? rgba(1, 1, 1, 1) : rgba(0.10F, 0.55F, 1, 1), right = white ? rgba(1, 1, 1, 1) : rgba(0.40F, 1, 0.15F, 1);
		out.submitCustomGeometry(pose, RenderTypes.entityCutout(WHITE), (p, b) -> {
			Vec3 c = m.add(f.scale(26));
			for (int side = -1; side <= 1; side += 2) facet(p, b, e, new Vec3[] {c.add(v.scale(-60)), c.add(v.scale(60)), c.add(v.scale(60)).add(u.scale(side * 90)), c.add(v.scale(-60)).add(u.scale(side * 90))}, new float[][] {side < 0 ? left : right});
			RandomSource r = RandomSource.create(start * 100L + q);
			for (int i = 0; i < 95; i++) {
				double a = r.nextDouble() * Math.PI * 2, in = 6.5 + 7 * r.nextDouble(), w = 0.006 + 0.024 * r.nextDouble();
				Vec3 near = m.add(f.scale(12)).add(u.scale(Math.cos(a) * in)).add(v.scale(Math.sin(a) * in * 0.7));
				Vec3 d1 = u.scale(Math.cos(a - w) * 40).add(v.scale(Math.sin(a - w) * 40)), d2 = u.scale(Math.cos(a + w) * 40).add(v.scale(Math.sin(a + w) * 40));
				facet(p, b, e, new Vec3[] {near, m.add(f.scale(12)).add(d1), m.add(f.scale(12)).add(d2)}, new float[][] {rgba(0, 0, 0, 1)});
			}
		});
		for (int who = 0; who < 2; who++) Fighters.draw(out, pose, who, 0, Fighters.at(who, t), t, 1, true);
	}

	// ---- on the ground -------------------------------------------------------------------------------
	private static final double SKY = 190;

	private static void ground(SubmitNodeCollector out, PoseStack pose, Vec3 eye, Press p, float t) {
		Vec3 heart = p.target.add(0, SKY, 0), e = eye.subtract(heart);
		if (t >= RUSH && t < IMPACT + 40) at(pose, heart, eye, () -> sky(out, pose, e, t));
		at(pose, p.target, eye, () -> {
			if (t > RUSH && t < IMPACT) ring(out, pose, t);
			if (t >= FALL && t < IMPACT + 26) comet(out, pose, eye.subtract(p.target), t);
			if (t >= IMPACT) blast(out, pose, eye.subtract(p.target), t - IMPACT);
		});
	}

	/** Two lights chasing each other round the sky, until the sky has had enough. */
	private static void sky(SubmitNodeCollector out, PoseStack pose, Vec3 e, float t) {
		float gone = 1 - smooth((t - IMPACT - 6) / 30);
		if (t < FISTS + 8) shine(out, pose, e, light -> {
			for (int who = 0; who < 2; who++) {
				Vec3 last = Fighters.place(who, t).scale(6);
				light.blob(last, 19, fade(AURA[who], 1));
				light.blob(last, 8, rgba(1, 1, 1, 1));
				Vec3[] way = new Vec3[12];
				double[] w = new double[12];
				float[][] c = new float[12][];
				for (int i = 0; i < 12; i++) {
					way[i] = Fighters.place(who, t - i * 0.6F).scale(6);
					w[i] = 6.5 * (1 - i / 13.0);
					c[i] = fade(AURA[who], 0.8F * (1 - i / 11F));
				}
				light.strip(way, w, c);
			}
			for (int at : new int[] {MEET, SMASH, KICK_HIT, PINBALL[0], PINBALL[1], PINBALL[2], PINBALL[3], BURST, FISTS}) light.hit(Fighters.place(GREEN, at).scale(6), (t - at) * 0.8F, at == FISTS || at == BURST ? 60 : 26, at % 4 == 0 ? CORE[BLUE] : CORE[GREEN], at);
		});
		if (t >= SHATTER) hole(out, pose, e, t, gone);
		if (t >= FISTS + 7 && t < SHATTER + 30) pane(out, pose, e, Vec3.ZERO, 95, t, 1);
	}

	/** The other place, seen through the gap. */
	private static void hole(SubmitNodeCollector out, PoseStack pose, Vec3 e, float t, float gone) {
		float q = t - SHATTER, open = smooth(q / 8) * gone;
		if (open <= 0.01F) return;
		Vec3 view = e.normalize(), u = new Vec3(0, 1, 0).cross(view).normalize(), v = view.cross(u), c = view.scale(-4);
		double size = 88 * open;
		out.submitCustomGeometry(pose, RenderTypes.entityCutout(WHITE), (p, b) -> {
			for (int i = 1; i < 6; i++) for (int j = 0; j < SECTORS; j++) {
				float[] a = PANE[i - 1][j], d = PANE[i][j], g = PANE[i][(j + 1) % SECTORS], h = PANE[i - 1][(j + 1) % SECTORS];
				float seed = Mth.frac(i * 0.37F + j * 0.73F), hue = seed + q * 0.02F, light = 0.45F + 0.5F * Mth.abs(Mth.sin(seed * 9 + q * 0.12F));
				facet(p, b, e, new Vec3[] {on(c, u, v, a, size), on(c, u, v, d, size), on(c, u, v, g, size), on(c, u, v, h, size)}, new float[][] {rainbow(hue, light, 1), rainbow(hue + 0.12F, light * 0.7F, 1), rainbow(hue + 0.25F, light, 1), rainbow(hue + 0.1F, light * 1.2F, 1)});
			}
		});
		shine(out, pose, e, light -> {
			for (int j = 0; j < SECTORS; j++) {
				Vec3 a = on(Vec3.ZERO, u, v, PANE[5][j], size), b = on(Vec3.ZERO, u, v, PANE[5][(j + 1) % SECTORS], size);
				light.ribbon(a, b, 5, 5, rgba(1, 1, 1, open), rgba(1, 1, 1, open));
			}
			light.blob(Vec3.ZERO, 130 * open, rgba(0.6F, 0.8F, 1, 0.35F * open));
		});
	}

	/** For everyone who did not press it: run. */
	private static void ring(SubmitNodeCollector out, PoseStack pose, float t) {
		float kill = (float) GleepTimeline.KILL_RADIUS, in = smooth((t - RUSH) / 24), p = (t - RUSH) / (IMPACT - RUSH), blink = 0.6F + 0.4F * Mth.sin(t * (0.2F + 0.5F * p * p));
		float[] blue = rgba(0.15F, 0.6F, 1, 0.9F * in * blink), green = rgba(0.4F, 1, 0.15F, 0.9F * in * blink);
		paint(out, pose, pen -> {
			pen.band(kill, 0.4F, kill - 1, 0.4F, 110, 0, blue, green);
			pen.band(kill, 0.2F, kill, 11, 110, 0, fade(blue, 0.42F * in * blink), clear(green));
			float r = kill * (1 - p);
			pen.band(r, 0.5F, r + 4, 0.5F, 90, 0, rgba(1, 1, 1, 0.8F * in), clear(green));
			pen.star(kill * 0.97F, 7, 3, t * 0.006F, 0.35F, 0.4F, blue);
			pen.star(kill * 0.6F, 7, 2, -t * 0.012F, 0.4F, 0.3F, green);
		});
	}

	/** How high up they still are. */
	static double falling(float t) {
		return SKY * (1 - Math.pow(Mth.clamp((t - FALL - 6) / (IMPACT - FALL - 6), 0, 1), 1.8));
	}

	/** Still at it on the way down, round and round each other. */
	private static void comet(SubmitNodeCollector out, PoseStack pose, Vec3 e, float t) {
		float k = (t - FALL - 6) / (IMPACT - FALL - 6), left = 1 - smooth((t - IMPACT) / 22);
		if (k < 0) return;
		double y = falling(t);
		shine(out, pose, e, light -> {
			for (int who = 0; who < 2; who++) {
				Vec3[] way = new Vec3[45];
				double[] wide = new double[45], thin = new double[45];
				float[][] outer = new float[45][], inner = new float[45][];
				for (int i = 0; i <= 44; i++) {
					double h = y + i * (SKY - y) / 44, a = h * 0.075 + who * Math.PI + t * 0.12, r = 9 * Math.min(1, (h - y) / 26 + 0.12);
					float f = left * (1 - 0.7F * i / 44F);
					way[i] = new Vec3(Math.cos(a) * r, h, Math.sin(a) * r);
					wide[i] = 5.5;
					thin[i] = 1.7;
					outer[i] = fade(AURA[who], 0.85F * f);
					inner[i] = fade(CORE[who], f);
				}
				light.strip(way, wide, outer);
				light.strip(way, thin, inner);
				light.blob(new Vec3((who * 2 - 1) * -3, y, 0), 26, fade(AURA[who], 0.8F * left));
			}
			light.blob(new Vec3(0, y, 0), 12, rgba(1, 1, 1, left));
			light.ribbon(new Vec3(0, y, 0), new Vec3(0, SKY, 0), 4, 1, rgba(1, 1, 1, 0.8F * left), rgba(1, 1, 1, 0.1F * left));
		});
	}

	private static void blast(SubmitNodeCollector out, PoseStack pose, Vec3 e, float q) {
		pose.pushPose();
		pose.scale(2.71F, 2.71F, 2.71F);
		StrikeVisuals.impact(out, pose, q * 0.62F, true, true);
		pose.popPose();
		float fade = 1 - smooth((q - 30) / 70), grow = 1 - (float) Math.exp(-q * 0.055F);
		if (fade > 0) paint(out, pose, pen -> {
			pen.dome(100 * grow, 0.85F, 48, rgba(0.1F, 0.5F, 1, 0.40F * fade), rgba(0.4F, 1, 0.3F, 0.20F * fade));
			pen.dome(72 * grow, 1.05F, 40, rgba(0.35F, 1, 0.2F, 0.34F * fade), rgba(0.5F, 0.9F, 1, 0.20F * fade));
			for (int i = 0; i < 6; i++) {
				float w = (q - i * 7) * 3.4F, a = 0.85F * (1 - smooth((q - i * 7) / 62));
				if (w <= 0 || a <= 0) continue;
				float[] c = rainbow(i * 0.17F, 1.1F, a);
				pen.band(w, 0.6F, Math.max(0, w - 12), 0.6F, 100, 0, c, clear(c));
				pen.band(w, 0.4F, w + 4, 16 * a + 2, 100, 0, fade(c, a * 0.6F), clear(c));
			}
		});
		// Light bursting out of the seams.
		if (fade > 0) shine(out, pose, e, light -> {
			for (int i = 0; i < 26; i++) {
				double a = i * 2.39996 + q * 0.004, up = 0.12 + 0.88 * Mth.frac(i * 0.618F);
				Vec3 d = new Vec3(Math.cos(a) * Math.sqrt(1 - up * up), up, Math.sin(a) * Math.sqrt(1 - up * up));
				double l = (90 + 130 * Mth.frac(i * 0.37F)) * grow;
				float[] c = i % 3 == 0 ? rainbow(i * 0.21F, 1, 0.5F * fade) : fade(AURA[i % 2], 0.6F * fade);
				light.ribbon(d.scale(8), d.scale(l), 2 + 3 * fade, 9, c, clear(c));
			}
			light.blob(new Vec3(0, 14, 0), 110 * grow, rgba(0.6F, 1, 0.95F, 0.6F * fade));
		});
		// It rains pieces of the sky.
		float life = 1 - smooth((q - 110) / 50);
		if (life > 0) out.submitCustomGeometry(pose, RenderTypes.entityCutout(WHITE), (p, b) -> {
			RandomSource r = RandomSource.create(808);
			for (int i = 0; i < 260; i++) {
				double a = r.nextDouble() * Math.PI * 2, v = 0.5 + 2.1 * r.nextDouble(), up = 1.6 + 2.8 * r.nextDouble(), spin = r.nextDouble() * 0.3, size = (0.8 + 2.6 * r.nextDouble() * r.nextDouble()) * life;
				Vec3 at = new Vec3(Math.cos(a) * v * q * 0.8, 6 + up * q - 0.026 * q * q, Math.sin(a) * v * q * 0.8), axis = new Vec3(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).normalize();
				float hue = r.nextFloat();
				if (at.y < -30 || at.distanceToSqr(e) < 900) continue;
				Vec3 x = turn(new Vec3(size, 0, 0), axis, (float) (q * spin) + i), y = turn(new Vec3(0, size * 0.45, 0), axis, (float) (q * spin) + i);
				facet(p, b, e, new Vec3[] {at.add(x), at.add(y), at.subtract(x)}, new float[][] {rgba(1, 1, 1, 1), rainbow(hue, 1, 1), rainbow(hue + 0.2F, 0.7F, 1)});
			}
		});
	}

	private ClashVisuals() {}
}
