package dev.extinction;

import dev.extinction.entity.Boulder;
import dev.extinction.entity.Dino;
import dev.extinction.entity.Species;
import dev.extinction.entity.Venom;
import dev.extinction.entity.boss.BossDino;
import dev.extinction.entity.boss.Broodmother;
import dev.extinction.entity.boss.OmegaRex;
import dev.extinction.entity.boss.RedGiant;
import dev.extinction.entity.boss.Skytyrant;
import dev.extinction.entity.boss.Stonehide;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.levelgen.Heightmap;

public final class ModEntities {
	private static final Map<EntityType<?>, Species> SPECIES = new HashMap<>();
	public static final Map<String, EntityType<? extends Entity>> EGGS = new LinkedHashMap<>();

	public static final EntityType<Dino> VELOCIRAPTOR = dino(Species.VELOCIRAPTOR, 0.9F, 1.5F, 1.55F);
	public static final EntityType<Dino> DILOPHOSAURUS = dino(Species.DILOPHOSAURUS, 1.1F, 2.0F, 2.15F);
	public static final EntityType<Dino> TYRANNOSAURUS = dino(Species.TYRANNOSAURUS, 2.8F, 4.0F, 3.85F);
	public static final EntityType<Dino> TRICERATOPS = dino(Species.TRICERATOPS, 2.2F, 2.4F, 2.75F);
	public static final EntityType<Dino> STEGOSAURUS = dino(Species.STEGOSAURUS, 1.9F, 2.3F, 2.6F);
	public static final EntityType<Dino> BRACHIOSAURUS = dino(Species.BRACHIOSAURUS, 3.4F, 6.0F, 5.85F);
	public static final EntityType<Dino> PTERANODON = dino(Species.PTERANODON, 1.3F, 1.2F, 1.2F);

	public static final EntityType<Dino> DODO = dino(Species.DODO, 0.7F, 1.0F, 0.9F);

	public static final EntityType<Broodmother> BROODMOTHER = boss("broodmother", Broodmother::new, 2.2F, 3.4F, BossDino.attributes(300, 24.7, 0.36));
	public static final EntityType<Stonehide> STONEHIDE = boss("stonehide", Stonehide::new, 3.8F, 3.4F, BossDino.attributes(450, 44.2, 0.25));
	public static final EntityType<Skytyrant> SKYTYRANT = boss("skytyrant", Skytyrant::new, 3.2F, 2.8F, BossDino.attributes(420, 61.7, 0.3));
	public static final EntityType<OmegaRex> OMEGA_REX = boss("omega_rex", OmegaRex::new, 4.4F, 7.6F, BossDino.attributes(900, 112, 0.31));
	/** Rides the Omega Rex, then fights on foot. */
	public static final EntityType<RedGiant> RED_GIANT = boss("red_giant", RedGiant::new, 2.9F, 6.2F, BossDino.attributes(1200, 115, 0.35));

	/** Bloodmoon's. Comes for whoever has it, and leaves nothing behind but that. */
	public static final EntityType<dev.extinction.entity.boss.LastOwner> LAST_OWNER = duelist();

	public static final EntityType<Venom> VENOM = reg("venom", EntityType.Builder.<Venom>of(Venom::new, MobCategory.MISC).noLootTable().sized(0.35F, 0.35F).clientTrackingRange(6).updateInterval(2));
	public static final EntityType<Boulder> BOULDER = reg("boulder", EntityType.Builder.<Boulder>of(Boulder::new, MobCategory.MISC).noLootTable().noSave().fireImmune().sized(0.9F, 0.9F).clientTrackingRange(10).updateInterval(2));

	public static final EntityType<dev.extinction.entity.RoarBlast> ROAR_BLAST = reg("roar_blast", EntityType.Builder.<dev.extinction.entity.RoarBlast>of(dev.extinction.entity.RoarBlast::new, MobCategory.MISC).noLootTable().noSave().fireImmune().sized(1.2F, 1.2F).clientTrackingRange(10).updateInterval(1));
	public static final EntityType<dev.extinction.entity.Omen> OMEN = reg("omen", EntityType.Builder.<dev.extinction.entity.Omen>of(dev.extinction.entity.Omen::new, MobCategory.MISC).noLootTable().noSave().fireImmune().sized(1.7F, 2.4F).clientTrackingRange(10));

	public static Species speciesOf(EntityType<?> type) {
		return SPECIES.get(type);
	}

	public static EntityType<?> typeOf(Species species) {
		return EGGS.get(species.id);
	}

	private static EntityType<Dino> dino(Species s, float width, float height, float seat) {
		EntityType.Builder<Dino> builder = EntityType.Builder.<Dino>of(Dino::new, s.mood == Species.Mood.HUNTER ? MobCategory.MONSTER : MobCategory.CREATURE)
			.sized(width, height).passengerAttachments(seat).clientTrackingRange(10);
		if (s.mood == Species.Mood.HUNTER) builder.notInPeaceful();
		EntityType<Dino> type = reg(s.id, builder);
		SPECIES.put(type, s);
		EGGS.put(s.id, type);
		FabricDefaultAttributeRegistry.register(type, Dino.attributes(s));
		if (s.mood == Species.Mood.HUNTER) SpawnPlacements.register(type, SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Dino::checkHunterSpawn);
		else SpawnPlacements.register(type, SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, s == Species.PTERANODON ? net.minecraft.world.entity.Mob::checkMobSpawnRules : Animal::checkAnimalSpawnRules);
		return type;
	}

	private static <T extends BossDino> EntityType<T> boss(String name, EntityType.EntityFactory<T> factory, float width, float height, net.minecraft.world.entity.ai.attributes.AttributeSupplier.Builder attributes) {
		EntityType<T> type = reg(name, EntityType.Builder.of(factory, MobCategory.MONSTER).sized(width, height).fireImmune().clientTrackingRange(12).updateInterval(2).notInPeaceful());
		EGGS.put(name, type);
		FabricDefaultAttributeRegistry.register(type, attributes);
		return type;
	}

	private static EntityType<dev.extinction.entity.boss.LastOwner> duelist() {
		EntityType<dev.extinction.entity.boss.LastOwner> type = reg("last_owner", EntityType.Builder.of(dev.extinction.entity.boss.LastOwner::new, MobCategory.MONSTER).sized(0.6F, 1.8F).eyeHeight(1.62F).noLootTable().noSave().fireImmune().clientTrackingRange(12).updateInterval(1).notInPeaceful());
		EGGS.put("last_owner", type);
		FabricDefaultAttributeRegistry.register(type, BossDino.attributes(400, 112, 0.33).add(net.minecraft.world.entity.ai.attributes.Attributes.STEP_HEIGHT, 1.1));
		return type;
	}

	private static <T extends Entity> EntityType<T> reg(String name, EntityType.Builder<T> builder) {
		ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, Extinction.id(name));
		return Registry.register(BuiltInRegistries.ENTITY_TYPE, key, builder.build(key));
	}

	static void init() {}
}
