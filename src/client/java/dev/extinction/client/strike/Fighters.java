package dev.extinction.client.strike;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.extinction.Extinction;
import dev.extinction.client.model.RigLoader;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import static dev.extinction.client.strike.ClientStrike.smooth;
import static dev.extinction.gleep.ClashTimeline.*;

/** The two of them: where they are at every moment of the fight, how they stand, and how they are drawn. Blocks, around the middle of the scene. */
final class Fighters {
	static final int BLUE = 0, GREEN = 1;
	private static final String[] NAMES = {"go_getter", "broccoli", "pepper", "marble"};
	/** Scale of the rig, and how high its hips are in rig blocks. */
	static final float[] SIZE = {0.5F, 0.58F, 0.5F, 0.5F}, HIPS = {30 / 16F, 34 / 16F, 31 / 16F, 31 / 16F};

	/** Everything there is to know about one of them at one moment. Yaw turns +z towards the opponent. */
	record Body(Vec3 pos, float yaw, float[] pose, boolean visible, boolean shout) {}

	// ---- poses, in degrees: arm l xyz, elbow l, arm r xyz, elbow r, leg l xz, knee l, leg r xz, knee r, chest xy, head xy, lean -----------
	private static final float[]
		FOLDED = {-30, 66, -6, -84, -18, -70, 8, -88, -4, -4, 10, -16, 5, 30, -4, 0, 4, 0, 0},
		LOOM = {8, 0, -30, -28, 8, 0, 30, -28, -10, -9, 22, 8, 9, 26, 12, 0, 8, 0, 4},
		GUARD = {-66, 16, -8, -84, -42, -12, 12, -104, -34, -5, 50, 16, 6, 34, 10, -18, -8, 16, 6},
		SCREAM = {14, 0, -36, -74, 14, 0, 36, -74, -14, -14, 30, -6, 14, 24, -6, 0, -6, 0, 0},
		FLY = {34, 0, -14, -14, 34, 0, 14, -14, 10, -3, 8, 26, 3, 20, 0, 0, -56, 0, 66},
		WINDUP = {-74, 14, 0, -24, 40, 0, 34, -112, -40, -4, 66, 24, 5, 40, 8, 36, -8, -30, 12},
		PUNCH = {28, 0, -24, -98, -92, 34, 0, 0, -48, -4, 74, 26, 4, 18, 10, -40, -8, 34, 10},
		HURT = {-64, 10, -46, -18, -58, -10, 48, -22, -62, -8, 44, -40, 9, 28, 22, 10, 26, 0, -24},
		KICK = {24, 0, -46, -52, -24, 0, 62, -48, 14, -4, 62, -98, 10, 4, -22, -34, -4, 26, -8},
		HAMMER = {-168, 24, 0, -26, -168, -24, 0, -26, -20, -5, 60, 14, 5, 60, -20, 0, 8, 0, -6},
		SLAM = {-46, 26, 0, -8, -46, -26, 0, -8, -34, -5, 50, 20, 5, 30, 34, 0, -14, 0, 16},
		CUP = {-34, -46, 0, -66, 30, 0, 18, -72, -40, -8, 58, 28, 8, 32, 12, -34, -8, 32, 6},
		BEAM = {-88, 26, 0, -4, -88, -26, 0, -4, -40, -8, 58, 30, 8, 28, 8, 0, -6, 0, 10};

	/** The other hand, the other leg. */
	private static float[] flip(float[] p) {
		return new float[] {p[4], -p[5], -p[6], p[7], p[0], -p[1], -p[2], p[3], p[11], -p[12], p[13], p[8], -p[9], p[10], p[14], -p[15], p[16], -p[17], p[18]};
	}

	private record Stance(float t, float[] pose, float blend) {}

