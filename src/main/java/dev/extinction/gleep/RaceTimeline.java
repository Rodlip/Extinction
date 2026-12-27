package dev.extinction.gleep;

/** Tick marks of the Race Button, shared by server logic and client visuals so they always line up. */
public final class RaceTimeline {
	public static final int LAUNCH = 20;
	/** The track, then one rival, then the other. */
	public static final int TRACK = 56, PEPPER = 92, MARBLE = 124;
	/** In the stalls, and off. */
	public static final int GATE = 156, START = 184;
	/** Marble finds a way through, and the two of them leave the rest behind. */
	public static final int WEAVE = 236, STRETCH = 284;
	public static final int METEOR = 312, TIDE = 380;
	/** Both of them, side by side. */
	public static final int BOTH = 448;
	/** Time slows down in front of the line. */
	public static final int SLOW = 512, LINE = 540;
	public static final int WINNER = 578;
	/** Back on the ground, where the fireworks are. */
	public static final int FIREWORKS = 656, RELEASE = 660, END = 780;

	private RaceTimeline() {}
}
