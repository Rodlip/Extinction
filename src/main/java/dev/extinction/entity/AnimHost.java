package dev.extinction.entity;

/** Anything drawn by the dinosaur renderer. */
public interface AnimHost {
	Anim currentAnim();

	/** Client tick the current animation started on. */
	int animStart();

	default boolean isAirborne() {
		return false;
	}

	default int phase() {
		return 1;
	}

	default boolean isResting() {
		return false;
	}
}