	private static final float[] LEFT = flip(PUNCH), LEFT_BACK = flip(WINDUP);
	private static final Stance[][] STANCES = {{
		new Stance(0, FOLDED, 1), new Stance(FACE, GUARD, 9), new Stance(RUSH, FLY, 4), new Stance(MEET - 4, WINDUP, 2.5F), new Stance(MEET - 1.2F, PUNCH, 1.2F),
		new Stance(SMASH, HURT, 1.5F), new Stance(VOLLEY + 2, GUARD, 4), new Stance(VOLLEY + 7, FLY, 4), new Stance(BLINK - 2, WINDUP, 2), new Stance(BLINK + 1, flip(KICK), 1), new Stance(KICK_HIT - 3.5F, WINDUP, 2), new Stance(KICK_HIT - 1, KICK, 1.2F),
		new Stance(267, WINDUP, 1), new Stance(269, PUNCH, 1), new Stance(273, LEFT_BACK, 1), new Stance(275, LEFT, 1), new Stance(279, WINDUP, 1), new Stance(281, KICK, 1), new Stance(284, HAMMER, 1), new Stance(287.2F, SLAM, 1),
		new Stance(292, CUP, 3), new Stance(STRUGGLE + 8, BEAM, 2), new Stance(BURST, HURT, 2), new Stance(CHARGE + 1, SCREAM, 4), new Stance(DIVE - 3, FLY, 3), new Stance(FISTS - 6, WINDUP, 3), new Stance(FISTS - 1.5F, PUNCH, 1.5F),
		new Stance(SHATTER + 2, GUARD, 4), new Stance(SHATTER + 40, FLY, 2), new Stance(LAST - 7, WINDUP, 3), new Stance(LAST - 1.5F, PUNCH, 1.5F)
	}, {
		new Stance(0, LOOM, 1), new Stance(RIVAL + 14, SCREAM, 6), new Stance(FACE - 6, LOOM, 8), new Stance(RUSH, FLY, 4), new Stance(MEET - 4, WINDUP, 2.5F), new Stance(MEET - 1.2F, PUNCH, 1.2F),
		new Stance(SMASH - 6, WINDUP, 4), new Stance(SMASH - 1.2F, PUNCH, 1.4F), new Stance(SMASH + 9, LOOM, 5), new Stance(BLINK, GUARD, 3), new Stance(KICK_HIT, HURT, 1),
		new Stance(293, LOOM, 3), new Stance(STRUGGLE, WINDUP, 4), new Stance(STRUGGLE + 8, PUNCH, 2), new Stance(BURST, HURT, 2), new Stance(CHARGE, LOOM, 5), new Stance(CHARGE_RIVAL - 1, SCREAM, 4), new Stance(DIVE - 3, FLY, 3), new Stance(FISTS - 6, WINDUP, 3), new Stance(FISTS - 1.5F, PUNCH, 1.5F),
		new Stance(SHATTER + 2, GUARD, 4), new Stance(SHATTER + 40, FLY, 2), new Stance(LAST - 7, WINDUP, 3), new Stance(LAST - 1.5F, PUNCH, 1.5F)
	}};

