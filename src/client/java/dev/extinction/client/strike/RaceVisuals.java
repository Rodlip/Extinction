package dev.extinction.client.strike;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.extinction.Extinction;
import dev.extinction.client.model.RigLoader;
import dev.extinction.client.strike.ClashVisuals.Light;
import dev.extinction.client.strike.ClientGleep.Press;
import dev.extinction.client.strike.Fighters.Body;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

import static dev.extinction.client.strike.ClashVisuals.clear;
import static dev.extinction.client.strike.ClashVisuals.facet;
import static dev.extinction.client.strike.ClashVisuals.fade;
import static dev.extinction.client.strike.ClashVisuals.rainbow;
import static dev.extinction.client.strike.ClashVisuals.shine;
import static dev.extinction.client.strike.ClientStrike.smooth;
import static dev.extinction.client.strike.Racers.MARBLE;
import static dev.extinction.client.strike.Racers.PEPPER;
import static dev.extinction.client.strike.StrikeVisuals.at;
import static dev.extinction.client.strike.StrikeVisuals.cube;
import static dev.extinction.client.strike.StrikeVisuals.mix;
import static dev.extinction.client.strike.StrikeVisuals.rgba;
import static dev.extinction.gleep.RaceTimeline.BOTH;
import static dev.extinction.gleep.RaceTimeline.GATE;
import static dev.extinction.gleep.RaceTimeline.LINE;
import static dev.extinction.gleep.RaceTimeline.METEOR;
import static dev.extinction.gleep.RaceTimeline.START;
import static dev.extinction.gleep.RaceTimeline.STRETCH;
import static dev.extinction.gleep.RaceTimeline.TIDE;
import static dev.extinction.gleep.RaceTimeline.WINNER;

/** The track and everyone on it, and the two places the leaders go when nothing else matters. */
final class RaceVisuals {
	private static final double EDGE = 6.5;
	private static final float[] FIRE = {1, 0.45F, 0.08F, 1}, HOT = {1, 0.86F, 0.5F, 1}, PINK = {1, 0.25F, 0.65F, 1}, SEA = {0.1F, 0.8F, 0.7F, 1}, FOAM = {0.75F, 1, 0.95F, 1};
	/** The rest of the field: rig, scale, lane, how far behind, how fast its legs go. */
	private record Runner(String rig, float size, double lane, double behind, float pace) {}

	private static final Runner[] FIELD = {new Runner("velociraptor", 1.0F, -3.2, 0.5, 0.9F), new Runner("dodo", 1.5F, 0.0, 1.5, 1.5F), new Runner("dilophosaurus", 0.9F, 3.3, 2.2, 0.8F), new Runner("dodo", 1.3F, -4.6, 3.4, 1.7F), new Runner("velociraptor", 1.1F, 1.0, 4.4, 0.9F), new Runner("triceratops", 0.7F, 4.9, 3.0, 0.7F)};
	private static final Map<String, ModelPart> MODELS = new HashMap<>();

	static void render(SubmitNodeCollector out, PoseStack pose, Vec3 eye, float partial) {
		for (Press p : ClientRace.active()) {
			float t = p.age + partial;
			if (!ClientRace.away(p, t)) continue;
			Vec3 s = p.space();
			at(pose, s, eye, () -> scene(out, pose, eye.subtract(s), t));
		}
	}

	/** How much of the picture belongs to each of them. */
	private static float fire(float t) {
		return t >= METEOR + 10 && t < TIDE + 12 || t >= BOTH && t < WINNER ? 1 : 0;
	}

	private static float water(float t) {
		return t >= TIDE + 12 && t < WINNER ? 1 : 0;
	}

