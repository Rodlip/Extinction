package dev.extinction.client.strike;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.extinction.Extinction;
import dev.extinction.ModItems;
import dev.extinction.client.model.RigLoader;
import dev.extinction.entity.boss.LastOwner;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

import static dev.extinction.client.strike.ClientStrike.smooth;
import static dev.extinction.client.strike.StrikeVisuals.paint;
import static dev.extinction.client.strike.StrikeVisuals.rgba;

/** Bloodmoon: worn on the hip with a hand on the hilt, drawn for every cut, and put away again. */
public final class ClientBlade {
	/** Ticks: thumb on the guard, the cut itself, the follow-through, and the drift into the guard for the next one. */
	private static final float DRAW = 1.2F, CUT = 3.4F, FOLLOW = 4.8F, READY = 10.5F;
	/** Once the attack has recharged the blade waits this long, 0.3 seconds, then turns for the scabbard and slides home. */
	private static final float PATIENCE = 6, TURN = 3.4F, SLIDE = 4.2F;
	/** How far the blade is out of the scabbard when the hand lets it take over, as a share of its length. */
	static final float REACH = 0.36F;
	private static final float LENGTH = 40 / 16F;
	/** The right hand on the hilt, and on it with the blade partly out. Pitch and yaw; mirrored for the left-handed. */
	static final float HILT_X = -1.02F, HILT_Y = -1.22F, OUT_X = -1.30F, OUT_Y = -0.74F;

	/** Where the blade is: in the hand, turned and rolled there, or this far out of its scabbard. */
	record Blade(boolean drawn, float slid, float turn, float roll) {
		static final Blade HOME = new Blade(false, 0, 0, 0);
	}

	/** Where the arm points, right and up of straight ahead in radians, and how the blade sits in the fist. */
	private record Pose(float yaw, float pitch, float roll, float turn) {
		Pose to(Pose o, float k) {
			// The wrist turns the short way round.
			return new Pose(Mth.lerp(k, this.yaw, o.yaw), Mth.lerp(k, this.pitch, o.pitch), Mth.rotLerp(k, this.roll, o.roll), Mth.lerp(k, this.turn, o.turn));
		}

		float x() {
			return -Mth.HALF_PI - this.pitch;
		}
	}

	/** A cut from one corner to another, for a right hand. */
	private record Stroke(float yaw0, float pitch0, float yaw1, float pitch1) {
		/** The edge always leads: down is 0, right -90, up 180. */
		float roll() {
			return -90 - (float) (Mth.atan2(this.pitch1 - this.pitch0, this.yaw1 - this.yaw0) * Mth.RAD_TO_DEG);
		}

		/** The blade lags behind the hand at first and overtakes it at the end. */
		Pose at(float w) {
			return new Pose(Mth.lerp(w, this.yaw0, this.yaw1), Mth.lerp(w, this.pitch0, this.pitch1), this.roll(), -90 + Mth.lerp(w, 46, -16));
		}
	}

	private static final Stroke[] STROKES = {
		// Out of the scabbard and up to the right.
		new Stroke(-1.25F, -0.60F, 1.02F, 0.74F),
		// From over the left shoulder down to the right.
		new Stroke(-0.98F, 0.82F, 1.05F, -0.74F),
		// From over the right shoulder down to the left.
		new Stroke(0.98F, 0.86F, -1.15F, -0.66F),
		// Flat, right to left.
		new Stroke(1.32F, 0.10F, -1.22F, -0.05F)
	};
	/** Point towards the mouth of the scabbard. */
	private static final Pose HOMEWARD = new Pose(OUT_Y, -Mth.HALF_PI - OUT_X, 0, 78);

	/** Between two cuts of someone who does not say what comes next: blade out in front. */
	private static final Pose WAITING = new Pose(0.12F, -0.42F, 0, -48);

	private static final class Attack {
		int start;
		final int stroke, next;
		/** Ticks the blade is held back before the cut, for all to see. Players do not wait. */
		final int wait;
		/** Straight out of the scabbard, or from wherever the blade was. */
		final boolean draws;
		final @Nullable Pose from;
		/** Ticks until the attack is ready again. */
		final float recharge;
		boolean sliding, home;

