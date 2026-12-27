package dev.extinction.client.strike;

import dev.extinction.client.strike.Fighters.Body;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import static dev.extinction.client.strike.ClientStrike.smooth;
import static dev.extinction.gleep.RaceTimeline.*;

/** Who is where on the track, and what their legs are doing. The track runs along +x; the ground is y = 0. */
final class Racers {
	static final int PEPPER = 2, MARBLE = 3;
	/** Tail to nose, one tick of racing. */
	private static final float PACE = 1.05F;
	static final double FINISH = lead(LINE_TIME());
	/** Time, lead over the field, lane. */
	private static final double[][] PEPPER_RUN = {{START, 0, -1.6}, {START + 20, 3.4, -1.6}, {WEAVE, 5.5, -1.5}, {STRETCH, 7.5, -1.4}, {METEOR, 8, -1.4}, {METEOR + 50, 16, -1.4}, {TIDE, 17, -1.4}, {BOTH, 17.4, -1.4}, {BOTH + 14, 18, -1.3}, {BOTH + 28, 17.6, -1.2}, {BOTH + 44, 18.3, -1.2}, {SLOW, 18, -1.2}, {600, 18, -1.2}};
	private static final double[][] MARBLE_RUN = {{START, 0, 1.6}, {START + 20, -2.6, 1.6}, {WEAVE, -7, 2.4}, {WEAVE + 14, -4.6, 3.8}, {WEAVE + 26, -1.2, 0.2}, {WEAVE + 38, 1.8, 2.6}, {STRETCH, 3, 1.4}, {METEOR, 3.6, 1.4}, {TIDE, 5.5, 1.4}, {TIDE + 14, 5.8, 1.4}, {BOTH, 17, 1.4}, {BOTH + 14, 17.2, 1.3}, {BOTH + 28, 18.3, 1.2}, {BOTH + 44, 17.7, 1.2}, {SLOW, 17.8, 1.2}, {SLOW + 11, 18.16, 1.2}, {600, 18.16, 1.2}};

	private static float LINE_TIME() {
		return SLOW + (LINE - SLOW) * 0.4F;
	}

	/** The last strides are seen at less than half speed, and nothing moves once the picture is taken. */
	static float clock(float t) {
		return t < SLOW ? t : Math.min(SLOW + (t - SLOW) * 0.4F, LINE_TIME());
	}

	/** Where the middle of the field is. */
	static double field(float clock) {
		float q = Math.max(0, clock - START);
		return PACE * (q < 24 ? q * q / 48 : q - 12);
	}

	private static double lead(float clock) {
		return field(clock) + 18.16;
	}

	private static double at(double[][] run, float t, int k) {
		int i = run.length - 1;
		while (i > 0 && t < run[i][0]) i--;
		if (i == run.length - 1 || t < run[0][0]) return run[i][k];
		return Mth.lerp(smooth((float) ((t - run[i][0]) / (run[i + 1][0] - run[i][0]))), run[i][k], run[i + 1][k]);
	}

	/** Feet on the ground. */
	static Vec3 place(int who, float t) {
		float c = clock(t);
		double[][] run = who == PEPPER ? PEPPER_RUN : MARBLE_RUN;
		return new Vec3(field(c) + at(run, c, 1), 0, at(run, c, 2));
	}

	static boolean inZone(int who, float t) {
		return t >= (who == PEPPER ? METEOR + 10 : TIDE + 12);
	}

	/** One stride: legs and arms swing against each other, the knee folds on the way forward. */
	private static float[] stride(float p, float reach, float lean) {
		float s = Mth.sin(p), c = Mth.cos(p), k = 0.7F + 0.3F * reach;
		return new float[] {58 * s * k, 0, -7, -96, -58 * s * k, 0, 7, -96, -16 - 62 * s * k, -1, 14 + 92 * Math.max(0, c) * k, -16 + 62 * s * k, 1, 14 + 92 * Math.max(0, -c) * k, 4, 11 * s, -lean * 0.8F, -8 * s, lean};
	}

	private static final float[] READY = {-34, 0, -8, -84, 38, 0, 10, -78, -52, -3, 62, 26, 3, 34, 16, -8, -22, 8, 20},
		STAND = {4, 0, -7, -14, 4, 0, 7, -14, -2, -4, 4, 2, 4, 4, 0, 0, 0, 0, 0}, HIPS = {22, 26, -40, -86, 22, -26, 40, -86, -3, -7, 4, 3, 7, 4, -4, 0, -6, 0, 0},
		CHEER = {-172, 0, -16, -12, -168, 0, 18, -8, -4, -7, 8, 6, 7, 10, -8, 0, -16, 0, 0}, CLAP = {-62, 28, 0, -56, -62, -28, 0, -56, -2, -4, 4, 3, 4, 4, 6, 0, 2, 0, 0};

	private static float[] lerp(float[] a, float[] b, float k) {
		float[] out = new float[a.length];
		for (int i = 0; i < out.length; i++) out[i] = Mth.lerp(k, a[i], b[i]);
		return out;
	}

	/** In front of the arch, once it is over. */
	static Vec3 podium(int who) {
		return new Vec3(FINISH + 9, 0, who == MARBLE ? 0.75 : -0.85);
	}

	static Body at(int who, float t) {
		float hips = Fighters.HIPS[who] * Fighters.SIZE[who], beat = Mth.sin(t * 0.1F + who);
		if (t >= WINNER) {
			float q = t - WINNER, hop = who == MARBLE ? 0.32F * Mth.abs(Mth.sin(q * 0.27F)) * smooth(q / 6) : 0;
			// She is allowed to be disappointed for about a second.
			float[] pose = who == MARBLE ? lerp(STAND, CHEER, smooth(q / 6)).clone() : lerp(HIPS, CLAP, smooth((q - 18) / 8)).clone();
			if (who == PEPPER && q > 26) {
				pose[1] += 12 * Mth.sin(q * 1.1F);
				pose[5] -= 12 * Mth.sin(q * 1.1F);
			}
			pose[17] = who == PEPPER ? -22 * smooth((q - 14) / 8) : 14 * Mth.sin(q * 0.2F);
			return new Body(podium(who).add(0, hips + hop, 0), 180 - 90, pose, true, who == MARBLE || q > 24);
		}
		Vec3 feet = place(who, t);
		if (t < START) {
			float[] pose = t < GATE ? who == PEPPER ? HIPS.clone() : STAND.clone() : lerp(STAND, READY, smooth((t - GATE - 6) / 10));
			pose[14] += 2 * beat;
			if (t < GATE) pose[17] += 9 * beat;
			return new Body(feet.add(0, hips - (t < GATE ? 0 : 0.10F * smooth((t - GATE - 6) / 10)), 0), 90, pose, true, false);
		}
		float c = clock(t), go = smooth((c - START) / 10), p = (c - START) * (who == PEPPER ? 0.66F : 0.60F) + who, zone = inZone(who, t) ? 1 : 0;
		float[] pose = lerp(READY, stride(p, 0.4F + 0.6F * zone, 17 + 13 * zone), go);
		return new Body(feet.add(0, hips + 0.13 * Math.abs(Mth.cos(p)) * go - 0.05, 0), 90, pose, true, t >= BOTH || zone > 0 && who == PEPPER && t < METEOR + 40 || who == MARBLE && t >= TIDE + 12);
	}

	private Racers() {}
}
