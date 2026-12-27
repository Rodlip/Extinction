package dev.extinction.client.strike;

import dev.extinction.strike.StrikePayload;
import dev.extinction.strike.StrikeTimeline;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Client bookkeeping for casts: timing, particles, screen shake and the caster's cinematic. */
public final class ClientStrikes {
	private static final List<ClientStrike> ACTIVE = new ArrayList<>();
	private static @Nullable CameraType savedCamera;
	private static boolean skipped;
	private static float shake, shakeOld;

	public static List<ClientStrike> active() {
		return ACTIVE;
	}

	public static void receive(StrikePayload p) {
		if (p.age() < 0) {
			ACTIVE.removeIf(s -> s.id == p.id());
			return;
		}
		for (ClientStrike s : ACTIVE) {
			if (s.id == p.id()) {
				s.target = p.target();
				s.age = p.age();
				return;
			}
		}
		ACTIVE.add(new ClientStrike(p));
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null && p.casterId() == mc.player.getId()) skipped = false;
	}

	public static void clear() {
		ACTIVE.clear();
		ClientDawn.clear();
		ClientGleep.clear();
		ClientClash.clear();
		ClientRace.clear();
		ClientCombo.clear();
		ClientBlade.clear();
		shake = shakeOld = 0;
		restoreCamera();
	}

	public static @Nullable ClientStrike byCaster(int entityId) {
		for (ClientStrike s : ACTIVE) if (s.casterId == entityId && s.age < StrikeTimeline.RELEASE + 5) return s;
		return null;
	}

	/** The local player's own cast while the cinematic is playing. */
	public static @Nullable ClientStrike cinematic() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || skipped) return null;
		ClientStrike s = byCaster(mc.player.getId());
		return s != null && s.age < StrikeTimeline.RELEASE ? s : null;
	}

	static void rattle(float at) {
		shake = Math.max(shake, at);
	}

	public static float shake(float partial) {
		return Mth.lerp(partial, shakeOld, shake) * Minecraft.getInstance().options.screenEffectScale().get().floatValue();
	}

	private static void restoreCamera() {
		if (savedCamera != null) {
			Minecraft.getInstance().options.setCameraType(savedCamera);
			savedCamera = null;
		}
	}

	public static void tick(Minecraft mc) {
		if (mc.level == null || mc.player == null) {
			clear();
			return;
		}
		if (mc.isPaused()) return;
		ACTIVE.removeIf(s -> ++s.age >= StrikeTimeline.END);
		shakeOld = shake;
		shake *= 0.9F;
		ClientDawn.tick(mc);
		ClientGleep.tick(mc);
		ClientClash.tick(mc);
		ClientRace.tick(mc);
		ClientCombo.tick(mc);
		ClientBlade.tick(mc);
		if (cinematic() != null || ClientDawn.filming() || ClientGleep.filming() || ClientClash.filming() || ClientRace.filming() || ClientCombo.filming()) {
			// Sneak skips the camera work, never the strike.
			if (cinematic() != null && mc.options.keyShift.isDown() && cinematic().age > 10) skipped = true;
			else if (savedCamera == null) {
				savedCamera = mc.options.getCameraType();
				mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
			}
		}
		if (cinematic() == null && !ClientDawn.filming() && !ClientGleep.filming() && !ClientClash.filming() && !ClientRace.filming() && !ClientCombo.filming()) restoreCamera();
		for (ClientStrike s : ACTIVE) effects(mc.level, mc.gameRenderer.mainCamera().position(), s);
	}

	private static void effects(ClientLevel level, Vec3 eye, ClientStrike s) {
		RandomSource r = level.getRandom();
		int age = s.age;
		Vec3 staff = s.origin.add(0, 2.4 + ClientStrike.lift(age), 0);
		double near = eye.distanceTo(s.origin), hit = eye.distanceTo(s.target);
		if (age < StrikeTimeline.BEAM) {
			float k = age / (float) StrikeTimeline.BEAM;
			shake = Math.max(shake, near < 40 ? 0.10F * k : 0);
			for (int i = 0; i < 4 + k * 10; i++) {
				double a = r.nextDouble() * Math.PI * 2, d = 3 + r.nextDouble() * 4, h = r.nextDouble() * 3;
				Vec3 from = s.origin.add(Math.cos(a) * d, h, Math.sin(a) * d), v = staff.subtract(from).scale(0.07);
				put(level, r.nextInt(3) == 0 ? ParticleTypes.END_ROD : ParticleTypes.FLAME, from, v);
			}
			if (age % 3 == 0) put(level, ParticleTypes.LARGE_SMOKE, s.origin.add(r.nextGaussian(), 0.1, r.nextGaussian()), new Vec3(0, 0.08, 0));
		} else if (age == StrikeTimeline.BEAM) {
			if (near < 90) shake = Math.max(shake, 0.6F);
			for (int i = 0; i < 90; i++) {
				double a = Math.PI * 2 * i / 90;
				put(level, ParticleTypes.CLOUD, s.origin.add(0, 0.3, 0), new Vec3(Math.cos(a) * 0.9, 0.04, Math.sin(a) * 0.9));
			}
		} else if (age < StrikeTimeline.IMPACT) {
			float k = Math.max(0, (age - StrikeTimeline.FALL) / (float) (StrikeTimeline.IMPACT - StrikeTimeline.FALL));
			shake = Math.max(shake, 0.32F * k * k * Mth.clamp(1.3F - (float) Math.min(hit, near) / 160, 0, 1));
			if (age > StrikeTimeline.FALL) {
				Vec3 m = s.meteor(age), back = s.rift().subtract(s.target).normalize();
				for (int i = 0; i < 26; i++) {
					Vec3 p = m.add(r.nextGaussian() * 3.4, r.nextGaussian() * 3.4, r.nextGaussian() * 3.4);
					put(level, i % 3 == 0 ? ParticleTypes.CAMPFIRE_SIGNAL_SMOKE : i % 3 == 1 ? ParticleTypes.FLAME : ParticleTypes.LAVA, p, back.scale(0.35 + r.nextDouble() * 0.4));
				}
				// Dust lifts toward the falling rock.
				for (int i = 0; i < 10 * k; i++) put(level, ParticleTypes.ASH, s.target.add(r.nextGaussian() * 10, r.nextDouble() * 3, r.nextGaussian() * 10), new Vec3(0, 0.4, 0));
			}
		} else aftermath(level, eye, s.target, age - StrikeTimeline.IMPACT, true);
	}

	/** Debris, dust front and smoke, t ticks after contact. */
	static void aftermath(ClientLevel level, Vec3 eye, Vec3 target, int t, boolean smoke) {
		RandomSource r = level.getRandom();
		double hit = eye.distanceTo(target);
		if (t == 0) {
			shake = Math.max(shake, 2.6F * Mth.clamp(1.15F - (float) hit / 260, 0.05F, 1));
			for (int i = 0; i < 14; i++) put(level, ParticleTypes.EXPLOSION_EMITTER, target.add(r.nextGaussian() * 9, 2 + r.nextDouble() * 6, r.nextGaussian() * 9), Vec3.ZERO);
			for (int i = 0; i < 420; i++) {
				double a = r.nextDouble() * Math.PI * 2, e = r.nextDouble() * 1.3, v = 0.6 + r.nextDouble() * 1.6;
				put(level, i % 4 == 0 ? ParticleTypes.LAVA : i % 4 == 1 ? ParticleTypes.LARGE_SMOKE : ParticleTypes.FLAME, target.add(0, 2, 0), new Vec3(Math.cos(a) * Math.cos(e) * v, Math.sin(e) * v, Math.sin(a) * Math.cos(e) * v));
			}
		} else if (t < 110) {
			if (t < 45) shake = Math.max(shake, 0.5F * (1 - t / 45F) * Mth.clamp(1.2F - (float) hit / 200, 0, 1));
			// Ground-hugging dust front.
			if (t < 40) for (int i = 0; i < 70; i++) {
				double a = r.nextDouble() * Math.PI * 2, d = 6 + t * 1.35;
				put(level, i % 5 == 0 ? ParticleTypes.CAMPFIRE_COSY_SMOKE : ParticleTypes.CLOUD, target.add(Math.cos(a) * d, 1 + r.nextDouble() * 2.5, Math.sin(a) * d), new Vec3(Math.cos(a) * 0.55, 0.06, Math.sin(a) * 0.55));
			}
			if (!smoke) {
				// He has to stay visible: flames around him, none in front.
				for (int i = 0; i < 26; i++) {
					double a = r.nextDouble() * Math.PI * 2, d = 3 + r.nextDouble() * 15;
					put(level, i % 7 == 0 ? ParticleTypes.LAVA : ParticleTypes.FLAME, target.add(Math.cos(a) * d, 0.2, Math.sin(a) * d), new Vec3(0, 0.05 + r.nextDouble() * 0.12, 0));
				}
				return;
			}
			// Stem and rolling cap of the mushroom cloud.
			double top = Math.min(36, t * 0.9);
			for (int i = 0; i < 16; i++) {
				double a = r.nextDouble() * Math.PI * 2, d = 1.5 + r.nextDouble() * 3;
				put(level, i % 4 == 0 ? ParticleTypes.FLAME : ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, target.add(Math.cos(a) * d, r.nextDouble() * top, Math.sin(a) * d), new Vec3(0, 0.28, 0));
			}
			for (int i = 0; i < 22; i++) {
				double a = r.nextDouble() * Math.PI * 2, d = Math.min(16, 3 + t * 0.32) * (0.6 + 0.4 * r.nextDouble());
				put(level, i % 6 == 0 && t < 50 ? ParticleTypes.LAVA : ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, target.add(Math.cos(a) * d, top + r.nextGaussian() * 2.5, Math.sin(a) * d), new Vec3(Math.cos(a) * 0.12, 0.05, Math.sin(a) * 0.12));
			}
			for (int i = 0; i < 8; i++) put(level, new DustParticleOptions(0xFF7A1C, 2), target.add(r.nextGaussian() * 16, r.nextDouble() * 14, r.nextGaussian() * 16), new Vec3(0, -0.05, 0));
		}
	}

	static void put(ClientLevel level, ParticleOptions particle, Vec3 at, Vec3 v) {
		level.addParticle(particle, true, true, at.x, at.y, at.z, v.x, v.y, v.z);
	}
}