		Attack(int start, int stroke, int next, int wait, @Nullable Pose from, float recharge) {
			this.wait = wait;
			this.start = start;
			this.stroke = stroke;
			this.next = next;
			this.from = from;
			this.draws = from == null;
			this.recharge = recharge;
		}

		float begins() {
			return this.draws ? Math.max(DRAW, this.wait) : this.wait;
		}

		/** When it gives up waiting for another attack. */
		float leaves() {
			return Math.max(this.recharge + PATIENCE, this.begins() + FOLLOW);
		}

		float slides() {
			return this.leaves() + TURN;
		}

		float ends() {
			return this.slides() + SLIDE;
		}

		/** How far through the cut, with the speed in the middle of it. */
		float through(float t) {
			return smooth((t - this.begins()) / CUT);
		}

		Pose pose(float t) {
			float u = t - this.begins();
			Pose p = STROKES[this.stroke].at(this.through(t) + 0.10F * smooth((u - CUT) / (FOLLOW - CUT)));
			if (this.from != null) p = this.wait == 0 ? this.from.to(p, smooth(u / 1.4F)) : this.from.to(p, smooth(t / (this.wait * 0.6F)));
			// Already on its way to where the next cut starts, whichever that will be.
			Pose guard = this.next < 0 ? WAITING : STROKES[this.next].at(0);
			float sway = 0.03F * Mth.sin(t * 0.16F);
			p = p.to(new Pose(guard.yaw, guard.pitch + sway, guard.roll, guard.turn), smooth((u - FOLLOW) / (READY - FOLLOW)));
			return p.to(HOMEWARD, smooth((t - this.leaves()) / TURN));
		}
	}

	private static final class Drop {
		Vec3 at, before;
		double fall;
		int age;

		Drop(Vec3 at) {
			this.at = this.before = at;
		}
	}

	private record Stain(Vec3 at, float size, float turn, int born) {}

	private record Seen(Vec3[] wet, boolean drawn, long time) {}

	private static final Map<Integer, Attack> ATTACKS = new HashMap<>();
	private static final Map<Integer, Float> LAST = new HashMap<>();
	private static final Map<Integer, Integer> CODES = new HashMap<>();
	private static final Map<Integer, Seen> SEEN = new HashMap<>();
	private static final List<Drop> DROPS = new ArrayList<>();
	private static final List<Stain> STAINS = new ArrayList<>();
	private static final Map<String, ModelPart> MODELS = new HashMap<>();
	private static int clock;

	static void clear() {
		ATTACKS.clear();
		LAST.clear();
		CODES.clear();
		SEEN.clear();
		DROPS.clear();
		STAINS.clear();
	}

	/** For tests. */
	public static int drops() {
		return DROPS.size();
	}

	public static int stains() {
		return STAINS.size();
	}

	public static boolean isDrawn(int entityId) {
		return blade(entityId, 0, 1).drawn;
	}

	/** Which of the cuts was struck last, or -1. */
	public static int stroke(int entityId) {
		Attack a = ATTACKS.get(entityId);
		return a == null ? -1 : a.stroke;
	}

	public static int strokes() {
		return STROKES.length;
	}

	public static boolean carries(ArmedEntityRenderState state) {
		return state instanceof AvatarRenderState && state.getMainHandItemStack().is(ModItems.BLOODMOON);
	}

	// ---- timing ------------------------------------------------------------------------------------
	private static float since(Attack a, float partial) {
		return clock - a.start + partial;
	}

	static Blade blade(int id, float partial, float s) {
		Blade combo = ClientCombo.blade(id, partial, s);
		if (combo != null) return combo;
		Attack a = ATTACKS.get(id);
		if (a == null) return Blade.HOME;
		float t = since(a, partial);
		if (t >= a.ends()) return Blade.HOME;
		if (a.draws && t < a.begins()) return new Blade(false, REACH * smooth(t / a.begins()), 0, 0);
		if (t >= a.slides()) return new Blade(false, REACH * (1 - smooth((t - a.slides()) / (SLIDE - 0.4F))), 0, 0);
		Pose p = a.pose(t);
		return new Blade(true, 0, p.turn, p.roll * s);
	}