	private static void scene(SubmitNodeCollector out, PoseStack pose, Vec3 e, float t) {
		float fire = fire(t), water = water(t), run = Racers.clock(t);
		boolean plain = fire == 0 && water == 0;
		sky(out, pose, e, run, fire, water);
		ground(out, pose, e, run, fire, water);
		if (plain) {
			stadium(out, pose, e, t);
			if (t < STRETCH + 10) field(out, pose, t);
		}
		if (plain || t >= dev.extinction.gleep.RaceTimeline.SLOW) arch(out, pose);
		if (t >= GATE - 100 && t < START + 40) stalls(out, pose, t);
		for (int who : new int[] {PEPPER, MARBLE}) Fighters.draw(out, pose, who, 0, Racers.at(who, t), t, t < START ? 0.1F : t >= WINNER ? 0.15F : t >= LINE ? 0.8F : Racers.inZone(who, t) ? 1 : 0.6F, false);
		if (water > 0) leviathan(out, pose, run);
		shine(out, pose, e, light -> {
			if (t < WINNER) {
				if (fire > 0) meteors(light, e, run, water > 0);
				if (fire > 0) burning(light, t);
				if (water > 0) splashing(light, t);
				if (t >= BOTH) seam(light, run);
				if (t > START + 10) dust(light, t, plain);
				eyes(light, t);
			} else party(light, t);
		});
		if (t >= WINNER) confetti(out, pose, e, t);
	}

	// ---- places --------------------------------------------------------------------------------------
	private static float[] tone(double up, double side, float run, float fire, float water, float seed) {
		float k = (float) Mth.clamp(up * 1.3, 0, 1);
		float[] day = mix(rgba(1, 0.78F, 0.55F, 1), rgba(0.30F, 0.55F, 0.92F, 1), k);
		float[] burnt = mix(rgba(0.95F, 0.34F, 0.06F, 1), rgba(0.12F, 0.02F, 0.10F, 1), Mth.clamp(k * 1.7F + 0.25F * seed, 0, 1));
		float[] deep = mix(rgba(0.10F, 0.62F, 0.62F, 1), rgba(0.03F, 0.05F, 0.22F, 1), Mth.clamp(k * 1.6F + 0.2F * seed, 0, 1));
		if (fire > 0 && water > 0) return side < 0 ? burnt : deep;
		return fire > 0 ? burnt : water > 0 ? deep : day;
	}

	private static void sky(SubmitNodeCollector out, PoseStack pose, Vec3 e, float run, float fire, float water) {
		out.submitCustomGeometry(pose, RenderTypes.entityCutout(ClashVisuals.WHITE), (p, b) -> {
			int rows = 10, cols = 32;
			for (int i = 0; i < rows; i++) for (int j = 0; j < cols; j++) {
				Vec3[] v = new Vec3[4];
				float[][] c = new float[4][];
				float seed = Mth.frac(Mth.sin(i * 12.99F + j * 78.23F) * 43758.5F);
				double side = Math.sin(Math.PI * 2 * (j + 0.5) / cols);
				for (int k = 0; k < 4; k++) {
					double up = (Math.PI / 2 + 0.12) * (i + (k == 1 || k == 2 ? 1 : 0)) / rows - 0.12, a = Math.PI * 2 * (j + (k > 1 ? 1 : 0)) / cols;
					v[k] = e.add(Math.cos(up) * Math.cos(a) * 108, Math.sin(up) * 108, Math.cos(up) * Math.sin(a) * 108);
					c[k] = tone(Math.sin(up), side, run, fire, water, fire + water > 0 ? seed : 0);
				}
				facet(p, b, e, v, c);
			}
		});
	}

	private static void flat(PoseStack.Pose p, VertexConsumer b, Vec3 e, double x0, double x1, double z0, double z1, double y, float[] c) {
		facet(p, b, e, new Vec3[] {new Vec3(x0, y, z0), new Vec3(x1, y, z0), new Vec3(x1, y, z1), new Vec3(x0, y, z1)}, new float[][] {c});
	}

	private static double swell(double x, double z, float run) {
		return 0.10 * Math.sin(x * 0.55 + run * 0.35) + 0.12 * Math.sin(z * 0.7 - run * 0.28 + x * 0.2) + Math.max(0, Math.abs(z) - 7) * 0.05 * Math.sin(x * 0.12 + z * 0.1 + run * 0.12);
	}

