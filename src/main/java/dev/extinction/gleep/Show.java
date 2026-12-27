package dev.extinction.gleep;

import java.util.Locale;

/** What a button plays before the ground goes. From noReturn on, it happens with or without whoever pressed it. */
public enum Show {
	GLEEP(GleepTimeline.CLICK, GleepTimeline.IMPACT, GleepTimeline.CRATER_DONE, GleepTimeline.RELEASE, GleepTimeline.END),
	CLASH(ClashTimeline.FISTS, ClashTimeline.IMPACT, ClashTimeline.CRATER_DONE, ClashTimeline.RELEASE, ClashTimeline.END),
	/** Nobody gets hurt. */
	RACE(RaceTimeline.LINE, RaceTimeline.FIREWORKS, RaceTimeline.RELEASE, RaceTimeline.RELEASE, RaceTimeline.END);

	public final int noReturn, impact, craterDone, release, end;

	Show(int noReturn, int impact, int craterDone, int release, int end) {
		this.noReturn = noReturn;
		this.impact = impact;
		this.craterDone = craterDone;
		this.release = release;
		this.end = end;
	}

	public boolean harmless() {
		return this == RACE;
	}

	/** As in item and message ids. */
	public String key() {
		return switch (this) {
			case GLEEP -> "red_button";
			case CLASH -> "clash_button";
			case RACE -> "race_button";
		};
	}

	static Show of(int i) {
		return values()[Math.clamp(i, 0, values().length - 1)];
	}

	@Override
	public String toString() {
		return this.name().toLowerCase(Locale.ROOT);
	}
}