	/** Time, place, and how they get there: 0 eases in and out, 1 is steady, 2 speeds up, 3 slows down, 4 is simply there. */
	private static final double[][][] PATHS = {{
		{0, -10, 0, 0, 1}, {RUSH, -10, 0, 0, 1}, {MEET, -1.25, 0, 0, 2}, {SMASH, -1.25, 2, 0, 0}, {ASTEROID, -32, -3, -5, 1}, {VOLLEY + 2, -33.4, -3.2, -5.4, 3},
		{241, -27, 1, -2, 2}, {246, -22, -2, 2, 0}, {251, -16.5, 3, -1.2, 0}, {BLINK, -12, 0.5, 1, 0}, {BLINK + 0.1, 4.9, 3.1, 0, 4}, {KICK_HIT, 3.7, 2.6, 0, 2},
		{266.9, 1, 3, 0, 1}, {267, -10.7, 6.8, 2.4, 4}, {270.5, -10.4, 6.7, 2.3, 1}, {272.9, -10, 6.5, 2.2, 1}, {273, 6.7, -3.9, -2.5, 4}, {276.5, 6.4, -3.8, -2.4, 1}, {278.9, 6, -3.4, -2.2, 1},
		{279, -7.7, -5.1, 3.7, 4}, {282.5, -7.3, -4.8, 3.5, 1}, {284.4, -7, -4.5, 3.4, 1}, {284.5, 0, 9.4, 0.3, 4}, {290, 0, 9.0, 0.2, 1}, {291.9, 0, 9, 0.2, 1},
		{292, -13, 2, 0, 4}, {BURST, -13, 2, 0, 1}, {CHARGE + 2, -17, 1.2, 0, 3}, {DIVE, -13, 0, 0, 0}, {SHATTER + 5, -4, 0, 0, 3}, {SHATTER + 12, -1.25, 0.4, 0, 2}, {SHATTER + 38, -1.25, 1, 0, 0}, {SHATTER + 48, -8.5, 0, 0, 3}
	}, {
		{0, 10, 0, 0, 1}, {RUSH, 10, 0, 0, 1}, {MEET, 1.25, 0, 0, 2}, {SMASH, 1.25, 2, 0, 0}, {KICK_HIT, 2, 2, 0, 0},
		{270, -9, 6, 2, 1}, {276, 5, -3, -2, 1}, {282, -6, -4, 3, 1}, {288, 0, 7, 0, 1}, {292, 0.6, -8, 0, 1}, {STRUGGLE, 13, -1, 0, 0}, {BURST, 13, -1, 0, 1}, {CHARGE + 2, 17, -0.6, 0, 3}, {DIVE, 13, 0, 0, 0},
		{SHATTER + 5, 4, 0, 0, 3}, {SHATTER + 12, 1.25, 0.2, 0, 2}, {SHATTER + 38, 1.25, 0.8, 0, 0}, {SHATTER + 48, 8.5, 0, 0, 3}
	}};
	private static final Map<String, ModelPart> MODELS = new HashMap<>();
	private static final Vec3[] REACH = new Vec3[2];

	static Vec3 place(int who, float t) {
		// Knuckle to knuckle, exactly in the middle.
		for (int hit : new int[] {FISTS, LAST}) {
			float from = hit == FISTS ? DIVE : SHATTER + 48, until = hit == FISTS ? SHATTER : 1000;
			if (t < from || t >= until) continue;
			float q = Mth.clamp((t - from) / (hit - from), 0, 1), k = q * q * q;
			return along(who, from).lerp(reach(who), k);
		}
		return along(who, t);
	}

	private static Vec3 along(int who, float t) {
		double[][] path = PATHS[who];
		int i = path.length - 1;
		while (i > 0 && t < path[i][0]) i--;
		Vec3 a = new Vec3(path[i][1], path[i][2], path[i][3]);
		if (i == path.length - 1) return a;
		double[] next = path[i + 1];
		float q = (float) Mth.clamp((t - path[i][0]) / (next[0] - path[i][0]), 0, 1);
		q = switch ((int) next[4]) {
			case 0 -> smooth(q);
			case 2 -> q * q * q;
			case 3 -> 1 - (1 - q) * (1 - q) * (1 - q);
			case 4 -> 0;
			default -> q;
		};
		return a.lerp(new Vec3(next[1], next[2], next[3]), q);
	}

	private static float[] lerp(float[] a, float[] b, float k) {
		float[] out = new float[a.length];
		for (int i = 0; i < out.length; i++) out[i] = Mth.lerp(k, a[i], b[i]);
		return out;
	}

	/** Trading blows faster than anyone can follow. */
	static boolean flurry(float t) {
		return t >= MEET + 3 && t < SMASH - 5 || t >= SHATTER + 12 && t < SHATTER + 38;
	}

	private static float[] stance(int who, float t) {
		Stance[] all = STANCES[who];
		int i = all.length - 1;
		while (i > 0 && t < all[i].t) i--;
		float[] now = all[i].pose;
		float k = smooth((t - all[i].t) / all[i].blend);
		if (i > 0 && k < 1) now = lerp(all[i - 1].pose, now, k);
		if (flurry(t)) {
			float beat = t * (who == BLUE ? 0.36F : 0.27F) + who * 0.4F, out = (float) Math.pow(Mth.sin(Mth.PI * Mth.frac(beat)), 0.55);
			boolean right = Mth.floor(beat) % 2 == 0;
			now = lerp(right ? GUARD : flip(GUARD), right ? PUNCH : LEFT, out);
		}
		// One arm, then the other.
		if (who == GREEN && t >= VOLLEY - 2 && t < BLINK) {
			float beat = (t - VOLLEY) / 3F, out = Mth.sin(Mth.PI * Mth.frac(beat));
			now = lerp(LOOM, Mth.floor(beat) % 2 == 0 ? PUNCH : LEFT, 0.25F + 0.75F * out);
		}
		return now;
	}