	private static void ground(SubmitNodeCollector out, PoseStack pose, Vec3 e, float run, float fire, float water) {
		int from = Mth.floor((e.x - 92) / 4), to = from + 46;
		out.submitCustomGeometry(pose, RenderTypes.entityCutout(ClashVisuals.WHITE), (p, b) -> {
			for (int i = from; i < to; i++) {
				double x = i * 4;
				float stripe = Math.floorMod(i, 4) < 2 ? 1 : 0.9F;
				if (fire == 0 && water == 0) {
					flat(p, b, e, x, x + 4, -90, 90, -0.06, rgba(0.36F * stripe, 0.62F * stripe, 0.24F * stripe, 1));
					flat(p, b, e, x, x + 4, -EDGE, EDGE, 0, rgba(0.70F * stripe, 0.44F * stripe, 0.28F * stripe, 1));
					for (int lane = -3; lane <= 3; lane++) if (lane == -3 || lane == 3 || i % 2 == 0) flat(p, b, e, x, x + 4, lane * 2.16 - 0.05, lane * 2.16 + 0.05, 0.012, rgba(0.95F, 0.93F, 0.86F, 1));
					continue;
				}
				if (fire > 0) for (int j = -11; j < (water > 0 ? 0 : 11); j++) {
					// Cooling rock, and what is underneath it.
					float seed = Mth.frac(Mth.sin(i * 45.1F + j * 91.7F) * 9871.3F), heat = 0.5F + 0.5F * Mth.sin(run * 0.3F + seed * 12);
					double z0 = j * 4, wide = Math.abs(j + 0.5) < 1.7 ? 0.10 : 0.35;
					flat(p, b, e, x, x + 4, z0, z0 + 4, -0.03, mix(rgba(1, 0.35F, 0.05F, 1), rgba(1, 0.85F, 0.35F, 1), heat * seed));
					flat(p, b, e, x + wide, x + 4 - wide, z0 + wide, z0 + 4 - wide, 0, rgba(0.13F + 0.07F * seed, 0.07F + 0.03F * seed, 0.11F, 1));
				}
				if (water > 0) for (int j = fire > 0 ? 0 : -11; j < 11; j++) for (int half = 0; half < 2; half++) {
					double z0 = j * 4, x0 = x + half * 2;
					Vec3[] v = {new Vec3(x0, swell(x0, z0, run), z0), new Vec3(x0 + 2, swell(x0 + 2, z0, run), z0), new Vec3(x0 + 2, swell(x0 + 2, z0 + 4, run), z0 + 4), new Vec3(x0, swell(x0, z0 + 4, run), z0 + 4)};
					float[][] c = new float[4][];
					for (int k = 0; k < 4; k++) c[k] = mix(rgba(0.03F, 0.26F, 0.42F, 1), rgba(0.30F, 0.86F, 0.80F, 1), Mth.clamp((float) v[k].y * 1.6F + 0.32F, 0, 1));
					facet(p, b, e, v, c);
				}
			}
			if (water > 0) wall(p, b, e, run);
		});
	}

	/** The wave that follows her: a cliff of water along the far side, curling over at the top. */
	private static void wall(PoseStack.Pose p, VertexConsumer b, Vec3 e, float run) {
		int n = 40;
		for (int i = 0; i < n; i++) for (int j = 0; j < 7; j++) {
			Vec3[] v = new Vec3[4];
			float[][] c = new float[4][];
			for (int k = 0; k < 4; k++) {
				double x = Math.floor(e.x / 4) * 4 - 80 + (i + (k == 1 || k == 2 ? 1 : 0)) * 4, h = (j + (k > 1 ? 1 : 0)) / 7.0, tall = 15 + 5 * Math.sin(x * 0.07 + run * 0.05) + 1.5 * Math.sin(x * 0.4 + run * 0.3);
				v[k] = new Vec3(x, h * tall, 30 + 9 * h - 13 * h * h * h + 0.8 * Math.sin(x * 0.3 + h * 5 - run * 0.2));
				c[k] = h > 0.86 ? rgba(0.92F, 1, 0.98F, 1) : mix(rgba(0.02F, 0.22F, 0.38F, 1), rgba(0.25F, 0.85F, 0.80F, 1), (float) (h * h + 0.12 * Math.sin(x * 0.8 + j * 2 + run * 0.4)));
			}
			facet(p, b, e, v, c);
		}
	}

	private static float noise(int i, int j) {
		return Mth.frac(Mth.sin(i * 127.1F + j * 311.7F) * 43758.5F);
	}

