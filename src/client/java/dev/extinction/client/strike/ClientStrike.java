package dev.extinction.client.strike;

import dev.extinction.strike.StrikePayload;
import dev.extinction.strike.StrikeTimeline;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** A cast as this client sees it. */
public final class ClientStrike {
	public final int id, casterId;
	public final Vec3 origin;
	public Vec3 target;
	public int age;

	ClientStrike(StrikePayload p) {
		this.id = p.id();
		this.casterId = p.casterId();
		this.origin = p.origin();
		this.target = p.target();
		this.age = p.age();
	}

	/** Horizontal direction from caster to target. */
	public Vec3 heading() {
		Vec3 d = new Vec3(this.target.x - this.origin.x, 0, this.target.z - this.origin.z);
		return d.lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : d.normalize();
	}

	/** Where the sky opens. */
	public Vec3 rift() {
		return this.target.add(this.heading().scale(75)).add(0, 190, 0);
	}

	public Vec3 meteor(float age) {
		float p = Mth.clamp((age - StrikeTimeline.FALL) / (StrikeTimeline.IMPACT - StrikeTimeline.FALL), 0, 1);
		return this.rift().lerp(this.target, p * p * 0.55 + p * 0.45);
	}

	/** How far the caster floats off the ground, in blocks. */
	public static float lift(float age) {
		float up = smooth((age - 14) / 40F), down = smooth((age - 184) / 26F);
		return 2.4F * up * (1 - down) + (up > 0 && down < 1 ? 0.12F * Mth.sin(age * 0.12F) * up * (1 - down) : 0);
	}

	public static float smooth(float t) {
		t = Mth.clamp(t, 0, 1);
		return t * t * (3 - 2 * t);
	}
}
