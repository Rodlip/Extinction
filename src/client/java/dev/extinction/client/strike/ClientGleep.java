package dev.extinction.client.strike;

import dev.extinction.ModSounds;
import dev.extinction.gleep.GleepPayload;
import dev.extinction.gleep.GleepTimeline;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import static dev.extinction.client.strike.ClientStrike.smooth;

/** Presses of the red button as this client sees them: timing, sound, particles, camera and captions. */
public final class ClientGleep {
	static final class Press {
		final int id, casterId;
		final Vec3 origin, target;
		int age;

		Press(GleepPayload p) {
			this.id = p.id();
			this.casterId = p.casterId();
			this.origin = p.origin();
			this.target = p.target();
			this.age = p.age();
		}

		/** The space scenes play far above the target, where there is nothing else to see. */
		Vec3 space() {
			return new Vec3(this.target.x, 4000, this.target.z);
		}

		/** Horizontal direction from the target back to the caster. */
		Vec3 side() {
			Vec3 d = this.origin.subtract(this.target).multiply(1, 0, 1);
			return d.lengthSqr() < 9 ? new Vec3(0, 0, 1) : d.normalize();
		}
	}

	private static final List<Press> ACTIVE = new ArrayList<>();
	private static boolean skipped;

	static List<Press> active() {
		return ACTIVE;
	}

	/** For tests: how far along the running show is, or -1. */
	public static int age() {
		return ACTIVE.isEmpty() ? -1 : ACTIVE.getFirst().age;
	}