	static Body at(int who, float t) {
		Vec3 pos = place(who, t), d = place(1 - who, t).subtract(pos);
		// He does not see it coming.
		if (who == GREEN && t >= BLINK && t < KICK_HIT + 1) d = new Vec3(-1, 0, 0);
		float[] pose = stance(who, t).clone();
		float bob = who == BLUE ? 0.07F : 0.10F, hover = t < RUSH || t > VOLLEY && t < BLINK ? Mth.sin(t * 0.09F + who * 2) * bob : 0;
		boolean tense = t >= FISTS && t < SHATTER || t >= LAST || t >= STRUGGLE + 8 && t < BURST || t >= CHARGE && t < DIVE || who == GREEN && t > RIVAL + 14 && t < FACE - 6;
		if (tense) for (int i = 0; i < 18; i++) pose[i] += 1.6F * Mth.sin(t * 3.1F + i * 2.3F);
		boolean seen = who == GREEN || !(t >= BLINK - 1 && t < BLINK + 0.6F || t >= 266 && t < 267.4F || t >= 272 && t < 273.4F || t >= 278 && t < 279.4F || t >= 283.6F && t < 284.8F || t >= 290.5F && t < 292.5F);
		boolean shout = who == GREEN ? t >= RIVAL + 14 && t < FACE - 4 || t >= RUSH && t < VOLLEY || t >= STRUGGLE : t >= RUSH && t < MEET + 6 || t >= STRUGGLE + 6 && t < BURST || t >= CHARGE && t < SHATTER || t >= SHATTER + 38;
		return new Body(pos.add(0, hover, 0), (float) (Mth.atan2(d.x, d.z) * Mth.RAD_TO_DEG), pose, seen, shout);
	}

	// ---- drawing ------------------------------------------------------------------------------------
	/** Drawing waits until the end of the frame, so whoever is to be seen in two poses at once needs two models. */
	private static ModelPart model(int who, int slot) {
		return MODELS.computeIfAbsent(NAMES[who] + slot, n -> Minecraft.getInstance().getEntityModels().bakeLayer(RigLoader.layer(NAMES[who])));
	}

	private static void rotate(ModelPart part, float x, float y, float z) {
		part.xRot = x * Mth.DEG_TO_RAD;
		part.yRot = y * Mth.DEG_TO_RAD;
		part.zRot = z * Mth.DEG_TO_RAD;
	}

	private static ModelPart pose(int who, int slot, float[] p, boolean shout, float t, float wind) {
		ModelPart root = model(who, slot), body = root.getChild("main").getChild("body"), chest = body.getChild("chest"), head = chest.getChild("neck").getChild("head");
		rotate(chest, p[14], p[15], 0);
		rotate(head, p[16], p[17], 0);
		for (int i = 0; i < 2; i++) {
			String n = i == 0 ? "_l" : "_r";
			ModelPart arm = chest.getChild("arm" + n), leg = body.getChild("leg" + n);
			rotate(arm, p[i * 4], p[i * 4 + 1], p[i * 4 + 2]);
			rotate(arm.getChild("fore" + n), p[i * 4 + 3], 0, 0);
			rotate(leg, p[8 + i * 3], 0, p[9 + i * 3]);
			rotate(leg.getChild("shin" + n), p[10 + i * 3], 0, 0);
			leg.getChild("shin" + n).getChild("foot" + n).xRot = 0.45F;
		}
		head.getChild("maw").visible = shout;
		// Hair in a wind that is not there.
		for (int i = 0; head.hasChild("lock" + i); i++) {
			ModelPart lock = head.getChild("lock" + i);
			var rest = lock.getInitialPose();
			lock.xRot = rest.xRot() + (0.03F + 0.05F * wind) * Mth.sin(t * (0.25F + 0.9F * wind) + i * 1.7F) + 0.10F * wind;
			lock.zRot = rest.zRot() * (1 - 0.18F * wind) + (0.03F + 0.05F * wind) * Mth.cos(t * (0.21F + 0.8F * wind) + i * 2.1F);
		}
		chain(body, "tail", t, wind);
		chain(head, "pony", t, wind);
		if (body.hasChild("sash")) body.getChild("sash").xRot = -0.2F - 0.5F * wind + 0.15F * Mth.sin(t * (0.2F + 0.6F * wind));
		return root;
	}

