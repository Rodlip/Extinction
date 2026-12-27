package dev.extinction.gleep;

/** Tick marks of the Clash Button, shared by server logic and client visuals so they always line up. */
public final class ClashTimeline {
	/** The camera leaves the ground. */
	public static final int LAUNCH = 20;
	/** The blue one, then the green one, then both. */
	public static final int SPACE = 56, RIVAL = 100, FACE = 144;
	/** They go for each other, and meet. */
	public static final int RUSH = 160, MEET = 168;
	/** A punch sends the blue one through an asteroid. */
	public static final int SMASH = 214, ASTEROID = 226;
	public static final int VOLLEY = 234, BLINK = 258, KICK_HIT = 264;
	/** Struck back and forth across the sky. */
	public static final int[] PINBALL = {270, 276, 282, 288};
	public static final int STRUGGLE = 296, BURST = 336;
	public static final int CHARGE = 340, CHARGE_RIVAL = 356, DIVE = 372;
	/** Fist against fist. */
	public static final int FISTS = 384;
	/** Space gives way. */
	public static final int SHATTER = 416;
	/** Once more, on the other side. */
	public static final int LAST = 476;
	/** Back on the ground, and here they come. */
	public static final int FALL = 490;
	public static final int IMPACT = 524;
	public static final int CRATER_DONE = 654;
	public static final int RELEASE = 664;
	public static final int END = 820;

	private ClashTimeline() {}
}