	/** Who can carry it at all. */
	private static boolean person(Entity e) {
		return e instanceof Avatar || e instanceof LastOwner;
	}

	/** The last owner's cuts are decided by the server, wind-up included. */
	private static void follow(LastOwner who) {
		int id = who.getId(), code = who.cutCode();
		Integer seen = CODES.put(id, code);
		if (seen == null || seen == code) return;
		Attack old = ATTACKS.get(id);
		float t = old == null ? 999 : since(old, 0);
		boolean out = old != null && t < old.slides() && !(old.draws && t < old.begins());
		int stroke = LastOwner.stroke(code), wait = LastOwner.windup(code);
		if (stroke == LastOwner.SHEATHE) {
			if (out && t < old.leaves()) old.start = clock - (int) Math.ceil(old.leaves());
		} else ATTACKS.put(id, new Attack(clock, stroke, -1, wait, out ? old.pose(t) : null, wait + 60));
	}

	private static void attack(ClientLevel level, Avatar who) {
		int id = who.getId();
		RandomSource r = level.getRandom();
		Attack old = ATTACKS.get(id);
		float t = old == null ? 999 : since(old, 0);
		// Still in the middle of the last one: holding the button on a block, say.
		if (t < (old == null ? 0 : old.begins()) + CUT * 0.8F) return;
		boolean out = old != null && t < old.slides();
		int stroke = out ? old.next : 0, next = (stroke + 1 + r.nextInt(STROKES.length - 1)) % STROKES.length;
		ATTACKS.put(id, new Attack(clock, stroke, next, 0, out ? old.pose(t) : null, who instanceof Player p ? p.getCurrentItemAttackStrengthDelay() : 11.1F));
		level.playLocalSound(who.getX(), who.getY() + 1, who.getZ(), dev.extinction.ModSounds.SLASH, SoundSource.PLAYERS, 0.55F, 0.98F + 0.05F * stroke + r.nextFloat() * 0.14F, false);
	}

	// ---- the body ----------------------------------------------------------------------------------
	/** No vanilla chop with this one; everything happens in carry. */
	public static boolean replacesSwing(HumanoidRenderState state) {
		return carries(state) && state.currentSwing != null && state.currentSwing.hand() == InteractionHand.MAIN_HAND;
	}

	static void carry(HumanoidModel<?> m, AvatarRenderState state) {
		if (!carries(state) || state.isUsingItem || state.isVisuallySwimming || state.isFallFlying || ClientCombo.busy(state.id)) return;
		boolean right = state.mainArm == HumanoidArm.RIGHT;
		float s = right ? 1 : -1, partial = Mth.frac(state.ageInTicks), breath = Mth.sin(state.ageInTicks * 0.07F) * 0.02F;
		ModelPart arm = right ? m.rightArm : m.leftArm, off = right ? m.leftArm : m.rightArm;
		steady(off, s);
		off.xRot += breath;
		float x = HILT_X + breath, y = HILT_Y;
		Attack a = ATTACKS.get(state.id);
		float t = a == null ? 999 : since(a, partial);
		if (a != null && t < a.ends()) {
			Pose p = a.pose(a.draws ? Math.max(t, a.begins()) : t);
			float ready = a.draws ? smooth(t / a.begins()) : 1, in = smooth((t - a.slides()) / (SLIDE - 0.4F));
			x = Mth.lerp(in, Mth.lerp(ready, x, p.x()), x);
			y = Mth.lerp(in, Mth.lerp(ready, y, p.yaw), y);
			// Shoulders follow the hand, and the weight goes into the low cuts.
			float body = ready * (1 - smooth((t - a.leaves()) / TURN));
			twist(m, s * p.yaw * 0.42F * body, state.ageScale);
			m.body.zRot = s * -0.05F * p.yaw * body;
		}
		arm.xRot = x;
		arm.yRot = s * y;
		arm.zRot = 0;
	}

