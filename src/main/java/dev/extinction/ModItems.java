package dev.extinction;

import dev.extinction.gear.AbilitySword;
import dev.extinction.entity.Species;
import dev.extinction.gear.DinoSaddle;
import dev.extinction.gear.LoreItem;
import dev.extinction.gear.Tier;
import dev.extinction.strike.ChicxulubItem;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.component.Consumables;
import net.minecraft.world.item.consume_effects.ApplyStatusEffectsConsumeEffect;
import net.minecraft.world.item.equipment.ArmorType;

public final class ModItems {
	public static final Map<String, Item> ALL = new LinkedHashMap<>();

	public static Item AMBER, BROOD_TOTEM, TITAN_TOTEM, STORM_TOTEM, EXTINCTION_TOTEM, CHICXULUB, RED_BUTTON, CLASH_BUTTON, RACE_BUTTON, BLOODMOON, BROKEN_BLOODMOON;

	static void init() {
		ModBlocks.ALL.forEach((name, block) -> reg(name, p -> new BlockItem(block, p), new Item.Properties().useBlockDescriptionPrefix()));
		AMBER = reg("amber", Item::new, new Item.Properties());
		for (Tier tier : Tier.values()) {
			if (tier != Tier.AMBER) {
				reg("raw_" + tier.id, Item::new, props(tier));
				reg(tier.id + "_ingot", Item::new, props(tier));
			}
		}
		reg("dino_bone", Item::new, new Item.Properties());
		reg("raptor_claw", Item::new, new Item.Properties());
		reg("raw_dino_meat", Item::new, new Item.Properties().food(new FoodProperties(4, 0.4F, false)));
		reg("cooked_dino_meat", Item::new, new Item.Properties().food(new FoodProperties(12, 1.0F, false),
			Consumables.defaultFood().onConsume(new ApplyStatusEffectsConsumeEffect(new MobEffectInstance(MobEffects.STRENGTH, 20 * 30))).build()));
		for (Tier tier : Tier.values()) {
			String id = tier.id;
			reg(id + "_sword", p -> new AbilitySword(tier, p), props(tier).sword(tier.tool, 3.0F, -2.4F));
			reg(id + "_pickaxe", Item::new, props(tier).pickaxe(tier.tool, 1.0F, -2.8F));
			reg(id + "_axe", Item::new, props(tier).axe(tier.tool, 5.0F, -3.0F));
			reg(id + "_shovel", Item::new, props(tier).shovel(tier.tool, 1.5F, -3.0F));
			reg(id + "_hoe", Item::new, props(tier).hoe(tier.tool, -3.0F, 0.0F));
			for (ArmorType type : List.of(ArmorType.HELMET, ArmorType.CHESTPLATE, ArmorType.LEGGINGS, ArmorType.BOOTS)) {
				reg(id + "_" + type.getName(), p -> new LoreItem(p, "tooltip.extinction.set." + id), props(tier).humanoidArmor(tier.armor, type));
			}
		}
		for (String name : List.of("broodmother_claw", "titan_plate", "storm_core")) {
			reg(name, p -> new LoreItem(p, "tooltip.extinction.template"), new Item.Properties().rarity(Rarity.UNCOMMON).fireResistant());
		}
		BROOD_TOTEM = totem("brood_totem");
		TITAN_TOTEM = totem("titan_totem");
		STORM_TOTEM = totem("storm_totem");
		EXTINCTION_TOTEM = totem("extinction_totem");
		for (Species species : Species.BY_SADDLE) reg(species.id + "_saddle", p -> new DinoSaddle(species, p), new Item.Properties());
		reg("extinction_heart", Item::new, new Item.Properties().rarity(Rarity.EPIC).fireResistant());
		CHICXULUB = reg("chicxulub", ChicxulubItem::new, new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant());
		RED_BUTTON = reg("red_button", p -> new dev.extinction.gleep.RedButtonItem(dev.extinction.gleep.Show.GLEEP, p), new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant());
		CLASH_BUTTON = reg("clash_button", p -> new dev.extinction.gleep.RedButtonItem(dev.extinction.gleep.Show.CLASH, p), new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant());
		RACE_BUTTON = reg("race_button", p -> new dev.extinction.gleep.RedButtonItem(dev.extinction.gleep.Show.RACE, p), new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant());
		BLOODMOON = reg("bloodmoon", dev.extinction.bloodmoon.BloodmoonItem::new, new Item.Properties().sword(Tier.IRIDIUM.tool, 4.0F, -2.2F).rarity(Rarity.EPIC).fireResistant());
		// Can never break: it is a promise, not a tool.
		BROKEN_BLOODMOON = reg("broken_bloodmoon", dev.extinction.bloodmoon.BrokenBloodmoonItem::new, new Item.Properties().sword(net.minecraft.world.item.ToolMaterial.DIAMOND, 3.0F, -2.4F).rarity(Rarity.RARE).fireResistant()
			.component(net.minecraft.core.component.DataComponents.UNBREAKABLE, net.minecraft.util.Unit.INSTANCE));
		ModEntities.EGGS.forEach((name, type) -> reg(name + "_spawn_egg", SpawnEggItem::new, new Item.Properties().spawnEgg(type)));

		ModCreativeTabs.init();
	}

	private static Item.Properties props(Tier tier) {
		Item.Properties p = new Item.Properties();
		if (tier.ordinal() >= Tier.PYROLITE.ordinal()) p.fireResistant();
		return tier == Tier.IRIDIUM ? p.rarity(Rarity.RARE) : p;
	}

	private static Item totem(String name) {
		return reg(name, p -> new LoreItem(p, "tooltip.extinction.totem"), new Item.Properties().stacksTo(1).rarity(Rarity.RARE).fireResistant());
	}

	private static Item reg(String name, Function<Item.Properties, Item> factory, Item.Properties properties) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Extinction.id(name));
		Item item = Registry.register(BuiltInRegistries.ITEM, key, factory.apply(properties.setId(key)));
		if (item instanceof BlockItem blockItem) blockItem.registerBlocks(Item.BY_BLOCK, item);
		ALL.put(name, item);
		return item;
	}
}
