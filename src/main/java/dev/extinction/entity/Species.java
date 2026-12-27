package dev.extinction.entity;

import dev.extinction.Extinction;
import dev.extinction.ModSounds;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;

public enum Species {
	VELOCIRAPTOR(24, 5, 0.34, 0, Mood.HUNTER, "carnivore_food", 0.2F, ModSounds.RAPTOR_CALL, 1.0F),
	DILOPHOSAURUS(36, 5, 0.29, 0, Mood.HUNTER, "carnivore_food", 0.15F, ModSounds.RAPTOR_CALL, 0.7F),
	TYRANNOSAURUS(160, 16, 0.30, 0.8, Mood.HUNTER, "carnivore_food", 0.08F, ModSounds.REX_ROAR, 1.0F),
	TRICERATOPS(70, 9, 0.24, 0.7, Mood.GUARDED, "herbivore_food", 0.25F, ModSounds.TRIKE_BELLOW, 1.0F),
	STEGOSAURUS(60, 8, 0.21, 0.6, Mood.GUARDED, "herbivore_food", 0.25F, ModSounds.DINO_GRUNT, 0.8F),
	BRACHIOSAURUS(200, 14, 0.20, 1.0, Mood.GUARDED, "herbivore_food", 0.12F, ModSounds.DINO_GRUNT, 0.45F),
	PTERANODON(26, 4, 0.22, 0, Mood.SHY, "pteranodon_food", 0.25F, ModSounds.PTERA_CRY, 1.0F),
	DODO(30, 2.5, 0.27, 0.1, Mood.GUARDED, "dodo_food", 0.33F, ModSounds.DODO_CALL, 1.0F);

	/** Saddle crafting order, easiest first. */
	public static final List<Species> BY_SADDLE = List.of(STEGOSAURUS, TRICERATOPS, VELOCIRAPTOR, DILOPHOSAURUS, BRACHIOSAURUS, PTERANODON, TYRANNOSAURUS);

	/** Everything but the dodo carries a rider. */
	public boolean rideable() {
		return this != DODO;
	}

	public enum Mood { HUNTER, GUARDED, SHY }

	public final String id = this.name().toLowerCase(Locale.ROOT);
	public final double health, damage, speed, sturdiness;
	public final Mood mood;
	public final TagKey<Item> food;
	public final float tameChance, voicePitch;
	public final SoundEvent voice;

	Species(double health, double damage, double speed, double sturdiness, Mood mood, String food, float tameChance, SoundEvent voice, float voicePitch) {
		this.health = health;
		this.damage = damage;
		this.speed = speed;
		this.sturdiness = sturdiness;
		this.mood = mood;
		this.food = TagKey.create(Registries.ITEM, Extinction.id(food));
		this.tameChance = tameChance;
		this.voice = voice;
		this.voicePitch = voicePitch;
	}
}