	/** The other hand on the mouth of the scabbard. */
	static void steady(ModelPart off, float s) {
		off.xRot = 0.10F;
		off.yRot = s * 0.2F;
		off.zRot = s * -0.13F;
	}

	/** The whole upper body goes with the cut, shoulders and all. */
	static void twist(HumanoidModel<?> m, float twist, float scale) {
		m.body.yRot = twist;
		m.rightArm.z = Mth.sin(twist) * 5 * scale;
		m.rightArm.x = -Mth.cos(twist) * 5 * scale;
		m.leftArm.z = -Mth.sin(twist) * 5 * scale;
		m.leftArm.x = Mth.cos(twist) * 5 * scale;
	}

	// ---- drawing it --------------------------------------------------------------------------------
	static void part(OrderedSubmitNodeCollector out, PoseStack pose, String name, int light) {
		out.submitModelPart(MODELS.computeIfAbsent(name, n -> Minecraft.getInstance().getEntityModels().bakeLayer(RigLoader.layer(n))), pose, RenderTypes.entityCutout(Extinction.id("textures/entity/" + name + ".png")), light, OverlayTexture.NO_OVERLAY, null);
	}

	/** Scabbard on the hip, and the sword in it or in the hand. Replaces the item on everyone who walks upright. */
	public static final class Layer extends RenderLayer<AvatarRenderState, PlayerModel> {
		public Layer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
			super(parent);
		}

