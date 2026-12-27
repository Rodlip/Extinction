package dev.extinction.entity;

/** Attack/emote animations. Synced by ordinal, so append only. */
public enum Anim {
	NONE, BITE, ROAR, TAIL, STOMP, LEAP, CHARGE, BREATH, DIVE, GUST, STUN, SPIT, SUMMON, DEATH, PUNCH, HAMMER, THROW, CLAP, POUND, RITE, DOOM;

	private static final Anim[] VALUES = values();

	/** Packs the animation with a counter so replaying the same one still triggers a sync. */
	public static int pack(Anim anim, int previous) {
		return anim.ordinal() | ((previous >> 8) + 1 & 0xFFFF) << 8;
	}

	public static Anim unpack(int packed) {
		return VALUES[Math.min(packed & 0xFF, VALUES.length - 1)];
	}
}