	public static void receive(GleepPayload p) {
		ACTIVE.removeIf(o -> o.id == p.id());
		if (p.age() < 0) return;
		ACTIVE.add(new Press(p));
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null && p.casterId() == mc.player.getId()) skipped = false;
	}

	static void clear() {
		ACTIVE.clear();
	}

	/** The local player's own press, while the camera is not theirs. */
	static @Nullable Press film() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || skipped) return null;
		for (Press p : ACTIVE) if (p.casterId == mc.player.getId() && p.age < GleepTimeline.RELEASE) return p;
		return null;
	}

	public static boolean filming() {
		return film() != null;
	}

	static boolean inSpace(Press p, float t) {
		return p == film() && t >= GleepTimeline.SPACE && t < GleepTimeline.BEAM;
	}

	static void tick(Minecraft mc) {
		ACTIVE.removeIf(p -> ++p.age >= GleepTimeline.END);
		Press film = film();
		if (film != null) {
			if (mc.options.keyShift.isDown() && film.age > 10) {
				skipped = true;
				return;
			}
			sounds(mc, film.age);
		}
		Vec3 eye = mc.gameRenderer.mainCamera().position();
		for (Press p : ACTIVE) if (!inSpace(p, p.age)) effects(mc.level, eye, p);
	}

	/** The microphone travels with the camera, so scenes in space bring their own sound. */
	private static void sounds(Minecraft mc, int t) {
		if (t == GleepTimeline.LAUNCH) play(mc, ModSounds.METEOR_BEAM, 0.7F, 1.5F);
		if (t == GleepTimeline.JOHN - 40) play(mc, ModSounds.METEOR_CHARGE, 0.35F, 2);
		if (t == GleepTimeline.JOHN + 26) play(mc, ModSounds.GLEEP, 1, 1);
		if (t == GleepTimeline.CLICK - 24) play(mc, ModSounds.GLEEP, 0.8F, 1.35F);
		if (t == GleepTimeline.CLICK) {
			play(mc, ModSounds.BUTTON, 1, 0.8F);
			play(mc, SoundEvents.ANVIL_LAND, 0.4F, 0.6F);
		}
		if (t == GleepTimeline.GALAXIES) play(mc, ModSounds.GALAXIES, 1, 1);
		if (t == GleepTimeline.MERGE) play(mc, ModSounds.METEOR_IMPACT, 0.8F, 1.5F);
	}

	private static void play(Minecraft mc, SoundEvent sound, float volume, float pitch) {
		mc.getSoundManager().play(SimpleSoundInstance.forLocalAmbience(sound, volume, pitch));
	}

	private static void effects(ClientLevel level, Vec3 eye, Press p) {
		RandomSource r = level.getRandom();
		int t = p.age;
		Vec3 c = p.target;
		double near = eye.distanceTo(c);
		float close = Mth.clamp(1.5F - (float) near / 260, 0, 1);
		if (t >= GleepTimeline.LAUNCH && t < GleepTimeline.LAUNCH + 30 && eye.distanceTo(p.origin) < 120) for (int i = 0; i < 10; i++) {
			double a = r.nextDouble() * Math.PI * 2;
			ClientStrikes.put(level, ParticleTypes.CLOUD, p.origin.add(0, 0.2, 0), new Vec3(Math.cos(a) * 0.6, 0.03, Math.sin(a) * 0.6));
		}
		if (t > GleepTimeline.CLICK && t < GleepTimeline.IMPACT) {
			float k = (t - GleepTimeline.CLICK) / (float) (GleepTimeline.IMPACT - GleepTimeline.CLICK);
			ClientStrikes.rattle(0.35F * k * k * close);
			for (int i = 0; i < 26 * k; i++) {
				double a = r.nextDouble() * Math.PI * 2, d = Math.sqrt(r.nextDouble()) * GleepTimeline.KILL_RADIUS;
				ClientStrikes.put(level, i % 3 == 0 ? ParticleTypes.END_ROD : ParticleTypes.REVERSE_PORTAL, c.add(Math.cos(a) * d, r.nextDouble() * 4, Math.sin(a) * d), new Vec3(0, 0.15 + 0.5 * k, 0));
			}
		}
		if (t == GleepTimeline.IMPACT) {
			ClientStrikes.rattle(4 * close);
			for (int i = 0; i < 40; i++) ClientStrikes.put(level, ParticleTypes.EXPLOSION_EMITTER, c.add(r.nextGaussian() * 26, 4 + r.nextDouble() * 18, r.nextGaussian() * 26), Vec3.ZERO);
			for (int i = 0; i < 700; i++) {
				double a = r.nextDouble() * Math.PI * 2, e = r.nextDouble() * 1.4, v = 1.2 + r.nextDouble() * 3;
				ClientStrikes.put(level, i % 4 == 0 ? ParticleTypes.LAVA : i % 4 == 1 ? ParticleTypes.END_ROD : i % 4 == 2 ? ParticleTypes.FLAME : ParticleTypes.LARGE_SMOKE, c.add(0, 4, 0), new Vec3(Math.cos(a) * Math.cos(e) * v, Math.sin(e) * v, Math.sin(a) * Math.cos(e) * v));
			}
		} else if (t > GleepTimeline.IMPACT && t < GleepTimeline.IMPACT + 150) {
			int q = t - GleepTimeline.IMPACT;
			if (q < 100) ClientStrikes.rattle(1.1F * (1 - q / 100F) * close);
			if (q < 70) for (int i = 0; i < 90; i++) {
				double a = r.nextDouble() * Math.PI * 2, d = 12 + q * 1.9;
				ClientStrikes.put(level, i % 4 == 0 ? ParticleTypes.CAMPFIRE_COSY_SMOKE : ParticleTypes.CLOUD, c.add(Math.cos(a) * d, 1 + r.nextDouble() * 6, Math.sin(a) * d), new Vec3(Math.cos(a) * 0.9, 0.1, Math.sin(a) * 0.9));
			}
			for (int i = 0; i < 24; i++) ClientStrikes.put(level, new DustParticleOptions(i % 3 == 0 ? 0x8A4DFF : i % 3 == 1 ? 0x4DD8FF : 0xFF7A1C, 3), c.add(r.nextGaussian() * 45, r.nextDouble() * 50, r.nextGaussian() * 45), new Vec3(0, -0.08, 0));
		}
	}

	/** How far the sky has turned, 0 to 1. */
	static float dread(Vec3 eye, float partial) {
		float dread = 0;
		for (Press p : ACTIVE) {
			float t = p.age + partial;
			if (inSpace(p, t)) return 0;
			dread = Math.max(dread, smooth((t - GleepTimeline.CLICK) / 90) * (1 - smooth((t - GleepTimeline.IMPACT - 110) / 140)) * Mth.clamp(1.8F - (float) eye.distanceTo(p.target) / 300, 0, 1));
		}
		return dread;
	}

	/** Night falls as the camera climbs; up there it is black. */
	static float black(float partial) {
		Press p = film();
		if (p == null) return 0;
		float t = p.age + partial;
		return inSpace(p, t) ? 1 : t < GleepTimeline.SPACE ? smooth((t - GleepTimeline.LAUNCH - 26) / 32) : 0;
	}

	// ---- camera ------------------------------------------------------------------------------
	static CinematicCamera.@Nullable View view(Vec3 eye, float yaw, float pitch, float partial) {
		Press p = film();
		Minecraft mc = Minecraft.getInstance();
		if (p == null || mc.level == null) return null;
		float t = p.age + partial;
		Vec3 body = p.origin.add(0, 1.3, 0), f = p.side().scale(-1), right = new Vec3(-f.z, 0, f.x), s = p.space(), pos, look;
		if (t < GleepTimeline.LAUNCH) {
			// Over the shoulder, onto the button.
			float k = smooth(t / 10);
			pos = eye.lerp(body.add(f.scale(1.9)).add(right.scale(1.3)).add(0, 0.7, 0), k);
			look = eye.add(Vec3.directionFromRotation(pitch, yaw).scale(6)).lerp(body.add(0, 0.1, 0), k);
		} else if (t < GleepTimeline.SPACE) {
			float q = (t - GleepTimeline.LAUNCH) / (GleepTimeline.SPACE - GleepTimeline.LAUNCH), up = (float) Math.pow(q, 2.3) * 290;
			pos = body.add(f.scale(1.9 - 1.8 * smooth(q * 3))).add(right.scale(1.3 * (1 - smooth(q * 3)))).add(0, 0.7 + up, 0);
			look = body.add(f.scale(0.5));
		} else if (t < GleepTimeline.JOHN) {
			float q = (t - GleepTimeline.SPACE) / (GleepTimeline.JOHN - GleepTimeline.SPACE);
			pos = s.add(-3 + 5 * q, 3, 2 - 2 * q);
			look = s.add(-9, -5, -40).lerp(s.add(GleepVisuals.saucer(t)), smooth(q * 1.7F - 0.2F));
		} else if (t < GleepTimeline.GALAXIES) {
			float q = t - GleepTimeline.JOHN;
			if (q < 30) {
				// The whole ship, him on the bridge.
				pos = s.add(-3.4 + q * 0.03, 2.5, 6.4 - q * 0.05);
				look = s.add(0, 1.0, 0);
			} else if (q < 64) {
				// Him.
				pos = s.add(0.75 - (q - 30) * 0.012, 1.75, 3.5 - (q - 30) * 0.016);
				look = s.add(0, 1.5, 0);
			} else {
				// His hand, over his button.
				float z = smooth((t - GleepTimeline.CLICK + 8) / 8);
				pos = s.add(-2.15 + 0.3 * z, 1.35 - 0.1 * z, 2.5 - 0.3 * z);
				look = s.add(0, 1.22 - 0.2 * z, 0.4);
			}
		} else if (t < GleepTimeline.BEAM) {
			float q = (t - GleepTimeline.GALAXIES) / (GleepTimeline.MERGE - GleepTimeline.GALAXIES);
			double a = -0.35 + 0.6 * q;
			pos = s.add(Math.sin(a) * (92 - 20 * q), 20 + 8 * q, Math.cos(a) * (92 - 20 * q));
			look = s;
		} else {
			float q = t - GleepTimeline.IMPACT, out = smooth(q / 60), over = smooth((q - 74) / 32);
			double a = Math.atan2(p.side().z, p.side().x) + 0.25 + Math.max(0, t - GleepTimeline.BEAM) * 0.0016;
			double r = 135 + 60 * out - 62 * over, x = p.target.x + Math.cos(a) * r, z = p.target.z + Math.sin(a) * r;
			double floor = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(x), Mth.floor(z)) + 5;
			pos = new Vec3(x, Math.max(floor, p.target.y + 26 + 40 * out + 62 * over), z);
			look = p.target.add(0, t < GleepTimeline.IMPACT ? 118 * (1 - smooth((t - GleepTimeline.BEAM - 4) / 21)) + 16 : 16 + 32 * out - 60 * over, 0);
			float home = smooth((t - GleepTimeline.RELEASE + 14) / 13);
			pos = pos.lerp(eye, home);
			look = look.lerp(eye.add(Vec3.directionFromRotation(pitch, yaw).scale(40)), home);
		}
		Vec3 d = look.subtract(pos);
		return new CinematicCamera.View(pos, (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90, (float) (-Mth.atan2(d.y, d.horizontalDistance()) * Mth.RAD_TO_DEG));
	}

	// ---- captions and flashes ------------------------------------------------------------------
	static float flash(Vec3 eye, float partial) {
		float flash = 0;
		for (Press p : ACTIVE) {
			float t = p.age + partial;
			if (inSpace(p, t)) {
				flash = Math.max(flash, smooth((t - GleepTimeline.MERGE - 6) / 14));
				continue;
			}
			float reach = Mth.clamp(1.5F - (float) eye.distanceTo(p.target) / 400, 0, 1);
			if (t >= GleepTimeline.BEAM) flash = Math.max(flash, reach * (p == film() ? 1 - smooth((t - GleepTimeline.BEAM) / 10) : 0));
			if (t >= GleepTimeline.IMPACT) flash = Math.max(flash, reach * (1 - smooth((t - GleepTimeline.IMPACT - 4) / 44)));
		}
		return flash;
	}

	static void draw(GuiGraphicsExtractor g, float partial) {
		Press p = film();
		if (p == null) return;
		Minecraft mc = Minecraft.getInstance();
		int w = g.guiWidth(), h = g.guiHeight();
		float t = p.age + partial;
		// Cuts between scenes.
		float dark = Math.max(cut(t, GleepTimeline.SPACE, 9), Math.max(cut(t, GleepTimeline.JOHN, 5), cut(t, GleepTimeline.GALAXIES, 5)));
		if (dark > 0) g.fill(0, 0, w, h, ARGB.colorFromFloat(dark, 0, 0, 0));
		float red = t >= GleepTimeline.CLICK && t < GleepTimeline.CLICK + 14 ? 0.55F * (1 - (t - GleepTimeline.CLICK) / 14) : 0;
		if (red > 0) g.fill(0, 0, w, h, ARGB.colorFromFloat(red, 1, 0.05F, 0));
		int bar = (int) (h * 0.115F * smooth(t / 10) * (1 - smooth((t - GleepTimeline.RELEASE + 14) / 12)));
		g.fill(0, 0, w, bar, 0xFF000000);
		g.fill(0, h - bar, w, h, 0xFF000000);
		Font font = mc.font;
		caption(g, font, "gleep.extinction.orbit", "gleep.extinction.orbit.sub", t - GleepTimeline.SPACE - 8, 44, 14, h - bar - 34, 0xFFFFFF);
		caption(g, font, "gleep.extinction.name", "gleep.extinction.role", t - GleepTimeline.JOHN - 6, 58, 14, h - bar - 34, 0x9CFF5A);
		caption(g, font, "gleep.extinction.galaxies", "gleep.extinction.galaxies.sub", t - GleepTimeline.GALAXIES - 10, 70, 14, h - bar - 34, 0xD9B8FF);
		float says = Math.max(window(t, GleepTimeline.JOHN + 26, 34), window(t, GleepTimeline.CLICK - 24, 20));
		if (says > 0) g.centeredText(font, Component.translatable("gleep.extinction.says"), w / 2, h - bar + (bar - 8) / 2, ARGB.colorFromFloat(says, 1, 1, 0.75F));
	}

	static float cut(float t, int at, float width) {
		return Mth.clamp(1.25F - Math.abs(t - at) / width, 0, 1);
	}

	static float window(float t, int from, int length) {
		return Math.min(smooth((t - from) / 4), 1 - smooth((t - from - length + 4) / 4));
	}

	/** Typed out letter by letter. */
	static void caption(GuiGraphicsExtractor g, Font font, String title, String sub, float t, int length, int x, int y, int color) {
		float k = window(t, 0, length);
		if (k < 0.05F) return;
		String a = Component.translatable(title).getString(), b = Component.translatable(sub).getString();
		int alpha = (int) (k * 255) << 24;
		g.text(font, a.substring(0, Math.min(a.length(), (int) (t * 1.2F))), x, y, alpha | color);
		g.text(font, b.substring(0, Math.min(b.length(), Math.max(0, (int) (t * 1.6F) - 10))), x, y + 12, alpha | 0xB8B8C0);
	}

	static void pose(HumanoidModel<?> m, AvatarRenderState state) {
		for (Press p : ACTIVE) if (p.casterId == state.id && p.age <= GleepTimeline.RELEASE) {
			press(m, state, p.age, GleepTimeline.RELEASE);
			return;
		}
	}

	/** Holding the thing out and slapping it. */
	static void press(HumanoidModel<?> m, AvatarRenderState state, int age, int release) {
		float t = age + Mth.frac(state.ageInTicks), hold = smooth(t / 5) * (1 - smooth((t - release + 10) / 10)), press = smooth((t - 6) / 4) * (1 - smooth((t - 14) / 6)), up = smooth((t - 24) / 16);
		boolean right = state.mainArm == HumanoidArm.RIGHT;
		ModelPart main = right ? m.rightArm : m.leftArm, off = right ? m.leftArm : m.rightArm;
		float side = right ? 1 : -1;
		main.xRot = Mth.lerp(hold, main.xRot, -1.25F);
		main.yRot = Mth.lerp(hold, main.yRot, side * -0.35F);
		off.xRot = Mth.lerp(hold, off.xRot, Mth.lerp(up, -1.9F + 0.75F * press, -2.9F));
		off.yRot = Mth.lerp(hold, off.yRot, Mth.lerp(up, side * 0.7F, 0));
		m.head.xRot = Mth.lerp(hold, m.head.xRot, Mth.lerp(up, 0.55F, -0.9F));
	}

	private ClientGleep() {}
}