	private static void stadium(SubmitNodeCollector out, PoseStack pose, Vec3 e, float t) {
		float loud = t < START ? 0.12F : t >= WINNER ? 0.5F : 0.28F;
		out.submitCustomGeometry(pose, RenderTypes.entityCutout(ClashVisuals.WHITE), (p, b) -> {
			int x0 = Mth.floor(e.x) - 64;
			for (int i = 0; i < 66; i++) {
				int n = Math.floorDiv(x0, 2) + i;
				double x = n * 2;
				for (int side = -1; side <= 1; side += 2) {
					// Rails.
					if (n % 2 == 0) cube(p, b, (float) x, 0.45F, side * 7.1F, 0.09F, 0, rgba(0.95F, 0.95F, 0.92F, 1));
					flat(p, b, e, x, x + 2, side * 7.1 - 0.12, side * 7.1 + 0.12, 0.95, rgba(1, 1, 0.98F, 1));
					facet(p, b, e, new Vec3[] {new Vec3(x, 0.72, side * 7), new Vec3(x + 2, 0.72, side * 7), new Vec3(x + 2, 0.95, side * 7), new Vec3(x, 0.95, side * 7)}, new float[][] {rgba(0.93F, 0.92F, 0.88F, 1)});
				}
				for (int row = 0; row < 6; row++) {
					double z = -12 - row * 2.2, y = 0.8 + row * 1.35;
					float[] seat = row % 2 == 0 ? rgba(0.55F, 0.50F, 0.46F, 1) : rgba(0.62F, 0.57F, 0.52F, 1);
					facet(p, b, e, new Vec3[] {new Vec3(x, y - 1.35, z), new Vec3(x + 2, y - 1.35, z), new Vec3(x + 2, y, z), new Vec3(x, y, z)}, new float[][] {seat});
					flat(p, b, e, x, x + 2, z - 2.2, z, y, rgba(seat[0] * 0.85F, seat[1] * 0.85F, seat[2] * 0.85F, 1));
					for (int k = 0; k < 2; k++) {
						float seed = noise(n * 2 + k, row), hop = loud * Mth.abs(Mth.sin(t * (0.25F + 0.2F * seed) + seed * 20));
						if (seed < 0.1F) continue;
						float px = (float) x + 0.5F + k, pz = (float) z - 1.1F, py = (float) y + 0.45F + hop;
						cube(p, b, px, py, pz, 0.34F, 0, rainbow(seed * 7, 0.95F, 1));
						cube(p, b, px, py + 0.55F, pz, 0.23F, 0, mix(rgba(0.35F, 0.55F, 0.30F, 1), rgba(0.85F, 0.70F, 0.45F, 1), noise(row, n * 3 + k)));
					}
				}
				// Ferns on the near side, hills far away.
				if (noise(n, 77) > 0.62F) {
					float z = 13 + 22 * noise(n, 5), tall = 2 + 4 * noise(n, 9);
					cube(p, b, (float) x, tall * 0.5F, z, 0.28F, 0, rgba(0.42F, 0.28F, 0.18F, 1));
					cube(p, b, (float) x, tall * 0.5F + 0.55F, z, 0.27F, 0.4F, rgba(0.42F, 0.28F, 0.18F, 1));
					for (int k = 0; k < 5; k++) cube(p, b, (float) x + Mth.cos(k * 1.26F) * 1.1F, tall * 0.5F + 1.1F - (k % 2) * 0.35F, z + Mth.sin(k * 1.26F) * 1.1F, 0.62F, k, rgba(0.16F + 0.05F * k, 0.46F + 0.04F * k, 0.20F, 1));
				}
				if (n % 6 == 0) cube(p, b, (float) x, 3, -58 - 14 * noise(n, 3), 7 + 9 * noise(n, 4), 0.5F, rgba(0.42F, 0.60F, 0.42F, 1));
			}
		});
	}

