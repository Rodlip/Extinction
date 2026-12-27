package dev.extinction.gleep;

/** Tick marks of the Red Button, shared by server logic and client visuals so they always line up. */
public final class GleepTimeline {
	/** The camera leaves the ground. */
	public static final int LAUNCH = 22;
	/** Low orbit. */
	public static final int SPACE = 82;
	/** Mr. Gleep's office. */
	public static final int JOHN = 146;
	/** He presses his button. */
	public static final int CLICK = 236;
	/** Two galaxies take notice. */
	public static final int GALAXIES = 256;
	/** They meet. */
	public static final int MERGE = 376;
	/** Back on the ground, and here it comes. */
	public static final int BEAM = 400;
	public static final int IMPACT = 426;
	public static final int CRATER_DONE = 556;
	public static final int RELEASE = 566;
	public static final int END = 720;

	public static final int RANGE = 200;
	/** Twenty times the volume of the Chicxulub's crater. */
	public static final double CRATER = 65, DEPTH = 36.7, HEADROOM = 80;
	public static final double KILL_RADIUS = 72, SHOCK_RADIUS = 140;

	private GleepTimeline() {}
}
