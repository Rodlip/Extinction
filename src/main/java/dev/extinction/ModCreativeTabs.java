package dev.extinction;

import java.util.Arrays;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;

/** Everything lives in its own tab, and also beside its vanilla relatives. */
final class ModCreativeTabs {
	static void init() {
		Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, Extinction.id("main"), FabricCreativeModeTab.builder()
			.title(Component.translatable("itemGroup.extinction")).icon(() -> new ItemStack(ModItems.CHICXULUB))
			.displayItems((params, out) -> ModItems.ALL.values().forEach(out::accept)).build());

		after(CreativeModeTabs.COMBAT, Items.NETHERITE_SWORD, "_sword");
		after(CreativeModeTabs.COMBAT, Items.NETHERITE_AXE, "_axe");
		after(CreativeModeTabs.COMBAT, Items.NETHERITE_BOOTS, "_helmet", "_chestplate", "_leggings", "_boots");
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.COMBAT).register(out -> {
			out.prepend(ModItems.RACE_BUTTON);
			out.prepend(ModItems.CLASH_BUTTON);
			out.prepend(ModItems.RED_BUTTON);
			out.prepend(ModItems.BROKEN_BLOODMOON);
			out.prepend(ModItems.BLOODMOON);
			out.prepend(ModItems.CHICXULUB);
		});
		after(CreativeModeTabs.TOOLS_AND_UTILITIES, Items.NETHERITE_HOE, "_shovel", "_pickaxe", "_axe", "_hoe");
		after(CreativeModeTabs.TOOLS_AND_UTILITIES, Items.SADDLE, "_saddle");
		after(CreativeModeTabs.BUILDING_BLOCKS, Items.NETHERITE_BLOCK, "amber_block", "cretacite_block", "pyrolite_block", "iridium_block");
		after(CreativeModeTabs.NATURAL_BLOCKS, Items.ANCIENT_DEBRIS, "_ore");
		after(CreativeModeTabs.FUNCTIONAL_BLOCKS, Items.RESPAWN_ANCHOR, "primeval_altar", "_totem");
		after(CreativeModeTabs.FOOD_AND_DRINKS, Items.COOKED_BEEF, "_dino_meat");
		after(CreativeModeTabs.INGREDIENTS, Items.NETHERITE_INGOT, "raw_cretacite", "raw_pyrolite", "raw_iridium", "amber", "_ingot", "dino_bone", "raptor_claw",
			"broodmother_claw", "titan_plate", "storm_core", "extinction_heart");
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(out -> Arrays.stream(find("_spawn_egg")).forEach(out::accept));
	}

	private static void after(ResourceKey<CreativeModeTab> tab, Item anchor, String... names) {
		ItemLike[] items = Arrays.stream(names).flatMap(name -> Arrays.stream(find(name))).toArray(ItemLike[]::new);
		CreativeModeTabEvents.modifyOutputEvent(tab).register(out -> out.insertAfter(anchor, items));
	}

	/** A leading underscore matches every item with that suffix, in tier order. */
	private static Item[] find(String name) {
		Item[] found = ModItems.ALL.entrySet().stream().filter(e -> name.startsWith("_") ? e.getKey().endsWith(name) : e.getKey().equals(name)).map(java.util.Map.Entry::getValue).toArray(Item[]::new);
		if (found.length == 0) throw new IllegalStateException("no items match " + name);
		return found;
	}
}
