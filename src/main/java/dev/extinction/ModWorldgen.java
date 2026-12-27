package dev.extinction;

import java.util.function.Predicate;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectionContext;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.GenerationStep;

public final class ModWorldgen {
	static void init() {
		ore("ore_amber", BiomeSelectors.foundInOverworld());
		ore("ore_cretacite", BiomeSelectors.foundInOverworld());
		ore("ore_pyrolite", BiomeSelectors.foundInTheNether());
		ore("ore_iridium", BiomeSelectors.foundInTheEnd());

		Predicate<BiomeSelectionContext> jungle = BiomeSelectors.tag(BiomeTags.IS_JUNGLE), forest = BiomeSelectors.tag(BiomeTags.IS_FOREST),
			savanna = BiomeSelectors.tag(BiomeTags.IS_SAVANNA), badlands = BiomeSelectors.tag(BiomeTags.IS_BADLANDS), taiga = BiomeSelectors.tag(BiomeTags.IS_TAIGA),
			plains = BiomeSelectors.includeByKey(Biomes.PLAINS, Biomes.SUNFLOWER_PLAINS), desert = BiomeSelectors.includeByKey(Biomes.DESERT),
			swamp = BiomeSelectors.includeByKey(Biomes.SWAMP, Biomes.MANGROVE_SWAMP), hills = BiomeSelectors.tag(BiomeTags.IS_HILL), beach = BiomeSelectors.tag(BiomeTags.IS_BEACH);
		BiomeModifications.addSpawn(jungle.or(forest).or(plains).or(savanna).or(badlands), MobCategory.MONSTER, ModEntities.VELOCIRAPTOR, 30, 3, 5);
		BiomeModifications.addSpawn(jungle.or(swamp), MobCategory.MONSTER, ModEntities.DILOPHOSAURUS, 35, 1, 2);
		BiomeModifications.addSpawn(savanna.or(badlands).or(jungle).or(plains), MobCategory.MONSTER, ModEntities.TYRANNOSAURUS, 4, 1, 1);
		BiomeModifications.addSpawn(plains.or(savanna).or(forest), MobCategory.CREATURE, ModEntities.TRICERATOPS, 10, 2, 4);
		BiomeModifications.addSpawn(forest.or(taiga).or(jungle), MobCategory.CREATURE, ModEntities.STEGOSAURUS, 10, 1, 3);
		BiomeModifications.addSpawn(plains.or(savanna).or(swamp), MobCategory.CREATURE, ModEntities.BRACHIOSAURUS, 5, 1, 2);
		BiomeModifications.addSpawn(plains.or(forest).or(jungle).or(savanna), MobCategory.CREATURE, ModEntities.DODO, 10, 3, 5);
		BiomeModifications.addSpawn(hills.or(beach).or(badlands).or(desert), MobCategory.CREATURE, ModEntities.PTERANODON, 12, 2, 4);
	}

	private static void ore(String name, Predicate<BiomeSelectionContext> where) {
		BiomeModifications.addFeature(where, GenerationStep.Decoration.UNDERGROUND_ORES, ResourceKey.create(Registries.PLACED_FEATURE, Extinction.id(name)));
	}
}
