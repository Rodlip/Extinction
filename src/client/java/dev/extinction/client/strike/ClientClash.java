package dev.extinction.client.strike;

import dev.extinction.ModSounds;
import dev.extinction.client.strike.ClientGleep.Press;
import dev.extinction.gleep.GleepPayload;
import dev.extinction.gleep.GleepTimeline;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import static dev.extinction.client.strike.ClientStrike.smooth;
import static dev.extinction.gleep.ClashTimeline.*;

/** Presses of the Clash Button as this client sees them: timing, sound, particles, camera and captions. */
public final class ClientClash {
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
		for (Press p : ACTIVE) if (p.casterId == mc.player.getId() && p.age < RELEASE) return p;
		return null;
	}

	public static boolean filming() {
		return film() != null;
	}

	static boolean inSpace(Press p, float t) {
		return p == film() && t >= SPACE && t < FALL;
	}

	/** Frames of pure ink when something really lands. Not for anyone who asked for no flashes. */
	static boolean isInk(float t) {
		if (Minecraft.getInstance().options.hideLightningFlash().get()) return false;
		return t >= MEET && t < MEET + 2 || t >= SMASH && t < SMASH + 3 || t >= KICK_HIT && t < KICK_HIT + 2 || t >= FISTS && t < FISTS + 7 || t >= LAST && t < LAST + 6;
	}

	static void tick(Minecraft mc) {
		ACTIVE.removeIf(p -> ++p.age >= END);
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

	/** Space is silent for everyone but the audience. */
	private static void sounds(Minecraft mc, int t) {
		if (t == LAUNCH) play(mc, ModSounds.METEOR_BEAM, 0.7F, 1.5F);
		if (t == SPACE + 10) play(mc, ModSounds.AURA, 0.7F, 1.35F);
		if (t == RIVAL + 4) play(mc, ModSounds.GIANT_GRUNT, 0.9F, 0.9F);
		if (t == RIVAL + 15 || t == CHARGE_RIVAL) roar(mc, 1);
		if (t == RUSH) play(mc, ModSounds.AURA, 0.9F, 1.6F);
		if (t == MEET) hit(mc, 1.0F, 0.9F, 1.2F);
		if (Fighters.flurry(t) && t % 3 == 0) {
			play(mc, ModSounds.PUNCH, 0.55F, 0.9F + mc.level.getRandom().nextFloat() * 0.5F);
			ClientStrikes.rattle(0.22F);
		}
		if (t == SMASH - 6) play(mc, ModSounds.GIANT_GRUNT, 0.9F, 1.1F);
		if (t == SMASH) hit(mc, 1.1F, 0.75F, 1.5F);
		if (t == ASTEROID) {
			play(mc, ModSounds.SLAM, 1, 0.8F);
			ClientStrikes.rattle(1.1F);
		}
		if (t >= VOLLEY && t < BLINK && (t - VOLLEY) % 3 == 1) play(mc, ModSounds.KI, 0.6F, 0.75F + mc.level.getRandom().nextFloat() * 0.3F);
		if (t == BLINK || t == STRUGGLE - 5) play(mc, ModSounds.BLINK, 1, 1);
		if (t == KICK_HIT) hit(mc, 1, 1, 1.4F);
		for (int at : PINBALL) {
			if (t == at - 3) play(mc, ModSounds.BLINK, 0.8F, 1.2F);
			if (t == at) hit(mc, 0.9F, at == PINBALL[3] ? 0.8F : 1.1F, 1);
		}
		if (t == STRUGGLE - 2) play(mc, ModSounds.METEOR_CHARGE, 0.45F, 2);
		if (t == STRUGGLE + 8) {
			play(mc, ModSounds.METEOR_BEAM, 1, 1.1F);
			play(mc, ModSounds.KI, 1, 0.6F);
		}
		if (t > STRUGGLE + 8 && t < BURST) ClientStrikes.rattle(0.15F + 0.35F * (t - STRUGGLE) / (BURST - STRUGGLE));
		if (t == BURST) {
			play(mc, ModSounds.METEOR_IMPACT, 0.8F, 1.6F);
			ClientStrikes.rattle(1.8F);
		}
		if (t == CHARGE + 2) play(mc, ModSounds.AURA, 1, 1.2F);
		if (t == CHARGE_RIVAL) play(mc, ModSounds.AURA, 1, 0.8F);
		if (t >= CHARGE && t < DIVE) ClientStrikes.rattle(0.28F);
		if (t == DIVE) play(mc, ModSounds.METEOR_FALL, 0.6F, 2);
		if (t == FISTS || t == LAST) {
			play(mc, ModSounds.FISTS, 1.2F, t == FISTS ? 1 : 0.75F);
			ClientStrikes.rattle(2.6F);
		}
		if (t > FISTS && t < SHATTER) ClientStrikes.rattle(0.20F + 0.5F * (t - FISTS) / (SHATTER - FISTS));
		for (int i = 0; i < ClashVisuals.CRACKS.length; i++) if (t == ClashVisuals.CRACKS[i]) {
			play(mc, ModSounds.GLASS, 0.35F + 0.12F * i, 1.9F - 0.2F * i);
			ClientStrikes.rattle(0.8F);
		}
		if (t == SHATTER) {
			play(mc, ModSounds.GLASS, 1.3F, 0.9F);
			play(mc, ModSounds.COSMIC_IMPACT, 0.5F, 1.8F);
			ClientStrikes.rattle(2.4F);
		}
		if (t == SHATTER + 6) play(mc, ModSounds.GALAXIES, 0.6F, 1.7F);
		if (t == SHATTER + 44) play(mc, ModSounds.AURA, 1, 1);
		if (t > LAST) ClientStrikes.rattle(0.9F);
	}

	private static void hit(Minecraft mc, float volume, float pitch, float shake) {
		play(mc, ModSounds.PUNCH, volume, pitch);
		play(mc, ModSounds.FISTS, volume * 0.55F, pitch * 1.4F);
		ClientStrikes.rattle(shake);
	}

	private static void roar(Minecraft mc, float volume) {
		play(mc, ModSounds.GIANT_ROAR, volume, 1.12F);
		ClientStrikes.rattle(1.2F);
	}

	private static void play(Minecraft mc, SoundEvent sound, float volume, float pitch) {
		mc.getSoundManager().play(SimpleSoundInstance.forLocalAmbience(sound, volume, pitch));
	}

	private static void effects(ClientLevel level, Vec3 eye, Press p) {
		RandomSource r = level.getRandom();
		int t = p.age;
		Vec3 c = p.target;
		float close = Mth.clamp(1.5F - (float) eye.distanceTo(c) / 260, 0, 1);
		if (t >= LAUNCH && t < LAUNCH + 30 && eye.distanceTo(p.origin) < 120) for (int i = 0; i < 10; i++) {
			double a = r.nextDouble() * Math.PI * 2;
			ClientStrikes.put(level, ParticleTypes.CLOUD, p.origin.add(0, 0.2, 0), new Vec3(Math.cos(a) * 0.6, 0.03, Math.sin(a) * 0.6));
		}
		if (t == FISTS || t == SHATTER || t == LAST) ClientStrikes.rattle(1.2F * close);
		if (t > FISTS && t < IMPACT) {
			float k = (t - FISTS) / (float) (IMPACT - FISTS);
			ClientStrikes.rattle(0.35F * k * k * close);
			for (int i = 0; i < 26 * k; i++) {
				double a = r.nextDouble() * Math.PI * 2, d = Math.sqrt(r.nextDouble()) * GleepTimeline.KILL_RADIUS;
				ClientStrikes.put(level, i % 3 == 0 ? ParticleTypes.END_ROD : new DustParticleOptions(i % 3 == 1 ? 0x35B4FF : 0x7CFF3A, 2), c.add(Math.cos(a) * d, r.nextDouble() * 4, Math.sin(a) * d), new Vec3(0, 0.15 + 0.5 * k, 0));
			}
		}
		if (t == IMPACT) {
			ClientStrikes.rattle(4 * close);
			for (int i = 0; i < 40; i++) ClientStrikes.put(level, ParticleTypes.EXPLOSION_EMITTER, c.add(r.nextGaussian() * 26, 4 + r.nextDouble() * 18, r.nextGaussian() * 26), Vec3.ZERO);
			for (int i = 0; i < 700; i++) {
				double a = r.nextDouble() * Math.PI * 2, e = r.nextDouble() * 1.4, v = 1.2 + r.nextDouble() * 3;
				ClientStrikes.put(level, i % 4 == 0 ? ParticleTypes.SOUL_FIRE_FLAME : i % 4 == 1 ? ParticleTypes.END_ROD : i % 4 == 2 ? new DustParticleOptions(0x8CFF4A, 4) : ParticleTypes.LARGE_SMOKE, c.add(0, 4, 0), new Vec3(Math.cos(a) * Math.cos(e) * v, Math.sin(e) * v, Math.sin(a) * Math.cos(e) * v));
			}
		} else if (t > IMPACT && t < IMPACT + 150) {
			int q = t - IMPACT;
			if (q < 100) ClientStrikes.rattle(1.1F * (1 - q / 100F) * close);
			if (q < 70) for (int i = 0; i < 90; i++) {
				double a = r.nextDouble() * Math.PI * 2, d = 12 + q * 1.9;
				ClientStrikes.put(level, i % 4 == 0 ? ParticleTypes.CAMPFIRE_COSY_SMOKE : ParticleTypes.CLOUD, c.add(Math.cos(a) * d, 1 + r.nextDouble() * 6, Math.sin(a) * d), new Vec3(Math.cos(a) * 0.9, 0.1, Math.sin(a) * 0.9));
			}
			for (int i = 0; i < 24; i++) ClientStrikes.put(level, new DustParticleOptions(i % 3 == 0 ? 0x35B4FF : i % 3 == 1 ? 0x7CFF3A : 0xFF8AF0, 3), c.add(r.nextGaussian() * 45, r.nextDouble() * 50, r.nextGaussian() * 45), new Vec3(0, -0.08, 0));
		}
	}

	/** How far the sky has turned, 0 to 1. */
	static float dread(Vec3 eye, float partial) {
		float dread = 0;
		for (Press p : ACTIVE) {
			float t = p.age + partial;
			if (inSpace(p, t)) return 0;
			dread = Math.max(dread, (0.45F * smooth((t - RUSH) / 60) + 0.55F * smooth((t - FISTS) / 24)) * (1 - smooth((t - IMPACT - 110) / 140)) * Mth.clamp(1.8F - (float) eye.distanceTo(p.target) / 300, 0, 1));
		}
		return dread;
	}

	/** Night falls as the camera climbs; up there it is black. */
	static float black(float partial) {
		Press p = film();
		if (p == null) return 0;
		float t = p.age + partial;
		return inSpace(p, t) ? 1 : t < SPACE ? smooth((t - LAUNCH - 14) / 20) : 0;
	}

	/** The angle of view, given what it would have been. */
	public static float lens(float own, float partial) {
		Press p = film();
		if (p == null) return own;
		float t = p.age + partial;
		return t < SPACE ? own : t < FALL ? 62 : Mth.lerp(smooth((t - RELEASE + 14) / 13), 48, own);
	}

	// ---- camera ------------------------------------------------------------------------------
	private static Vec3 v(double x, double y, double z) {
		return new Vec3(x, y, z);
	}

	/** Where the camera is and what it looks at, around the middle of the scene. */
	static Vec3[] shot(float t) {
		Vec3 blue = Fighters.place(Fighters.BLUE, t), green = Fighters.place(Fighters.GREEN, t);
		if (t < RIVAL) {
			// From the boots up, then round to the face.
			float q = (t - SPACE) / (RIVAL - SPACE), k = smooth(q * 1.3F);
			return new Vec3[] {blue.add(Mth.lerp(k, 2.3, 1.75), Mth.lerp(k, -0.9, 0.95), Mth.lerp(k, 1.5, 0.85) - 0.2 * q), blue.add(0, Mth.lerp(k, -0.3, 0.92), 0)};
		}
		if (t < FACE) {
			// He is big. Look up.
			float q = (t - RIVAL) / (FACE - RIVAL), k = smooth(q * 1.4F);
			return new Vec3[] {green.add(-2.5 - 0.5 * k, Mth.lerp(k, 1.5, 0.1), Mth.lerp(k, -0.9, 1.5)), green.add(0, Mth.lerp(k, 1.75, 1.05), 0)};
		}
		if (t < RUSH) return new Vec3[] {v(0, 1.2, 13 - 0.10 * (t - FACE)), v(0, 0.6, 0)};
		if (t < MEET + 3) {
			float q = Mth.clamp((t - RUSH) / (MEET - RUSH), 0, 1), k = q * q * q;
			return new Vec3[] {v(-1.2 * k, 1.1 - 0.4 * k, 11.4 - 7.4 * k), v(0, 0.55, 0)};
		}
		if (t < SMASH) {
			// Round and round them.
			float q = (t - MEET - 3) / (SMASH - MEET - 3);
			double a = 1.95 - 0.95 * smooth(q);
			Vec3 m = blue.add(green).scale(0.5);
			return new Vec3[] {m.add(Math.cos(a) * (4.4 - 0.5 * q), 0.7 + 0.9 * Math.sin(q * 5), Math.sin(a) * (4.4 - 0.5 * q)), m.add(0, 0.6, 0)};
		}
		if (t < VOLLEY) {
			// Along for the ride.
			float k = smooth((t - SMASH - 2) / 5);
			return new Vec3[] {v(-0.6, 2.9, 3.9).lerp(blue.add(4.6, 1.4, 4.4), k), v(0, 2.7, 0).lerp(blue.add(0, 0.2, 0), k)};
		}
		if (t < BLINK - 2) return new Vec3[] {green.add(2.6, 1.9, 2.3), green.lerp(blue, 0.5).add(0, 0.5, 0)};
		if (t < KICK_HIT + 3) return new Vec3[] {v(2.8, 3.1, 4.9 - 0.08 * (t - BLINK)), v(3.0, 2.9, 0)};
		if (t < STRUGGLE - 4) {
			Vec3 m = green.scale(0.62);
			return new Vec3[] {m.add(2 * Math.sin(t * 0.06), 1.6, 9.5), m.lerp(green, 0.7).add(0, 0.5, 0)};
		}
		if (t < STRUGGLE + 8) return new Vec3[] {blue.add(2.0, 0.55, 1.7 - 0.03 * (t - STRUGGLE)), blue.add(0, 0.6, 0)};
		if (t < STRUGGLE + 20) return new Vec3[] {blue.add(-2.4, 1.5, 1.7), v(2, 0.6, -1.5)};
		if (t < STRUGGLE + 28) return new Vec3[] {green.add(-2.6, -0.3, 2.3), green.add(0, 1.0, 0)};
		if (t < CHARGE) return new Vec3[] {v(1.5, 2.2, 15.5 - 0.06 * (t - STRUGGLE)), v(0, 0.6, 0)};
		if (t < CHARGE_RIVAL) return new Vec3[] {blue.add(2.0 - 0.03 * (t - CHARGE), 0.5, 1.4), blue.add(0, 0.8, 0)};
		if (t < DIVE - 2) return new Vec3[] {green.add(-2.7 + 0.03 * (t - CHARGE_RIVAL), 0.5, 1.8), green.add(0, 1.2, 0)};
		if (t < FISTS) {
			float q = Mth.clamp((t - DIVE + 2) / (FISTS - DIVE + 2), 0, 1), k = q * q * q;
			return new Vec3[] {v(0, 0.9 - 0.4 * k, 17 - 13.3 * k), v(0, 0.15, 0)};
		}
		if (t < SHATTER + 8) return new Vec3[] {v(0, 0.5, 3.7 - 0.012 * (Math.min(t, SHATTER) - FISTS) + 0.35 * Math.max(0, t - SHATTER)), v(0, 0.15, 0)};
		if (t < LAST - 4) {
			float q = (t - SHATTER - 8) / (LAST - 12 - SHATTER);
			double a = Math.PI / 2 + 0.75 * Math.sin(q * 4.2), r = 6.5 - 2 * smooth(q * 5) + 5 * smooth((q - 0.55F) / 0.3F);
			return new Vec3[] {v(Math.cos(a) * r, 0.8 + 1.6 * Math.sin(q * 5), Math.sin(a) * r), blue.add(green).scale(0.5).add(0, 0.6, 0)};
		}
		return new Vec3[] {v(0, 0.4, 4.2 - 0.05 * (t - LAST)), v(0, 0.15, 0)};
	}

	static CinematicCamera.@Nullable View view(Vec3 eye, float yaw, float pitch, float partial) {
		Press p = film();
		Minecraft mc = Minecraft.getInstance();
		if (p == null || mc.level == null) return null;
		float t = p.age + partial;
		Vec3 body = p.origin.add(0, 1.3, 0), f = p.side().scale(-1), right = new Vec3(-f.z, 0, f.x), s = p.space(), pos, look;
		if (t < LAUNCH) {
			// Over the shoulder, onto the button.
			float k = smooth(t / 10);
			pos = eye.lerp(body.add(f.scale(1.9)).add(right.scale(1.3)).add(0, 0.7, 0), k);
			look = eye.add(Vec3.directionFromRotation(pitch, yaw).scale(6)).lerp(body.add(0, 0.1, 0), k);
		} else if (t < SPACE) {
			float q = (t - LAUNCH) / (SPACE - LAUNCH), up = (float) Math.pow(q, 2.3) * 290;
			pos = body.add(f.scale(1.9 - 1.8 * smooth(q * 3))).add(right.scale(1.3 * (1 - smooth(q * 3)))).add(0, 0.7 + up, 0);
			look = body.add(f.scale(0.5));
		} else if (t < FALL) {
			Vec3[] shot = shot(t);
			pos = s.add(shot[0]);
			look = s.add(shot[1]);
		} else {
			float q = t - IMPACT, out = smooth(q / 60), over = smooth((q - 74) / 32);
			double a = Math.atan2(p.side().z, p.side().x) + 0.25 + Math.max(0, t - FALL) * 0.0016;
			double r = 135 + 60 * out - 62 * over, x = p.target.x + Math.cos(a) * r, z = p.target.z + Math.sin(a) * r;
			double floor = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(x), Mth.floor(z)) + 5;
			pos = new Vec3(x, Math.max(floor, p.target.y + 26 + 40 * out + 62 * over), z);
			look = p.target.add(0, t < IMPACT ? Math.max(16, 0.86 * ClashVisuals.falling(t) - 8) : 16 + 32 * out - 60 * over, 0);
			float home = smooth((t - RELEASE + 14) / 13);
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
				flash = Math.max(flash, smooth((t - LAST - 5) / 8));
				for (int at : new int[] {MEET + 2, SMASH + 3, KICK_HIT + 2, FISTS + 7}) if (t >= at) flash = Math.max(flash, 0.55F * (1 - (t - at) / 4));
				if (t >= BURST) flash = Math.max(flash, 1 - smooth((t - BURST) / 10));
				if (t >= SHATTER) flash = Math.max(flash, 0.9F * (1 - smooth((t - SHATTER) / 7)));
				continue;
			}
			float reach = Mth.clamp(1.5F - (float) eye.distanceTo(p.target) / 400, 0, 1);
			if (t >= FALL && p == film()) flash = Math.max(flash, reach * (1 - smooth((t - FALL) / 9)));
			if (t >= IMPACT) flash = Math.max(flash, reach * (1 - smooth((t - IMPACT - 4) / 44)));
		}
		return flash;
	}

	static void draw(GuiGraphicsExtractor g, float partial) {
		Press p = film();
		if (p == null) return;
		Minecraft mc = Minecraft.getInstance();
		int w = g.guiWidth(), h = g.guiHeight();
		float t = p.age + partial;
		float dark = Math.max(ClientGleep.cut(t, SPACE, 8), Math.max(ClientGleep.cut(t, RIVAL, 4), ClientGleep.cut(t, FACE, 3)));
		if (dark > 0) g.fill(0, 0, w, h, ARGB.colorFromFloat(dark, 0, 0, 0));
		int bar = (int) (h * 0.115F * smooth(t / 10) * (1 - smooth((t - RELEASE + 14) / 12)));
		g.fill(0, 0, w, bar, 0xFF000000);
		g.fill(0, h - bar, w, h, 0xFF000000);
		ClientGleep.caption(g, mc.font, "clash.extinction.blue", "clash.extinction.blue.sub", t - SPACE - 6, 38, 14, h - bar - 34, 0x6FD0FF);
		ClientGleep.caption(g, mc.font, "clash.extinction.green", "clash.extinction.green.sub", t - RIVAL - 5, 38, 14, h - bar - 34, 0x9CFF5A);
		ClientGleep.caption(g, mc.font, "clash.extinction.prism", "clash.extinction.prism.sub", t - SHATTER - 12, 44, 14, h - bar - 34, 0xFFFFFF);
	}

	static void pose(HumanoidModel<?> m, AvatarRenderState state) {
		for (Press p : ACTIVE) if (p.casterId == state.id && p.age <= RELEASE) {
			ClientGleep.press(m, state, p.age, RELEASE);
			return;
		}
	}

	private ClientClash() {}
}
