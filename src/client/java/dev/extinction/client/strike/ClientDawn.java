package dev.extinction.client.strike;

import dev.extinction.entity.Omen;
import dev.extinction.entity.boss.Dawn;
import dev.extinction.entity.boss.RedGiant;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import static dev.extinction.client.strike.ClientStrike.smooth;

/** The Last Dawn as this client sees it. Everything follows from the giant's synced stage and clock, so all players see the same thing. */
public final class ClientDawn {
	/** Explosions outlive the giant's own clock. */
	static final class Blast {
		final Vec3 at;
		final int giant;
		int age;

		Blast(Vec3 at, int giant) {
			this.at = at;
			this.giant = giant;
		}
	}

	private static final List<Blast> BLASTS = new ArrayList<>();
	private static @Nullable RedGiant star;
	private static @Nullable LocalPlayer victim;
	private static Vec3 stage = Vec3.ZERO;

	static List<Blast> blasts() {
		return BLASTS;
	}

	static List<RedGiant> giants(@Nullable ClientLevel level) {
		List<RedGiant> out = new ArrayList<>();
		if (level != null) for (var e : level.entitiesForRendering()) if (e instanceof RedGiant g && g.dawnStage() != Dawn.NONE) out.add(g);
		return out;
	}

	static List<Omen> omens(ClientLevel level) {
		List<Omen> out = new ArrayList<>();
		for (var e : level.entitiesForRendering()) if (e instanceof Omen o) out.add(o);
		return out;
	}

	static Vec3 meteor(RedGiant g, float t) {
		return g.position().add(0, Dawn.height(g.dawnStage(), t, g.dawnLimit()), 0);
	}

	/** True while the local player is one of the doomed: the camera belongs to the scene. */
	public static boolean filming() {
		return star != null;
	}

	static void clear() {
		BLASTS.clear();
		star = null;
		victim = null;
	}

	static void tick(Minecraft mc) {
		ClientLevel level = mc.level;
		LocalPlayer me = mc.player;
		BLASTS.removeIf(b -> ++b.age > 180);
		Vec3 eye = mc.gameRenderer.mainCamera().position();
		for (Blast b : BLASTS) ClientStrikes.aftermath(level, eye, b.at, b.age, false);
		for (RedGiant g : giants(level)) {
			int t = g.dawnAge(), stage = g.dawnStage();
			effects(level, eye, g, stage, t);
			if (stage != Dawn.DOOM) continue;
			if (t >= Dawn.IMPACT && t < Dawn.IMPACT + 10 && BLASTS.stream().noneMatch(b -> b.giant == g.getId() && b.age < 40)) {
				Blast b = new Blast(g.position(), g.getId());
				BLASTS.add(b);
				ClientStrikes.aftermath(level, eye, b.at, 0, false);
			}
			if (star == null && t < Dawn.IMPACT - 5 && me.isAlive() && !me.isCreative() && !me.isSpectator() && me.position().subtract(g.position()).horizontalDistance() < Dawn.GATHER + 4) {
				star = g;
				victim = me;
				ClientDawn.stage = g.position();
			}
		}
		// Hands the camera back when the scene is over, or as soon as they respawn.
		if (star != null && (victim != me || star.isRemoved() || star.dawnStage() != Dawn.DOOM || star.dawnAge() > Dawn.DOOM_TICKS - 8)) {
			star = null;
			victim = null;
		}
	}

	private static void effects(ClientLevel level, Vec3 eye, RedGiant g, int stage, int t) {
		RandomSource r = level.getRandom();
		Vec3 m = meteor(g, t), c = g.position();
		double near = eye.distanceTo(c);
		float close = Mth.clamp(1.4F - (float) near / 90, 0, 1);
		if (stage == Dawn.TRIAL || stage == Dawn.DOOM && t < Dawn.IMPACT) {
			float size = Dawn.size(stage, t, g.dawnLimit()), p = stage == Dawn.DOOM ? Mth.clamp((t - Dawn.LET_GO) / (float) (Dawn.IMPACT - Dawn.LET_GO), 0, 1) : 0;
			ClientStrikes.rattle(close * (stage == Dawn.TRIAL ? 0.02F + 0.12F * smooth((t - g.dawnLimit() + 120) / 120F) : 0.12F + 0.6F * p * p));
			for (int i = 0; i < 10 + 20 * p; i++) {
				Vec3 at = m.add(r.nextGaussian() * size * 0.55, r.nextGaussian() * size * 0.55, r.nextGaussian() * size * 0.55);
				ClientStrikes.put(level, i % 3 == 0 ? ParticleTypes.CAMPFIRE_SIGNAL_SMOKE : i % 3 == 1 ? ParticleTypes.FLAME : ParticleTypes.LAVA, at, new Vec3(0, 0.25 + r.nextDouble() * 0.4, 0));
			}
			// Everything loose drifts up towards it.
			for (int i = 0; i < (stage == Dawn.DOOM ? 24 : 8); i++) {
				double a = r.nextDouble() * Math.PI * 2, d = r.nextDouble() * Dawn.ARENA;
				ClientStrikes.put(level, i % 3 == 0 ? ParticleTypes.FLAME : ParticleTypes.ASH, c.add(Math.cos(a) * d, r.nextDouble() * 3, Math.sin(a) * d), new Vec3(0, 0.12 + 0.3 * p, 0));
			}
			// His raised fists feed it.
			for (int i = 0; i < 3; i++) ClientStrikes.put(level, ParticleTypes.FLAME, c.add(r.nextGaussian() * 1.6, 8 + r.nextDouble() * 2, r.nextGaussian() * 1.6), new Vec3(0, 0.8, 0));
		} else if (stage == Dawn.SAVED) {
			if (t == 0 || t == 1) {
				ClientStrikes.rattle(1.3F * close);
				for (int i = 0; i < 10; i++) ClientStrikes.put(level, ParticleTypes.EXPLOSION_EMITTER, m.add(r.nextGaussian() * 5, r.nextGaussian() * 5, r.nextGaussian() * 5), Vec3.ZERO);
				for (int i = 0; i < 260; i++) {
					Vec3 v = new Vec3(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).normalize().scale(0.5 + r.nextDouble() * 1.2);
					ClientStrikes.put(level, i % 3 == 0 ? ParticleTypes.LAVA : i % 3 == 1 ? ParticleTypes.FLAME : ParticleTypes.FIREWORK, m, v);
				}
			}
			// Embers rain down on the winners.
			for (int i = 0; i < 14; i++) ClientStrikes.put(level, i % 2 == 0 ? ParticleTypes.FLAME : ParticleTypes.END_ROD, c.add(r.nextGaussian() * 14, 10 + r.nextDouble() * 25, r.nextGaussian() * 14), new Vec3(0, -0.35, 0));
		}
	}