	/** The finish: the ribs of something that did not. */
	private static void arch(SubmitNodeCollector out, PoseStack pose) {
		out.submitCustomGeometry(pose, RenderTypes.entityCutout(ClashVisuals.WHITE), (p, b) -> {
			float x = (float) Racers.FINISH;
			for (int rib = 0; rib < 3; rib++) for (int i = 0; i <= 22; i++) {
				float a = Mth.PI * i / 22, r = 9.2F - rib * 0.2F;
				cube(p, b, x + rib * 2.2F, Mth.sin(a) * r * 0.92F, Mth.cos(a) * r, 0.62F - 0.25F * Mth.sin(a), a, rgba(0.93F, 0.89F, 0.78F, 1));
			}
			for (int i = 0; i < 7; i++) cube(p, b, x - 0.6F + i, 8.7F, 0, 0.55F, 0, rgba(0.88F, 0.84F, 0.72F, 1));
			// The line, in squares.
			for (int i = 0; i < 26; i++) for (int j = 0; j < 2; j++) cube(p, b, x + 0.25F * j, -0.235F, -6.25F + i * 0.5F, 0.25F, 0, (i + j) % 2 == 0 ? rgba(1, 1, 1, 1) : rgba(0.06F, 0.06F, 0.08F, 1));
		});
	}

	private static void stalls(SubmitNodeCollector out, PoseStack pose, float t) {
		float open = smooth((t - START) / 3);
		out.submitCustomGeometry(pose, RenderTypes.entityCutout(ClashVisuals.WHITE), (p, b) -> {
			for (int i = 0; i <= 8; i++) {
				float z = -6.4F + i * 1.6F;
				for (int k = 0; k < 9; k++) cube(p, b, -1.6F, 0.15F + k * 0.3F, z, 0.15F, 0, rgba(0.20F, 0.42F, 0.34F, 1));
				for (int k = 0; k < 10; k++) cube(p, b, -1.6F - k * 0.3F, 2.75F, z, 0.15F, 0, rgba(0.26F, 0.52F, 0.42F, 1));
				if (i < 8 && t < GATE) continue;
				if (i < 8) for (int side = -1; side <= 1; side += 2) for (int k = 0; k < 5; k++) {
					// Two little doors each.
					float a = open * 1.5F, d = 0.08F + k * 0.15F;
					cube(p, b, 0.75F + Mth.sin(a) * d, 0.75F, z + 0.8F + side * (0.78F - Mth.cos(a) * d), 0.085F, 0, rgba(0.95F, 0.75F, 0.25F, 1));
				}
			}
			for (int i = 0; i < 44; i++) cube(p, b, -1.6F, 3.05F, -6.5F + i * 0.3F, 0.18F, 0, i % 4 < 2 ? rgba(0.95F, 0.95F, 0.92F, 1) : rgba(0.85F, 0.25F, 0.25F, 1));
		});
	}

	// ---- the rest of the field -------------------------------------------------------------------------
	private static void field(SubmitNodeCollector out, PoseStack pose, float t) {
		float c = Racers.clock(t), go = smooth((c - START) / 12);
		for (int i = 0; i < FIELD.length; i++) {
			Runner r = FIELD[i];
			// They stay where they are; the two of them do not.
			double x = Racers.field(c) - r.behind * go - Math.max(0, c - dev.extinction.gleep.RaceTimeline.WEAVE - 20) * 0.28 + 0.5 * Math.sin(t * 0.07 + i * 2) * go;
			ModelPart root = MODELS.computeIfAbsent(r.rig + i, n -> Minecraft.getInstance().getEntityModels().bakeLayer(RigLoader.layer(r.rig)));
			Function<String, ModelPart> parts = root.createPartLookup();
			String[] legs = r.rig.equals("triceratops") ? new String[] {"_fl", "_br", "_fr", "_bl"} : new String[] {"_l", "_r"};
			float phase = c * r.pace + i;
			for (int k = 0; k < legs.length; k++) {
				float p = phase + (k < legs.length / 2 ? 0 : Mth.PI);
				turn(parts.apply("leg" + legs[k]), 0.85F * Mth.sin(p) * go);
				turn(parts.apply("shin" + legs[k]), 0.8F * Math.max(0, Mth.cos(p)) * go);
			}
			turn(parts.apply("neck"), 0.12F * Mth.sin(phase * 2) * go);
			ModelPart saddle = parts.apply("saddle");
			if (saddle != null) saddle.visible = false;
			pose.pushPose();
			pose.translate(x, 0.12 * Math.abs(Mth.sin(phase)) * go, r.lane);
			pose.rotateDegrees(Axis.YP, 90);
			pose.scale(r.size, r.size, r.size);
			pose.rotateDegrees(Axis.YP, 180);
			pose.scale(-1, -1, 1);
			pose.translate(0, -1.5F, 0);
			out.submitModelPart(root, pose, RenderTypes.entityCutout(Extinction.id("textures/entity/" + r.rig + ".png")), 0xF000F0, OverlayTexture.NO_OVERLAY, null);
			pose.popPose();
		}
	}

