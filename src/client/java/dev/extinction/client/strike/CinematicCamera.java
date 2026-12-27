package dev.extinction.client.strike;

import dev.extinction.strike.StrikeTimeline;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import static dev.extinction.client.strike.ClientStrike.smooth;

/** Shots: orbit the caster, look up the beam, ride over the shoulder into the impact, hand control back. */
public final class CinematicCamera {
	public record View(Vec3 pos, float yaw, float pitch) {}

	private record Shot(Vec3 pos, Vec3 look) {
		Shot mix(Shot o, float k) {
			return new Shot(this.pos.lerp(o.pos, k), this.look.lerp(o.look, k));
		}
	}

	public static @Nullable View view(Vec3 playerEye, float yaw, float pitch, float partial) {
		View film = ClientDawn.view(partial);
		if (film == null) film = ClientGleep.view(playerEye, yaw, pitch, partial);
		if (film == null) film = ClientClash.view(playerEye, yaw, pitch, partial);
		if (film == null) film = ClientRace.view(playerEye, yaw, pitch, partial);
		if (film == null) film = ClientCombo.view(playerEye, yaw, pitch, partial);
		if (film != null) return film;
		ClientStrike s = ClientStrikes.cinematic();
		Minecraft mc = Minecraft.getInstance();
		if (s == null || mc.level == null || mc.player == null) return null;
		float t = s.age + partial;
		Vec3 body = s.origin.add(0, 1.3 + ClientStrike.lift(t), 0), f = s.heading(), right = new Vec3(-f.z, 0, f.x);

		double a = Math.atan2(-f.z, -f.x) + Math.PI * 1.15 * (1 - smooth(t / 66)), r = Mth.lerp(smooth(t / 60), 3.2F, 7.5F);
		Shot orbit = new Shot(body.add(Math.cos(a) * r, Mth.lerp(smooth(t / 60), -0.4F, 0.9F), Math.sin(a) * r), body.add(0, 0.5, 0));
		Shot sky = new Shot(body.subtract(f.scale(8.5)).add(right.scale(1.5)).add(0, -2.0, 0), body.add(0, 4.2, 0).add(f.scale(2)));
		Vec3 m = s.meteor(t);
		Shot shoulder = new Shot(body.subtract(f.scale(6.5)).add(right.scale(2.8)).add(0, 1.9, 0), t < StrikeTimeline.IMPACT ? body.lerp(m, 0.55) : s.target.add(0, Math.min(16, (t - StrikeTimeline.IMPACT) * 0.5), 0));
		Shot shot = orbit.mix(sky, smooth((t - 58) / 12)).mix(shoulder, smooth((t - 90) / 16));

		Shot own = new Shot(playerEye, playerEye.add(Vec3.directionFromRotation(pitch, yaw).scale(20)));
		shot = own.mix(shot, smooth(t / 10) * (1 - smooth((t - StrikeTimeline.RELEASE + 16) / 15)));

		// Stay out of walls.
		Vec3 pos = shot.pos;
		HitResult hit = mc.level.clip(new ClipContext(body, pos, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
		if (hit.getType() != HitResult.Type.MISS) pos = body.lerp(hit.getLocation(), 0.88);
		Vec3 d = shot.look.subtract(pos);
		return new View(pos, (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90, (float) (-Mth.atan2(d.y, d.horizontalDistance()) * Mth.RAD_TO_DEG));
	}
}