	/** How dark the world gets, 0 to 1. */
	static float dread(Vec3 eye, float partial) {
		float dread = 0;
		for (RedGiant g : giants(Minecraft.getInstance().level)) {
			float t = g.dawnAge() + partial, k = switch (g.dawnStage()) {
				case Dawn.TRIAL -> 0.55F * smooth(t / 50) + 0.4F * smooth(t / g.dawnLimit());
				case Dawn.DOOM -> 1 - smooth((t - Dawn.IMPACT - 20) / 50);
				default -> 0.9F * (1 - smooth(t / 40));
			};
			dread = Math.max(dread, k * Mth.clamp(1.6F - (float) eye.distanceTo(g.position()) / 120, 0, 1));
		}
		return dread;
	}

	static float flash(Vec3 eye, float partial) {
		float flash = 0;
		for (Blast b : BLASTS) flash = Math.max(flash, Mth.clamp(1.25F - (float) eye.distanceTo(b.at) / 220, 0, 1) * (1 - smooth((b.age + partial) / 34)));
		for (RedGiant g : giants(Minecraft.getInstance().level)) if (g.dawnStage() == Dawn.SAVED) flash = Math.max(flash, 0.6F * Mth.clamp(1.25F - (float) eye.distanceTo(g.position()) / 120, 0, 1) * (1 - smooth((g.dawnAge() + partial) / 14)));
		return flash;
	}

	/** Shots: circle the ring of helpless players, look up past him at the rock, watch it come down, then find him standing in the fire. */
	static CinematicCamera.@Nullable View view(float partial) {
		RedGiant g = star;
		Minecraft mc = Minecraft.getInstance();
		if (g == null || mc.level == null || mc.player == null) return null;
		float t = g.dawnAge() + partial;
		Vec3 c = stage, m = c.add(0, Dawn.height(Dawn.DOOM, t, 1), 0);
		double a = Math.toRadians(g.getYRot() + 90) + 0.5 + t * 0.012, r, y;
		Vec3 look;
		if (t < 40) {
			r = 17;
			y = 5 + t * 0.05;
			look = c.add(0, 4.5, 0);
		} else if (t < 74) {
			a += 0.9;
			r = 18;
			y = 1;
			look = c.add(0, 6, 0).lerp(m, 0.05);
		} else if (t < Dawn.IMPACT) {
			a -= 0.6;
			r = 25;
			y = 13;
			look = c.add(0, 8, 0);
		} else {
			float q = t - Dawn.IMPACT;
			a -= 0.6;
			r = Mth.lerp(smooth(q / 14), 25, 40) - 24 * smooth((q - 22) / 26);
			y = 13 - 9 * smooth((q - 22) / 26);
			look = c.add(0, 8 - 3 * smooth((q - 22) / 26), 0);
		}
		Vec3 pos = c.add(Math.cos(a) * r, y, Math.sin(a) * r), from = c.add(0, 7, 0);
		HitResult hit = mc.level.clip(new ClipContext(from, pos, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
		if (hit.getType() != HitResult.Type.MISS) pos = from.lerp(hit.getLocation(), 0.88);
		Vec3 d = look.subtract(pos);
		return new CinematicCamera.View(pos, (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90, (float) (-Mth.atan2(d.y, d.horizontalDistance()) * Mth.RAD_TO_DEG));
	}

	/** Black bars, 0 to 1. */
	static float bars(float partial) {
		return star == null ? 0 : smooth((star.dawnAge() + partial) / 8) * (1 - smooth((star.dawnAge() + partial - Dawn.DOOM_TICKS + 20) / 12));
	}
}
