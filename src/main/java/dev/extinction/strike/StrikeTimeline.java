package dev.extinction.strike;

/** Tick marks of the Chicxulub cast, shared by server logic and client visuals so they always line up. */
public final class StrikeTimeline {
	/** Staff ignites, runes unfold. */
	public static final int CHARGE = 0;
	/** Beam punches the sky open. After this the caster can no longer stop it. */
	public static final int BEAM = 64;
	/** The meteor enters. */
	public static final int FALL = 84;
	/** Contact. */
	public static final int IMPACT = 160;
	/** Crater finished. */
	public static final int CRATER_DONE = 190;
	/** Caster is released. */
	public static final int RELEASE = 215;
	/** Visuals gone. */
	public static final int END = 340;

	public static final int RANGE = 160;
	public static final int MIN_RANGE = 30;
	public static final double KILL_RADIUS = 26;
	public static final double SHOCK_RADIUS = 56;
	public static final int COOLDOWN = 20 * 60;
}
