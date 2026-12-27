package dev.extinction.entity.boss;

import net.minecraft.util.Mth;

/** Tick marks of the Last Dawn, shared by server logic and client visuals so they always line up. */
public final class Dawn {
	public static final int NONE = 0, TRIAL = 1, SAVED = 2, DOOM = 3;

	/** Anchors and runes stand this far from him. */
	public static final double RING = 12;
	/** Standing time to charge one rune: 6.25 seconds. */
	public static final int CHARGE_TICKS = 125, ROUNDS = 4;
	/** In the doom: everyone hangs around him, then the rock lets go, then contact, then he stands laughing in the fire, and only then do they drop dead. */
	public static final int LET_GO = 44, IMPACT = 100, KILL = 152, DOOM_TICKS = 176;
	/** The meteor breaking apart overhead. */
	public static final int SAVED_TICKS = 80;
	/** Nobody leaves this circle while the trial lasts. */
	public static final double ARENA = 24;
	/** Where the doomed are gathered. */
	public static final double GATHER = 8;
	public static final double HANG = 58;

	/** Height of the meteor over the giant. */
	public static double height(int stage, float t, int limit) {
		return switch (stage) {
			case TRIAL -> Mth.lerp(Mth.clamp(t / limit, 0, 1), 125, HANG);
			case DOOM -> {
				float p = Mth.clamp((t - LET_GO) / (IMPACT - LET_GO), 0, 1);
				yield HANG * (1 - p * p);
			}
			default -> HANG;
		};
	}

	public static float size(int stage, float t, int limit) {
		return stage == TRIAL ? Mth.lerp(Mth.clamp(t / limit, 0, 1), 3, 8) : 8;
	}

	private Dawn() {}
}
