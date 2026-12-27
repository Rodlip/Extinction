package dev.extinction;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DropExperienceBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

public final class ModBlocks {
	public static final Map<String, Block> ALL = new LinkedHashMap<>();

	public static final Block AMBER_ORE = ore("amber_ore", MapColor.STONE, 3.0F, SoundType.STONE, 3, 7, 0);
	public static final Block DEEPSLATE_AMBER_ORE = ore("deepslate_amber_ore", MapColor.DEEPSLATE, 4.5F, SoundType.DEEPSLATE, 3, 7, 0);
	public static final Block CRETACITE_ORE = ore("cretacite_ore", MapColor.DEEPSLATE, 5.5F, SoundType.DEEPSLATE, 0, 0, 0);
	public static final Block PYROLITE_ORE = ore("pyrolite_ore", MapColor.NETHER, 7.0F, SoundType.NETHER_ORE, 0, 0, 6);
	public static final Block IRIDIUM_ORE = ore("iridium_ore", MapColor.SAND, 9.0F, SoundType.STONE, 0, 0, 4);
	public static final Block AMBER_BLOCK = metal("amber_block", MapColor.COLOR_ORANGE, 5.0F, 7);
	public static final Block CRETACITE_BLOCK = metal("cretacite_block", MapColor.COLOR_GREEN, 8.0F, 0);
	public static final Block PYROLITE_BLOCK = metal("pyrolite_block", MapColor.COLOR_RED, 12.0F, 10);
	public static final Block IRIDIUM_BLOCK = metal("iridium_block", MapColor.COLOR_LIGHT_BLUE, 20.0F, 4);
	public static final Block ALTAR = reg("primeval_altar", PrimevalAltarBlock::new,
		BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).requiresCorrectToolForDrops().strength(12.0F, 1200.0F).sound(SoundType.DEEPSLATE_BRICKS).lightLevel(s -> 10).noOcclusion());

	private static Block ore(String name, MapColor color, float hardness, SoundType sound, int xpMin, int xpMax, int light) {
		return reg(name, p -> new DropExperienceBlock(UniformInt.of(xpMin, xpMax), p),
			BlockBehaviour.Properties.of().mapColor(color).requiresCorrectToolForDrops().strength(hardness, 3.0F + hardness).sound(sound).lightLevel(s -> light));
	}

	private static Block metal(String name, MapColor color, float hardness, int light) {
		return reg(name, Block::new, BlockBehaviour.Properties.of().mapColor(color).requiresCorrectToolForDrops().strength(hardness, hardness + 4).sound(SoundType.METAL).lightLevel(s -> light));
	}

	private static Block reg(String name, Function<BlockBehaviour.Properties, Block> factory, BlockBehaviour.Properties properties) {
		Block block = Blocks.register(ResourceKey.create(Registries.BLOCK, Extinction.id(name)), factory, properties);
		ALL.put(name, block);
		return block;
	}

	static void init() {}
}
