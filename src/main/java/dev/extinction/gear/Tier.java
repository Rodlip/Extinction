package dev.extinction.gear;

import dev.extinction.Extinction;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraft.world.item.equipment.EquipmentAssets;

/** The four gear tiers, weakest first. Each upgrade needs a drop from the previous boss. */
public enum Tier {
	// Between iron and diamond: it is easier to find than diamond.
	AMBER(1400, 7.0F, 2.5F, 14, 34, 3, 5, 7, 2, 1.0F, 0.0F, SoundEvents.ARMOR_EQUIP_GOLD),
	CRETACITE(2300, 10.0F, 5.0F, 16, 42, 4, 7, 9, 4, 3.5F, 0.1F, SoundEvents.ARMOR_EQUIP_DIAMOND),
	PYROLITE(3000, 11.5F, 7.0F, 17, 50, 5, 8, 10, 5, 4.5F, 0.15F, SoundEvents.ARMOR_EQUIP_NETHERITE),
	/** 32 beats gold (22 and 25) on every piece. Much higher and Protection IV gets rarer, because its cost range tops out. */
	// Speed 19.5: with Efficiency V stone breaks the moment you touch it, which no vanilla pickaxe manages without a beacon.
	IRIDIUM(4200, 19.5F, 10.0F, 32, 64, 6, 9, 12, 6, 6.0F, 0.2F, SoundEvents.ARMOR_EQUIP_NETHERITE);

	public final String id = this.name().toLowerCase(java.util.Locale.ROOT);
	public final ToolMaterial tool;
	public final ArmorMaterial armor;

	Tier(int durability, float speed, float damage, int enchant, int armorDurability, int head, int legs, int chest, int feet, float toughness, float knockback, Holder<SoundEvent> equip) {
		TagKey<Item> repair = TagKey.create(Registries.ITEM, Extinction.id(this.id + "_materials"));
		this.tool = new ToolMaterial(TagKey.create(Registries.BLOCK, Extinction.id("incorrect_for_" + this.id + "_tool")), durability, speed, damage, enchant, repair);
		this.armor = new ArmorMaterial(armorDurability, Map.of(ArmorType.HELMET, head, ArmorType.LEGGINGS, legs, ArmorType.CHESTPLATE, chest, ArmorType.BOOTS, feet, ArmorType.BODY, chest),
			enchant, equip, toughness, knockback, repair, ResourceKey.create(EquipmentAssets.ROOT_ID, Extinction.id(this.id)));
	}
}