	private static void turn(ModelPart part, float by) {
		if (part != null) part.xRot = part.getInitialPose().xRot() + by;
	}

	// ---- Meteor Lane -------------------------------------------------------------------------------------
	private static void meteors(Light light, Vec3 e, float run, boolean half) {
		RandomSource r = RandomSource.create(4242);
		for (int i = 0; i < 46; i++) {
			double life = Mth.frac(run * (0.012F + 0.016F * r.nextFloat()) + r.nextFloat()), z = (half ? -1 : r.nextBoolean() ? 1 : -1) * (12 + 62 * r.nextDouble()), size = 0.4 + 1.3 * r.nextDouble();
			Vec3 at = new Vec3(e.x + 90 - 190 * life, 62 - 66 * life + 12 * r.nextDouble(), z), back = new Vec3(0.94, 0.33, 0);
			light.ribbon(at, at.add(back.scale(9 + 10 * size)), size, 0.05, fade(FIRE, 0.85F), clear(PINK));
			light.blob(at, size * 1.8, fade(HOT, 0.95F));
		}
	}

	/** She is not running from it. She is it. */
	private static void burning(Light light, float t) {
		Vec3 at = Racers.at(PEPPER, t).pos();
		float run = Racers.clock(t), beat = 1 + 0.08F * Mth.sin(run * 1.7F), grow = smooth((t - METEOR - 10) / 14) * (1 - 0.45F * smooth((t - dev.extinction.gleep.RaceTimeline.SLOW) / 12));
		int n = 30;
		for (int k = 0; k < 9; k++) {
			Vec3[] way = new Vec3[n];
			double[] w = new double[n];
			float[][] c = new float[n][];
			for (int i = 0; i < n; i++) {
				double q = i / (n - 1.0), a = k * 0.7 + run * 0.12 + q * 2.4, d = (0.45 + 2.6 * q) * (0.4 + 0.6 * ((k * 7) % 5) / 4.0);
				way[i] = at.add(0.5 - q * 24 * grow, Math.sin(a) * d * 0.7 + 0.15 + q * 1.4, Math.cos(a) * d);
				w[i] = (0.18 + 0.75 * q) * (1 - 0.5 * q);
				c[i] = fade(mix(k % 3 == 0 ? HOT : FIRE, PINK, (float) q), 0.55F * grow * (float) (1 - q));
			}
			light.strip(way, w, c);
		}
		light.blob(at.add(-0.5, 0.2, 0), 2.6 * beat, fade(FIRE, 0.45F * grow));
		// A bow wave of heat in front.
		for (int i = 0; i < 9; i++) {
			double a = Math.PI * 2 * i / 9 + run * 0.1;
			Vec3 nose = at.add(1.5, 0.1, 0), rim = at.add(-0.6, 0.1 + Math.sin(a) * 1.5, Math.cos(a) * 1.5);
			light.ribbon(nose, rim, 0.03, 0.22, fade(HOT, 0.5F * grow), clear(FIRE));
		}
		RandomSource r = RandomSource.create((long) run * 7);
		for (int i = 0; i < 26; i++) light.blob(at.add(-r.nextDouble() * 9, r.nextGaussian() * 0.8 - 0.2, r.nextGaussian() * 0.9), 0.05 + 0.09 * r.nextDouble(), fade(HOT, 0.9F));
	}

