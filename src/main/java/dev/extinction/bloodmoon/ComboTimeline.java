package dev.extinction.bloodmoon;

/** Tick marks of the scimitar's combo, shared by server logic and client animation. */
public final class ComboTimeline {
	/** Gone from where you stood. */
	public static final int DASH = 6;
	public static final int[] SLASHES = {8, 13, 18, 22, 26, 30, 33, 36, 39, 42, 45, 48};
	/** Silence. The blade goes back. */
	public static final int HUSH = 55;
	/** It clicks home. */
	public static final int CLICK = 78;
	/** And only now does the target notice. */
	public static final int FINISH = 82;
	/** A player drops a moment later, so the death screen does not cover the end of it. */
	public static final int PLAYER_FALLS = FINISH + 11;
	public static final int RELEASE = 110;
	public static final int END = 126;

	public static final int RANGE = 24;
	/** Between two combos. A kill with an ordinary cut takes PER_KILL off it. In creative there is barely any wait. */
	public static final int COOLDOWN = 200, PER_KILL = 100, CREATIVE_COOLDOWN = 130;
	/** What a boss loses, as a share of its health. */
	public static final float BOSS_SHARE = 0.10F, CREATIVE_BOSS_SHARE = 1 / 3F;

	private ComboTimeline() {}
}
