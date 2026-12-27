package dev.extinction.test;

import dev.extinction.Extinction;
import dev.extinction.ModBlocks;
import dev.extinction.ModEntities;
import dev.extinction.ModItems;
import dev.extinction.entity.Dino;
import dev.extinction.entity.boss.BossDino;
import dev.extinction.entity.boss.OmegaRex;
import dev.extinction.entity.boss.RedGiant;
import dev.extinction.gear.GearEffects;
import dev.extinction.gear.Tier;
import dev.extinction.strike.StrikeManager;
import dev.extinction.strike.StrikeTimeline;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.Vec3;

public class ServerTests {
	private static void check(GameTestHelper t, boolean ok, String what) {
		if (!ok) throw t.assertionException(net.minecraft.network.chat.Component.literal(what));
	}

	/** Vanilla's mock player is always creative and never "loaded", so nothing can hurt it. This one is mortal. */
	private static ServerPlayer survivor(GameTestHelper t) {
		var server = t.getLevel().getServer();
		var cookie = net.minecraft.server.network.CommonListenerCookie.createInitial(new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "survivor"), false);
		ServerPlayer player = new ServerPlayer(server, t.getLevel(), cookie.gameProfile(), cookie.clientInformation());
		var connection = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
		new io.netty.channel.embedded.EmbeddedChannel(connection);
		server.getPlayerList().placeNewPlayer(connection, player, cookie);
		player.setGameMode(GameType.SURVIVAL);
		player.connection.handleAcceptPlayerLoad(new net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket());
		return player;
	}

	private static BlockPos arena(GameTestHelper t, int radius) {
		return arena(t, radius, t.absolutePos(new BlockPos(4, 1, 4)));
	}

	private static BlockPos arena(GameTestHelper t, int radius, BlockPos c) {
		ServerLevel level = t.getLevel();
		int chunks = (radius >> 4) + 3;
		for (int x = -chunks; x <= chunks; x++) for (int z = -chunks; z <= chunks; z++) level.setChunkForced((c.getX() >> 4) + x, (c.getZ() >> 4) + z, true);
		for (BlockPos p : BlockPos.betweenClosed(c.offset(-radius, -2, -radius), c.offset(radius, 16, radius))) level.setBlock(p, (p.getY() < c.getY() ? Blocks.STONE : Blocks.AIR).defaultBlockState(), 2);
		return c;
	}

	/** Every JSON the generator writes must survive the real parsers. */
	@GameTest
	public void dataLoads(GameTestHelper t) {
		var server = t.getLevel().getServer();
		long recipes = server.getRecipeManager().getRecipes().stream().filter(r -> r.id().identifier().getNamespace().equals(Extinction.ID)).count();
		check(t, recipes == 75, "expected 75 recipes, got " + recipes);
		var loot = server.reloadableRegistries();
		for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
			if (!BuiltInRegistries.ENTITY_TYPE.getKey(type).getNamespace().equals(Extinction.ID)) continue;
			type.getDefaultLootTable().ifPresent(key -> check(t, loot.getLootTable(key) != LootTable.EMPTY, "no loot table for " + type));
		}
		ModBlocks.ALL.forEach((name, block) -> check(t, loot.getLootTable(block.getLootTable().orElseThrow()) != LootTable.EMPTY, "no loot table for " + name));
		var access = t.getLevel().registryAccess();
		for (String s : List.of("arena_verdant", "arena_scorched", "arena_frozen", "fossil_dig")) {
			check(t, access.lookupOrThrow(Registries.STRUCTURE).containsKey(Extinction.id(s)), "structure " + s);
			check(t, t.getLevel().getStructureTemplateManager().get(Extinction.id(s)).isPresent(), "template " + s);
		}
		BlockPos at = t.absolutePos(new BlockPos(0, 2, 0));
		var arena = t.getLevel().getStructureTemplateManager().get(Extinction.id("arena_verdant")).orElseThrow();
		var info = new net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings();
		check(t, arena.filterBlocks(at, info, ModBlocks.ALTAR).size() == 1, "arena must contain its altar");
		check(t, arena.filterBlocks(at, info, Blocks.BONE_BLOCK).size() > 50, "arena must contain ribs");
		var dig = t.getLevel().getStructureTemplateManager().get(Extinction.id("fossil_dig")).orElseThrow();
		check(t, dig.filterBlocks(at, info, Blocks.BARREL).size() == 2, "dig must contain loot");
		for (String s : List.of("ore_amber", "ore_cretacite", "ore_pyrolite", "ore_iridium")) check(t, access.lookupOrThrow(Registries.PLACED_FEATURE).containsKey(Extinction.id(s)), s);
		check(t, access.lookupOrThrow(Registries.DAMAGE_TYPE).containsKey(StrikeManager.METEOR), "damage type");
		for (String s : List.of("root", "chicxulub", "omega_rex", "red_giant")) check(t, server.getAdvancements().get(Extinction.id(s)) != null, "advancement " + s);
		t.succeed();
	}

	@GameTest
	public void miningTiers(GameTestHelper t) {
		String[] ores = {"amber_ore", "cretacite_ore", "pyrolite_ore", "iridium_ore"};
		// Which ores each pickaxe can harvest, as a prefix of the list above.
		Object[][] table = {{"minecraft:stone_pickaxe", 0}, {"minecraft:iron_pickaxe", 1}, {"minecraft:diamond_pickaxe", 2}, {"minecraft:netherite_pickaxe", 2},
			{"extinction:amber_pickaxe", 2}, {"extinction:cretacite_pickaxe", 3}, {"extinction:pyrolite_pickaxe", 4}, {"extinction:iridium_pickaxe", 4}};
		for (Object[] row : table) {
			ItemStack pick = new ItemStack(BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.parse((String) row[0])));
			for (int i = 0; i < ores.length; i++) check(t, pick.isCorrectToolForDrops(ModBlocks.ALL.get(ores[i]).defaultBlockState()) == i < (int) row[1], row[0] + " vs " + ores[i]);
		}
		t.succeed();
	}

	/** Every living thing in the mod has an egg, and using it on the ground spawns that exact mob. */
	@GameTest(maxTicks = 40, skyAccess = true, padding = 30)
	public void everyMobHasAWorkingEgg(GameTestHelper t) {
		ServerLevel level = t.getLevel();
		BlockPos c = arena(t, 12);
		ServerPlayer player = survivor(t);
		player.teleportTo(c.getX(), c.getY(), c.getZ() - 5);
		int eggs = 0;
		for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
			var id = BuiltInRegistries.ENTITY_TYPE.getKey(type);
			if (!id.getNamespace().equals(Extinction.ID) || List.of(ModEntities.VENOM, ModEntities.BOULDER, ModEntities.OMEN, ModEntities.ROAR_BLAST).contains(type)) continue;
			var egg = ModItems.ALL.get(id.getPath() + "_spawn_egg");
			check(t, egg != null, "no spawn egg for " + id);
			player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(egg));
			BlockPos ground = c.below();
			var hit = new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(ground).add(0, 0.5, 0), net.minecraft.core.Direction.UP, ground, false);
			egg.useOn(new net.minecraft.world.item.context.UseOnContext(player, net.minecraft.world.InteractionHand.MAIN_HAND, hit));
			var found = level.getEntities((Entity) null, new net.minecraft.world.phys.AABB(c).inflate(4), e -> e.getType() == type);
			check(t, found.size() == 1, id + " egg spawned " + found.size());
			found.forEach(Entity::discard);
			eggs++;
		}
		Extinction.LOGGER.info("[eggs] {} mobs, every egg works", eggs);
		level.getServer().getPlayerList().remove(player);
		t.succeed();
	}

	/** Dodos from a world saved before the nerf come back with the new numbers. */
	@GameTest
	public void oldDodosAreToned(GameTestHelper t) {
		ServerLevel level = t.getLevel();
		Dino old = ModEntities.DODO.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
		check(t, old.getAttributeValue(Attributes.ATTACK_DAMAGE) == 2.5 && old.getAttributeValue(Attributes.MOVEMENT_SPEED) == 0.27, "fresh dodo stats");
		old.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(4);
		old.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.33);
		var out = net.minecraft.world.level.storage.TagValueOutput.createWithContext(net.minecraft.util.ProblemReporter.DISCARDING, level.registryAccess());
		old.saveWithoutId(out);
		var saved = out.buildResult();
		check(t, saved.toString().contains("0.33"), "old speed really is in the save");
		Dino copy = ModEntities.DODO.create(level, net.minecraft.world.entity.EntitySpawnReason.LOAD);
		copy.load(net.minecraft.world.level.storage.TagValueInput.create(net.minecraft.util.ProblemReporter.DISCARDING, level.registryAccess(), saved));
		check(t, copy.getAttributeValue(Attributes.ATTACK_DAMAGE) == 2.5 && copy.getAttributeValue(Attributes.MOVEMENT_SPEED) == 0.27, "old dodo gets the new stats");
		t.succeed();
	}

	/** A real punch sends the flock; they keep to one target until it dies, then take the next. */
	@GameTest(maxTicks = 700, skyAccess = true, padding = 50)
	public void dodosHuntUntilDead(GameTestHelper t) {
		ServerLevel level = t.getLevel();
		BlockPos c = arena(t, 14);
		ServerPlayer owner = survivor(t);
		owner.teleportTo(c.getX() + 0.5, c.getY(), c.getZ() - 4.5);
		var flock = new java.util.ArrayList<Dino>();
		for (int i = 0; i < 4; i++) {
			Dino d = ModEntities.DODO.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
			d.snapTo(c.getX() - 2 + i, c.getY(), c.getZ() - 5, 0, 0);
			level.addFreshEntity(d);
			d.tame(owner);
			flock.add(d);
		}
		Dino sitter = flock.get(3);
		sitter.setOrderedToSit(true);
		var foes = new java.util.ArrayList<net.minecraft.world.entity.Mob>();
		for (int i = 0; i < 3; i++) {
			var golem = EntityTypes.IRON_GOLEM.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
			golem.snapTo(c.getX() - 4 + i * 4, c.getY(), c.getZ() + 5, 0, 0);
			golem.setNoAi(true);
			golem.setPersistenceRequired();
			golem.getAttribute(Attributes.MAX_HEALTH).setBaseValue(60);
			golem.setHealth(60);
			level.addFreshEntity(golem);
			foes.add(golem);
		}
		var first = foes.get(0);
		var second = foes.get(1);
		var bystander = foes.get(2);
		List<Dino> hunters = flock.subList(0, 3);
		t.runAfterDelay(10, () -> {
			for (Dino d : flock) check(t, d.getTarget() == null, "calm until the owner attacks");
			owner.attack(first);
			for (Dino d : hunters) check(t, d.getTarget() == first, "flock joins the owner's first punch");
			check(t, sitter.getTarget() == null, "sitting dodos stay out of it");
			owner.attack(hunters.get(1));
			check(t, hunters.get(0).getTarget() == first, "own pets are never targets");
		});
		t.runAfterDelay(40, () -> {
			// Distractions: another enemy hits a dodo, and the owner hits something else.
			hunters.get(0).hurtServer(level, level.damageSources().mobAttack(bystander), 2);
			owner.attack(second);
		});
		boolean[] done = {false, false};
		t.onEachTick(() -> {
			if (done[1] || t.getTick() < 45) return;
			if (first.isAlive()) for (Dino d : hunters) check(t, d.getTarget() == first, "must not let go while the first target lives");
			else if (!done[0]) {
				done[0] = true;
				Extinction.LOGGER.info("[dodo] first target dead at tick {}", t.getTick());
			}
			if (done[0] && !second.isAlive()) {
				done[1] = true;
				Extinction.LOGGER.info("[dodo] second target dead at tick {}", t.getTick());
				t.runAfterDelay(5, () -> {
					for (Dino d : hunters) check(t, d.isAlive() && d.getTarget() == null, "stands down when the work is done");
					check(t, bystander.getHealth() == bystander.getMaxHealth(), "never touched what the owner did not attack");
					check(t, sitter.getTarget() == null, "sitter still sitting");
					flock.forEach(Entity::discard);
					foes.forEach(Entity::discard);
					level.getServer().getPlayerList().remove(owner);
					t.succeed();
				});
			}
		});
	}

	/** Each set grants exactly its own bonus; Iridium grants all of them. */
	@GameTest(maxTicks = 400, skyAccess = true, padding = 30)
	public void setBonuses(GameTestHelper t) {
		ServerLevel level = t.getLevel();
		BlockPos c = arena(t, 8);
		ServerPlayer p = survivor(t);
		p.setGameMode(GameType.SURVIVAL);
		p.teleportTo(c.getX() + 0.5, c.getY(), c.getZ() + 0.5);
		var fx = List.of(net.minecraft.world.effect.MobEffects.REGENERATION, net.minecraft.world.effect.MobEffects.SPEED, net.minecraft.world.effect.MobEffects.JUMP_BOOST,
			net.minecraft.world.effect.MobEffects.FIRE_RESISTANCE, net.minecraft.world.effect.MobEffects.STRENGTH, net.minecraft.world.effect.MobEffects.RESISTANCE);
		// Expected effects, in the order above.
		String[] want = {"100000", "011000", "000100", "111111"};
		EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
		String[] names = {"helmet", "chestplate", "leggings", "boots"};
		for (Tier tier : Tier.values()) {
			int at = 5 + tier.ordinal() * 60;
			t.runAfterDelay(at, () -> {
				p.removeAllEffects();
				for (int i = 0; i < 4; i++) p.setItemSlot(slots[i], new ItemStack(ModItems.ALL.get(tier.id + "_" + names[i])));
				p.setHealth(6);
			});
			t.runAfterDelay(at + 25, () -> {
				StringBuilder got = new StringBuilder();
				for (var effect : fx) got.append(p.hasEffect(effect) ? '1' : '0');
				check(t, got.toString().equals(want[tier.ordinal()]), tier + " effects " + got + ", wanted " + want[tier.ordinal()]);
				p.setHealth(p.getMaxHealth());
				LivingEntity zombie = EntityTypes.ZOMBIE.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
				zombie.snapTo(c.getX() + 2, c.getY(), c.getZ(), 0, 0);
				level.addFreshEntity(zombie);
				p.damageCooldownTime = 0;
				check(t, p.hurtServer(level, level.damageSources().mobAttack(zombie), 6), tier + ": the zombie's hit must land");
				boolean burns = tier == Tier.PYROLITE || tier == Tier.IRIDIUM;
				check(t, zombie.isOnFire() == burns, tier + " burning attackers should be " + burns);
				zombie.discard();
			});
			t.runAfterDelay(at + 50, () -> {
				p.setHealth(p.getMaxHealth());
				p.damageCooldownTime = 0;
				boolean hurt = p.hurtServer(level, level.damageSources().fall(), 8);
				check(t, hurt == (tier != Tier.IRIDIUM), tier + " fall damage applied: " + hurt);
			});
		}
		t.runAfterDelay(260, () -> {
			level.getServer().getPlayerList().remove(p);
			t.succeed();
		});
	}

	/** The regeneration bonus has to heal, not just show its icon: hungry player, so nothing else does. */
	@GameTest(maxTicks = 260, skyAccess = true, padding = 30)
	public void setRegenerationHeals(GameTestHelper t) {
		ServerLevel level = t.getLevel();
		BlockPos c = arena(t, 6);
		EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
		String[] names = {"helmet", "chestplate", "leggings", "boots"};
		var healed = new java.util.EnumMap<Tier, Float>(Tier.class);
		for (Tier tier : List.of(Tier.AMBER, Tier.CRETACITE, Tier.IRIDIUM)) {
			ServerPlayer p = survivor(t);
			p.teleportTo(c.getX() + 0.5, c.getY(), c.getZ() + 0.5);
			p.getFoodData().setFoodLevel(10);
			for (int i = 0; i < 4; i++) p.setItemSlot(slots[i], new ItemStack(ModItems.ALL.get(tier.id + "_" + names[i])));
			t.runAfterDelay(5, () -> p.setHealth(1));
			// Without a real connection nobody ticks this player.
			for (int i = 1; i < 205; i++) t.runAfterDelay(i, p::doTick);
			t.runAfterDelay(205, () -> {
				healed.put(tier, p.getHealth() - 1);
				level.getServer().getPlayerList().remove(p);
			});
		}
		t.runAfterDelay(210, () -> {
			Extinction.LOGGER.info("[regen] healed in 200 ticks: {}", healed);
			check(t, healed.get(Tier.CRETACITE) == 0, "nothing else heals: " + healed);
			check(t, healed.get(Tier.AMBER) >= 3 && healed.get(Tier.AMBER) <= 5, "amber heals gently: " + healed);
			check(t, healed.get(Tier.IRIDIUM) >= 7 && healed.get(Tier.IRIDIUM) <= 10, "iridium heals: " + healed);
			t.succeed();
		});
	}

	private static net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment> ench(GameTestHelper t, net.minecraft.resources.ResourceKey<net.minecraft.world.item.enchantment.Enchantment> key) {
		return t.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(key);
	}

	/** Every piece of gear takes exactly what its netherite twin takes, by book and at the table, and Iridium rolls better than gold. */
	@GameTest
	public void gearEnchantsLikeVanilla(GameTestHelper t) {
		var reg = t.getLevel().registryAccess();
		var all = reg.lookupOrThrow(Registries.ENCHANTMENT);
		var table = all.get(net.minecraft.tags.EnchantmentTags.IN_ENCHANTING_TABLE);
		var rnd = net.minecraft.util.RandomSource.create(66);
		int pairs = 0, takes = 0;
		for (String piece : List.of("sword", "pickaxe", "axe", "shovel", "hoe", "helmet", "chestplate", "leggings", "boots")) {
			ItemStack twin = new ItemStack(BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.withDefaultNamespace("netherite_" + piece)));
			check(t, twin.isEnchantable(), "netherite twin found for " + piece);
			for (Tier tier : Tier.values()) {
				ItemStack ours = new ItemStack(ModItems.ALL.get(tier.id + "_" + piece));
				check(t, ours.isEnchantable(), ours + " goes in the table");
				for (var e : all.listElements().toList()) {
					check(t, e.value().canEnchant(ours) == e.value().canEnchant(twin) && e.value().isPrimaryItem(ours) == e.value().isPrimaryItem(twin), tier + " " + piece + " differs from netherite on " + e.key());
					pairs++;
					if (e.value().canEnchant(ours)) takes++;
				}
				check(t, net.minecraft.world.item.enchantment.EnchantmentHelper.enchantItem(rnd, ours, 30, reg, table).isEnchanted(), tier + " " + piece + " came out of the table plain");
			}
			double[] quality = new double[2];
			String[] ids = {"minecraft:golden_" + piece, "extinction:iridium_" + piece};
			for (int k = 0; k < 2; k++) for (int i = 0; i < 6000; i++) {
				ItemStack rolled = net.minecraft.world.item.enchantment.EnchantmentHelper.enchantItem(rnd, new ItemStack(BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.parse(ids[k]))), 30, reg, table);
				for (var en : rolled.getEnchantments().entrySet()) if (en.getIntValue() == en.getKey().value().getMaxLevel()) quality[k]++;
			}
			Extinction.LOGGER.info("[enchant] {}: max-level enchantments per item, gold {} iridium {}", piece, quality[0] / 6000, quality[1] / 6000);
			check(t, quality[1] > quality[0], "iridium " + piece + " should beat gold");
		}
		Extinction.LOGGER.info("[enchant] {} gear and enchantment pairs match netherite, {} of them allowed", pairs, takes);
		t.succeed();
	}

	/** The enchantments have to do something, and an upgrade must not eat them. */
	@GameTest(maxTicks = 60, skyAccess = true, padding = 30)
	public void enchantmentsWork(GameTestHelper t) {
		ServerLevel level = t.getLevel();
		BlockPos c = arena(t, 8);
		ServerPlayer p = survivor(t);
		p.teleportTo(c.getX() + 0.5, c.getY(), c.getZ() + 0.5);
		var key = net.minecraft.world.item.enchantment.Enchantments.SHARPNESS;
		float[] dealt = new float[2];
		boolean[] burning = new boolean[2];
		ItemStack sword = new ItemStack(ModItems.ALL.get("pyrolite_sword"));
		t.runAfterDelay(5, () -> {
			for (int i = 0; i < 2; i++) {
				if (i == 1) {
					sword.enchant(ench(t, key), 5);
					sword.enchant(ench(t, net.minecraft.world.item.enchantment.Enchantments.FIRE_ASPECT), 2);
				}
				p.setItemSlot(EquipmentSlot.MAINHAND, sword);
				for (int k = 0; k < 40; k++) p.doTick();
				var golem = EntityTypes.IRON_GOLEM.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
				golem.snapTo(c.getX() + 2.5, c.getY(), c.getZ() + 0.5, 0, 0);
				golem.setNoAi(true);
				level.addFreshEntity(golem);
				p.attack(golem);
				dealt[i] = golem.getMaxHealth() - golem.getHealth();
				burning[i] = golem.isOnFire();
				golem.discard();
			}
			Extinction.LOGGER.info("[enchant] pyrolite sword hit {} plain, {} with Sharpness V", dealt[0], dealt[1]);
			check(t, dealt[0] > 0 && Math.abs(dealt[1] - dealt[0] - 3) < 0.01, "Sharpness V adds 3 damage: " + dealt[0] + " then " + dealt[1]);
			check(t, !burning[0] && burning[1], "Fire Aspect sets it alight");

			// Smithing upgrade, through the real recipe.
			var in = new net.minecraft.world.item.crafting.SmithingRecipeInput(new ItemStack(ModItems.ALL.get("storm_core")), sword, new ItemStack(ModItems.ALL.get("iridium_ingot")));
			ItemStack up = level.recipeAccess().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.SMITHING, in, level).orElseThrow().value().assemble(in);
			check(t, up.is(ModItems.ALL.get("iridium_sword")) && up.getEnchantments().getLevel(ench(t, key)) == 5, "upgrade keeps the enchantments: " + up);

			// Mining, with real loot tables.
			var ore = dev.extinction.ModBlocks.ALL.get("iridium_ore").defaultBlockState();
			ItemStack plain = new ItemStack(ModItems.ALL.get("iridium_pickaxe")), fortune = plain.copy(), silk = plain.copy(), fast = plain.copy();
			fortune.enchant(ench(t, net.minecraft.world.item.enchantment.Enchantments.FORTUNE), 3);
			silk.enchant(ench(t, net.minecraft.world.item.enchantment.Enchantments.SILK_TOUCH), 1);
			fast.enchant(ench(t, net.minecraft.world.item.enchantment.Enchantments.EFFICIENCY), 5);
			int a = 0, b = 0;
			for (int i = 0; i < 400; i++) {
				for (ItemStack s : net.minecraft.world.level.block.Block.getDrops(ore, level, c, null, p, plain)) a += s.getCount();
				for (ItemStack s : net.minecraft.world.level.block.Block.getDrops(ore, level, c, null, p, fortune)) b += s.getCount();
			}
			Extinction.LOGGER.info("[enchant] 400 iridium ore dropped {} plain, {} with Fortune III", a, b);
			check(t, a == 400 && b > 700, "Fortune III pays off: " + a + " then " + b);
			check(t, net.minecraft.world.level.block.Block.getDrops(ore, level, c, null, p, silk).getFirst().is(ModItems.ALL.get("iridium_ore")), "Silk Touch gives the ore block");
			p.setOnGround(true);
			p.setItemSlot(EquipmentSlot.MAINHAND, plain);
			p.doTick();
			p.setOnGround(true);
			float slow = p.getDestroySpeed(ore);
			p.setItemSlot(EquipmentSlot.MAINHAND, fast);
			p.doTick();
			p.setOnGround(true);
			float quick = p.getDestroySpeed(ore);
			Extinction.LOGGER.info("[enchant] mining speed {} plain, {} with Efficiency V", slow, quick);
			check(t, quick > slow + 1, "Efficiency V speeds up mining: " + slow + " then " + quick);

			// Protection on armor.
			float[] lost = new float[2];
			for (int i = 0; i < 2; i++) {
				ItemStack chest = new ItemStack(ModItems.ALL.get("iridium_chestplate"));
				if (i == 1) chest.enchant(ench(t, net.minecraft.world.item.enchantment.Enchantments.PROTECTION), 4);
				p.setItemSlot(EquipmentSlot.CHEST, chest);
				p.doTick();
				p.setHealth(20);
				p.damageCooldownTime = 0;
				p.hurtServer(level, level.damageSources().generic(), 10);
				lost[i] = 20 - p.getHealth();
			}
			Extinction.LOGGER.info("[enchant] a 10 damage hit costs {} plain, {} with Protection IV", lost[0], lost[1]);
			check(t, lost[1] > 0 && lost[1] < lost[0] * 0.9, "Protection IV protects: " + lost[0] + " then " + lost[1]);
			level.getServer().getPlayerList().remove(p);
			t.succeed();
		});
	}

	/** Sharpness has to show on every boss in the best gear, and in every sword's power, and Efficiency V has to be felt on plain stone. */
	@GameTest(maxTicks = 400, skyAccess = true, padding = 60)
	public void enchantmentsAreFelt(GameTestHelper t) {
		ServerLevel level = t.getLevel();
		BlockPos c = arena(t, 14);
		ServerPlayer p = survivor(t);
		p.teleportTo(c.getX() + 0.5, c.getY(), c.getZ() - 3.5);
		var sharpness = ench(t, net.minecraft.world.item.enchantment.Enchantments.SHARPNESS);
		var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
		var problems = new java.util.ArrayList<String>();
		t.runAfterDelay(5, () -> {
			p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.STRENGTH, -1, 1));
			for (var type : List.of(ModEntities.BROODMOTHER, ModEntities.STONEHIDE, ModEntities.SKYTYRANT, ModEntities.OMEGA_REX, ModEntities.RED_GIANT)) {
				float[] dealt = new float[2];
				for (int i = 0; i < 2; i++) {
					ItemStack sword = new ItemStack(ModItems.ALL.get("iridium_sword"));
					if (i == 1) sword.enchant(sharpness, 5);
					p.setItemInHand(hand, sword);
					for (int k = 0; k < 40; k++) p.doTick();
					BossDino boss = type.create(level, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);
					boss.snapTo(c.getX() + 0.5, c.getY(), c.getZ() + 0.5, 180, 0);
					level.addFreshEntity(boss);
					p.attack(boss);
					dealt[i] = boss.getMaxHealth() - boss.getHealth();
					boss.discard();
				}
				Extinction.LOGGER.info("[felt] {}: {} plain, {} with Sharpness V", BuiltInRegistries.ENTITY_TYPE.getKey(type).getPath(), dealt[0], dealt[1]);
				if (dealt[1] < dealt[0] + 0.9F) problems.add(type + " " + dealt[0] + " then " + dealt[1]);
			}
			p.removeAllEffects();
			var stone = Blocks.STONE.defaultBlockState();
			float[] progress = new float[2];
			for (int i = 0; i < 2; i++) {
				ItemStack pick = new ItemStack(ModItems.ALL.get("iridium_pickaxe"));
				if (i == 1) pick.enchant(ench(t, net.minecraft.world.item.enchantment.Enchantments.EFFICIENCY), 5);
				p.setItemInHand(hand, pick);
				p.doTick();
				p.setOnGround(true);
				progress[i] = stone.getDestroyProgress(p, level, c.below());
			}
			Extinction.LOGGER.info("[felt] iridium on stone, share broken per tick: {} plain, {} with Efficiency V", progress[0], progress[1]);
			if (progress[0] >= 1 || progress[1] < 1) problems.add("Efficiency V should break stone instantly, and only then: " + progress[0] + " then " + progress[1]);
		});
		// The powers, one after another: the star takes a while to land.
		var dealt = new java.util.HashMap<String, Float>();
		int step = 0;
		for (Tier tier : Tier.values()) for (int i = 0; i < 2; i++) {
			int at = 20 + 40 * step++, level5 = i * 5;
			String key = tier.id + level5;
			net.minecraft.world.entity.Mob[] golem = {null};
			t.runAfterDelay(at, () -> {
				ItemStack sword = new ItemStack(ModItems.ALL.get(tier.id + "_sword"));
				if (level5 > 0) sword.enchant(sharpness, level5);
				p.getCooldowns().removeCooldown(p.getCooldowns().getCooldownGroup(sword));
				p.setItemInHand(hand, sword);
				p.teleportTo(c.getX() + 0.5, c.getY(), c.getZ() - 3.5);
				golem[0] = EntityTypes.IRON_GOLEM.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
				golem[0].snapTo(c.getX() + 0.5, c.getY(), c.getZ() + 0.5, 180, 0);
				golem[0].setNoAi(true);
				level.addFreshEntity(golem[0]);
				p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, golem[0].position().add(0, 1.4, 0));
				p.gameMode.useItem(p, level, sword, hand);
			});
			t.runAfterDelay(at + 35, () -> {
				dealt.put(key, golem[0].getMaxHealth() - golem[0].getHealth());
				golem[0].discard();
			});
		}
		t.runAfterDelay(20 + 40 * step, () -> {
			for (Tier tier : Tier.values()) {
				float plain = dealt.get(tier.id + 0), sharp = dealt.get(tier.id + 5);
				Extinction.LOGGER.info("[felt] {} power: {} plain, {} with Sharpness V", tier, plain, sharp);
				if (plain <= 0 || sharp < plain + 2.9F) problems.add(tier + " power " + plain + " then " + sharp);
			}
			level.getServer().getPlayerList().remove(p);
			check(t, problems.isEmpty(), problems.toString());
			t.succeed();
		});
	}

	/** Health is multiplied by the players within 200 blocks of the altar, past vanilla's 1024 limit, and the giant gets the same. */
	@GameTest(maxTicks = 200, skyAccess = true)
	public void bossHealthPerPlayer(GameTestHelper t) {
		ServerLevel level = t.getLevel();
		// Far from every other test, whose players would be counted too.
		BlockPos c = arena(t, 12, t.absolutePos(new BlockPos(4, 1, 5004)));
		level.setBlock(c, dev.extinction.ModBlocks.ALL.get("primeval_altar").defaultBlockState(), 3);
		var party = new java.util.ArrayList<ServerPlayer>();
		double[] away = {4, 150, 195, 230};
		for (double d : away) {
			ServerPlayer p = survivor(t);
			p.teleportTo(c.getX() + 0.5 + d, c.getY(), c.getZ() + 0.5);
			party.add(p);
		}
		ServerPlayer watcher = survivor(t);
		watcher.setGameMode(GameType.SPECTATOR);
		watcher.teleportTo(c.getX() + 3, c.getY(), c.getZ());
		party.add(watcher);
		ServerPlayer caller = party.get(0);
		caller.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(ModItems.EXTINCTION_TOTEM));
		var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(c), net.minecraft.core.Direction.UP, c, false);
		var result = caller.gameMode.useItemOn(caller, level, caller.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, hit);
		OmegaRex[] rex = {null};
		t.runAfterDelay(2, () -> {
			var found = near(level, c, OmegaRex.class);
			check(t, found.size() == 1, "the altar woke " + found.size() + ", click said " + result);
			rex[0] = found.getFirst();
			check(t, rex[0].getMaxHealth() == 2700 && rex[0].getHealth() == 2700, "three in range, so triple: " + rex[0].getHealth() + "/" + rex[0].getMaxHealth());
			// One walks into range halfway through the bar, another leaves.
			rex[0].setHealth(1350);
			party.get(3).teleportTo(c.getX() + 100.5, c.getY(), c.getZ() + 0.5);
		});
		t.runAfterDelay(30, () -> {
			check(t, rex[0].getMaxHealth() == 3600 && Math.abs(rex[0].getHealth() - 1800) < 1, "a latecomer raises it, same share of the bar: " + rex[0].getHealth() + "/" + rex[0].getMaxHealth());
			party.get(1).teleportTo(c.getX() + 400.5, c.getY(), c.getZ() + 0.5);
			party.get(2).teleportTo(c.getX() + 400.5, c.getY(), c.getZ() + 0.5);
		});
		t.runAfterDelay(60, () -> {
			check(t, rex[0].getMaxHealth() == 3600, "leaving does not lower it");
			var out = net.minecraft.world.level.storage.TagValueOutput.createWithContext(net.minecraft.util.ProblemReporter.DISCARDING, level.registryAccess());
			rex[0].saveWithoutId(out);
			OmegaRex copy = ModEntities.OMEGA_REX.create(level, net.minecraft.world.entity.EntitySpawnReason.LOAD);
			copy.load(net.minecraft.world.level.storage.TagValueInput.create(net.minecraft.util.ProblemReporter.DISCARDING, level.registryAccess(), out.buildResult()));
			check(t, copy.getMaxHealth() == 3600 && Math.abs(copy.getHealth() - 1800) < 1, "survives a save: " + copy.getHealth() + "/" + copy.getMaxHealth());
			rex[0].hurtServer(level, level.damageSources().genericKill(), 1_000_000);
		});
		t.runAfterDelay(100, () -> {
			var giants = near(level, c, dev.extinction.entity.boss.RedGiant.class);
			check(t, giants.size() == 1, "giants: " + giants.size());
			var giant = giants.getFirst();
			Extinction.LOGGER.info("[party] rex 2700 for three, 3600 for four; giant {}/{}", giant.getHealth(), giant.getMaxHealth());
			check(t, giant.getMaxHealth() == 4800 && giant.getHealth() == 4800, "the giant gets the same four: " + giant.getHealth() + "/" + giant.getMaxHealth());
			near(level, c, BossDino.class).forEach(Entity::discard);
			party.forEach(p -> level.getServer().getPlayerList().remove(p));
			t.succeed();
		});
	}

	private static void wear(GameTestHelper t, ServerPlayer p, Tier tier, int protection) {
		EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
		String[] names = {"helmet", "chestplate", "leggings", "boots"};
		for (int i = 0; i < 4; i++) {
			ItemStack piece = new ItemStack(ModItems.ALL.get(tier.id + "_" + names[i]));
			if (protection > 0) piece.enchant(ench(t, net.minecraft.world.item.enchantment.Enchantments.PROTECTION), protection);
			p.setItemSlot(slots[i], piece);
		}
	}

	/** Every attack of every boss, landed on a player in the gear for that fight: two real hits kill, one never does. */
	private void twoShot(GameTestHelper t, EntityType<? extends BossDino> type, Tier tier, int protection) {
		ServerLevel level = t.getLevel();
		BlockPos c = arena(t, 30);
		ServerPlayer p = survivor(t);
		wear(t, p, tier, protection);
		BossDino boss = type.create(level, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);
		boss.snapTo(c.getX() + 0.5, c.getY(), c.getZ() + 0.5, 0, 0);
		if (boss instanceof OmegaRex rex) rex.setRidden(false);
		p.teleportTo(c.getX() + 0.5, c.getY(), c.getZ() + 12.5);
		String id = BuiltInRegistries.ENTITY_TYPE.getKey(type).getPath();
		List<String> names = boss.attackNames();
		var hits = new java.util.LinkedHashMap<String, List<Float>>();
		double[] at = {12};
		String[] doing = {null};
		int start = 45, each = type == ModEntities.LAST_OWNER ? 165 : 120, end = start + names.size() * each;
		t.runAfterDelay(1, () -> level.addFreshEntity(boss));
		for (int i = 1; i < end; i++) t.runAfterDelay(i, () -> {
			// Nobody ticks a player without a connection. Keep them in place and top them up after each hit.
			p.teleportTo(c.getX() + 0.5, c.getY(), c.getZ() + 0.5 + at[0]);
			p.setDeltaMovement(Vec3.ZERO);
			p.doTick();
			check(t, p.isAlive(), id + " " + doing[0] + " killed in one hit");
			float lost = 20 - p.getHealth();
			if (doing[0] != null && lost > 1.01F) hits.get(doing[0]).add(Math.round(lost * 10) / 10F);
			p.setHealth(20);
			p.getFoodData().setFoodLevel(10);
			level.getEntitiesOfClass(Dino.class, new net.minecraft.world.phys.AABB(c).inflate(40)).forEach(Entity::discard);
		});
		for (int i = 0; i < names.size(); i++) {
			String name = names.get(i);
			hits.put(name, new java.util.ArrayList<>());
			t.runAfterDelay(start + i * each, () -> {
				doing[0] = name;
				at[0] = switch (name) {
					case "cuts" -> 1.8;
					case "dash", "moon" -> 8;
					case "bite", "punch" -> boss.getBbWidth() * 0.5 + 1.5;
					case "club", "tail", "stomp", "hammer", "tantrum" -> 4.5;
					default -> 12;
				};
				boss.setHealth(boss.getMaxHealth());
				boss.snapTo(c.getX() + 0.5, c.getY() + (type == ModEntities.SKYTYRANT ? 8 : 0), c.getZ() + 0.5, 0, 0);
				boss.setDeltaMovement(Vec3.ZERO);
				p.teleportTo(c.getX() + 0.5, c.getY(), c.getZ() + 0.5 + at[0]);
				boss.setTarget(p);
				boss.forceAttack(name);
			});
		}
		t.runAfterDelay(end, () -> {
			hits.forEach((name, list) -> Extinction.LOGGER.info("[twoshot] {} {}: {}", id, name, list));
			hits.forEach((name, list) -> {
				if (name.equals("brood")) return;
				float worst = list.stream().max(Float::compare).orElse(0F);
				boolean glancing = name.equals("breath") || name.equals("gust");
				// The barrage scatters at random and may only graze.
				check(t, worst < 20 && worst >= (name.equals("barrage") ? 0 : glancing ? 3 : 10), id + " " + name + " does " + worst + " to a player in " + tier);
			});
			check(t, !boss.blow().scalesWithDifficulty(), "same on every difficulty");
			// The bare minimum for the last two: with Protection III everywhere, one hit is the end.
			if (tier == Tier.IRIDIUM) {
				wear(t, p, tier, 3);
				p.doTick();
				p.setHealth(20);
				p.damageCooldownTime = 0;
				p.hurtServer(level, boss.blow(), (float) boss.getAttributeValue(Attributes.ATTACK_DAMAGE));
				check(t, p.isDeadOrDying(), "Protection III is not enough, yet " + p.getHealth() + " health left");
			}
			boss.discard();
			level.getServer().getPlayerList().remove(p);
			t.succeed();
		});
	}

	@GameTest(maxTicks = 1300, padding = 100, skyAccess = true)
	public void broodmotherTwoShots(GameTestHelper t) { this.twoShot(t, ModEntities.BROODMOTHER, Tier.AMBER, 0); }

	@GameTest(maxTicks = 1300, padding = 100, skyAccess = true)
	public void stonehideTwoShots(GameTestHelper t) { this.twoShot(t, ModEntities.STONEHIDE, Tier.CRETACITE, 0); }

	@GameTest(maxTicks = 1300, padding = 100, skyAccess = true)
	public void skytyrantTwoShots(GameTestHelper t) { this.twoShot(t, ModEntities.SKYTYRANT, Tier.PYROLITE, 0); }

	@GameTest(maxTicks = 1300, padding = 100, skyAccess = true)
	public void omegaRexTwoShots(GameTestHelper t) { this.twoShot(t, ModEntities.OMEGA_REX, Tier.IRIDIUM, 4); }

	@GameTest(maxTicks = 1300, padding = 100, skyAccess = true)
	public void redGiantTwoShots(GameTestHelper t) { this.twoShot(t, ModEntities.RED_GIANT, Tier.IRIDIUM, 4); }

	/** The four titans feed it once each, by its own edge only. */
	@GameTest(maxTicks = 60, padding = 60, skyAccess = true)
	public void brokenBladeFeeds(GameTestHelper t) {
		ServerLevel level = t.getLevel();
		BlockPos c = arena(t, 24);
		ServerPlayer p = survivor(t);
		var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
		ItemStack blade = new ItemStack(ModItems.BROKEN_BLOODMOON), other = new ItemStack(ModItems.ALL.get("iridium_sword"));
		p.teleportTo(c.getX() + 0.5, c.getY(), c.getZ() + 4.5);
		java.util.function.BiConsumer<EntityType<? extends BossDino>, ItemStack> kill = (type, weapon) -> {
			BossDino boss = type.create(level, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);
			if (boss instanceof OmegaRex rex) rex.setRidden(false);
			boss.snapTo(c.getX() + 0.5, c.getY(), c.getZ() + 8.5, 0, 0);
			level.addFreshEntity(boss);
			boss.setHealth(1);
			p.setItemInHand(hand, weapon);
			// A full swing, as anyone would.
			for (int i = 0; i < 30; i++) p.doTick();
			if (weapon.isEmpty()) boss.hurtServer(level, level.damageSources().indirectMagic(p, p), 30);
			else p.attack(boss);
			check(t, boss.isDeadOrDying(), type + " dies of it, health " + boss.getHealth() + ", charge " + p.getAttackStrengthScale(0));
			boss.discard();
			near(level, c, BossDino.class).forEach(Entity::discard);
		};
		t.runAfterDelay(3, () -> {
			check(t, new ItemStack(ModItems.BLOODMOON).is(net.minecraft.tags.ItemTags.SWORDS) && blade.is(net.minecraft.tags.ItemTags.SWORDS), "both take sword enchantments");
			kill.accept(ModEntities.BROODMOTHER, other);
			check(t, dev.extinction.bloodmoon.BrokenBloodmoonItem.fed(blade) == 0, "another sword does not count");
			kill.accept(ModEntities.OMEGA_REX, blade);
			check(t, dev.extinction.bloodmoon.BrokenBloodmoonItem.fed(blade) == 0, "nor does the Omega Rex, only his rider");
			int fed = 0;
			for (var type : List.<EntityType<? extends BossDino>>of(ModEntities.RED_GIANT, ModEntities.BROODMOTHER, ModEntities.SKYTYRANT, ModEntities.STONEHIDE)) {
				p.setItemInHand(hand, blade);
				check(t, "message.extinction.blade_hungry".equals(dev.extinction.bloodmoon.Duels.begin(p, blade)), "not ready with " + fed);
				kill.accept(type, blade);
				check(t, dev.extinction.bloodmoon.BrokenBloodmoonItem.fed(blade) == ++fed, type + " feeds it: " + dev.extinction.bloodmoon.BrokenBloodmoonItem.fed(blade));
				kill.accept(type, blade);
				check(t, dev.extinction.bloodmoon.BrokenBloodmoonItem.fed(blade) == fed, type + " only once");
			}
			check(t, dev.extinction.bloodmoon.BrokenBloodmoonItem.isFull(blade) && blade.getDamageValue() == 0, "full, and not worn");
			Extinction.LOGGER.info("[blade] fed by all four, in any order, once each");
			near(level, c, ItemEntity.class).forEach(Entity::discard);
			level.getServer().getPlayerList().remove(p);
			t.succeed();
		});
	}

	/** One chest in twenty. */
	@GameTest
	public void brokenBladeInEndCities(GameTestHelper t) {
		ServerLevel level = t.getLevel();
		var table = level.getServer().reloadableRegistries().getLootTable(net.minecraft.world.level.storage.loot.BuiltInLootTables.END_CITY_TREASURE);
		var params = new net.minecraft.world.level.storage.loot.LootParams.Builder(level).withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN, Vec3.atCenterOf(t.absolutePos(BlockPos.ZERO))).create(net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.CHEST);
		int chests = 20000, found = 0, empty = 0;
		for (int i = 0; i < chests; i++) {
			var loot = table.getRandomItems(params, i * 31L + 7);
			for (ItemStack stack : loot) if (stack.is(ModItems.BROKEN_BLOODMOON)) found++;
			if (loot.stream().allMatch(x -> x.is(ModItems.BROKEN_BLOODMOON))) empty++;
		}
		Extinction.LOGGER.info("[loot] a broken blade in {}% of {} End City chests", 100F * found / chests, chests);
		check(t, found > chests * 0.043 && found < chests * 0.057 && empty == 0, "about one in twenty, on top of the usual: " + found);
		t.succeed();
	}

	/** One against one: nobody else can touch either of them. Losing costs a night, winning makes the blade whole. */
	@GameTest(maxTicks = 420, padding = 80, skyAccess = true)
	public void theDuel(GameTestHelper t) {
		ServerLevel level = t.getLevel();
		BlockPos c = arena(t, 30);
		ServerPlayer p = survivor(t), friend = survivor(t);
		var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
		ItemStack blade = new ItemStack(ModItems.BROKEN_BLOODMOON);
		blade.enchant(ench(t, net.minecraft.world.item.enchantment.Enchantments.SHARPNESS), 5);
		dev.extinction.bloodmoon.BrokenBloodmoonItem.meals().forEach(type -> dev.extinction.bloodmoon.BrokenBloodmoonItem.feed(blade, type));
		p.setItemInHand(hand, blade);
		friend.setItemInHand(hand, new ItemStack(ModItems.ALL.get("iridium_sword")));
		java.util.function.Supplier<dev.extinction.entity.boss.LastOwner> him = () -> near(level, c, dev.extinction.entity.boss.LastOwner.class).stream().filter(LivingEntity::isAlive).findFirst().orElse(null);
		Runnable places = () -> {
			p.teleportTo(c.getX() + 0.5, c.getY(), c.getZ() - 4.5);
			p.setYRot(0);
			friend.teleportTo(c.getX() + 3.5, c.getY(), c.getZ() + 0.5);
		};
		t.runAfterDelay(3, () -> {
			places.run();
			check(t, level.isDarkOutside() || "message.extinction.duel_day".equals(dev.extinction.bloodmoon.Duels.begin(p, blade)), "not by day");
			check(t, dev.extinction.bloodmoon.Duels.call(p, blade) == null && him.get() != null, "he comes");
			check(t, dev.extinction.bloodmoon.Duels.call(p, blade) != null, "only one of him");
			check(t, dev.extinction.strike.StrikeManager.begin(p) != null, "no meteors from inside a duel");
			check(t, him.get().getMaxHealth() == 400, "health");
		});
		t.runAfterDelay(90, () -> {
			var foe = him.get();
			foe.setNoAi(true);
			float full = foe.getHealth();
			friend.attack(foe);
			check(t, foe.getHealth() == full, "a friend does nothing");
			var wolf = EntityTypes.WOLF.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
			foe.hurtServer(level, level.damageSources().mobAttack(wolf), 10);
			foe.hurtServer(level, level.damageSources().generic(), 10);
			var arrow = new net.minecraft.world.entity.projectile.arrow.Arrow(level, p, new ItemStack(net.minecraft.world.item.Items.ARROW), null);
			foe.hurtServer(level, level.damageSources().arrow(arrow, p), 10);
			foe.hurtServer(level, new net.minecraft.world.damagesource.DamageSource(level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.DAMAGE_TYPE).getOrThrow(dev.extinction.strike.StrikeManager.METEOR), p), 1_000_000);
			check(t, foe.getHealth() == full, "nor do pets, accidents, arrows or meteors: " + foe.getHealth());
			p.damageCooldownTime = 0;
			check(t, !p.hurtServer(level, level.damageSources().playerAttack(friend), 3) && !p.hurtServer(level, level.damageSources().mobAttack(wolf), 3) && p.hurtServer(level, foe.blow(), 1), "the challenger can only be hurt by him");
			for (int i = 0; i < 30; i++) p.doTick();
			p.attack(foe);
			check(t, foe.getHealth() < full, "the challenger's blade bites: " + foe.getHealth());
			foe.setNoAi(false);
			// Run for it.
			p.teleportTo(c.getX() + 0.5, c.getY(), c.getZ() + 27.5);
		});
		t.runAfterDelay(94, () -> {
			check(t, p.getZ() < c.getZ() + 16, "nobody leaves the ring: " + (p.getZ() - c.getZ()));
			friend.teleportTo(c.getX() + 0.5, c.getY(), c.getZ() + 27.5);
		});
		t.runAfterDelay(98, () -> {
			check(t, friend.getZ() > c.getZ() + 25, "but anyone else can");
			p.damageCooldownTime = 0;
			p.hurtServer(level, him.get().blow(), 100_000);
			check(t, p.isDeadOrDying(), "lost");
		});
		t.runAfterDelay(150, () -> {
			check(t, him.get() == null && dev.extinction.bloodmoon.Duels.foe(p) == null, "he leaves");
			check(t, dev.extinction.bloodmoon.BrokenBloodmoonItem.isFull(blade), "the blade stays full");
			check(t, dev.extinction.bloodmoon.LastDuel.wasTonight(level.getServer()), "and the server remembers the night");
			// The friend picks it up and does better.
			near(level, c, ItemEntity.class).forEach(Entity::discard);
			friend.setItemInHand(hand, blade.copy());
			friend.teleportTo(c.getX() + 0.5, c.getY(), c.getZ() - 4.5);
			friend.setYRot(0);
			check(t, dev.extinction.bloodmoon.Duels.call(friend, friend.getMainHandItem()) == null, "a second duel");
		});
		t.runAfterDelay(240, () -> {
			var foe = him.get();
			foe.setHealth(1);
			for (int i = 0; i < 30; i++) friend.doTick();
			friend.attack(foe);
			check(t, foe.isDeadOrDying(), "won, he has " + foe.getHealth());
			ItemStack won = friend.getMainHandItem();
			check(t, won.is(ModItems.BLOODMOON) && won.getEnchantments().getLevel(ench(t, net.minecraft.world.item.enchantment.Enchantments.SHARPNESS)) == 5 && !won.has(dev.extinction.bloodmoon.BrokenBloodmoonItem.BLOOD), "whole, with its enchantments: " + won);
			check(t, won.getDamageValue() <= 1, "and as new");
		});
		t.runAfterDelay(330, () -> {
			check(t, near(level, c, dev.extinction.entity.boss.LastOwner.class).isEmpty(), "gone");
			check(t, near(level, c, ItemEntity.class).stream().noneMatch(e -> e.getItem().is(ModItems.BLOODMOON)), "he drops no second one");
			Extinction.LOGGER.info("[duel] lost once, won once");
			level.getServer().getPlayerList().remove(p);
			level.getServer().getPlayerList().remove(friend);
			t.succeed();
		});
	}

	/** A shield turns a cut and staggers him, and the giant and he turn the combo. Kills bring it back sooner. */
	@GameTest(maxTicks = 220, padding = 60, skyAccess = true)
	public void bloodmoonLimits(GameTestHelper t) {
		ServerLevel level = t.getLevel();
		BlockPos c = arena(t, 24);
		ServerPlayer p = survivor(t);
		var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
		ItemStack blade = new ItemStack(ModItems.BLOODMOON);
		p.setItemInHand(hand, blade);
		p.teleportTo(c.getX() + 0.5, c.getY(), c.getZ() - 5.5);
		RedGiant g = giant(t, c.offset(0, 0, 2));
		g.setNoAi(true);
		t.runAfterDelay(5, () -> {
			p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, g.position().add(0, 3, 0));
			check(t, "message.extinction.combo_parried".equals(dev.extinction.bloodmoon.ComboManager.begin(p)) && !p.getCooldowns().isOnCooldown(blade), "Brakkus turns it aside: " + dev.extinction.bloodmoon.ComboManager.begin(p));
			g.discard();
			p.getCooldowns().addCooldown(blade, dev.extinction.bloodmoon.ComboTimeline.COOLDOWN);
			float before = p.getCooldowns().getCooldownPercent(blade, 0);
			for (int i = 0; i < 1; i++) {
				var cow = EntityTypes.COW.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
				cow.snapTo(c.getX() + 0.5, c.getY(), c.getZ() - 3.5, 180, 0);
				level.addFreshEntity(cow);
				cow.hurtServer(level, level.damageSources().playerAttack(p), 100);
				check(t, cow.isDeadOrDying(), "a cow falls");
			}
			float after = p.getCooldowns().getCooldownPercent(blade, 0);
			Extinction.LOGGER.info("[blade] combo recharge {}% left, {}% after one kill", Math.round(before * 100), Math.round(after * 100));
			check(t, Math.abs(before - after - 0.5F) < 0.01F, "five seconds a kill: " + before + " to " + after);
			for (int i = 0; i < 1; i++) {
				var cow = EntityTypes.COW.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
				cow.snapTo(c.getX() + 0.5, c.getY(), c.getZ() - 3.5, 180, 0);
				level.addFreshEntity(cow);
				cow.hurtServer(level, level.damageSources().playerAttack(p), 100);
			}
			p.doTick();
			check(t, !p.getCooldowns().isOnCooldown(blade), "and a second one brings it back at once");
			near(level, c, ItemEntity.class).forEach(Entity::discard);
		});
		dev.extinction.entity.boss.LastOwner[] foe = {null};
		t.runAfterDelay(10, () -> {
			foe[0] = ModEntities.LAST_OWNER.create(level, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);
			foe[0].snapTo(c.getX() + 0.5, c.getY(), c.getZ() - 3.5, 180, 0);
			foe[0].challenge(p, Vec3.atBottomCenterOf(c));
			level.addFreshEntity(foe[0]);
			p.teleportTo(c.getX() + 0.5, c.getY(), c.getZ() - 5.7);
			p.setYRot(0);
			p.setXRot(0);
			p.setItemInHand(hand, new ItemStack(net.minecraft.world.item.Items.SHIELD));
			p.startUsingItem(hand);
			foe[0].forceAttack("cuts");
		});
		boolean[] stunned = {false};
		for (int i = 11; i < 60; i++) t.runAfterDelay(i, () -> {
			if (stunned[0]) return;
			p.teleportTo(c.getX() + 0.5, c.getY(), c.getZ() - 5.7);
			p.doTick();
			if (foe[0].currentAnim() == dev.extinction.entity.Anim.STUN) {
				stunned[0] = true;
				check(t, p.getHealth() == p.getMaxHealth(), "not a scratch: " + p.getHealth());
			}
		});
		t.runAfterDelay(62, () -> {
			check(t, stunned[0], "a blocked cut staggers him; he is doing " + foe[0].currentAnim() + ", health " + p.getHealth() + ", blocking " + p.isBlocking());
			foe[0].discard();
			level.getServer().getPlayerList().remove(p);
			t.succeed();
		});
	}

	@GameTest(maxTicks = 1300, padding = 100, skyAccess = true)
	public void lastOwnerTwoShots(GameTestHelper t) { this.twoShot(t, ModEntities.LAST_OWNER, Tier.IRIDIUM, 4); }

	private static List<ServerPlayer> party(GameTestHelper t, BlockPos c, int size) {
		var out = new java.util.ArrayList<ServerPlayer>();
		for (int i = 0; i < size; i++) {
			ServerPlayer p = survivor(t);
			p.teleportTo(c.getX() + 0.5 + i * 2, c.getY(), c.getZ() - 8.5);
			// Shrugs off everything but the meteor, which ignores it.
			p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.RESISTANCE, -1, 4));
			out.add(p);
		}
		return out;
	}

	private static RedGiant giant(GameTestHelper t, BlockPos c) {
		RedGiant g = ModEntities.RED_GIANT.create(t.getLevel(), net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);
		g.snapTo(c.getX() + 0.5, c.getY(), c.getZ() + 0.5, 0, 0);
		t.getLevel().addFreshEntity(g);
		return g;
	}

	private static List<dev.extinction.entity.Omen> omens(GameTestHelper t, BlockPos c) {
		return near(t.getLevel(), c, dev.extinction.entity.Omen.class);
	}

	private static int ground(ServerLevel level, BlockPos c) {
		int hash = 1;
		for (BlockPos p : BlockPos.betweenClosed(c.offset(-28, -2, -28), c.offset(28, 14, 28))) hash = hash * 31 + net.minecraft.world.level.block.Block.getId(level.getBlockState(p));
		return hash;
	}

	/** Alone: three anchors, broken with ordinary hits, and he ends up on his knees. */
	@GameTest(maxTicks = 500, padding = 100, skyAccess = true)
	public void dawnAnchorsSolo(GameTestHelper t) {
		ServerLevel level = t.getLevel();
		BlockPos c = arena(t, 30);
		ServerPlayer p = party(t, c, 1).getFirst();
		RedGiant g = giant(t, c);
		t.runAfterDelay(10, () -> {
			check(t, g.dawnStage() == dev.extinction.entity.boss.Dawn.NONE, "not before he is hurt");
			g.setHealth(g.getMaxHealth() * 0.59F);
		});
		boolean[] started = {false}, won = {false};
		float[] health = {0};
		int[] blows = {0};
		t.onEachTick(() -> {
			if (won[0]) return;
			if (!started[0]) {
				if (g.dawnStage() != dev.extinction.entity.boss.Dawn.TRIAL) return;
				started[0] = true;
				health[0] = g.getHealth();
				check(t, omens(t, c).size() == 3, "three anchors for one player, not " + omens(t, c).size());
				check(t, omens(t, c).stream().allMatch(o -> o.left() == 7), "seven hits each when alone");
				check(t, !g.hurtServer(level, level.damageSources().playerAttack(p), 50) && g.getHealth() == health[0], "untouchable during the ritual");
				return;
			}
			var left = omens(t, c);
			if (!left.isEmpty()) {
				var omen = left.getFirst();
				p.teleportTo(omen.getX() + 1.5, omen.getY(), omen.getZ());
				if (t.getTick() % 10 == 0) {
					p.attack(omen);
					blows[0]++;
				}
				return;
			}
			if (g.dawnStage() != dev.extinction.entity.boss.Dawn.SAVED) return;
			won[0] = true;
			Extinction.LOGGER.info("[dawn] solo: 3 anchors down after {} blows", blows[0]);
			t.runAfterDelay(20, () -> {
				check(t, p.isAlive(), "the player lives");
				check(t, g.currentAnim() == dev.extinction.entity.Anim.STUN, "he is stunned, not " + g.currentAnim());
				float before = g.getHealth();
				check(t, g.hurtServer(level, level.damageSources().playerAttack(p), 10) && g.getHealth() < before, "and can be hurt");
				g.discard();
				level.getServer().getPlayerList().remove(p);
				t.succeed();
			});
		});
	}

	/** Too late: he gathers them, kills them all, breaks no block, and is as good as new. A creative onlooker is spared. */
	@GameTest(maxTicks = 900, padding = 100, skyAccess = true)
	public void dawnDoomsEveryone(GameTestHelper t) {
		ServerLevel level = t.getLevel();
		BlockPos c = arena(t, 30);
		var party = party(t, c, 3);
		ServerPlayer watcher = survivor(t);
		watcher.setGameMode(GameType.CREATIVE);
		watcher.teleportTo(c.getX() + 5, c.getY(), c.getZ() + 5);
		RedGiant g = giant(t, c);
		int before = ground(level, c);
		g.setHealth(g.getMaxHealth() * 0.5F);
		int[] began = {-1};
		boolean[] gathered = {false};
		t.onEachTick(() -> {
			int stage = g.dawnStage(), age = g.dawnAge();
			if (stage == dev.extinction.entity.boss.Dawn.TRIAL && began[0] < 0) {
				began[0] = (int) t.getTick();
				check(t, omens(t, c).size() == 3 && omens(t, c).stream().allMatch(o -> o.left() == 13), "three anchors with thirteen hits each for three players");
				// Running is no use.
				party.get(1).teleportTo(c.getX() + 45, c.getY(), c.getZ());
			}
			if (stage == dev.extinction.entity.boss.Dawn.TRIAL && age == 20) check(t, party.get(1).distanceTo(g) < 26, "runaway is brought back: " + party.get(1).distanceTo(g));
			if (stage == dev.extinction.entity.boss.Dawn.DOOM && age == 60 && !gathered[0]) {
				gathered[0] = true;
				check(t, omens(t, c).isEmpty(), "anchors are gone");
				for (ServerPlayer p : party) check(t, p.isAlive() && Math.abs(p.position().subtract(g.position()).horizontalDistance() - 8) < 1.5, "gathered around him: " + p.position().subtract(g.position()));
				check(t, party.get(0).distanceTo(party.get(1)) > 8 && party.get(1).distanceTo(party.get(2)) > 8, "on all sides of him");
			}
			if (stage != dev.extinction.entity.boss.Dawn.DOOM || age != dev.extinction.entity.boss.Dawn.KILL + 5) {
				if (stage == dev.extinction.entity.boss.Dawn.DOOM && age < dev.extinction.entity.boss.Dawn.KILL - 1) check(t, party.stream().allMatch(ServerPlayer::isAlive), "they see it out");
				return;
			}
			check(t, gathered[0], "saw the gathering");
			for (ServerPlayer p : party) check(t, p.isDeadOrDying(), "nobody survives failing");
			check(t, watcher.isAlive(), "creative players are left alone");
			check(t, g.getHealth() == g.getMaxHealth() && g.phase() == 1, "healed in full: " + g.getHealth() + "/" + g.getMaxHealth() + " phase " + g.phase());
			check(t, ground(level, c) == before, "not a block out of place");
			Extinction.LOGGER.info("[dawn] three players failed after {} ticks, giant back at {}", t.getTick() - began[0], g.getHealth());
			g.discard();
			party.forEach(p -> level.getServer().getPlayerList().remove(p));
			level.getServer().getPlayerList().remove(watcher);
			t.succeed();
		});
	}

	/** One survivor, saved by a totem, is enough to keep him from healing. Once they leave too, he does. */
	@GameTest(maxTicks = 900, padding = 100, skyAccess = true)
	public void dawnTotemSurvivor(GameTestHelper t) {
		ServerLevel level = t.getLevel();
		BlockPos c = arena(t, 30);
		var party = party(t, c, 2);
		party.get(0).setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(net.minecraft.world.item.Items.TOTEM_OF_UNDYING));
		RedGiant g = giant(t, c);
		g.setHealth(g.getMaxHealth() * 0.5F);
		int[] left = {-1};
		t.onEachTick(() -> {
			if (left[0] < 0) {
				if (g.dawnStage() != dev.extinction.entity.boss.Dawn.DOOM || g.dawnAge() != dev.extinction.entity.boss.Dawn.KILL + 5) return;
				check(t, party.get(0).isAlive() && party.get(0).getOffhandItem().isEmpty(), "the totem saves its owner");
				check(t, party.get(1).isDeadOrDying(), "but nobody else");
				check(t, g.getHealth() < g.getMaxHealth() * 0.6F, "no healing while someone stands: " + g.getHealth());
				left[0] = (int) t.getTick();
				party.get(0).teleportTo(c.getX() + 90, c.getY(), c.getZ());
				return;
			}
			if (g.getHealth() < g.getMaxHealth()) return;
			Extinction.LOGGER.info("[dawn] totem survivor left, giant healed {} ticks later", t.getTick() - left[0]);
			g.discard();
			party.forEach(p -> level.getServer().getPlayerList().remove(p));
			t.succeed();
		});
	}

	/** Three players, three runes, four rounds. A full rune waits for the others, empties when its player is knocked off, and nobody can hold two. */
	@GameTest(maxTicks = 900, padding = 100, skyAccess = true)
	public void dawnRunesTogether(GameTestHelper t) {
		ServerLevel level = t.getLevel();
		BlockPos c = arena(t, 30);
		var party = party(t, c, 3);
		RedGiant g = giant(t, c);
		t.runAfterDelay(5, () -> {
			g.beginDawn(true);
			// Room for the mistakes this test makes on purpose.
			g.grantTime(900);
		});
		int[] rounds = {0}, since = {0}, first = {-1};
		var seen = new java.util.HashSet<Integer>();
		boolean[] won = {false};
		java.util.function.BiConsumer<Integer, Entity> stand = (i, at) -> {
			if (at == null) party.get(i).teleportTo(c.getX() + 0.5 + i, c.getY(), c.getZ() - 3.5);
			else party.get(i).teleportTo(at.getX(), at.getY(), at.getZ());
		};
		t.onEachTick(() -> {
			if (won[0] || t.getTick() < 7) return;
			var runes = new java.util.ArrayList<>(omens(t, c));
			runes.sort(java.util.Comparator.comparingInt(Entity::getId));
			if (runes.isEmpty()) {
				if (g.dawnStage() != dev.extinction.entity.boss.Dawn.SAVED) return;
				won[0] = true;
				check(t, rounds[0] == 4, "four rounds, saw " + rounds[0]);
				check(t, party.stream().allMatch(ServerPlayer::isAlive), "everyone lives");
				Extinction.LOGGER.info("[dawn] three players charged {} rounds of runes by tick {}", rounds[0], t.getTick());
				g.discard();
				party.forEach(p -> level.getServer().getPlayerList().remove(p));
				t.succeed();
				return;
			}
			check(t, runes.size() == 3 && runes.stream().allMatch(dev.extinction.entity.Omen::isRune), "one rune each: " + runes.size());
			if (seen.add(runes.getFirst().getId())) {
				rounds[0]++;
				since[0] = (int) t.getTick();
			}
			int age = (int) t.getTick() - since[0];
			if (rounds[0] > 1) {
				for (int i = 0; i < 3; i++) stand.accept(i, runes.get(i));
				return;
			}
			// Round one: two players crowd the first rune, then the second is taken too, the third never.
			if (age < 140) {
				stand.accept(0, runes.get(0));
				stand.accept(1, runes.get(0));
				stand.accept(2, null);
				if (age == 60) check(t, runes.get(0).fill() > 0.3F && runes.get(0).fill() < 0.6F, "two players charge no faster than one: " + runes.get(0).fill());
				if (age == 138) check(t, runes.get(0).fill() == 1 && runes.get(1).fill() == 0 && runes.get(2).fill() == 0, "one full rune waits");
			} else if (age < 160) {
				// Knocked off.
				for (int i = 0; i < 3; i++) stand.accept(i, null);
				if (age == 155) check(t, runes.get(0).fill() < 0.6F, "an abandoned rune drains: " + runes.get(0).fill());
			} else {
				for (int i = 0; i < 3; i++) stand.accept(i, runes.get(i));
				if (first[0] < 0 && runes.get(0).fill() == 1) {
					first[0] = age;
					check(t, runes.get(1).fill() < 1, "the head start shows");
				}
			}
		});
	}

	/** Bots with a real player's speed and reactions run both tasks again and again: always winnable, never comfortable. */
	private void cleanRuns(GameTestHelper t, int size) {
		ServerLevel level = t.getLevel();
		BlockPos c = arena(t, 30);
		var party = party(t, c, size);
		RedGiant g = giant(t, c);
		int runs = 12;
		int[] run = {-1}, age = {0}, wake = {0};
		java.util.Map<Integer, Integer> goal = new java.util.HashMap<>(), ready = new java.util.HashMap<>();
		var left = List.of(new java.util.ArrayList<Double>(), new java.util.ArrayList<Double>());
		var took = List.of(new java.util.ArrayList<Double>(), new java.util.ArrayList<Double>());
		var random = net.minecraft.util.RandomSource.create(size);
		t.onEachTick(() -> {
			int now = (int) t.getTick();
			if (now < 5) return;
			boolean runes = run[0] % 2 == 1;
			check(t, g.dawnStage() != dev.extinction.entity.boss.Dawn.DOOM, size + " players: a clean run came too late, run " + run[0]);
			if (run[0] >= 0 && g.dawnStage() == dev.extinction.entity.boss.Dawn.TRIAL) age[0] = g.dawnAge();
			else {
				if (run[0] >= 0) {
					left.get(run[0] % 2).add((g.dawnLimit() - age[0]) / 20.0);
					took.get(run[0] % 2).add(age[0] / 20.0);
				}
				if (++run[0] == runs) {
					for (int k = 0; k < 2; k++) {
						double low = left.get(k).stream().min(Double::compare).get(), high = left.get(k).stream().max(Double::compare).get();
						Extinction.LOGGER.info("[clean] {} players, {}: took {} s, left {} to {} s", size, k == 0 ? "anchors" : "runes", took.get(k), low, high);
						check(t, low >= 0.8 && high <= (size == 1 ? 2.4 : 4), size + " players have " + low + " to " + high + " s left");
					}
					g.discard();
					party.forEach(p -> level.getServer().getPlayerList().remove(p));
					t.succeed();
					return;
				}
				for (ServerPlayer p : party) {
					double a = random.nextDouble() * Math.PI * 2, r = 5 + random.nextDouble() * 12;
					p.teleportTo(c.getX() + 0.5 + Math.cos(a) * r, c.getY(), c.getZ() + 0.5 + Math.sin(a) * r);
				}
				g.setHealth(g.getMaxHealth());
				g.stunFor(0);
				g.beginDawn(run[0] % 2 == 1);
				goal.clear();
				ready.clear();
				return;
			}
			var omens = omens(t, c);
			for (int i = 0; i < size; i++) {
				ServerPlayer p = party.get(i);
				Integer id = goal.get(i);
				var target = omens.stream().filter(o -> id != null && o.getId() == id).findFirst().orElse(null);
				if (target == null) {
					goal.remove(i);
					target = omens.stream().filter(o -> !goal.containsValue(o.getId())).min(java.util.Comparator.comparingDouble(p::distanceToSqr)).orElse(omens.stream().min(java.util.Comparator.comparingDouble(p::distanceToSqr)).orElse(null));
					if (target == null) continue;
					goal.put(i, target.getId());
					ready.put(i, now + (runes ? 12 : id == null ? 6 : 2));
				}
				if (now < ready.get(i)) continue;
				Vec3 d = target.position().subtract(p.position()).multiply(1, 0, 1);
				double stop = runes ? 1 : 3.6;
				if (d.length() > stop) {
					Vec3 to = p.position().add(d.normalize().scale(Math.min(9.5 / 20, d.length() - stop + 0.01)));
					p.teleportTo(to.x, c.getY(), to.z);
				} else if (!runes) p.attack(target);
			}
		});
	}

	@GameTest(maxTicks = 7000, padding = 100, skyAccess = true)
	public void cleanRunSolo(GameTestHelper t) { this.cleanRuns(t, 1); }

	@GameTest(maxTicks = 7000, padding = 100, skyAccess = true)
	public void cleanRunTwo(GameTestHelper t) { this.cleanRuns(t, 2); }

	@GameTest(maxTicks = 7000, padding = 100, skyAccess = true)
	public void cleanRunThree(GameTestHelper t) { this.cleanRuns(t, 3); }

	@GameTest(maxTicks = 7000, padding = 100, skyAccess = true)
	public void cleanRunFive(GameTestHelper t) { this.cleanRuns(t, 5); }

	/** The scimitar holds its target still, protects its wielder, kills what it should, dents what it should, and leaves nobody frozen. */
	@GameTest(maxTicks = 700, padding = 60, skyAccess = true)
	public void bloodmoonCombo(GameTestHelper t) {
		ServerLevel level = t.getLevel();
		BlockPos c = arena(t, 20);
		ServerPlayer p = survivor(t);
		var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
		int length = dev.extinction.bloodmoon.ComboTimeline.END + 12;
		List<EntityType<? extends net.minecraft.world.entity.Mob>> foes = List.of(EntityTypes.HUSK, EntityTypes.CREEPER, ModEntities.STONEHIDE, ModEntities.BROODMOTHER);
		for (int i = 0; i < foes.size(); i++) {
			var type = foes.get(i);
			net.minecraft.world.entity.Mob[] foe = {null};
			Vec3[] held = {null};
			int at = 3 + i * length;
			t.runAfterDelay(at, () -> {
				p.teleportTo(c.getX() + 0.5, c.getY(), c.getZ() - 7.5);
				foe[0] = type.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
				foe[0].snapTo(c.getX() + 0.5, c.getY(), c.getZ() + 0.5, 180, 0);
				level.addFreshEntity(foe[0]);
				held[0] = foe[0].position();
				ItemStack blade = new ItemStack(ModItems.BLOODMOON);
				p.getCooldowns().removeCooldown(p.getCooldowns().getCooldownGroup(blade));
				p.setItemInHand(hand, blade);
				p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, held[0].add(0, foe[0].getBbHeight() * 0.6, 0));
				p.gameMode.useItem(p, level, blade, hand);
				check(t, dev.extinction.bloodmoon.ComboManager.isWielding(p), type + ": it begins");
				check(t, p.getCooldowns().isOnCooldown(blade), "cooling down");
			});
			for (int k = 4; k < 80; k += 19) t.runAfterDelay(at + k, () -> {
				check(t, foe[0].isAlive() && foe[0].isNoAi() && foe[0].position().distanceTo(held[0]) < 0.05, type + " is held still");
				check(t, foe[0].getHealth() == foe[0].getMaxHealth(), type + " owes the damage until the end");
				check(t, !p.hurtServer(level, level.damageSources().generic(), 5), "the wielder is untouchable");
			});
			t.runAfterDelay(at + 30, () -> check(t, p.position().distanceTo(held[0]) < 6 && p.getZ() > held[0].z, "past the target: " + p.position().subtract(held[0])));
			t.runAfterDelay(at + dev.extinction.bloodmoon.ComboTimeline.FINISH + 4, () -> {
				if (foe[0] instanceof BossDino) {
					float share = foe[0].getHealth() / foe[0].getMaxHealth();
					check(t, Math.abs(share - 0.9F) < 0.02F && !foe[0].isNoAi(), type + " loses a tenth and wakes up: " + share);
				} else check(t, foe[0].isDeadOrDying(), type + " is dead");
				foe[0].discard();
				level.getEntitiesOfClass(Dino.class, new net.minecraft.world.phys.AABB(c).inflate(40)).forEach(Entity::discard);
			});
			t.runAfterDelay(at + dev.extinction.bloodmoon.ComboTimeline.RELEASE + 3, () -> check(t, !dev.extinction.bloodmoon.ComboManager.isWielding(p) && p.getAttributeValue(Attributes.MOVEMENT_SPEED) > 0.05, "the wielder is let go"));
		}
		// The wielder vanishes halfway: the target must not stay frozen for ever.
		int last = 3 + foes.size() * length;
		net.minecraft.world.entity.Mob[] cow = {null};
		t.runAfterDelay(last, () -> {
			p.teleportTo(c.getX() + 0.5, c.getY(), c.getZ() - 7.5);
			cow[0] = EntityTypes.COW.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
			cow[0].snapTo(c.getX() + 0.5, c.getY(), c.getZ() + 0.5, 180, 0);
			level.addFreshEntity(cow[0]);
			p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, cow[0].position().add(0, 0.8, 0));
			check(t, dev.extinction.bloodmoon.ComboManager.begin(p) == null && cow[0].isNoAi(), "cow is held");
		});
		t.runAfterDelay(last + 20, () -> level.getServer().getPlayerList().remove(p));
		t.runAfterDelay(last + 24, () -> {
			check(t, cow[0].isAlive() && !cow[0].isNoAi() && cow[0].getHealth() == cow[0].getMaxHealth(), "freed unharmed when the wielder logs out");
			cow[0].discard();
			t.succeed();
		});
	}

	/** A player in full armor dies of it, and not one piece is scratched. */
	@GameTest(maxTicks = 160, padding = 60, skyAccess = true)
	public void bloodmoonSparesArmor(GameTestHelper t) {
		ServerLevel level = t.getLevel();
		BlockPos c = arena(t, 14);
		ServerPlayer p = survivor(t), victim = survivor(t);
		wear(t, victim, Tier.IRIDIUM, 4);
		victim.doTick();
		victim.teleportTo(c.getX() + 0.5, c.getY(), c.getZ() + 2.5);
		p.teleportTo(c.getX() + 0.5, c.getY(), c.getZ() - 5.5);
		EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
		var pieces = new java.util.ArrayList<ItemStack>();
		for (EquipmentSlot slot : slots) pieces.add(victim.getItemBySlot(slot));
		t.runAfterDelay(3, () -> {
			p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, victim.position().add(0, 1, 0));
			victim.setHealth(victim.getMaxHealth());
			String problem = dev.extinction.bloodmoon.ComboManager.begin(p);
			check(t, problem == null, "it begins: " + problem);
		});
		t.runAfterDelay(3 + dev.extinction.bloodmoon.ComboTimeline.PLAYER_FALLS - 2, () -> check(t, victim.isAlive() && victim.getHealth() == victim.getMaxHealth(), "still standing until the very end: alive " + victim.isAlive() + ", " + victim.getHealth() + "/" + victim.getMaxHealth() + ", held for " + dev.extinction.bloodmoon.ComboManager.heldFor(victim) + ", last hurt by " + victim.getLastDamageSource()));
		t.runAfterDelay(3 + dev.extinction.bloodmoon.ComboTimeline.PLAYER_FALLS + 2, () -> {
			check(t, victim.isDeadOrDying(), "dead, armor or not");
			for (ItemStack piece : pieces) check(t, piece.getDamageValue() == 0, piece + " was scratched");
			Extinction.LOGGER.info("[blade] a player in full Protection IV Iridium died with armor damage {}", pieces.stream().map(ItemStack::getDamageValue).toList());
			near(level, c, ItemEntity.class).forEach(Entity::discard);
			level.getServer().getPlayerList().remove(p);
			level.getServer().getPlayerList().remove(victim);
			t.succeed();
		});
	}

	/** Iridium has to stand firmer than netherite, against an ordinary hit and against a boss that throws people about. */
	@GameTest(maxTicks = 60, padding = 30, skyAccess = true)
	public void iridiumStandsFirm(GameTestHelper t) {
		ServerLevel level = t.getLevel();
		BlockPos c = arena(t, 8);
		EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
		String[] names = {"helmet", "chestplate", "leggings", "boots"}, sets = {"none", "minecraft:netherite", "extinction:iridium"};
		double[] resist = new double[3], hit = new double[3], boss = new double[3];
		t.runAfterDelay(3, () -> {
			for (int k = 0; k < 3; k++) {
				ServerPlayer p = survivor(t);
				p.teleportTo(c.getX() + 0.5, c.getY(), c.getZ() + 0.5);
				for (int i = 0; i < 4 && k > 0; i++) p.setItemSlot(slots[i], new ItemStack(BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.parse(sets[k] + "_" + names[i]))));
				p.doTick();
				resist[k] = p.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
				p.setDeltaMovement(Vec3.ZERO);
				p.knockback(1.0, 0, 1, level.damageSources().generic(), 1);
				hit[k] = p.getDeltaMovement().horizontalDistance();
				p.setDeltaMovement(Vec3.ZERO);
				dev.extinction.entity.Fx.fling(p, p.position().add(0, 0, -2), 2.0, 0.9);
				boss[k] = p.getDeltaMovement().horizontalDistance();
				level.getServer().getPlayerList().remove(p);
			}
			Extinction.LOGGER.info("[knock] bare, netherite, iridium: resistance {}, pushed by a hit {}, by a boss {}", resist, hit, boss);
			check(t, resist[2] > resist[1] && hit[2] < hit[1] && hit[1] < hit[0], "firmer than netherite against a hit");
			check(t, boss[2] < boss[1] && boss[1] < boss[0], "and against a boss: " + java.util.Arrays.toString(boss));
			t.succeed();
		});
	}

	/** Twenty Chicxulubs' worth of hole, in the time and for the players it should be. */
	@GameTest(maxTicks = 700, padding = 128, skyAccess = true)
	public void redButton(GameTestHelper t) {
		button(t, ModItems.RED_BUTTON, dev.extinction.gleep.Show.GLEEP, 9004);
	}

	/** A race, and nothing but. */
	@GameTest(maxTicks = 760, padding = 40, skyAccess = true)
	public void raceButton(GameTestHelper t) {
		ServerLevel level = t.getLevel();
		BlockPos c = arena(t, 12);
		ServerPlayer caster = survivor(t);
		caster.teleportTo(c.getX() + 0.5, c.getY(), c.getZ() - 5.5);
		var cow = EntityTypes.COW.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
		cow.snapTo(c.getX() + 0.5, c.getY(), c.getZ() + 0.5, 0, 0);
		cow.setNoAi(true);
		level.addFreshEntity(cow);
		int[] before = {0};
		t.runAfterDelay(5, () -> {
			before[0] = ground(level, c);
			ItemStack button = new ItemStack(ModItems.RACE_BUTTON);
			caster.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, button);
			caster.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, Vec3.atBottomCenterOf(c));
			caster.gameMode.useItem(caster, level, button, net.minecraft.world.InteractionHand.MAIN_HAND);
			check(t, dev.extinction.gleep.GleepManager.age(caster) >= 0 && !caster.hurtServer(level, level.damageSources().generic(), 5), "pressed, and safe while watching");
		});
		t.runAfterDelay(5 + dev.extinction.gleep.RaceTimeline.RELEASE + 10, () -> {
			check(t, cow.isAlive() && cow.getHealth() == cow.getMaxHealth() && ground(level, c) == before[0], "nobody and nothing gets hurt");
			check(t, caster.isAlive() && caster.getAttributeValue(Attributes.MOVEMENT_SPEED) > 0.05 && caster.getAttributeValue(Attributes.GRAVITY) > 0.05 && !caster.hasEffect(net.minecraft.world.effect.MobEffects.SLOW_FALLING), "and the audience can go home");
			cow.discard();
			level.getServer().getPlayerList().remove(caster);
			t.succeed();
		});
	}

	/** The same hole, by way of a fist fight. */
	@GameTest(maxTicks = 800, padding = 128, skyAccess = true)
	public void clashButton(GameTestHelper t) {
		button(t, ModItems.CLASH_BUTTON, dev.extinction.gleep.Show.CLASH, 14004);
	}

	private static void button(GameTestHelper t, net.minecraft.world.item.Item item, dev.extinction.gleep.Show show, int far) {
		ServerLevel level = t.getLevel();
		// Out of everyone's way, on ground of its own: a slab of stone 40 deep.
		BlockPos c = t.absolutePos(new BlockPos(4, 1, far)).atY(20);
		int r = 72, chunks = (r >> 4) + 3;
		for (int x = -chunks; x <= chunks; x++) for (int z = -chunks; z <= chunks; z++) level.setChunkForced((c.getX() >> 4) + x, (c.getZ() >> 4) + z, true);
		for (BlockPos p : BlockPos.betweenClosed(c.offset(-r, -40, -r), c.offset(r, -1, r))) level.setBlock(p, Blocks.STONE.defaultBlockState(), 2 | 16);
		for (BlockPos p : BlockPos.betweenClosed(c.offset(-6, 0, -6), c.offset(6, 12, 6))) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2 | 16);
		level.setBlock(c.offset(5, -3, 5), Blocks.BEDROCK.defaultBlockState(), 2);
		ServerPlayer caster = survivor(t);
		// Standing right on the edge of it.
		caster.teleportTo(c.getX() + 0.5, c.getY(), c.getZ() - 3.5);
		RedGiant g = giant(t, c.offset(0, 0, 3));
		g.setNoAi(true);
		t.runAfterDelay(5, () -> {
			ItemStack button = new ItemStack(item);
			caster.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, button);
			caster.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, Vec3.atBottomCenterOf(c));
			caster.gameMode.useItem(caster, level, button, net.minecraft.world.InteractionHand.MAIN_HAND);
			check(t, dev.extinction.gleep.GleepManager.age(caster) >= 0, "pressed");
			check(t, !caster.hurtServer(level, level.damageSources().generic(), 5), "safe while the camera is away");
		});
		t.runAfterDelay(5 + show.impact - 5, () -> check(t, g.isAlive() && !level.getBlockState(c.below()).isAir(), "nothing happens early"));
		t.runAfterDelay(5 + show.release + 5, () -> {
			int dug = 0;
			for (BlockPos p : BlockPos.betweenClosed(c.offset(-r, -40, -r), c.offset(r, -1, r))) if (level.getBlockState(p).isAir()) dug++;
			double small = 2.0 / 3 * Math.PI * 23 * 23 * 13;
			Extinction.LOGGER.info("[{}] dug {} blocks below ground, {} times the Chicxulub's {}", show, dug, Math.round(dug / small * 10) / 10.0, Math.round(small));
			check(t, dug / small > 16 && dug / small < 24, "about twenty times: " + dug / small);
			check(t, level.getBlockState(c.offset(5, -3, 5)).is(Blocks.BEDROCK), "bedrock holds");
			check(t, !g.isAlive(), "not even Brakkus argues with that");
			check(t, caster.isAlive() && caster.hasEffect(net.minecraft.world.effect.MobEffects.SLOW_FALLING), "the caster floats down unharmed");
			check(t, caster.getAttributeValue(Attributes.GRAVITY) > 0.05 && caster.getAttributeValue(Attributes.MOVEMENT_SPEED) > 0.05, "and can move again");
			near(level, c, Entity.class).stream().filter(e -> !(e instanceof ServerPlayer)).forEach(Entity::discard);
			level.getServer().getPlayerList().remove(caster);
			for (int x = -chunks; x <= chunks; x++) for (int z = -chunks; z <= chunks; z++) level.setChunkForced((c.getX() >> 4) + x, (c.getZ() >> 4) + z, false);
			t.succeed();
		});
	}

	/** The staff cannot touch its first owner, not even while he is only a rider. */
	@GameTest(maxTicks = 500, padding = 128, skyAccess = true)
	public void chicxulubSparesItsOwner(GameTestHelper t) {
		ServerLevel level = t.getLevel();
		BlockPos c = arena(t, 62);
		ServerPlayer caster = survivor(t);
		caster.teleportTo(c.getX() + 0.5, c.getY(), c.getZ() - 44.5);
		caster.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.RESISTANCE, -1, 4));
		RedGiant g = giant(t, c);
		g.setNoAi(true);
		float[] health = {0};
		t.runAfterDelay(5, () -> {
			caster.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(ModItems.CHICXULUB));
			caster.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, g.position().add(0, 3, 0));
			health[0] = g.getHealth();
			caster.gameMode.useItem(caster, level, caster.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND);
			check(t, StrikeManager.castAge(caster) >= 0, "the cast began");
			check(t, caster.getCooldowns().isOnCooldown(caster.getMainHandItem()), "cooling down");
		});
		t.runAfterDelay(5 + StrikeTimeline.IMPACT + 15, () -> {
			check(t, g.isAlive() && g.getHealth() == health[0], "a direct hit does nothing to him: " + g.getHealth() + " of " + health[0]);
			Extinction.LOGGER.info("[staff] direct hit on the giant: {} of {} health left, cooldown {} ticks", g.getHealth(), health[0], StrikeTimeline.COOLDOWN);
			check(t, StrikeTimeline.COOLDOWN == 1200, "one minute");
			g.discard();
			level.getServer().getPlayerList().remove(caster);
			t.succeed();
		});
	}

	/** Arrows work above half health. Below it they come back and hurt, distance protects nobody, and only close combat counts. */
	@GameTest(maxTicks = 200, padding = 100, skyAccess = true)
	public void omegaRexPunishesArchers(GameTestHelper t) {
		ServerLevel level = t.getLevel();
		BlockPos c = arena(t, 30);
		ServerPlayer archer = survivor(t);
		wear(t, archer, Tier.IRIDIUM, 4);
		archer.teleportTo(c.getX() + 0.5, c.getY(), c.getZ() + 20.5);
		archer.doTick();
		OmegaRex rex = ModEntities.OMEGA_REX.create(level, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);
		rex.setRidden(false);
		rex.snapTo(c.getX() + 0.5, c.getY(), c.getZ() - 5.5, 0, 0);
		level.addFreshEntity(rex);
		Runnable shoot = () -> {
			var arrow = new net.minecraft.world.entity.projectile.arrow.Arrow(level, archer, new ItemStack(net.minecraft.world.item.Items.ARROW), new ItemStack(net.minecraft.world.item.Items.BOW));
			Vec3 from = archer.getEyePosition(), d = rex.position().add(0, 4.5, 0).subtract(from);
			arrow.setPos(from.add(d.normalize()));
			arrow.shoot(d.x, d.y, d.z, 3, 0);
			level.addFreshEntity(arrow);
		};
		// Ticks shots, not decisions: he stands still for this.
		for (int i = 1; i < 190; i++) t.runAfterDelay(i, () -> {
			rex.setTarget(null);
			rex.setPos(c.getX() + 0.5, c.getY(), c.getZ() - 5.5);
			rex.setDeltaMovement(Vec3.ZERO);
			archer.teleportTo(c.getX() + 0.5, c.getY(), c.getZ() + 20.5);
			archer.doTick();
			rex.stunFor(2);
		});
		float[] mark = {0};
		t.runAfterDelay(5, () -> { mark[0] = rex.getHealth() / rex.getMaxHealth(); shoot.run(); });
		t.runAfterDelay(30, () -> {
			check(t, rex.getHealth() / rex.getMaxHealth() < mark[0] - 1.0E-4F, "arrows hurt him while he is fresh");
			rex.setHealth(rex.getMaxHealth() * 0.45F);
			archer.setHealth(20);
			archer.getFoodData().setFoodLevel(10);
			mark[0] = rex.getHealth() / rex.getMaxHealth();
			check(t, rex.isHardened(), "hardened below half");
			shoot.run();
		});
		t.runAfterDelay(65, () -> {
			float lost = 20 - archer.getHealth();
			Extinction.LOGGER.info("[archer] rex lost {}, the archer lost {} of 20", mark[0] - rex.getHealth() / rex.getMaxHealth(), lost);
			check(t, Math.abs(rex.getHealth() / rex.getMaxHealth() - mark[0]) < 1.0E-4F, "the arrow did nothing to him");
			check(t, lost > 3 && lost < 20, "and came back: archer lost " + lost);
			check(t, !rex.hurtServer(level, level.damageSources().playerAttack(archer), 30), "long-range abilities fail too");
			archer.setHealth(20);
			var star = new dev.extinction.entity.Boulder(ModEntities.BOULDER, level);
			star.setup(archer, rex.position().add(0, 14, 0), rex.position().add(0, 4, 0), 1.7, 30, 4.5F);
			level.addFreshEntity(star);
		});
		t.runAfterDelay(110, () -> {
			check(t, Math.abs(rex.getHealth() / rex.getMaxHealth() - mark[0]) < 1.0E-4F && archer.getHealth() < 17, "the falling star is thrown back: rex " + rex.getHealth() + ", archer " + archer.getHealth());
			ServerPlayer brave = survivor(t);
			brave.teleportTo(c.getX() + 0.5, c.getY(), c.getZ() - 1.5);
			check(t, rex.hurtServer(level, level.damageSources().playerAttack(brave), 30) && rex.getHealth() / rex.getMaxHealth() < mark[0] - 1.0E-4F, "melee gets through");
			level.getServer().getPlayerList().remove(brave);
			check(t, rex.hurtServer(level, level.damageSources().source(StrikeManager.METEOR), 1_000_000) && rex.isDeadOrDying(), "so does the Chicxulub");
			near(level, c, BossDino.class).forEach(Entity::discard);
			level.getServer().getPlayerList().remove(archer);
			t.succeed();
		});
	}

	/** Hiding on top of a pillar gets you shot at. */
	@GameTest(maxTicks = 260, padding = 100, skyAccess = true)
	public void omegaRexReachesPillars(GameTestHelper t) {
		ServerLevel level = t.getLevel();
		BlockPos c = arena(t, 30);
		ServerPlayer p = survivor(t);
		wear(t, p, Tier.IRIDIUM, 4);
		for (int y = 0; y < 14; y++) level.setBlock(c.offset(0, y, 8), Blocks.OBSIDIAN.defaultBlockState(), 2);
		OmegaRex rex = ModEntities.OMEGA_REX.create(level, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);
		rex.setRidden(false);
		rex.snapTo(c.getX() + 0.5, c.getY(), c.getZ() - 5.5, 0, 0);
		level.addFreshEntity(rex);
		t.onEachTick(() -> {
			p.teleportTo(c.getX() + 0.5, c.getY() + 14, c.getZ() + 8.5);
			p.setDeltaMovement(Vec3.ZERO);
			float before = p.getHealth();
			p.doTick();
			if (20 - before < 10) return;
			Extinction.LOGGER.info("[archer] on a 14 block pillar: hit for {} after {} ticks by {}", 20 - before, t.getTick(), rex.currentAttack());
			rex.discard();
			level.getServer().getPlayerList().remove(p);
			t.succeed();
		});
	}

	/** Feeding alone has to work, at full health, for every species, raw or cooked. */
	@GameTest(maxTicks = 40, skyAccess = true, padding = 30)
	public void feedingTames(GameTestHelper t) {
		ServerLevel level = t.getLevel();
		BlockPos c = arena(t, 8);
		ServerPlayer p = survivor(t);
		p.teleportTo(c.getX(), c.getY(), c.getZ() - 4);
		var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
		for (var species : dev.extinction.entity.Species.values()) for (int cooked = 0; cooked < 2; cooked++) {
			String food = switch (species) {
				case VELOCIRAPTOR, DILOPHOSAURUS, TYRANNOSAURUS -> cooked == 1 ? "cooked_beef" : "beef";
				case PTERANODON -> "cod";
				case DODO -> "wheat_seeds";
				default -> "wheat";
			};
			int most = 0, sum = 0;
			for (int i = 0; i < 40; i++) {
				Dino d = (Dino) ModEntities.typeOf(species).create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
				d.snapTo(c.getX(), c.getY(), c.getZ(), 0, 0);
				d.setNoAi(true);
				level.addFreshEntity(d);
				int fed = 0;
				while (!d.isTame() && fed < 64) {
					p.setItemInHand(hand, new ItemStack(BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.withDefaultNamespace(food))));
					d.interact(p, hand, Vec3.ZERO);
					fed++;
				}
				check(t, d.isTame() && d.isOwnedBy(p), species + " still wild after " + fed + " " + food);
				most = Math.max(most, fed);
				sum += fed;
				d.discard();
			}
			Extinction.LOGGER.info("[tame] {} with {}: {} meals on average, {} at worst", species, food, sum / 40F, most);
		}
		level.getServer().getPlayerList().remove(p);
		t.succeed();
	}

	/** Real clicks on every species: tame first, right saddle only, then it can be ridden, and it drops on death. */
	@GameTest(maxTicks = 60, skyAccess = true, padding = 30)
	public void saddlesGateRiding(GameTestHelper t) {
		ServerLevel level = t.getLevel();
		BlockPos c = arena(t, 12);
		ServerPlayer rider = survivor(t), thief = survivor(t);
		for (ServerPlayer p : List.of(rider, thief)) {
			p.setGameMode(GameType.SURVIVAL);
			p.teleportTo(c.getX(), c.getY(), c.getZ() - 6);
		}
		var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
		var saddleSlot = EquipmentSlot.SADDLE;
		for (var species : dev.extinction.entity.Species.BY_SADDLE) {
			String name = species.id;
			Dino d = (Dino) ModEntities.typeOf(species).create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
			d.snapTo(c.getX(), c.getY(), c.getZ(), 0, 0);
			d.setNoAi(true);
			level.addFreshEntity(d);
			ItemStack right = new ItemStack(ModItems.ALL.get(name + "_saddle")), wrong = new ItemStack(ModItems.ALL.get(name.equals("tyrannosaurus") ? "stegosaurus_saddle" : "tyrannosaurus_saddle"));
			rider.setItemInHand(hand, right.copy());
			d.interact(rider, hand, Vec3.ZERO);
			check(t, !d.isSaddled() && !rider.getMainHandItem().isEmpty(), name + ": wild dinosaurs refuse saddles");
			d.tame(rider);
			rider.setItemInHand(hand, ItemStack.EMPTY);
			d.interact(rider, hand, Vec3.ZERO);
			check(t, !rider.isPassenger(), name + ": no riding without a saddle");
			for (ItemStack bad : List.of(wrong, new ItemStack(net.minecraft.world.item.Items.SADDLE))) {
				rider.setItemInHand(hand, bad.copy());
				d.interact(rider, hand, Vec3.ZERO);
				check(t, !d.isSaddled() && !rider.isPassenger(), name + ": wrong saddle must not fit");
			}
			d.setOrderedToSit(false);
			thief.setItemInHand(hand, right.copy());
			d.interact(thief, hand, Vec3.ZERO);
			check(t, !d.isSaddled() && !thief.getMainHandItem().isEmpty(), name + ": only the owner may saddle");
			rider.setItemInHand(hand, right.copy());
			d.interact(rider, hand, Vec3.ZERO);
			check(t, d.isSaddled() && rider.getMainHandItem().isEmpty(), name + ": saddle goes on and is used up");
			thief.setItemInHand(hand, new ItemStack(net.minecraft.world.item.Items.SHEARS));
			d.interact(thief, hand, Vec3.ZERO);
			check(t, d.isSaddled(), name + ": strangers cannot shear it off");
			d.interact(rider, hand, Vec3.ZERO);
			check(t, rider.getVehicle() == d && d.getControllingPassenger() == rider, name + ": rideable once saddled");
			rider.stopRiding();
			rider.setItemInHand(hand, new ItemStack(net.minecraft.world.item.Items.SHEARS));
			d.interact(rider, hand, Vec3.ZERO);
			check(t, !d.isSaddled(), name + ": owner can shear it off");
			rider.setItemInHand(hand, right.copy());
			d.interact(rider, hand, Vec3.ZERO);
			var box = d.getBoundingBox().inflate(6);
			level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, box).forEach(Entity::discard);
			d.hurtServer(level, level.damageSources().genericKill(), 100000);
			long drops = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, box).stream().filter(i -> i.getItem().is(right.getItem())).count();
			check(t, drops == 1, name + ": saddle drops once on death, got " + drops);
			level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, box).forEach(Entity::discard);
			d.discard();
		}
		for (ServerPlayer p : List.of(rider, thief)) level.getServer().getPlayerList().remove(p);
		t.succeed();
	}

	@GameTest
	public void armorSets(GameTestHelper t) {
		LivingEntity stand = t.spawn(EntityTypes.ZOMBIE, new BlockPos(2, 2, 2));
		for (Tier tier : Tier.values()) {
			EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
			String[] names = {"helmet", "chestplate", "leggings", "boots"};
			for (int i = 0; i < 4; i++) stand.setItemSlot(slots[i], new ItemStack(ModItems.ALL.get(tier.id + "_" + names[i])));
			check(t, GearEffects.fullSet(stand) == tier, "full set " + tier);
		}
		stand.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
		check(t, GearEffects.fullSet(stand) == null, "partial set must not count");
		stand.discard();
		t.succeed();
	}

	@GameTest(maxTicks = 260, padding = 60, skyAccess = true)
	public void raptorHunts(GameTestHelper t) { this.dinos(t, true); }

	@GameTest(maxTicks = 260, padding = 60, skyAccess = true)
	public void dinosCoexist(GameTestHelper t) { this.dinos(t, false); }

	private void dinos(GameTestHelper t, boolean hunt) {
		BlockPos c = arena(t, 24);
		List<EntityType<Dino>> types = List.of(ModEntities.VELOCIRAPTOR, ModEntities.DILOPHOSAURUS, ModEntities.TYRANNOSAURUS, ModEntities.TRICERATOPS, ModEntities.STEGOSAURUS, ModEntities.BRACHIOSAURUS, ModEntities.PTERANODON);
		// Walls, so nobody runs off the platform.
		for (BlockPos p : BlockPos.betweenClosed(c.offset(-24, 0, -24), c.offset(24, 7, 24))) if (Math.abs(p.getX() - c.getX()) == 24 || Math.abs(p.getZ() - c.getZ()) == 24) t.getLevel().setBlock(p, Blocks.STONE.defaultBlockState(), 2);
		var dinos = new java.util.ArrayList<Dino>();
		for (int i = 0; i < types.size(); i++) {
			Dino d = types.get(i).create(t.getLevel(), net.minecraft.world.entity.EntitySpawnReason.COMMAND);
			d.setPersistenceRequired();
			d.snapTo(c.getX() - 18 + i * 6, c.getY(), c.getZ(), 0, 0);
			t.getLevel().addFreshEntity(d);
			dinos.add(d);
		}
		if (hunt) for (int i = 1; i < dinos.size(); i++) dinos.get(i).discard();
		LivingEntity cow = EntityTypes.COW.create(t.getLevel(), net.minecraft.world.entity.EntitySpawnReason.COMMAND);
		cow.snapTo(c.getX() - 18, c.getY(), c.getZ() + 5, 0, 0);
		t.getLevel().addFreshEntity(cow);
		t.runAfterDelay(240, () -> {
			if (hunt) check(t, !cow.isAlive() || cow.getHealth() < cow.getMaxHealth(), "raptor should hunt the cow");
			for (Dino d : dinos) check(t, d.getY() > c.getY() - 3 && !Double.isNaN(d.getX()), d.getType() + " fell out of the world");
			dinos.forEach(Entity::discard);
			cow.discard();
			t.succeed();
		});
	}

	/** A prey hovering beyond a bottomless gap must not lure the final bosses, and the loot, into the void. */
	@GameTest(maxTicks = 400, padding = 80, skyAccess = true)
	public void bossesStopAtTheVoid(GameTestHelper t) {
		BlockPos c = arena(t, 14);
		ServerLevel level = t.getLevel();
		for (BlockPos p : BlockPos.betweenClosed(c.getX() - 20, level.getMinY(), c.getZ() + 15, c.getX() + 20, c.getY() - 80, c.getZ() + 45)) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
		check(t, level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, c.getX(), c.getZ() + 18) == level.getMinY(), "the gap must be bottomless");
		LivingEntity prey = EntityTypes.IRON_GOLEM.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
		prey.snapTo(c.getX() + 0.5, c.getY(), c.getZ() + 28.5, 180, 0);
		((net.minecraft.world.entity.Mob) prey).setNoAi(true);
		prey.setNoGravity(true);
		prey.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
		prey.setHealth(1000);
		level.addFreshEntity(prey);
		record Try(EntityType<? extends BossDino> type, String attack) {}
		List<Try> tries = List.of(new Try(ModEntities.RED_GIANT, "rampage"), new Try(ModEntities.RED_GIANT, "leap"), new Try(ModEntities.OMEGA_REX, "charge"));
		for (int i = 0; i < tries.size(); i++) {
			Try a = tries.get(i);
			BossDino[] boss = {null};
			t.runAfterDelay(2 + i * 125, () -> {
				boss[0] = a.type.create(level, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);
				boss[0].snapTo(c.getX() + 0.5, c.getY(), c.getZ() - 5.5, 0, 0);
				level.addFreshEntity(boss[0]);
				boss[0].setTarget(prey);
				boss[0].forceAttack(a.attack);
			});
			// Long enough for the attack and some ordinary chasing afterwards.
			t.runAfterDelay(2 + i * 125 + 120, () -> {
				double z = boss[0].getZ() - c.getZ();
				check(t, boss[0].isAlive() && boss[0].getY() > c.getY() - 1, a + " fell to " + (boss[0].getY() - c.getY()));
				Extinction.LOGGER.info("[void] {} stopped at z {} of 15", a, z);
				boss[0].discard();
			});
		}
		t.runAfterDelay(385, () -> {
			prey.discard();
			t.succeed();
		});
	}

	private static <T extends Entity> List<T> near(ServerLevel level, BlockPos c, Class<T> type) {
		return level.getEntitiesOfClass(type, new net.minecraft.world.phys.AABB(c).inflate(50));
	}

	private static int dropped(ServerLevel level, BlockPos c, String item) {
		return near(level, c, ItemEntity.class).stream().filter(e -> e.getItem().is(ModItems.ALL.get(item))).mapToInt(e -> e.getItem().getCount()).sum();
	}

	/** Beat the Omega Rex the honest way: his rider jumps off, fights on foot, and only he drops the Chicxulub. */
	@GameTest(maxTicks = 700, padding = 80, skyAccess = true)
	public void riderTakesOver(GameTestHelper t) {
		BlockPos c = arena(t, 30);
		ServerLevel level = t.getLevel();
		ServerPlayer player = survivor(t);
		player.teleportTo(c.getX() + 0.5, c.getY(), c.getZ() + 14.5);
		player.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.RESISTANCE, 2000, 4));
		OmegaRex rex = ModEntities.OMEGA_REX.create(level, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);
		rex.snapTo(c.getX() + 0.5, c.getY(), c.getZ() + 0.5, 0, 0);
		level.addFreshEntity(rex);
		check(t, rex.isRidden(), "he starts in the saddle");
		// The empty saddle survives a save, and a rex from an older world gets its rider.
		var out = net.minecraft.world.level.storage.TagValueOutput.createWithContext(net.minecraft.util.ProblemReporter.DISCARDING, level.registryAccess());
		rex.setRidden(false);
		rex.saveWithoutId(out);
		rex.setRidden(true);
		var saved = out.buildResult();
		OmegaRex copy = ModEntities.OMEGA_REX.create(level, net.minecraft.world.entity.EntitySpawnReason.LOAD);
		copy.load(net.minecraft.world.level.storage.TagValueInput.create(net.minecraft.util.ProblemReporter.DISCARDING, level.registryAccess(), saved));
		check(t, !copy.isRidden(), "empty saddle must be saved");
		saved.remove("Ridden");
		copy.load(net.minecraft.world.level.storage.TagValueInput.create(net.minecraft.util.ProblemReporter.DISCARDING, level.registryAccess(), saved));
		check(t, copy.isRidden(), "older rexes get a rider");
		boolean[] threw = {false}, fought = {false};
		// The test platform floats; a charge would carry them off it.
		for (int i = 1; i < 520; i++) t.runAfterDelay(i, () -> near(level, c, BossDino.class).forEach(b -> {
			if (Math.abs(b.getX() - c.getX()) > 20 || Math.abs(b.getZ() - c.getZ()) > 20) b.snapTo(c.getX() + 0.5, c.getY(), c.getZ() + 0.5, b.getYRot(), 0);
		}));
		for (int i = 1; i < 260; i++) t.runAfterDelay(i, () -> {
			// Only the rider throws rocks this early in the fight.
			if (!near(level, c, dev.extinction.entity.Boulder.class).isEmpty()) threw[0] = true;
			if (rex.getTarget() != null && rex.distanceTo(player) < 9) player.teleportTo(c.getX() + 0.5, c.getY(), rex.getZ() > c.getZ() ? c.getZ() - 14.5 : c.getZ() + 14.5);
		});
		t.runAfterDelay(262, () -> {
			check(t, threw[0], "the rider throws rocks from the saddle");
			check(t, near(level, c, RedGiant.class).isEmpty(), "he stays mounted while the rex lives");
			rex.setHealth(1);
			rex.damageCooldownTime = 0;
			rex.hurtServer(level, level.damageSources().playerAttack(player), 20);
			// A phase change can shield the rex for a moment.
			if (!rex.isDeadOrDying()) rex.hurtServer(level, level.damageSources().genericKill(), 100000);
			check(t, rex.isDeadOrDying(), "rex dies");
		});
		t.runAfterDelay(296, () -> {
			var giants = near(level, c, RedGiant.class);
			check(t, giants.size() == 1, "one giant jumps off, found " + giants.size());
			check(t, !rex.isRidden(), "saddle is empty");
			check(t, !giants.getFirst().hurtServer(level, level.damageSources().playerAttack(player), 20), "untouchable during his entrance");
			check(t, dropped(level, c, "chicxulub") + dropped(level, c, "extinction_heart") == 0, "the rex must not give away the weapon");
		});
		for (int i = 360; i < 520; i++) t.runAfterDelay(i, () -> near(level, c, RedGiant.class).forEach(g -> fought[0] |= !g.currentAttack().isEmpty() && g.getTarget() == player));
		t.runAfterDelay(520, () -> {
			var giants = near(level, c, RedGiant.class);
			check(t, giants.size() == 1 && giants.getFirst().isAlive(), "still exactly one giant");
			RedGiant giant = giants.getFirst();
			check(t, fought[0], "he attacks the player on his own");
			check(t, rex.isRemoved(), "rex is gone");
			check(t, giant.getY() > c.getY() - 1 && giant.getY() < c.getY() + 12, "he landed in the arena");
			giant.damageCooldownTime = 0;
			giant.setHealth(giant.getMaxHealth());
			float before = giant.getHealth();
			giant.hurtServer(level, level.damageSources().playerAttack(player), 100000);
			check(t, before - giant.getHealth() <= giant.getMaxHealth() * 0.061F, "no one-shots from ordinary weapons");
			giant.hurtServer(level, level.damageSources().genericKill(), 100000);
			check(t, giant.isDeadOrDying(), "giant dies");
			check(t, dropped(level, c, "chicxulub") == 1, "he drops the weapon");
			check(t, dropped(level, c, "extinction_heart") == 1, "and the heart");
		});
		t.runAfterDelay(630, () -> {
			check(t, near(level, c, BossDino.class).isEmpty(), "fight is over");
			check(t, dropped(level, c, "chicxulub") == 1, "weapon still lying there");
			near(level, c, ItemEntity.class).forEach(Entity::discard);
			level.getServer().getPlayerList().remove(player);
			t.succeed();
		});
	}

	private void fight(GameTestHelper t, EntityType<? extends BossDino> type) {
		BlockPos c = arena(t, 30);
		ServerLevel level = t.getLevel();
		BossDino boss = type.create(level, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);
		boss.snapTo(c.getX() + 0.5, c.getY(), c.getZ() + 0.5, 0, 0);
		// The rider's rocks would hide a rex attack that misses.
		if (boss instanceof OmegaRex rex) rex.setRidden(false);
		level.addFreshEntity(boss);
		LivingEntity dummy = EntityTypes.IRON_GOLEM.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
		dummy.snapTo(c.getX() + 0.5, c.getY(), c.getZ() + 9.5, 180, 0);
		dummy.getAttribute(Attributes.MAX_HEALTH).setBaseValue(20000);
		dummy.setHealth(20000);
		dummy.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
		level.addFreshEntity(dummy);
		List<String> names = boss.attackNames();
		int[] hits = new int[names.size()];
		float[] before = {1000};
		for (int i = 0; i < names.size(); i++) {
			int n = i;
			t.runAfterDelay(5 + i * 130, () -> {
				dummy.setHealth(20000);
				boss.setHealth(boss.getMaxHealth());
				double dist = switch (names.get(n)) {
					case "bite", "punch" -> boss.getBbWidth() * 0.5 + 1.5;
					case "club", "tail", "stomp", "hammer" -> 4.5;
					default -> 12;
				};
				boss.snapTo(c.getX() + 0.5, c.getY() + (type == ModEntities.SKYTYRANT ? 8 : 0), c.getZ() + 0.5, 0, 0);
				boss.setDeltaMovement(Vec3.ZERO);
				dummy.snapTo(c.getX() + 0.5, c.getY(), c.getZ() + 0.5 + dist, 180, 0);
				dummy.setDeltaMovement(Vec3.ZERO);
				boss.setTarget(dummy);
				check(t, boss.forceAttack(names.get(n)), "attack " + names.get(n));
			});
			t.runAfterDelay(5 + i * 130 + 118, () -> {
				hits[n] = (int) (20000 - dummy.getHealth());
				Extinction.LOGGER.info("[boss] {} {} dealt {} boss at {}", BuiltInRegistries.ENTITY_TYPE.getKey(type).getPath(), names.get(n), hits[n], boss.position().subtract(Vec3.atBottomCenterOf(c)));
			});
		}
		t.runAfterDelay(10 + names.size() * 130, () -> {
			for (int i = 0; i < hits.length; i++) if (!List.of("brood", "lightning", "meteors").contains(names.get(i))) check(t, hits[i] > 0, names.get(i) + " never connected");
			dummy.discard();
			// Phases advance with health, then it dies on its own timeline and drops its key item.
			if (boss instanceof OmegaRex rex) rex.setRidden(true);
			boss.hurtServer(level, level.damageSources().source(StrikeManager.METEOR), 1_000_000);
			if (type == ModEntities.RED_GIANT) {
				check(t, boss.getHealth() == boss.getMaxHealth(), "his own meteor must not hurt him");
				boss.hurtServer(level, level.damageSources().genericKill(), 1_000_000);
			} else boss.vaporize();
			check(t, boss.isDeadOrDying(), "meteor damage must kill a boss");
		});
		t.runAfterDelay(10 + names.size() * 130 + 60, () -> {
			if (type != ModEntities.OMEGA_REX) return;
			var riders = near(level, c, RedGiant.class);
			check(t, riders.size() == 1 && riders.getFirst().isAlive() && riders.getFirst().getHealth() == riders.getFirst().getMaxHealth(), "the meteor leaves the rider unharmed");
			check(t, dropped(level, c, "chicxulub") == 0, "so no free weapon");
			riders.forEach(Entity::discard);
		});
		t.runAfterDelay(10 + names.size() * 130 + 100, () -> {
			check(t, boss.isRemoved(), "death animation must end");
			check(t, near(level, c, BossDino.class).isEmpty(), "no boss may be left over");
			near(level, c, ItemEntity.class).forEach(Entity::discard);
			level.getEntitiesOfClass(Dino.class, new net.minecraft.world.phys.AABB(c).inflate(50)).forEach(Entity::discard);
			t.succeed();
		});
	}

	@GameTest(maxTicks = 900, padding = 80, skyAccess = true)
	public void broodmother(GameTestHelper t) { this.fight(t, ModEntities.BROODMOTHER); }

	@GameTest(maxTicks = 900, padding = 80, skyAccess = true)
	public void stonehide(GameTestHelper t) { this.fight(t, ModEntities.STONEHIDE); }

	@GameTest(maxTicks = 900, padding = 80, skyAccess = true)
	public void skytyrant(GameTestHelper t) { this.fight(t, ModEntities.SKYTYRANT); }

	@GameTest(maxTicks = 1300, padding = 80, skyAccess = true)
	public void omegaRex(GameTestHelper t) { this.fight(t, ModEntities.OMEGA_REX); }

	@GameTest(maxTicks = 1300, padding = 80, skyAccess = true)
	public void redGiant(GameTestHelper t) { this.fight(t, ModEntities.RED_GIANT); }

	@GameTest(maxTicks = 420, padding = 128, skyAccess = true)
	public void chicxulubObliterates(GameTestHelper t) {
		BlockPos c = arena(t, 62);
		ServerLevel level = t.getLevel();
		ServerPlayer caster = survivor(t);
		caster.setGameMode(GameType.SURVIVAL);
		caster.teleportTo(c.getX() + 0.5, c.getY(), c.getZ() - 44.5);
		Vec3 hit = Vec3.atBottomCenterOf(c);
		BossDino boss = ModEntities.STONEHIDE.create(level, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);
		boss.snapTo(hit);
		boss.setNoAi(true);
		level.addFreshEntity(boss);
		net.minecraft.world.entity.Mob far = EntityTypes.IRON_GOLEM.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
		far.snapTo(c.getX() + 40, c.getY(), c.getZ(), 0, 0);
		far.setNoAi(true);
		level.addFreshEntity(far);
		level.setBlock(c.offset(3, -2, 3), Blocks.BEDROCK.defaultBlockState(), 2);
		t.runAfterDelay(5, () -> {
			caster.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, hit.add(0, 1.5, 0));
			check(t, caster.hurtServer(level, level.damageSources().generic(), 5), "caster can be hurt before casting");
			caster.setHealth(caster.getMaxHealth());
			String problem = StrikeManager.begin(caster);
			check(t, problem == null, "cast refused: " + problem);
			check(t, StrikeManager.begin(caster) != null, "double cast must be refused");
			check(t, caster.getAttributeValue(Attributes.MOVEMENT_SPEED) == 0, "caster is rooted");
		});
		t.runAfterDelay(80, () -> caster.damageCooldownTime = 0);
		t.runAfterDelay(81, () -> check(t, !caster.hurtServer(level, level.damageSources().generic(), 5), "caster is protected while casting"));
		t.runAfterDelay(5 + StrikeTimeline.IMPACT - 3, () -> check(t, boss.isAlive(), "nothing dies before impact"));
		t.runAfterDelay(5 + StrikeTimeline.CRATER_DONE + 5, () -> {
			check(t, boss.isDeadOrDying() || boss.isRemoved(), "target obliterated");
			check(t, far.isAlive() && far.getHealth() < far.getMaxHealth(), "shockwave hurts but spares the distance: " + far.getHealth());
			check(t, level.getBlockState(c.offset(0, -1, 0)).isAir(), "crater exists");
			check(t, level.getBlockState(c.offset(3, -2, 3)).is(Blocks.BEDROCK), "bedrock survives");
			check(t, !level.getBlockState(c.offset(40, -1, 0)).isAir(), "ground outside the crater survives");
			check(t, caster.isAlive() && caster.getHealth() == caster.getMaxHealth(), "caster unhurt");
		});
		t.runAfterDelay(5 + StrikeTimeline.RELEASE + 5, () -> {
			check(t, caster.getAttributeValue(Attributes.MOVEMENT_SPEED) > 0, "caster released");
			caster.damageCooldownTime = 0;
			check(t, caster.hurtServer(level, level.damageSources().generic(), 5), "caster is mortal again after release");
			far.discard();
			level.getServer().getPlayerList().remove(caster);
			t.succeed();
		});
	}
}