	// ---- High Tide -----------------------------------------------------------------------------------------
	/** Whatever it is, it is on her side. */
	private static void leviathan(SubmitNodeCollector out, PoseStack pose, float run) {
		out.submitCustomGeometry(pose, RenderTypes.entityCutout(ClashVisuals.WHITE), (p, b) -> {
			double lead = Racers.place(MARBLE, run).x + 5;
			for (int i = 0; i < 46; i++) {
				double x = lead - i * 0.72, y = -0.9 + 4.4 * Math.sin((x - run * 0.5) * 0.21), z = 14 + 1.6 * Math.sin(x * 0.1 + run * 0.06);
				float fat = i < 7 ? 0.85F + 0.06F * i : 1.25F * (1 - (i - 7) / 41F) + 0.12F;
				float[] c = i % 3 == 0 ? rgba(0.55F, 0.98F, 0.88F, 1) : rgba(0.10F, 0.46F, 0.55F, 1);
				float pitch = 0.3F * Mth.sin(i);
				cube(p, b, (float) x, (float) y, (float) z, fat, pitch * 0.2F, c);
				if (i > 6 && i % 3 == 1) cube(p, b, (float) x, (float) y + fat + 0.3F, (float) z, 0.45F, 0.6F, rgba(1, 0.60F, 0.52F, 1));
				if (i == 0) {
					cube(p, b, (float) x + 1.4F, (float) y - 0.25F, (float) z, 0.75F, 0, rgba(0.16F, 0.56F, 0.62F, 1));
					for (int s = -1; s <= 1; s += 2) cube(p, b, (float) x + 0.35F, (float) y + 0.55F, (float) z + s * 0.92F, 0.28F, 0, rgba(1, 0.95F, 0.55F, 1));
				}
				if (i == 9 || i == 22) for (int s = -1; s <= 1; s += 2) for (int k = 0; k < 4; k++) cube(p, b, (float) x - k * 0.6F, (float) y - 0.5F - 0.35F * k + 0.5F * Mth.sin(run * 0.3F + i), (float) z + s * (fat + 0.4F + k * 0.6F), 0.55F - 0.08F * k, 0.3F, rgba(0.14F, 0.52F, 0.60F, 1));
			}
		});
	}

	private static void splashing(Light light, float t) {
		Vec3 at = Racers.at(MARBLE, t).pos();
		float run = Racers.clock(t), grow = smooth((t - TIDE - 12) / 12) * (1 - 0.7F * smooth((t - dev.extinction.gleep.RaceTimeline.SLOW) / 12));
		// Two wings of spray, one on each side.
		for (int s = -1; s <= 1; s += 2) for (int k = 0; k < 7; k++) {
			int n = 16;
			Vec3[] way = new Vec3[n];
			double[] w = new double[n];
			float[][] c = new float[n][];
			for (int i = 0; i < n; i++) {
				double q = i / (n - 1.0), high = (0.7 + 0.32 * k) * (1 + 0.15 * Math.sin(run * 0.9 + k * 2));
				way[i] = at.add(0.3 - q * (3.5 + 1.1 * k), -0.85 + 4 * high * q * (1 - q) * 1.2, s * (0.25 + q * (1.1 + 0.42 * k)));
				w[i] = 0.10 + 0.34 * q;
				c[i] = fade(mix(FOAM, SEA, (float) q), 0.55F * grow * (float) (1 - q));
			}
			light.strip(way, w, c);
		}
		// Ripples where her feet were.
		for (int i = 0; i < 7; i++) {
			float q = Mth.frac(run * 0.11F + i / 7F);
			light.ring(new Vec3(at.x - 1.1 * 9 * q, 0.16, at.z + (i % 2 - 0.5) * 0.5), new Vec3(0, 1, 0), 0.3 + 2.4 * q, 0.22, fade(FOAM, 0.75F * grow * (1 - q)));
		}
		RandomSource r = RandomSource.create((long) run * 5 + 1);
		for (int i = 0; i < 34; i++) light.blob(at.add(1 - r.nextDouble() * 7, -0.6 + r.nextDouble() * 2.2, r.nextGaussian() * 1.6), 0.03 + 0.07 * r.nextDouble(), fade(FOAM, 0.9F * grow));
		light.blob(at, 2.3, fade(SEA, 0.35F * grow));
	}

	/** Where one place ends and the other begins, neither gives way. */
	private static void seam(Light light, float run) {
		double x0 = Racers.field(run) + 18;
		for (int i = -9; i < 13; i++) {
			long seed = (long) (run / 2) * 31 + i;
			light.bolt(new Vec3(x0 + i * 5, 0.1, 0), new Vec3(x0 + i * 5 + 5, 0.1, 0), 0.35, 0.10, i % 2 == 0 ? HOT : FOAM, seed);
			if (i % 2 == 0) light.ribbon(new Vec3(x0 + i * 5, 0, 0), new Vec3(x0 + i * 5, 3.2 + 1.5 * Math.sin(run + i), 0), 0.5, 0.05, rgba(1, 1, 1, 0.45F), rgba(1, 1, 1, 0));
		}
	}

