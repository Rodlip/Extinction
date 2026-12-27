package dev.extinction.gear;

import dev.extinction.ModEntities;
import dev.extinction.entity.Species;
import net.minecraft.core.component.DataComponents;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.equipment.Equippable;

/** Fits exactly one species. {@link dev.extinction.entity.Dino} handles putting it on, so ownership is always checked. */
public class DinoSaddle extends LoreItem {
	public DinoSaddle(Species species, Properties properties) {
		super(properties.stacksTo(1).component(DataComponents.EQUIPPABLE, Equippable.builder(EquipmentSlot.SADDLE).setEquipSound(SoundEvents.HORSE_SADDLE)
			.setAllowedEntities(ModEntities.typeOf(species)).setDispensable(false).setSwappable(false).setEquipOnInteract(false).setDamageOnHurt(false)
			.setCanBeSheared(true).setShearingSound(SoundEvents.SADDLE_UNEQUIP).build()), "tooltip.extinction.saddle." + species.id);
	}
}