		@Override
		public void submit(PoseStack pose, SubmitNodeCollector out, int light, AvatarRenderState state, float yRot, float xRot) {
			if (!carries(state) || state.isInvisible) return;
			float s = state.mainArm == HumanoidArm.RIGHT ? 1 : -1;
			Blade b = blade(state.id, Mth.frac(state.ageInTicks), s);
			PlayerModel m = this.getParentModel();
			m.setupAnim(state);
			pose.pushPose();
			m.root().translateAndRotate(pose);
			m.body.translateAndRotate(pose);
			// The mouth sits on the belt; from there it slopes down and back.
			pose.translate(s * 5.1F / 16, 10.2F / 16, -0.6F / 16);
			pose.rotateDegrees(Axis.YP, s * 9);
			pose.rotateDegrees(Axis.XP, -116);
			pose.rotateDegrees(Axis.YP, 180);
			pose.scale(0.5F, 0.5F, 0.5F);
			pose.translate(0, 10 / 16F, 0);
			part(out, pose, "saya", light);
			if (!b.drawn) {
				see(state, pose, false, 30, 40, 50);
				pose.translate(0, b.slid * LENGTH, 0);
				part(out, pose, "katana", light);
			}
			pose.popPose();
			if (!b.drawn) return;
			pose.pushPose();
			m.translateToHand(state, state.mainArm, pose);
			pose.rotateDegrees(Axis.XP, -90);
			pose.rotateDegrees(Axis.YP, 180);
			pose.translate(s / 16, 0.01F, -0.52F);
			pose.rotateDegrees(Axis.ZP, b.roll);
			pose.rotateDegrees(Axis.XP, b.turn + 180);
			pose.scale(0.5F, 0.5F, 0.5F);
			see(state, pose, true, 18, 30, 40, 48);
			part(out, pose, "katana", light);
			pose.popPose();
		}
	}

	/** Remembers where the wet parts really are, so the blood comes from there. */
	private static void see(AvatarRenderState state, PoseStack pose, boolean drawn, float... along) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return;
		Vec3 eye = mc.gameRenderer.mainCamera().position();
		Vec3[] wet = new Vec3[along.length];
		for (int i = 0; i < wet.length; i++) {
			Vector3f v = pose.last().pose().transformPosition(new Vector3f(0, -along[i] / 16, 0));
			wet[i] = eye.add(v.x, v.y, v.z);
			// The little figure in the inventory is somewhere else entirely.
			if (wet[i].distanceToSqr(state.x, state.y + 1, state.z) > 16) return;
		}
		SEEN.put(state.id, new Seen(wet, drawn, mc.level.getGameTime()));
	}

	/** First person: hilt and scabbard low on the left, your hands on both; cuts go right across the view. */
	public static void firstPerson(PoseStack pose, SubmitNodeCollector out, int light, float lowered, HumanoidArm arm, float partial) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		int id = mc.player.getId();
		float s = arm == HumanoidArm.RIGHT ? 1 : -1;
		Attack a = ClientCombo.busy(id) ? null : ATTACKS.get(id);
		float t = a == null ? 999 : since(a, partial);
		if (a != null && t >= a.ends()) a = null;
		// Other weapons dip out of sight while they recharge. This one has better things to do.
		if (a != null) lowered = 0;
		Blade b = a == null ? Blade.HOME : blade(id, partial, s);
		float busy = a == null ? 0 : smooth(t / DRAW) * (a.draws ? 1 : 0) + (a.draws ? 0 : 1);
		if (a != null) busy *= 1 - smooth((t - a.leaves() - 1) / (TURN + 1));
		// The pose we are given already carries the camera with it; hands are placed relative to that.
		org.joml.Matrix4f view = new org.joml.Matrix4f(pose.last().pose()).invert();
		Vec3 hilt = new Vec3(s * (-0.26F - 0.12F * busy), -0.36F - 0.16F * busy - 0.7F * lowered, -0.92F);
		pose.pushPose();
		pose.translate(hilt.x, hilt.y, hilt.z);
		pose.rotateDegrees(Axis.YP, s * 34);
		pose.rotateDegrees(Axis.ZP, s * -68);
		pose.rotateDegrees(Axis.XP, -14);
		pose.rotateDegrees(Axis.YP, s * 60);
		pose.scale(0.5F, 0.5F, 0.5F);
		part(out, pose, "saya", light);
		// Where the two hands go, in the space of the view.
		Vec3 mouth = spot(view, pose, 0, -12, 0), grip = null;
		if (!b.drawn()) {
			pose.translate(0, b.slid() * LENGTH, 0);
			part(out, pose, "katana", light);
			grip = spot(view, pose, 0, 1, 0);
		}
		pose.popPose();
		if (b.drawn()) {
			Pose p = a.pose(t);
			// The hand rides a shallow arc in front of the chest while the blade reaches out along it.
			float home = smooth((t - a.leaves()) / TURN);
			Vec3 at = new Vec3(s * (0.10 + Math.sin(p.yaw) * 0.44), -0.25 + p.pitch * (p.pitch > 0 ? 0.24 : 0.10) - 0.03 * Math.abs(p.yaw), -0.80 - 0.10 * Math.cos(p.yaw)).lerp(hilt.add(s * 0.16, 0.10, 0.06), home);
			pose.pushPose();
			pose.translate(at.x, at.y - 0.7 * lowered, at.z);
			pose.rotateDegrees(Axis.YP, s * -Mth.RAD_TO_DEG * p.yaw * 0.88F);
			pose.rotateDegrees(Axis.XP, -90 + Mth.RAD_TO_DEG * p.pitch * (p.pitch > 0 ? 0.80F : 0.40F) + 24);
			pose.rotateDegrees(Axis.YP, s * p.roll);
			pose.rotateDegrees(Axis.XP, 180 + (p.turn + 90) * (1 - home) + 100 * home);
			pose.scale(0.5F, 0.5F, 0.5F);
			part(out, pose, "katana", light);
			grip = spot(view, pose, 0, 1, 0);
			pose.popPose();
		}
		// Elbows out of sight below: the right one to the right, the left one to the left.
		reach(pose, out, light, arm, grip, new Vec3(s * (0.62 + 0.10 * busy), -1.02 - 0.7 * lowered, -0.10), s);
		reach(pose, out, light, arm.getOpposite(), mouth, new Vec3(s * -0.72, -1.05 - 0.7 * lowered, -0.25), -s);
	}

	private static Vec3 spot(org.joml.Matrix4f view, PoseStack pose, float x, float y, float z) {
		Vector3f v = view.transformPosition(pose.last().pose().transformPosition(new Vector3f(x / 16, y / 16, z / 16)));
		return new Vec3(v.x, v.y, v.z);
	}

	/** Lays an arm from the elbow to the thing it holds, palm around it. */
	private static void reach(PoseStack pose, SubmitNodeCollector out, int light, HumanoidArm arm, Vec3 hold, Vec3 elbow, float side) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.player.isInvisible() || !(mc.getEntityRenderDispatcher().getRenderer(mc.player) instanceof net.minecraft.client.renderer.entity.player.AvatarRenderer<?> body)) return;
		Vec3 d = elbow.subtract(hold).normalize();
		pose.pushPose();
		pose.translate(hold.x, hold.y, hold.z);
		// In the model the shoulder is at the top, which is minus y.
		pose.rotate(new org.joml.Quaternionf().rotationTo(0, -1, 0, (float) d.x, (float) d.y, (float) d.z));
		pose.scale(0.86F, 0.86F, 0.86F);
		pose.translate(side * 6 / 16F, -11 / 16F, 0);
		// The game only gets this ready for an empty hand, so ask the body itself.
		var skin = mc.player.getSkin().body().texturePath();
		if (arm == HumanoidArm.RIGHT) body.renderRightHand(pose, out, light, skin, mc.player.isModelPartShown(net.minecraft.world.entity.player.PlayerModelPart.RIGHT_SLEEVE));
		else body.renderLeftHand(pose, out, light, skin, mc.player.isModelPartShown(net.minecraft.world.entity.player.PlayerModelPart.LEFT_SLEEVE));
		pose.popPose();
	}

	// ---- blood --------------------------------------------------------------------------------------
	static void tick(Minecraft mc) {
		ClientLevel level = mc.level;
		clock++;
		RandomSource r = level.getRandom();
		for (Entity e : level.entitiesForRendering()) {
			if (!(e instanceof LivingEntity a) || !person(e)) continue;
			int id = a.getId();
			float now = a.getSwingAnimation(1), last = LAST.getOrDefault(id, 0F);
			LAST.put(id, now);
			if (!a.getMainHandItem().is(ModItems.BLOODMOON)) {
				ATTACKS.remove(id);
				continue;
			}
			if (ClientCombo.busy(id)) ATTACKS.remove(id);
			else if (a instanceof LastOwner owner) follow(owner);
			else if (now > 0 && (last <= 0 || now < last)) attack(level, (Avatar) a);
			Attack attack = ATTACKS.get(id);
			if (attack != null) {
				float t = since(attack, 0);
				if (t >= attack.slides() && !attack.sliding) {
					attack.sliding = true;
					level.playLocalSound(a.getX(), a.getY() + 1, a.getZ(), dev.extinction.ModSounds.SHEATHE, SoundSource.PLAYERS, 0.28F, 1.6F, false);
				}
				if (t >= attack.ends() && !attack.home) {
					attack.home = true;
					level.playLocalSound(a.getX(), a.getY() + 1, a.getZ(), SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.PLAYERS, 0.22F, 1.9F, false);
				}
			}
			boolean drawn = blade(id, 0, 1).drawn;
			// Runs freely off the bare blade, and only seeps from the scabbard.
			if (a.isInvisible() || a.isInWater() || ClientCombo.busy(id) || r.nextInt(drawn ? 1 : 16) != 0) continue;
			if (a.distanceToSqr(mc.gameRenderer.mainCamera().position()) > 48 * 48) continue;
			Seen seen = SEEN.get(id);
			Vec3 at;
			if (seen != null && seen.drawn == drawn && level.getGameTime() - seen.time <= 2) {
				int i = r.nextInt(seen.wet.length - 1);
				at = seen.wet[i].lerp(seen.wet[i + 1], r.nextFloat());
			} else if (drawn) continue;
			else {
				// Not drawn, as with your own body in first person: about where the tip of the scabbard would be.
				Vec3 behind = Vec3.directionFromRotation(0, a.yBodyRot).scale(-0.5 - r.nextDouble() * 0.6), side = Vec3.directionFromRotation(0, a.yBodyRot + (a.getMainArm() == HumanoidArm.RIGHT ? -90 : 90)).scale(0.36);
				at = a.position().add(behind).add(side).add(0, 0.45, 0);
			}
			DROPS.add(new Drop(at));
		}
		DROPS.removeIf(d -> {
			d.before = d.at;
			// Hangs on for a moment first.
			if (++d.age > 3) d.fall = Math.min(1.2, d.fall + 0.05);
			Vec3 next = d.at.add(0, -d.fall, 0);
			BlockHitResult hit = level.clip(new ClipContext(d.at, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, net.minecraft.world.phys.shapes.CollisionContext.empty()));
			if (hit.getType() == HitResult.Type.MISS) {
				d.at = next;
				return d.age > 80;
			}
			if (!level.getFluidState(hit.getBlockPos()).isEmpty()) return true;
			if (STAINS.size() > 220) STAINS.removeFirst();
			STAINS.add(new Stain(hit.getLocation().add(0, 0.006 + 0.0002 * (clock % 20), 0), 0.045F + r.nextFloat() * 0.075F, r.nextFloat() * 6.3F, clock));
			if (r.nextInt(3) == 0) level.playLocalSound(d.at.x, d.at.y, d.at.z, SoundEvents.POINTED_DRIPSTONE_DRIP_WATER, SoundSource.PLAYERS, 0.10F, 0.6F + r.nextFloat() * 0.2F, false);
			return true;
		});
		STAINS.removeIf(s -> clock - s.born > 200 || clock % 10 == 0 && level.getBlockState(BlockPos.containing(s.at.x, s.at.y - 0.05, s.at.z)).isAir());
		if (clock % 200 == 0) {
			SEEN.values().removeIf(s -> level.getGameTime() - s.time > 200);
			LAST.keySet().removeIf(id -> level.getEntity(id) == null);
			CODES.keySet().removeIf(id -> level.getEntity(id) == null);
			ATTACKS.keySet().removeIf(id -> level.getEntity(id) == null);
		}
	}

	private static float light(ClientLevel level, Vec3 at) {
		return 0.22F + 0.78F * level.getMaxLocalRawBrightness(BlockPos.containing(at.x, at.y + 0.1, at.z)) / 15F;
	}

	static void render(SubmitNodeCollector out, PoseStack pose, Vec3 eye, float partial) {
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null) return;
		trails(out, pose, level, eye, partial);
		if (DROPS.isEmpty() && STAINS.isEmpty()) return;
		paint(out, pose, pen -> {
			for (Stain s : STAINS) {
				float age = clock - s.born + partial, grow = smooth(age / 4), fade = 1 - smooth((age - 140) / 60), l = light(level, s.at), dry = smooth(age / 120);
				float[] c = rgba((0.50F - 0.26F * dry) * l, 0.01F * l, 0.03F * l, 0.92F * fade);
				float x = (float) (s.at.x - eye.x), y = (float) (s.at.y - eye.y), z = (float) (s.at.z - eye.z), a = s.size * grow;
				// Pixels, not circles: a square, a smaller one off its corner, and a speck.
				square(pen, x, y, z, a, c);
				square(pen, x + Mth.cos(s.turn) * a * 1.25F, y, z + Mth.sin(s.turn) * a * 1.25F, a * 0.5F, c);
				square(pen, x + Mth.cos(s.turn * 2.3F) * a * 2.2F, y, z + Mth.sin(s.turn * 2.3F) * a * 2.2F, a * 0.26F, c);
			}
			for (Drop d : DROPS) {
				Vec3 at = d.before.lerp(d.at, partial).subtract(eye);
				float l = light(level, d.at), w = 0.016F, h = 0.022F + 0.05F * (float) Math.min(1, d.fall * 2.4) + 0.008F * Math.min(3, d.age);
				Vec3 side = new Vec3(-at.z, 0, at.x).normalize().scale(w);
				float x = (float) at.x, y = (float) at.y, z = (float) at.z, sx = (float) side.x, sz = (float) side.z;
				pen.quad(new float[] {x - sx, y, z - sz}, new float[] {x + sx, y, z + sz}, new float[] {x + sx, y + h, z + sz}, new float[] {x - sx, y + h, z - sz}, rgba(0.62F * l, 0.02F * l, 0.05F * l, 1), rgba(0.36F * l, 0, 0.02F * l, 1));
			}
		});
	}

	/** The cut itself: a red sickle along the path of the blade that opens with it and thins out behind it. */
	private static void trails(SubmitNodeCollector out, PoseStack pose, ClientLevel level, Vec3 eye, float partial) {
		Minecraft mc = Minecraft.getInstance();
		for (var entry : ATTACKS.entrySet()) {
			Attack attack = entry.getValue();
			float t = since(attack, partial), u = t - attack.begins();
			if (u < 0 || u > CUT + 3 || !(level.getEntity(entry.getKey()) instanceof LivingEntity a) || ClientCombo.busy(a.getId())) continue;
			boolean mine = a == mc.player && mc.options.getCameraType().isFirstPerson();
			float s = a.getMainArm() == HumanoidArm.RIGHT ? 1 : -1, to = attack.through(t), from = smooth((u - 1.5F) / (CUT + 1.2F)), yaw = mine ? a.getViewYRot(partial) : a.yBodyRot, tilt = mine ? a.getViewXRot(partial) : 0;
			if (to - from < 0.01F) continue;
			Stroke stroke = STROKES[attack.stroke];
			Vec3 at = a.getPosition(partial).add(0, mine ? a.getEyeHeight() - 0.22 : 1.22, 0).subtract(eye);
			Vec3 ahead = Vec3.directionFromRotation(tilt, yaw), side = Vec3.directionFromRotation(0, yaw + 90).scale(s), above = side.cross(ahead).normalize().scale(s);
			Vec3 path = side.scale(stroke.yaw1 - stroke.yaw0).add(above.scale(stroke.pitch1 - stroke.pitch0)).normalize(), face = path.cross(ahead).normalize();
			paint(out, pose, pen -> {
				int n = 26;
				float r = 2.5F;
				for (int k = 0; k < n; k++) {
					float[][] p = new float[8][];
					for (int e = 0; e < 2; e++) {
						float w = Mth.lerp((k + e) / (float) n, from, to), b = Mth.lerp(w, stroke.yaw0, stroke.yaw1) * 1.05F, h = Mth.lerp(w, stroke.pitch0, stroke.pitch1) * 0.95F;
						float thick = 0.64F * Mth.sin(Mth.PI * Mth.clamp(w * 0.94F + 0.03F, 0, 1)) * Mth.clamp(1.1F - (to - w) * 0.9F, 0.12F, 1);
						Vec3 rim = ahead.scale(Math.cos(b) * Math.cos(h)).add(side.scale(Math.sin(b) * Math.cos(h))).add(above.scale(Math.sin(h)));
						// A sliver nearer to whoever is looking, so the bright line stays on top.
						Vec3 near = at.add(rim.scale(r)).normalize().scale(-0.012);
						// From behind the blade a flat sickle would be a hairline, so there it is turned to face the eye.
						Vec3 in = mine ? face.scale(0.42) : rim.scale(-1);
						p[e * 4] = point(at.add(rim.scale(r)));
						p[e * 4 + 1] = point(at.add(rim.scale(r)).add(in.scale(thick)));
						p[e * 4 + 2] = point(at.add(rim.scale(r)).add(in.scale(thick * 0.22)).add(near));
						p[e * 4 + 3] = point(at.add(rim.scale(r)).add(in.scale(thick * 0.48)).add(near));
					}
					pen.quad(p[0], p[4], p[5], p[1], rgba(0.10F, 0, 0.02F, 0.88F), rgba(0.78F, 0.02F, 0.07F, 0.85F));
					pen.quad(p[2], p[6], p[7], p[3], rgba(1, 0.45F, 0.45F, 0.9F), rgba(1, 0.2F, 0.24F, 0.8F));
				}
			});
		}
	}

	private static float[] point(Vec3 v) {
		return new float[] {(float) v.x, (float) v.y, (float) v.z};
	}

	private static void square(StrikeVisuals.Pen pen, float x, float y, float z, float a, float[] c) {
		pen.quad(new float[] {x - a, y, z - a}, new float[] {x - a, y, z + a}, new float[] {x + a, y, z + a}, new float[] {x + a, y, z - a}, c, c);
	}

	private ClientBlade() {}
}