	/** Tails and long hair: a wave runs down them, and speed pulls them straight. */
	private static void chain(ModelPart from, String name, float t, float wind) {
		for (int i = 0; from.hasChild(name + i); i++) {
			from = from.getChild(name + i);
			var rest = from.getInitialPose();
			from.xRot = rest.xRot() * (i == 0 && name.equals("pony") ? 1 + 0.5F * wind : 1 - 0.6F * wind) + (0.05F + 0.07F * wind) * Mth.sin(t * (0.2F + 0.55F * wind) - i * 0.9F);
			from.yRot = (0.07F + 0.09F * wind) * Mth.sin(t * (0.14F + 0.42F * wind) - i * 0.8F);
		}
	}

	private static void stand(PoseStack pose, int who, float yaw, float lean) {
		pose.rotateDegrees(Axis.YP, yaw);
		pose.rotateDegrees(Axis.XP, lean);
		pose.scale(SIZE[who], SIZE[who], SIZE[who]);
		pose.translate(0, -HIPS[who], 0);
		// Rigs are built upside down, feet at y = 24 pixels, looking at -z.
		pose.rotateDegrees(Axis.YP, 180);
		pose.scale(-1, -1, 1);
		pose.translate(0, -1.5F, 0);
	}

	/** Where they have to hang for the right fist to end up at the origin. */
	private static Vec3 reach(int who) {
		if (REACH[who] == null) REACH[who] = fist(who, PUNCH, who == BLUE ? 90 : -90, true).scale(-1);
		return REACH[who];
	}

	/** From the hips to the knuckles. */
	private static Vec3 fist(int who, float[] p, float yaw, boolean right) {
		String n = right ? "_r" : "_l";
		ModelPart root = pose(who, 9, p, false, 0, 0), body = root.getChild("main").getChild("body"), arm = body.getChild("chest").getChild("arm" + n);
		PoseStack pose = new PoseStack();
		stand(pose, who, yaw, p[18]);
		for (ModelPart part : new ModelPart[] {root.getChild("main"), body, body.getChild("chest"), arm, arm.getChild("fore" + n), arm.getChild("fore" + n).getChild("fist" + n)}) part.translateAndRotate(pose);
		Vector3f v = pose.last().pose().transformPosition(new Vector3f(0, (who == GREEN ? 9 : 6) / 16F, 0));
		return new Vec3(v.x, v.y, v.z);
	}

	static Vec3 fist(int who, Body b, boolean right) {
		return b.pos.add(fist(who, b.pose, b.yaw, right));
	}

	/** Ink leaves nothing but the outline. */
	static void draw(SubmitNodeCollector out, PoseStack pose, int who, int slot, Body b, float t, float wind, boolean ink) {
		if (!b.visible) return;
		pose.pushPose();
		pose.translate(b.pos);
		stand(pose, who, b.yaw, b.pose[18]);
		ModelPart root = pose(who, slot, b.pose, b.shout, t, wind);
		Identifier skin = Extinction.id("textures/entity/" + NAMES[who] + ".png");
		out.submitModelPart(root, pose, RenderTypes.entityCutout(skin), 0xF000F0, OverlayTexture.NO_OVERLAY, null, ink ? 0xFF000000 : -1);
		if (!ink) out.order(1).submitModelPart(root, pose, RenderTypes.eyes(Extinction.id("textures/entity/" + NAMES[who] + "_glow.png")), 0xF000F0, OverlayTexture.NO_OVERLAY, null);
		pose.popPose();
	}

	private Fighters() {}
}
