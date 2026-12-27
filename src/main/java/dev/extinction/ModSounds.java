package dev.extinction;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvent;

public final class ModSounds {
	public static final SoundEvent REX_ROAR = reg("rex_roar"), RAPTOR_SCREECH = reg("raptor_screech"), RAPTOR_CALL = reg("raptor_call"),
		DINO_GRUNT = reg("dino_grunt"), DINO_HURT = reg("dino_hurt"), DINO_DEATH = reg("dino_death"), TRIKE_BELLOW = reg("trike_bellow"),
		PTERA_CRY = reg("ptera_cry"), DODO_CALL = reg("dodo_call"), BROOD_ROAR = reg("brood_roar"), STONE_ROAR = reg("stone_roar"), SKY_SCREAM = reg("sky_scream"),
		OMEGA_ROAR = reg("omega_roar"), SLAM = reg("slam"), STOMP = reg("stomp"), VENOM_SPIT = reg("venom_spit"), SUMMON = reg("summon"),
		METEOR_CHARGE = reg("meteor_charge"), METEOR_BEAM = reg("meteor_beam"), METEOR_FALL = reg("meteor_fall"),
		METEOR_IMPACT = reg("meteor_impact"), ABILITY = reg("ability"),
		GIANT_ROAR = reg("giant_roar"), GIANT_GRUNT = reg("giant_grunt"), GIANT_HURT = reg("giant_hurt"),
		BUTTON = reg("button"), GLEEP = reg("gleep"), GALAXIES = reg("galaxies"), COSMIC_IMPACT = reg("cosmic_impact"),
		PUNCH = reg("punch"), AURA = reg("aura"), BLINK = reg("blink"), KI = reg("ki"), FISTS = reg("fists"), GLASS = reg("glass"),
		CROWD = reg("crowd"), STRIDES = reg("strides"), GATE = reg("gate"), ZONE = reg("zone"), WAVE = reg("wave"),
		SLASH = reg("slash"), SEVER = reg("sever"), SHEATHE = reg("sheathe");

	private static SoundEvent reg(String name) {
		return Registry.register(BuiltInRegistries.SOUND_EVENT, Extinction.id(name), SoundEvent.createVariableRangeEvent(Extinction.id(name)));
	}

	static void init() {}
}