	private static void dust(Light light, float t, boolean plain) {
		if (!plain) return;
		for (int who : new int[] {PEPPER, MARBLE}) {
			RandomSource r = RandomSource.create((long) Racers.clock(t) * 3 + who);
			Vec3 at = Racers.place(who, t);
			for (int i = 0; i < 9; i++) light.blob(at.add(-0.4 - r.nextDouble() * 2.6, 0.1 + r.nextDouble() * 0.5, r.nextGaussian() * 0.35), 0.12 + 0.22 * r.nextDouble(), rgba(0.85F, 0.6F, 0.4F, 0.22F));
		}
	}

	/** The moment before: only the eyes, and light coming out of them. */
	private static void eyes(Light light, float t) {
		for (int who : new int[] {PEPPER, MARBLE}) {
			float q = t - (who == PEPPER ? METEOR - 6 : TIDE - 4);
			if (q < 0 || q > 16) continue;
			Vec3 head = Racers.at(who, t).pos().add(0.62, 0.86, 0);
			float k = smooth(q / 8);
			float[] c = who == PEPPER ? HOT : rgba(0.75F, 0.5F, 1, 1);
			for (int s = -1; s <= 1; s += 2) {
				Vec3 at = head.add(0, 0, s * 0.095);
				light.blob(at, 0.13 * k, fade(c, 0.9F));
				light.ribbon(at, at.add(0, 0.02, s * (0.25 + 1.1 * k)), 0.022 * k, 0.002, fade(c, 0.95F), clear(c));
				// And they leave a line in the air.
				light.ribbon(at, at.add(-1.6 * k, 0.12, s * 0.25), 0.03, 0.004, fade(c, 0.8F), clear(c));
			}
		}
	}

	// ---- afterwards ------------------------------------------------------------------------------------------
	private static void party(Light light, float t) {
		for (int i = 0; i < 9; i++) {
			float q = t - WINNER - 4 - i * 8;
			if (q < 0 || q > 26) continue;
			RandomSource r = RandomSource.create(i * 77L);
			Vec3 at = new Vec3(Racers.FINISH - 8 - r.nextDouble() * 22, 9 + r.nextDouble() * 9, -14 + r.nextDouble() * 26);
			float[] c = rainbow(i * 0.23F, 1.1F, 1 - q / 26);
			for (int k = 0; k < 40; k++) {
				Vec3 d = new Vec3(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).normalize().scale(5.5 * (1 - Math.exp(-q * 0.13)));
				Vec3 to = at.add(d).add(0, -0.004 * q * q, 0);
				light.ribbon(at.add(d.scale(0.72)), to, 0.02, 0.10, clear(c), c);
			}
		}
	}

	private static void confetti(SubmitNodeCollector out, PoseStack pose, Vec3 e, float t) {
		float q = t - WINNER;
		out.submitCustomGeometry(pose, RenderTypes.entityCutout(ClashVisuals.WHITE), (p, b) -> {
			RandomSource r = RandomSource.create(909);
			for (int i = 0; i < 260; i++) {
				double x = Racers.FINISH + 9 + r.nextGaussian() * 6, z = r.nextGaussian() * 5, y = 9 * Mth.frac(r.nextFloat() - q * (0.006F + 0.006F * r.nextFloat()));
				float a = q * 0.2F * (r.nextFloat() + 0.3F) + i, hue = r.nextFloat();
				Vec3 at = new Vec3(x + 0.3 * Math.sin(a), y, z), u = new Vec3(Math.cos(a) * 0.09, Math.sin(a * 1.3) * 0.05, Math.sin(a) * 0.09), v = new Vec3(0, Math.cos(a * 1.3) * 0.06, 0.04);
				if (at.distanceToSqr(e) < 0.6) continue;
				facet(p, b, e, new Vec3[] {at.add(u).add(v), at.add(u).subtract(v), at.subtract(u).subtract(v), at.subtract(u).add(v)}, new float[][] {rainbow(hue, 1.1F, 1)});
			}
		});
	}

	private RaceVisuals() {}
}
