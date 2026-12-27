package dev.extinction.test;

import dev.extinction.ModEntities;
import dev.extinction.ModItems;
import dev.extinction.entity.Anim;
import dev.extinction.entity.Dino;
import dev.extinction.entity.boss.BossDino;
import dev.extinction.strike.StrikeManager;
import dev.extinction.strike.StrikeTimeline;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;

/** Scripted scenes that drive the real client and save screenshots. Pick one with -Pscene=name. */
public class ClientScenes implements FabricClientGameTest {
	private ClientGameTestContext ctx;
	private TestSingleplayerContext world;
	private org.joml.Vector2d pointer = new org.joml.Vector2d();

	@Override
	public void runTest(ClientGameTestContext context) {
		this.ctx = context;
		String scene = System.getProperty("extinction.scene", "all");
		context.runOnClient(mc -> {
			mc.options.renderDistance().set(12);
			mc.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER).set(0.0);
		});
		if (scene.equals("all") || scene.equals("dinos")) this.scene(this::dinos);
		if (scene.equals("all") || scene.equals("anims")) this.scene(this::anims);
		if (scene.equals("all") || scene.startsWith("bosses")) this.scene(this::bosses);
		if (scene.equals("all") || scene.equals("rider")) this.scene(this::rider);
		if (scene.equals("all") || scene.equals("dawn")) this.scene(() -> this.dawn(false));
		if (scene.equals("all") || scene.equals("runes")) this.scene(() -> this.dawn(true));
		if (scene.equals("all") || scene.equals("hide")) this.scene(this::hide);
		if (scene.equals("all") || scene.equals("strike")) this.scene(this::strike);
		if (scene.equals("all") || scene.equals("combo")) this.scene(() -> this.combo(List.of("minecraft:husk")));
		if (scene.equals("all") || scene.equals("blade")) this.scene(this::blade);
		if (scene.equals("all") || scene.equals("duel")) this.scene(this::duel);
		if (scene.equals("combonear")) this.scene(() -> this.combo(List.of("minecraft:villager", "minecraft:villager", "minecraft:wolf", "minecraft:villager", "minecraft:villager")));
		if (scene.equals("all") || scene.equals("combobig")) this.scene(() -> this.combo(List.of("extinction:red_giant", "minecraft:spider", "minecraft:villager")));
		if (scene.equals("chost")) this.scene(() -> Multiplayer.comboHost(this.ctx, this.world));
		if (scene.equals("cguest")) Multiplayer.comboGuest(this.ctx);
		if (scene.equals("all") || scene.equals("gleep")) this.scene(this::gleep);
		if (scene.equals("all") || scene.equals("clash")) this.scene(this::clash);
		if (scene.equals("all") || scene.equals("race")) this.scene(this::race);
		if (scene.equals("all") || scene.equals("gleepworld")) this.gleepWorld();
		if (scene.equals("ghost")) this.scene(() -> Multiplayer.gleepHost(this.ctx, this.world, false));
		if (scene.equals("khost")) this.scene(() -> Multiplayer.gleepHost(this.ctx, this.world, true));
		if (scene.equals("gguest")) Multiplayer.gleepGuest(this.ctx, false);
		if (scene.equals("kguest")) Multiplayer.gleepGuest(this.ctx, true);
		if (scene.equals("all") || scene.equals("items")) this.scene(this::items);
		if (scene.equals("all") || scene.equals("creative")) this.scene(this::creative);
		if (scene.equals("all") || scene.equals("fight")) this.scene(this::fight);
		if (scene.equals("all") || scene.equals("ride")) this.scene(this::ride);
		if (scene.equals("all") || scene.equals("dodos")) this.scene(this::dodos);
		if (scene.equals("all") || scene.equals("swords")) this.scene(this::swords);
		if (scene.equals("all") || scene.equals("enchants")) this.scene(this::enchants);
		if (scene.equals("all") || scene.equals("worldgen")) this.worldgen();
		if (scene.equals("all") || scene.startsWith("rarity")) this.rarity(scene.length() > 6 ? scene.substring(6) : "66000000");
		// These two run at the same time in separate processes: ./gradlew ... -Pscene=host and -Pscene=guest
		if (scene.equals("host")) this.scene(() -> Multiplayer.host(this.ctx, this.world));
		if (scene.equals("guest")) Multiplayer.guest(this.ctx);
	}

	private void scene(Runnable body) {
		try (TestSingleplayerContext w = this.ctx.worldBuilder().create()) {
			this.world = w;
			this.ctx.waitTicks(20);
			this.cmd("time set noon");
			this.cmd("weather clear");
			this.cmd("gamerule spawn_mobs false");
			this.cmd("gamemode creative @a");
			this.cmd("tp @a 0 -60 0 0 0");
			this.ctx.waitTicks(30);
			body.run();
		}
	}

	private void cmd(String command) {
		this.world.getServer().runCommand(command);
	}

	private void shot(String name) {
		this.ctx.takeScreenshot(name);
	}

	private <T extends Mob> void spawn(EntityType<T> type, double x, double y, double z, float yaw, boolean ai) {
		this.world.getServer().runOnServer(s -> {
			ServerLevel level = s.overworld();
			T mob = type.create(level, EntitySpawnReason.COMMAND);
			mob.snapTo(x, y, z, yaw, 0);
			mob.yBodyRot = mob.yHeadRot = yaw;
			mob.setPersistenceRequired();
			mob.setNoAi(!ai);
			level.addFreshEntity(mob);
		});
	}

	private void hideHud(boolean hidden) {
		this.ctx.runOnClient(mc -> { if (mc.gui.hud.isHidden() != hidden) mc.gui.hud.toggle(); });
	}

	private void dinos() {
		this.hideHud(true);
		this.cmd("gamemode spectator @a");
		this.cmd("tp @a 0 -57 -9 0 12");
		this.spawn(ModEntities.VELOCIRAPTOR, -7, -60, 0, 130, false);
		this.spawn(ModEntities.DILOPHOSAURUS, -3.5, -60, 0, 140, false);
		this.spawn(ModEntities.PTERANODON, 0.5, -60, 0, 150, false);
		this.spawn(ModEntities.TRICERATOPS, 5.5, -60, 2, 130, false);
		this.spawn(ModEntities.STEGOSAURUS, -7, -60, 8, 130, false);
		this.spawn(ModEntities.TYRANNOSAURUS, 0.5, -60, 9, 140, false);
		this.spawn(ModEntities.BRACHIOSAURUS, 11, -60, 14, 130, false);
		this.ctx.waitTicks(30);
		this.shot("dinos_lineup");
		this.cmd("tp @a 6.5 -55 -8 25 15");
		this.ctx.waitTicks(10);
		this.shot("dinos_lineup2");
		this.world.getServer().runOnServer(s -> s.overworld().getAllEntities().forEach(e -> {
			if (e instanceof Dino d) {
				d.tame(s.getPlayerList().getPlayers().getFirst());
				d.setItemSlot(net.minecraft.world.entity.EquipmentSlot.SADDLE, new ItemStack(ModItems.ALL.get(d.species().id + "_saddle")));
			}
		}));
		this.ctx.waitTicks(10);
		this.shot("dinos_saddled");
		this.cmd("kill @e[type=!player]");
		// Let live ones walk about.
		for (int i = 0; i < 4; i++) this.spawn(ModEntities.TRICERATOPS, -6 + i * 4, -60, 6, 90, true);
		this.spawn(ModEntities.BRACHIOSAURUS, 0, -60, 16, 90, true);
		this.spawn(ModEntities.PTERANODON, 0, -54, 6, 90, true);
		this.cmd("tp @a 0 -56 -6 0 15");
		this.ctx.waitTicks(90);
		this.shot("dinos_alive");
	}

	private void play(EntityType<?> type, Anim anim) {
		this.world.getServer().runOnServer(s -> s.overworld().getAllEntities().forEach(e -> {
			if (e.getType() == type && e instanceof Dino d) d.play(anim, 40);
		}));
	}

	private void anims() {
		this.hideHud(true);
		this.cmd("gamemode spectator @a");
		this.cmd("tp @a 0 -57.5 -10 0 5");
		this.spawn(ModEntities.TYRANNOSAURUS, -5, -60, 0, 150, false);
		this.spawn(ModEntities.VELOCIRAPTOR, 0, -60, -3, 130, false);
		this.spawn(ModEntities.TRICERATOPS, 5, -60, 0, 130, false);
		this.ctx.waitTicks(25);
		this.play(ModEntities.TYRANNOSAURUS, Anim.ROAR);
		this.play(ModEntities.VELOCIRAPTOR, Anim.LEAP);
		this.play(ModEntities.TRICERATOPS, Anim.CHARGE);
		this.ctx.waitTicks(20);
		this.shot("anim_roar_leap_charge");
		this.ctx.waitTicks(40);
		this.play(ModEntities.TYRANNOSAURUS, Anim.BITE);
		this.play(ModEntities.VELOCIRAPTOR, Anim.TAIL);
		this.play(ModEntities.TRICERATOPS, Anim.STOMP);
		this.ctx.waitTicks(9);
		this.shot("anim_bite_tail_stomp");
	}

	private void bosses() {
		this.hideHud(true);
		record Spec(EntityType<? extends BossDino> type, String name, double back, List<String> attacks, int[] when) {}
		List<Spec> specs = List.of(
			new Spec(ModEntities.BROODMOTHER, "broodmother", 9, List.of("pounce", "brood"), new int[] {14, 24}),
			new Spec(ModEntities.STONEHIDE, "stonehide", 12, List.of("club", "charge"), new int[] {16, 22}),
			new Spec(ModEntities.SKYTYRANT, "skytyrant", 14, List.of("lightning", "gust"), new int[] {33, 22}),
			new Spec(ModEntities.OMEGA_REX, "omega_rex", 17, List.of("breath", "meteors", "extinction"), new int[] {36, 40, 79}),
			new Spec(ModEntities.RED_GIANT, "red_giant", 11, List.of("punch", "hammer", "boulder", "leap", "rampage", "clap", "tantrum"), new int[] {10, 18, 22, 28, 30, 17, 41}));
		// bosses0..bosses4 film one fight each, so they can run side by side.
		String only = System.getProperty("extinction.scene", "").replaceAll("\\D", "");
		if (!only.isEmpty()) specs = List.of(specs.get(Integer.parseInt(only)));
		for (Spec spec : specs) {
			this.cmd("kill @e[type=!player]");
			this.cmd("gamemode creative @a");
			this.cmd("tp @a 0 -60 -3 0 0");
			this.world.getServer().runOnServer(s -> {
				s.overworld().setBlock(new BlockPos(0, -61, 9), dev.extinction.ModBlocks.ALTAR.defaultBlockState(), 3);
				ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
				BossDino boss = spec.type.create(s.overworld(), EntitySpawnReason.TRIGGERED);
				boss.snapTo(0.5, -60, 9.5, 160, 0);
				boss.beginSummon();
				s.overworld().addFreshEntity(boss);
			});
			this.cmd("gamemode spectator @a");
			this.cmd("tp @a 5 -56 " + (9 - spec.back) + " 18 6");
			this.ctx.waitTicks(52);
			this.shot("boss_" + spec.name + "_summon");
			this.ctx.waitTicks(30);
			// A sturdy stand-in keeps the boss fighting while the camera watches.
			this.world.getServer().runOnServer(s -> {
				Mob golem = net.minecraft.world.entity.EntityTypes.IRON_GOLEM.create(s.overworld(), EntitySpawnReason.COMMAND);
				golem.snapTo(0.5, -60, 0.5, 0, 0);
				golem.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(1000);
				golem.setHealth(1000);
				golem.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED).setBaseValue(0);
				s.overworld().addFreshEntity(golem);
			});
			for (int i = 0; i < spec.attacks.size(); i++) {
				String attack = spec.attacks.get(i);
				this.world.getServer().runOnServer(s -> {
					Mob golem = s.overworld().getEntitiesOfClass(net.minecraft.world.entity.animal.golem.IronGolem.class, new net.minecraft.world.phys.AABB(0, -60, 0, 1, -59, 1).inflate(60)).getFirst();
					golem.snapTo(0.5, -60, 0.5, 0, 0);
					for (BossDino b : s.overworld().getEntitiesOfClass(BossDino.class, golem.getBoundingBox().inflate(80))) {
						b.snapTo(0.5, spec.type == ModEntities.SKYTYRANT ? -53 : -60, 10.5, 180, 0);
						b.setTarget(golem);
						if (!b.forceAttack(attack)) throw new IllegalStateException("no attack " + attack);
					}
				});
				this.ctx.waitTicks(spec.when[i]);
				this.shot("boss_" + spec.name + "_" + attack);
				this.ctx.waitTicks(20);
			}
			this.world.getServer().runOnServer(s -> s.overworld().getEntitiesOfClass(BossDino.class, new net.minecraft.world.phys.AABB(0, -60, 0, 1, -59, 1).inflate(80)).forEach(b -> {
				b.snapTo(0.5, -60, 9.5, 160, 0);
				b.hurtServer(s.overworld(), s.overworld().damageSources().genericKill(), 1_000_000);
			}));
			this.ctx.waitTicks(56);
			this.shot("boss_" + spec.name + "_death");
		}
	}

	/** The hand-over: rider up, rock throw, rex dies, giant jumps off and gets angry. */
	private void rider() {
		this.hideHud(true);
		this.cmd("gamemode spectator @a");
		this.spawn(ModEntities.OMEGA_REX, 0.5, -60, 9.5, 180, false);
		String[] views = {"7 -52 -3 30 8", "-5 -51 1 -30 8", "16 -54 9.5 90 -2", "8 -53 20 150 4"};
		for (int i = 0; i < views.length; i++) {
			this.cmd("tp @a " + views[i]);
			this.ctx.waitTicks(12);
			this.shot("rider_view" + i);
		}
		this.cmd("tp @a 21 -56 2 85 -3");
		this.world.getServer().runOnServer(s -> {
			Mob golem = net.minecraft.world.entity.EntityTypes.IRON_GOLEM.create(s.overworld(), EntitySpawnReason.COMMAND);
			golem.snapTo(0.5, -60, -6.5, 0, 0);
			golem.setNoAi(true);
			s.overworld().addFreshEntity(golem);
			for (BossDino b : s.overworld().getEntitiesOfClass(BossDino.class, golem.getBoundingBox().inflate(80))) {
				b.setNoAi(false);
				b.setTarget(golem);
				b.setHealth(1);
				b.hurtServer(s.overworld(), s.overworld().damageSources().source(net.minecraft.world.damagesource.DamageTypes.GENERIC_KILL), 1_000_000);
			}
		});
		int now = 0;
		for (int at : new int[] {10, 19, 24, 32, 40, 46, 62, 72, 80}) {
			this.ctx.waitTicks(at - now);
			now = at;
			this.shot(String.format("rider_fall_%02d", at));
		}
		float seen = this.ctx.computeOnClient(mc -> mc.level.getEntitiesOfClass(dev.extinction.entity.boss.RedGiant.class, mc.player.getBoundingBox().inflate(100)).stream().map(net.minecraft.world.entity.LivingEntity::getMaxHealth).findFirst().orElse(0F));
		dev.extinction.Extinction.LOGGER.info("[party] the client sees a giant with {} health", seen);
		if (seen != 1200) throw new IllegalStateException("client thinks the giant has " + seen + " health");
	}

	private void untilDawn(int stage, int age) {
		dev.extinction.Extinction.LOGGER.info("[wait] {} {}: server {}, client {}", stage, age,
			this.world.getServer().computeOnServer(s -> s.overworld().getEntitiesOfClass(dev.extinction.entity.boss.RedGiant.class, new net.minecraft.world.phys.AABB(0, -60, 14, 1, -50, 15).inflate(120)).stream().map(g -> g.dawnStage() + "/" + g.dawnAge() + "/" + g.currentAnim() + "/" + g.getHealth() + "/" + g.position()).toList().toString()),
			this.ctx.computeOnClient(mc -> mc.level.getEntitiesOfClass(dev.extinction.entity.boss.RedGiant.class, new net.minecraft.world.phys.AABB(0, -60, 14, 1, -50, 15).inflate(120)).stream().map(g -> g.dawnStage() + "/" + g.dawnAge() + "/" + g.currentAnim()).toList().toString()));
		this.ctx.waitFor(mc -> {
			var found = mc.level.getEntitiesOfClass(dev.extinction.entity.boss.RedGiant.class, new net.minecraft.world.phys.AABB(0, -60, 14, 1, -50, 15).inflate(120));
			return !found.isEmpty() && found.getFirst().dawnStage() == stage && found.getFirst().dawnAge() >= age;
		}, 700);
	}

	/** The Last Dawn from a real player's eyes: failed with the anchors, or won on the runes. */
	private void dawn(boolean runes) {
		var server = this.world.getServer();
		this.cmd("gamemode survival @a");
		this.cmd("effect give @a minecraft:resistance infinite 4 true");
		this.cmd("gamerule show_death_messages true");
		this.cmd("tp @a 0.5 -60 0.5 0 -8");
		this.spawn(ModEntities.RED_GIANT, 0.5, -60, 14.5, 180, true);
		this.ctx.waitTicks(5);
		server.runOnServer(s -> s.overworld().getEntitiesOfClass(dev.extinction.entity.boss.RedGiant.class, new net.minecraft.world.phys.AABB(0, -60, 14, 1, -59, 15).inflate(30)).forEach(g -> {
			if (runes) g.beginDawn(true);
			else g.setHealth(g.getMaxHealth() * 0.55F);
		}));
		this.untilDawn(1, 30);
		String name = runes ? "runes" : "dawn";
		this.shot(name + "_trial_030");
		this.ctx.getInput().lookAt(0, -50);
		this.untilDawn(1, 60);
		this.shot(name + "_trial_060_up");
		this.ctx.getInput().lookAt(0, 0);
		if (runes) {
			// Keeps stepping back onto whichever rune is lit until the ritual breaks.
			for (int i = 0; i < 200; i++) {
				boolean over = server.computeOnServer(s -> {
					ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
					var o = s.overworld().getEntitiesOfClass(dev.extinction.entity.Omen.class, p.getBoundingBox().inflate(60));
					if (!o.isEmpty()) p.teleportTo(o.getFirst().getX(), o.getFirst().getY(), o.getFirst().getZ());
					return o.isEmpty();
				});
				if (over) break;
				this.ctx.waitTicks(4);
				if (i == 15) this.shot("runes_holding");
				if (i == 31) this.shot("runes_charged");
			}
			this.untilDawn(2, 0);
			this.ctx.getInput().lookAt(0, -40);
			this.untilDawn(2, 8);
			this.shot("runes_saved_08");
			this.untilDawn(2, 22);
			this.shot("runes_saved_22");
			this.ctx.getInput().lookAt(0, 0);
			boolean alive = server.computeOnServer(s -> s.getPlayerList().getPlayers().getFirst().isAlive());
			if (!alive) throw new IllegalStateException("won, yet died");
			return;
		}
		this.untilDawn(1, 240);
		this.shot("dawn_trial_240");
		for (int at : new int[] {12, 32, 56, 70, 86, 97, 104, 116, 130, 146}) {
			this.untilDawn(3, at);
			this.shot(String.format("dawn_doom_%03d", at));
		}
		this.untilDawn(3, 160);
		this.shot("dawn_doom_160");
		boolean dead = server.computeOnServer(s -> s.getPlayerList().getPlayers().getFirst().isDeadOrDying());
		if (!dead) throw new IllegalStateException("failed, yet lived");
		boolean healed = server.computeOnServer(s -> s.overworld().getEntitiesOfClass(dev.extinction.entity.boss.RedGiant.class, new net.minecraft.world.phys.AABB(0, -60, 14, 1, -59, 15).inflate(30)).stream().allMatch(g -> g.getHealth() == g.getMaxHealth()));
		if (!healed) throw new IllegalStateException("he should have healed");
		boolean intact = server.computeOnServer(s -> !s.overworld().getBlockState(new BlockPos(0, -61, 14)).isAir());
		if (!intact) throw new IllegalStateException("the ground was damaged");
		this.ctx.runOnClient(mc -> mc.player.respawn());
		this.ctx.waitTicks(30);
		boolean normal = this.ctx.computeOnClient(mc -> mc.options.getCameraType() == CameraType.FIRST_PERSON && mc.player.isAlive());
		if (!normal) throw new IllegalStateException("camera not handed back after respawning");
		dev.extinction.Extinction.LOGGER.info("[dawn] died, ground intact, giant healed, camera restored");
	}

	/** Omega Rex below half health, and his ranged roar. */
	private void hide() {
		this.hideHud(true);
		this.cmd("gamemode survival @a");
		this.cmd("effect give @a minecraft:resistance infinite 4 true");
		this.cmd("tp @a 6.5 -60 -6.5 20 -8");
		this.spawn(ModEntities.OMEGA_REX, 0.5, -60, 14.5, 190, false);
		this.world.getServer().runOnServer(s -> s.overworld().getEntitiesOfClass(BossDino.class, new net.minecraft.world.phys.AABB(0, -60, 14, 1, -59, 15).inflate(30)).forEach(b -> b.setHealth(b.getMaxHealth() * 0.4F)));
		this.ctx.waitTicks(20);
		this.shot("hide_shimmer");
		this.cmd("tp @a 10.5 -58 6.5 45 0");
		this.ctx.waitTicks(8);
		this.shot("hide_close");
		this.cmd("tp @a 6.5 -60 -9.5 20 -8");
		this.ctx.waitTicks(5);
		this.world.getServer().runOnServer(s -> {
			ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
			for (BossDino b : s.overworld().getEntitiesOfClass(BossDino.class, p.getBoundingBox().inflate(60))) {
				// Fresh again, so no phase change gets in the way.
				b.setHealth(b.getMaxHealth());
				b.setNoAi(false);
				b.setTarget(p);
				b.forceAttack("boom");
			}
		});
		this.ctx.waitTicks(20);
		this.shot("boom_charge");
		for (int i = 0; i < 4; i++) {
			this.ctx.waitTicks(4);
			this.shot("boom_" + i);
		}
	}

	private void strike() {
		this.cmd("gamemode survival @a");
		this.cmd("fill 20 -60 60 26 -50 66 minecraft:stone_bricks hollow");
		this.cmd("fill -14 -60 66 -8 -46 72 minecraft:oak_planks hollow");
		this.spawn(ModEntities.STONEHIDE, 0.5, -60, 66.5, 180, false);
		this.world.getServer().runOnServer(s -> {
			ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
			p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(ModItems.CHICXULUB));
			String[] gear = {"helmet", "chestplate", "leggings", "boots"};
			var slots = List.of(net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.entity.EquipmentSlot.CHEST, net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET);
			for (int i = 0; i < 4; i++) p.setItemSlot(slots.get(i), new ItemStack(ModItems.ALL.get("iridium_" + gear[i])));
		});
		this.ctx.waitTicks(20);
		this.shot("strike_000_ready");
		// Through the real input path: look at the boss and right-click.
		this.ctx.getInput().lookAt(0, -1.5F);
		this.ctx.waitTicks(2);
		this.ctx.getInput().pressKey(o -> o.keyUse);
		this.ctx.waitTicks(2);
		int began = this.world.getServer().computeOnServer(s -> StrikeManager.castAge(s.getPlayerList().getPlayers().getFirst()));
		if (began < 0) throw new IllegalStateException("right-click did not start the strike");
		for (int at : new int[] {30, 56, 70, 90, 120, 148, 158, 163, 170, 184, 205}) {
			this.ctx.waitFor(mc -> dev.extinction.client.strike.ClientStrikes.active().isEmpty() || dev.extinction.client.strike.ClientStrikes.active().getFirst().age >= at);
			this.shot(String.format("strike_%03d", at));
		}
		this.ctx.waitTicks(StrikeTimeline.END - 200);
		boolean firstPerson = this.ctx.computeOnClient(mc -> mc.options.getCameraType() == CameraType.FIRST_PERSON);
		if (!firstPerson) throw new IllegalStateException("camera not restored");
		this.shot("strike_400_after");
		this.cmd("gamemode spectator @a");
		this.cmd("tp @a 0 -25 20 0 40");
		this.ctx.waitTicks(20);
		this.shot("strike_410_crater");
	}

	/** How Bloodmoon is held and swung, on a mannequin that can be looked at from anywhere, then in first person. */
	private void blade() {
		var server = this.world.getServer();
		this.hideHud(true);
		this.cmd("gamemode spectator @a");
		server.runOnServer(s -> {
			var doll = net.minecraft.world.entity.EntityTypes.MANNEQUIN.create(s.overworld(), EntitySpawnReason.COMMAND);
			doll.snapTo(0.5, -60, 4.5, 180, 0);
			doll.yBodyRot = doll.yHeadRot = 180;
			doll.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(ModItems.BLOODMOON));
			s.overworld().addFreshEntity(doll);
		});
		String[] views = {"-2.6 -59.6 4.9 -90 14", "3.4 -59.6 4.9 90 14", "0.5 -59.4 1.6 0 12", "0.5 -59.2 7.8 180 16", "2.6 -59.0 2.4 45 18", "2.7 -58.6 6.8 140 24"};
		this.cmd("tp @a " + views[0]);
		this.ctx.waitTicks(80);
		for (int i = 0; i < views.length; i++) {
			this.cmd("tp @a " + views[i]);
			this.ctx.waitTicks(8);
			this.shot("blade_rest_" + i);
		}
		int[] blood = this.ctx.computeOnClient(mc -> new int[] {dev.extinction.client.strike.ClientBlade.drops(), dev.extinction.client.strike.ClientBlade.stains()});
		dev.extinction.Extinction.LOGGER.info("[blade] {} drops in the air, {} on the floor", blood[0], blood[1]);
		if (blood[1] < 1) throw new IllegalStateException("it does not drip");
		// A chain of attacks, each as soon as the last has recharged, watched from the front.
		this.cmd("tp @a 0.5 -58.8 0.7 0 8");
		this.ctx.waitTicks(20);
		int id = server.computeOnServer(s -> s.overworld().getEntitiesOfClass(net.minecraft.world.entity.decoration.Mannequin.class, new net.minecraft.world.phys.AABB(0, -60, 4, 1, -58, 5)).getFirst().getId());
		java.util.function.IntSupplier stroke = () -> this.ctx.computeOnClient(mc -> dev.extinction.client.strike.ClientBlade.stroke(id));
		java.util.function.BooleanSupplier drawn = () -> this.ctx.computeOnClient(mc -> dev.extinction.client.strike.ClientBlade.isDrawn(id));
		Runnable swing = () -> server.runOnServer(s -> ((net.minecraft.world.entity.LivingEntity) s.overworld().getEntity(id)).swing(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true));
		var struck = new java.util.ArrayList<Integer>();
		for (int n = 0; n < 26; n++) {
			swing.run();
			for (int f = 0; f < 12; f++) {
				this.ctx.waitTick();
				if (n < 5 && f > 0 && f % 2 == 1) this.shot(String.format("blade_chain_%d_%02d", n, f));
			}
			struck.add(stroke.getAsInt());
			if (!drawn.getAsBoolean()) throw new IllegalStateException("put away in the middle of a chain, after " + struck);
			if (n > 0 && struck.get(n).equals(struck.get(n - 1))) throw new IllegalStateException("the same cut twice: " + struck);
		}
		if (struck.getFirst() != 0) throw new IllegalStateException("the first cut comes out of the scabbard: " + struck);
		if (new java.util.HashSet<>(struck).size() != dev.extinction.client.strike.ClientBlade.strokes()) throw new IllegalStateException("not every cut turned up: " + struck);
		int waited = 12;
		while (drawn.getAsBoolean() && waited < 80) {
			this.ctx.waitTick();
			waited++;
			if (waited % 3 == 0) this.shot(String.format("blade_home_%02d", waited));
		}
		dev.extinction.Extinction.LOGGER.info("[blade] cuts {}; put away {} ticks after the last one", struck, waited);
		if (waited < 17 || waited > 25) throw new IllegalStateException("recharge is 11 ticks, then 6 more, then a turn: not " + waited);
		this.clearMobs();
		this.cmd("gamemode survival @a");
		this.cmd("tp @a 0.5 -60 0.5 0 6");
		this.cmd("item replace entity @a weapon.mainhand with extinction:bloodmoon");
		this.hideHud(false);
		this.ctx.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(true));
		this.ctx.waitTicks(220);
		this.shot("blade_first_rest");
		for (int n = 0; n < 5; n++) {
			this.ctx.getInput().pressKey(o -> o.keyAttack);
			for (int f = 0; f < 12; f++) {
				this.ctx.waitTick();
				if (f < 5 || f == 8 || f == 11) this.shot(String.format("blade_first_%d_%02d", n, f));
			}
		}
		for (int f = 0; f < 5; f++) {
			this.ctx.waitTicks(3);
			this.shot("blade_first_home_" + f);
		}
	}

	/** The whole duel through a real right-click at night: he arrives, every attack he has, and how it ends. */
	private void duel() {
		var server = this.world.getServer();
		java.util.function.Consumer<java.util.function.BiConsumer<ServerPlayer, dev.extinction.entity.boss.LastOwner>> with = act -> server.runOnServer(s -> {
			ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
			act.accept(p, s.overworld().getEntitiesOfClass(dev.extinction.entity.boss.LastOwner.class, p.getBoundingBox().inflate(60)).stream().findFirst().orElse(null));
		});
		this.cmd("time set 18000");
		this.cmd("gamemode survival @a");
		this.cmd("attribute @p minecraft:max_health base set 40");
		for (String piece : List.of("head:helmet", "chest:chestplate", "legs:leggings", "feet:boots")) this.cmd("item replace entity @a armor." + piece.substring(0, piece.indexOf(':')) + " with extinction:iridium_" + piece.substring(piece.indexOf(':') + 1) + "[enchantments={\"minecraft:protection\":4}]");
		this.ctx.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(true));
		this.cmd("effect give @a minecraft:night_vision infinite 0 true");
		this.cmd("tp @a 0.5 -60 0.5 0 4");
		for (int blood : new int[] {0, 3, 15}) {
			this.cmd("item replace entity @a weapon.mainhand with extinction:broken_bloodmoon[extinction:blood=" + blood + ",custom_model_data={floats:[" + Integer.bitCount(blood) + "f]}]");
			this.ctx.waitTicks(30);
			this.shot("duel_blade_" + Integer.bitCount(blood));
		}
		this.ctx.getInput().pressKey(o -> o.keyUse);
		this.ctx.waitTicks(6);
		if (!server.computeOnServer(s -> !s.overworld().getEntitiesOfClass(dev.extinction.entity.boss.LastOwner.class, new net.minecraft.world.phys.AABB(0, -60, 0, 1, -59, 1).inflate(40)).isEmpty())) throw new IllegalStateException("he did not come");
		for (int i = 0; i < 4; i++) {
			this.ctx.waitTicks(15);
			this.shot("duel_arrives_" + i);
		}
		this.ctx.waitTicks(12);
		// Close, then across the ring, then the combo; the player stands still and takes it.
		record Move(String name, double gap, int[] when) {}
		for (Move m : List.of(new Move("cuts", 2.2, new int[] {4, 10, 14, 16, 17, 18, 20, 24, 30, 36}), new Move("dash", 8, new int[] {6, 16, 22, 25, 27, 30, 36}), new Move("moon", 8, new int[] {8, 20, 34, 44, 50, 62, 75, 95, 115, 126, 140}))) {
			for (int camera = 0; camera < (m.name.equals("cuts") ? 2 : 1); camera++) {
				boolean behind = camera == 1;
				this.ctx.runOnClient(mc -> mc.options.setCameraType(behind ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON));
				with.accept((p, foe) -> {
					p.setHealth(40);
					p.teleportTo(0.5, -60, 0.5);
					foe.snapTo(0.5, -60, 0.5 + m.gap, 180, 0);
					foe.setTarget(p);
					foe.forceAttack(m.name);
				});
				this.ctx.getInput().lookAt(0, 6);
				int now = 0;
				for (int at : m.when) {
					this.ctx.waitTicks(at - now);
					now = at;
					this.shot(String.format("duel_%s%d_%03d", m.name, camera, at));
				}
				this.ctx.waitTicks(m.name.equals("moon") ? 30 : 10);
			}
			String how = server.computeOnServer(s -> "health " + s.getPlayerList().getPlayers().getFirst().getHealth());
			dev.extinction.Extinction.LOGGER.info("[duel] after {}: {}", m.name, how);
			if (how.equals("health 40.0")) throw new IllegalStateException(m.name + " missed someone standing still");
		}
		with.accept((p, foe) -> {
			p.teleportTo(0.5, -60, 0.5);
			foe.snapTo(0.5, -60, 3.5, 180, 0);
			foe.stunFor(45);
		});
		this.ctx.getInput().lookAt(0, 6);
		this.ctx.waitTicks(12);
		this.shot("duel_staggered");
		with.accept((p, foe) -> foe.setHealth(1));
		this.ctx.waitTicks(1);
		with.accept((p, foe) -> p.attack(foe));
		for (int i = 0; i < 4; i++) {
			this.ctx.waitTicks(18);
			this.shot("duel_won_" + i);
		}
		this.ctx.waitTicks(20);
		this.shot("duel_won_blade");
		if (!server.computeOnServer(s -> s.getPlayerList().getPlayers().getFirst().getMainHandItem().is(ModItems.BLOODMOON))) throw new IllegalStateException("no blade");
		// One duel a night for everybody: neither a fresh blade nor a restart brings him back before the next one.
		java.util.function.Supplier<String> again = () -> server.computeOnServer(s -> {
			ItemStack fresh = new ItemStack(ModItems.BROKEN_BLOODMOON);
			dev.extinction.bloodmoon.BrokenBloodmoonItem.meals().forEach(type -> dev.extinction.bloodmoon.BrokenBloodmoonItem.feed(fresh, type));
			return String.valueOf(dev.extinction.bloodmoon.Duels.begin(s.getPlayerList().getPlayers().getFirst(), fresh));
		});
		String same = again.get();
		server.runOnServer(s -> {
			s.getDataStorage().saveAndJoin();
			try (var disk = new net.minecraft.world.level.storage.SavedDataStorage(s.getWorldPath(net.minecraft.world.level.storage.LevelResource.DATA), s.getFixerUpper(), s.registryAccess())) {
				if (disk.get(dev.extinction.bloodmoon.LastDuel.TYPE) == null) throw new IllegalStateException("the night is not saved");
			}
		});
		this.cmd("time add 24000");
		this.ctx.waitTicks(5);
		String next = again.get();
		dev.extinction.Extinction.LOGGER.info("[duel] same night, fresh blade: {}; next night: {}", same, next);
		if (!same.equals("message.extinction.duel_tomorrow") || !next.equals("null")) throw new IllegalStateException("one a night: " + same + ", " + next);
		with.accept((p, foe) -> foe.discard());
		this.cmd("attribute @p minecraft:max_health base reset");
		this.cmd("item replace entity @a armor.head with air");
		this.cmd("clear @a");
		this.cmd("time set noon");
	}

	/** The scimitar through a real right-click: start to finish. */
	private void combo(List<String> foes) {
		var server = this.world.getServer();
		this.cmd("gamemode survival @a");
		this.cmd("effect give @a minecraft:resistance infinite 4 true");
		int shots = 0;
		for (String foe : foes) {
			String name = foe.substring(foe.indexOf(':') + 1);
			this.clearMobs();
			// He only puts up with it in creative.
			this.cmd("gamemode " + (foe.contains("giant") ? "creative" : "survival") + " @a");
			server.runOnServer(Multiplayer::rested);
			this.cmd("item replace entity @a weapon.mainhand with extinction:bloodmoon");
			this.cmd("tp @a 0.5 -60 0.5 0 0");
			this.cmd("summon " + foe + " 0.5 -60 " + (foe.contains("villager") || foe.contains("wolf") ? "2.9" : "9.5") + " {Rotation:[180f,0f],PersistenceRequired:1b" + (foe.contains("villager") || foe.contains("wolf") ? ",NoAI:1b}" : "}"));
			this.ctx.waitTicks(25);
			if (shots == 0) this.shot("combo_hand");
			this.cmd("tp @a 0.5 -60 0.5 0 0");
			this.ctx.waitTicks(2);
			this.ctx.getInput().lookAt(0, 3);
			this.ctx.waitTicks(1);
			server.runOnServer(s -> {
				ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
				Mob m = s.overworld().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(30)).getFirst();
				p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, m.position().add(0, m.getBbHeight() * 0.6, 0));
			});
			this.ctx.waitTicks(3);
			this.ctx.getInput().pressKey(o -> o.keyUse);
			this.ctx.waitTicks(1);
			if (this.ctx.computeOnClient(mc -> dev.extinction.client.strike.ClientCombo.age()) < 0) throw new IllegalStateException("nothing happened to " + foe + ": " + server.computeOnServer(s -> {
				ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
				return s.overworld().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(30)).stream().map(m -> m.getType() + " at " + m.position()).toList() + ", me at " + p.position() + " looking " + p.getYRot() + "/" + p.getXRot() + ", cooldown " + p.getCooldowns().isOnCooldown(p.getMainHandItem()) + ", retry says " + dev.extinction.bloodmoon.ComboManager.begin(p);
			}));
			for (int at : new int[] {2, 5, 8, 9, 13, 14, 18, 22, 26, 27, 30, 31, 34, 37, 40, 43, 46, 48, 52, 60, 72, 79, 82, 84, 87, 92, 97, 104, 112}) {
				this.ctx.waitFor(mc -> dev.extinction.client.strike.ClientCombo.age() >= at || dev.extinction.client.strike.ClientCombo.age() < 0, 200);
				this.shot(String.format("%s_%03d", name, at));
				shots++;
			}
			this.ctx.waitTicks(30);
			String end = server.computeOnServer(s -> {
				ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
				var left = s.overworld().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(40), net.minecraft.world.entity.LivingEntity::isAlive);
				return "alive " + p.isAlive() + ", at " + p.position() + ", left " + left.stream().map(m -> m.getType() + " " + m.getHealth() / m.getMaxHealth() + (m.isNoAi() ? " still frozen" : "")).toList();
			});
			dev.extinction.Extinction.LOGGER.info("[combo] {}: {}", foe, end);
			if (!end.startsWith("alive true") || end.contains("frozen") || !foe.contains("giant") && !end.endsWith("left []")) throw new IllegalStateException(end);
			if (!this.ctx.computeOnClient(mc -> mc.options.getCameraType() == CameraType.FIRST_PERSON)) throw new IllegalStateException("camera not restored");
			this.ctx.waitTicks(20);
		}
	}

	/** The same thing on real, deep, hilly terrain. */
	private void gleepWorld() {
		try (TestSingleplayerContext w = this.ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(ui -> {
			ui.setSeed("66000000");
			ui.setGameMode(net.minecraft.client.gui.screens.worldselection.WorldCreationUiState.SelectedGameMode.CREATIVE);
		}).create()) {
			this.world = w;
			var server = w.getServer();
			this.ctx.waitTicks(60);
			this.cmd("time set noon");
			this.cmd("weather clear");
			BlockPos at = server.computeOnServer(s -> s.getPlayerList().getPlayers().getFirst().blockPosition());
			this.cmd("tp @a " + at.getX() + " " + (at.getY() + 45) + " " + at.getZ() + " 0 26");
			this.cmd("fill ~-1 ~-1 ~-1 ~1 ~-1 ~1 glass");
			server.runOnServer(s -> {
				ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
				p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(ModItems.RED_BUTTON));
				s.overworld().setBlockAndUpdate(p.blockPosition().below(), net.minecraft.world.level.block.Blocks.GLASS.defaultBlockState());
			});
			this.ctx.waitTicks(120);
			this.shot("gworld_000_before");
			this.ctx.getInput().pressKey(o -> o.keyUse);
			this.ctx.waitTicks(3);
			if (this.ctx.computeOnClient(mc -> dev.extinction.client.strike.ClientGleep.age()) < 0) throw new IllegalStateException("pressing it did nothing");
			long worst = 0;
			for (int age = 402; age <= 585; age += 2) {
				int now = age;
				this.ctx.waitFor(mc -> dev.extinction.client.strike.ClientGleep.age() >= now, 500);
				worst = Math.max(worst, server.computeOnServer(s -> java.util.Arrays.stream(s.getTickTimesNanos()).max().orElse(0)) / 1_000_000);
				if (List.of(406, 420, 450, 480, 520, 536, 548).contains(age)) this.shot(String.format("gworld_%03d", age));
			}
			dev.extinction.Extinction.LOGGER.info("[gleep] real terrain: slowest server tick {} ms, player {}", worst, server.computeOnServer(s -> s.getPlayerList().getPlayers().getFirst().isAlive()));
			this.ctx.waitTicks(150);
			this.shot("gworld_900_after");
		}
	}

	/** The red button, start to finish, through the real right-click. */
	private void gleep() {
		var server = this.world.getServer();
		this.cmd("gamemode survival @a");
		this.cmd("item replace entity @a weapon.mainhand with extinction:red_button");
		this.spawn(ModEntities.STONEHIDE, 0.5, -60, 90.5, 180, false);
		this.cmd("tp @a 0.5 -60 0.5 0 0");
		this.ctx.waitTicks(20);
		this.shot("gleep_000_hand");
		this.ctx.getInput().lookAt(0, 1.0F);
		this.ctx.waitTicks(2);
		this.ctx.getInput().pressKey(o -> o.keyUse);
		this.ctx.waitTicks(2);
		if (this.ctx.computeOnClient(mc -> dev.extinction.client.strike.ClientGleep.age()) < 0) throw new IllegalStateException("pressing it did nothing");
		long worst = 0;
		for (int at : new int[] {12, 40, 62, 100, 122, 138, 158, 186, 204, 226, 237, 246, 282, 320, 350, 370, 384, 392, 408, 420, 432, 446, 466, 500, 545, 580}) {
			this.ctx.waitFor(mc -> dev.extinction.client.strike.ClientGleep.age() >= at, 400);
			this.shot(String.format("gleep_%03d", at));
			if (at > 430) worst = Math.max(worst, server.computeOnServer(s -> java.util.Arrays.stream(s.getTickTimesNanos()).max().orElse(0)) / 1_000_000);
		}
		this.ctx.waitTicks(30);
		this.shot("gleep_900_after");
		String end = server.computeOnServer(s -> {
			ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
			boolean boss = !s.overworld().getEntitiesOfClass(BossDino.class, p.getBoundingBox().inflate(200), BossDino::isAlive).isEmpty();
			return "alive " + p.isAlive() + ", boss " + boss + ", camera ground " + p.position();
		});
		dev.extinction.Extinction.LOGGER.info("[gleep] {}; slowest server tick while digging {} ms", end, worst);
		if (!end.startsWith("alive true, boss false")) throw new IllegalStateException(end);
		if (!this.ctx.computeOnClient(mc -> mc.options.getCameraType() == CameraType.FIRST_PERSON)) throw new IllegalStateException("camera not restored");
		this.cmd("gamemode spectator @a");
		this.cmd("tp @a 0 40 -40 0 45");
		this.ctx.waitTicks(40);
		this.shot("gleep_910_crater");
	}

	private void clash() {
		var server = this.world.getServer();
		this.cmd("gamemode survival @a");
		this.cmd("item replace entity @a weapon.mainhand with extinction:clash_button");
		this.spawn(ModEntities.STONEHIDE, 0.5, -60, 90.5, 180, false);
		this.cmd("tp @a 0.5 -60 0.5 0 0");
		this.ctx.waitTicks(20);
		this.shot("clash_000_hand");
		this.ctx.getInput().lookAt(0, 1.0F);
		this.ctx.waitTicks(2);
		this.ctx.getInput().pressKey(o -> o.keyUse);
		this.ctx.waitTicks(2);
		if (this.ctx.computeOnClient(mc -> dev.extinction.client.strike.ClientClash.age()) < 0) throw new IllegalStateException("pressing it did nothing");
		long worst = 0;
		for (int at : new int[] {12, 40, 66, 80, 95, 108, 120, 135, 152, 164, 168, 172, 182, 194, 205, 214, 218, 222, 226, 229, 240, 248, 256, 260, 264, 266, 270, 276, 282, 288, 291, 300, 308, 320, 328, 334, 338, 350, 364, 376, 381, 384, 387, 392, 400, 408, 415, 417, 420, 425, 434, 446, 458, 470, 476, 480, 494, 500, 508, 516, 522, 530, 545, 570, 600, 640, 690}) {
			this.ctx.waitFor(mc -> dev.extinction.client.strike.ClientClash.age() >= at, 400);
			this.shot(String.format("clash_%03d", at));
			if (at > 526) worst = Math.max(worst, server.computeOnServer(s -> java.util.Arrays.stream(s.getTickTimesNanos()).max().orElse(0)) / 1_000_000);
		}
		String end = server.computeOnServer(s -> {
			ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
			boolean boss = !s.overworld().getEntitiesOfClass(BossDino.class, p.getBoundingBox().inflate(200), BossDino::isAlive).isEmpty();
			return "alive " + p.isAlive() + ", boss " + boss + ", standing at " + p.position();
		});
		dev.extinction.Extinction.LOGGER.info("[clash] {}; slowest server tick while digging {} ms", end, worst);
		if (!end.startsWith("alive true, boss false")) throw new IllegalStateException(end);
		if (!this.ctx.computeOnClient(mc -> mc.options.getCameraType() == CameraType.FIRST_PERSON)) throw new IllegalStateException("camera not restored");
		this.cmd("gamemode spectator @a");
		this.cmd("tp @a 0 40 -40 0 45");
		this.ctx.waitTicks(40);
		this.shot("clash_910_crater");
	}

	private void race() {
		var server = this.world.getServer();
		this.cmd("gamemode survival @a");
		this.cmd("item replace entity @a weapon.mainhand with extinction:race_button");
		this.cmd("summon minecraft:cow 0.5 -60 30.5 {NoAI:1b}");
		this.cmd("tp @a 0.5 -60 0.5 0 0");
		this.ctx.waitTicks(20);
		this.shot("race_000_hand");
		this.ctx.getInput().lookAt(0, 1.0F);
		this.ctx.waitTicks(2);
		this.ctx.getInput().pressKey(o -> o.keyUse);
		this.ctx.waitTicks(2);
		if (this.ctx.computeOnClient(mc -> dev.extinction.client.strike.ClientRace.age()) < 0) throw new IllegalStateException("pressing it did nothing");
		for (int at : new int[] {12, 62, 80, 100, 116, 132, 148, 166, 182, 188, 196, 206, 222, 240, 252, 264, 280, 296, 304, 314, 324, 336, 350, 364, 374, 386, 394, 404, 418, 432, 444, 452, 464, 480, 496, 508, 520, 532, 541, 556, 582, 594, 612, 636, 662, 690}) {
			this.ctx.waitFor(mc -> dev.extinction.client.strike.ClientRace.age() >= at, 400);
			this.shot(String.format("race_%03d", at));
		}
		String end = server.computeOnServer(s -> {
			ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
			return "alive " + p.isAlive() + ", cows " + s.overworld().getEntitiesOfClass(net.minecraft.world.entity.animal.cow.Cow.class, p.getBoundingBox().inflate(60)).size() + ", ground " + !s.overworld().getBlockState(new BlockPos(0, -61, 30)).isAir();
		});
		dev.extinction.Extinction.LOGGER.info("[race] {}", end);
		if (!end.equals("alive true, cows 1, ground true")) throw new IllegalStateException(end);
		if (!this.ctx.computeOnClient(mc -> mc.options.getCameraType() == CameraType.FIRST_PERSON)) throw new IllegalStateException("camera not restored");
	}

	/** Every item must be in the mod's tab, in a normal tab and in search. */
	private void creative() {
		this.ctx.runOnClient(mc -> mc.gui.setScreen(new net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen(mc.player, mc.player.connection.enabledFeatures(), false)));
		this.ctx.waitTicks(5);
		var tabs = net.minecraft.core.registries.BuiltInRegistries.CREATIVE_MODE_TAB;
		var own = tabs.getValue(dev.extinction.Extinction.id("main"));
		String missing = this.ctx.computeOnClient(mc -> {
			StringBuilder out = new StringBuilder();
			ModItems.ALL.forEach((name, item) -> {
				var homes = tabs.stream().filter(t -> t.getType() == net.minecraft.world.item.CreativeModeTab.Type.CATEGORY && t.getDisplayItems().stream().anyMatch(s -> s.is(item))).toList();
				boolean search = tabs.getValue(net.minecraft.world.item.CreativeModeTabs.SEARCH).getDisplayItems().stream().anyMatch(s -> s.is(item));
				if (!homes.contains(own) || homes.size() < 2 || !search) out.append(name).append(' ');
			});
			return out.toString();
		});
		if (!missing.isEmpty()) throw new IllegalStateException("not in every expected tab: " + missing);
		dev.extinction.Extinction.LOGGER.info("[creative] all {} items found in the Extinction tab, a normal tab and search", ModItems.ALL.size());
		for (var key : List.of(net.minecraft.world.item.CreativeModeTabs.COMBAT, net.minecraft.world.item.CreativeModeTabs.TOOLS_AND_UTILITIES, net.minecraft.world.item.CreativeModeTabs.INGREDIENTS, net.minecraft.world.item.CreativeModeTabs.SPAWN_EGGS)) {
			this.ctx.runOnClient(mc -> ((net.fabricmc.fabric.api.client.creativetab.v1.FabricCreativeModeInventoryScreen) mc.gui.screen()).setSelectedTab(tabs.getValue(key)));
			this.ctx.waitTicks(3);
			if (key == net.minecraft.world.item.CreativeModeTabs.SPAWN_EGGS) {
				this.ctx.getInput().setCursorPos(427, 240);
				this.ctx.getInput().scroll(-60);
				this.ctx.waitTicks(3);
			}
			this.shot("creative_" + key.identifier().getPath());
		}
		this.ctx.runOnClient(mc -> mc.gui.setScreen(null));
	}

	/** Survival flow through real clicks: summon at an altar and let the boss fight the player. */
	private void fight() {
		var server = this.world.getServer();
		this.cmd("gamemode survival @a");
		this.cmd("setblock 0 -60 3 extinction:primeval_altar");
		this.cmd("item replace entity @a weapon.mainhand with extinction:brood_totem");
		this.cmd("effect give @a minecraft:resistance infinite 4");
		this.ctx.waitTicks(5);
		this.ctx.getInput().lookAt(new BlockPos(0, -60, 3));
		this.ctx.waitTicks(3);
		this.ctx.getInput().pressKey(o -> o.keyUse);
		this.ctx.waitTicks(25);
		boolean summoned = server.computeOnServer(s -> !s.overworld().getEntitiesOfClass(BossDino.class, new net.minecraft.world.phys.AABB(0, -60, 3, 1, -59, 4).inflate(20)).isEmpty());
		if (!summoned) throw new IllegalStateException("altar did not summon the boss");
		boolean consumed = server.computeOnServer(s -> s.getPlayerList().getPlayers().getFirst().getMainHandItem().isEmpty());
		if (!consumed) throw new IllegalStateException("totem was not consumed");
		// Let the real AI fight a real player.
		this.ctx.waitTicks(70);
		StringBuilder seen = new StringBuilder();
		for (int i = 0; i < 260; i++) {
			this.ctx.waitTick();
			String now = server.computeOnServer(s -> s.overworld().getEntitiesOfClass(BossDino.class, new net.minecraft.world.phys.AABB(0, -60, 3, 1, -59, 4).inflate(80)).getFirst().currentAttack());
			if (!now.isEmpty() && !seen.toString().endsWith(now + ",")) seen.append(now).append(',');
		}
		dev.extinction.Extinction.LOGGER.info("[play] broodmother chose: {}", seen);
		if (seen.toString().split(",").length < 3) throw new IllegalStateException("boss barely attacked: " + seen);
		this.shot("play_brood_fight");
	}

	/** Saddle and ride every species. */
	private void ride() {
		var server = this.world.getServer();
		this.cmd("gamemode survival @a");
		this.cmd("effect give @a minecraft:resistance infinite 4");
		for (EntityType<Dino> type : List.of(ModEntities.STEGOSAURUS, ModEntities.TRICERATOPS, ModEntities.VELOCIRAPTOR, ModEntities.DILOPHOSAURUS, ModEntities.BRACHIOSAURUS, ModEntities.PTERANODON, ModEntities.TYRANNOSAURUS)) {
			double z = -18.2 + type.getWidth() / 2;
			server.runOnServer(s -> {
				Dino d = type.create(s.overworld(), EntitySpawnReason.COMMAND);
				d.snapTo(0.5, -60, z, 180, 0);
				d.setNoAi(true);
				d.tame(s.getPlayerList().getPlayers().getFirst());
				s.overworld().addFreshEntity(d);
			});
			// Two real right-clicks: saddle on, then climb up.
			this.cmd("tp @a 0.5 -60 -20 0 " + (type == ModEntities.PTERANODON ? 25 : 8));
			this.cmd("item replace entity @a weapon.mainhand with extinction:" + dev.extinction.ModEntities.speciesOf(type).id + "_saddle");
			this.ctx.waitTicks(8);
			this.ctx.getInput().pressKey(o -> o.keyUse);
			this.ctx.waitTicks(8);
			this.ctx.getInput().pressKey(o -> o.keyUse);
			this.ctx.waitTicks(4);
			server.runOnServer(s -> s.overworld().getEntitiesOfClass(Dino.class, new net.minecraft.world.phys.AABB(0, -60, -20, 1, -59, -19).inflate(12)).forEach(d -> d.setNoAi(false)));
			this.ctx.waitTicks(2);
			net.minecraft.world.phys.Vec3 from = this.ctx.computeOnClient(mc -> mc.player.position());
			this.ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
			this.ctx.getInput().lookAt(0, type == ModEntities.PTERANODON ? -30 : 5);
			this.ctx.getInput().holdKey(o -> o.keyUp);
			this.ctx.waitTicks(35);
			this.shot("play_ride_" + type.toShortString());
			this.ctx.getInput().releaseKey(o -> o.keyUp);
			net.minecraft.world.phys.Vec3 to = this.ctx.computeOnClient(mc -> mc.player.position());
			dev.extinction.Extinction.LOGGER.info("[play] rode {} from {} to {}", type.toShortString(), from, to);
			if (!this.ctx.computeOnClient(mc -> mc.player.isPassenger()) || to.distanceTo(from) < 4) throw new IllegalStateException("riding failed for " + type);
			if (type == ModEntities.PTERANODON && to.y < from.y + 2) throw new IllegalStateException("pteranodon did not climb");
			this.ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
			server.runOnServer(s -> s.getPlayerList().getPlayers().getFirst().stopRiding());
			this.cmd("kill @e[type=!player]");
			this.cmd("tp @a 0.5 -60 -20 0 10");
			this.ctx.waitTicks(28);
			this.cmd("kill @e[type=item]");
			this.cmd("clear @a");
		}
	}

	/** Tame a dodo by hand with seeds, then punch something and watch the flock. */
	private void dodos() {
		var server = this.world.getServer();
		this.cmd("gamemode survival @a");
		this.cmd("effect give @a minecraft:resistance infinite 4 true");
		this.cmd("tp @a 0.5 -60 0.5 0 22");
		this.cmd("give @a minecraft:wheat_seeds 64");
		this.spawn(ModEntities.DODO, 0.5, -60, 2.6, 180, false);
		this.ctx.waitTicks(12);
		int seeds = 0;
		while (!server.computeOnServer(s -> s.overworld().getEntitiesOfClass(Dino.class, new net.minecraft.world.phys.AABB(0, -60, 0, 1, -59, 1).inflate(20)).getFirst().isTame())) {
			if (seeds++ > 40) throw new IllegalStateException("40 seeds and still wild");
			this.ctx.getInput().pressKey(o -> o.keyUse);
			this.ctx.waitTicks(6);
		}
		dev.extinction.Extinction.LOGGER.info("[dodo] tamed by clicking with {} seeds", seeds);
		this.shot("dodo_tamed");
		server.runOnServer(s -> {
			ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
			for (Dino d : s.overworld().getEntitiesOfClass(Dino.class, p.getBoundingBox().inflate(20))) {
				d.setNoAi(false);
				d.snapTo(-1.5, -60, 1.5, 0, 0);
			}
			for (int i = 0; i < 4; i++) {
				Dino d = ModEntities.DODO.create(s.overworld(), EntitySpawnReason.COMMAND);
				d.snapTo(-2 + i * 1.6, -60, 0, 0, 0);
				d.tame(p);
				s.overworld().addFreshEntity(d);
			}
			Mob cow = net.minecraft.world.entity.EntityTypes.RAVAGER.create(s.overworld(), EntitySpawnReason.COMMAND);
			cow.snapTo(0.5, -60, 4, 180, 0);
			cow.setNoAi(true);
			s.overworld().addFreshEntity(cow);
		});
		this.ctx.waitTicks(12);
		this.ctx.getInput().lookAt(0, 5);
		this.ctx.waitTicks(2);
		this.ctx.getInput().pressKey(o -> o.keyAttack);
		this.ctx.waitTicks(4);
		this.cmd("gamemode spectator @a");
		this.cmd("tp @a 5.5 -57.5 1.5 65 22");
		this.ctx.waitTicks(28);
		this.shot("dodo_attack");
		this.ctx.waitTicks(240);
		boolean dead = server.computeOnServer(s -> s.overworld().getEntitiesOfClass(net.minecraft.world.entity.monster.Ravager.class, new net.minecraft.world.phys.AABB(0, -60, 0, 1, -59, 1).inflate(30)).isEmpty());
		if (!dead) throw new IllegalStateException("the flock did not finish the ravager");
		dev.extinction.Extinction.LOGGER.info("[dodo] one punch, and the flock killed a 100 health ravager");
	}

	private String tooltip() {
		return this.ctx.computeOnClient(mc -> mc.player.getMainHandItem().getTooltipLines(net.minecraft.world.item.Item.TooltipContext.of(mc.level), mc.player, net.minecraft.world.item.TooltipFlag.NORMAL).stream().map(net.minecraft.network.chat.Component::getString).toList().toString());
	}

	private void clearMobs() {
		this.world.getServer().runOnServer(s -> s.overworld().getEntities((net.minecraft.world.entity.Entity) null, new net.minecraft.world.phys.AABB(0, -60, 0, 1, -59, 1).inflate(100), e -> !(e instanceof net.minecraft.world.entity.player.Player)).forEach(net.minecraft.world.entity.Entity::discard));
	}

	private float hit(String foe, String weapon) {
		var server = this.world.getServer();
		this.clearMobs();
		this.cmd("tp @a 0.5 -60 0.5 0 0");
		this.cmd("item replace entity @a weapon.mainhand with " + weapon);
		this.cmd("summon " + foe + " 0.5 -60 4.0 {NoAI:1b,Rotation:[180f,0f]}");
		this.ctx.waitTicks(25);
		this.ctx.getInput().lookAt(0, 0);
		this.ctx.waitTicks(2);
		java.util.function.Supplier<Float> health = () -> server.computeOnServer(s -> s.overworld().getEntitiesOfClass(Mob.class, new net.minecraft.world.phys.AABB(0, -60, 3, 1, -59, 5).inflate(8)).stream().map(Mob::getHealth).findFirst().orElse(-1F));
		float before = health.get();
		this.ctx.getInput().pressKey(o -> o.keyAttack);
		this.ctx.waitTicks(4);
		return before - health.get();
	}

	/** Real clicks with enchanted gear, next to netherite. */
	private void enchants() {
		var server = this.world.getServer();
		this.cmd("gamemode survival @a");
		this.cmd("effect give @a minecraft:resistance infinite 4 true");
		String sharp = "[enchantments={sharpness:5}]";
		// The number itself has to include Sharpness: 14 becomes 17. Vanilla items stay as vanilla shows them.
		for (String[] row : new String[][] {{"extinction:iridium_sword", " 14 Attack Damage", " 17 Attack Damage"}, {"extinction:amber_sword", " 6.5 Attack Damage", " 9.5 Attack Damage"}, {"extinction:amber_axe", " 8.5 Attack Damage", " 11.5 Attack Damage"}, {"minecraft:netherite_sword", " 8 Attack Damage", " 8 Attack Damage"}}) for (int k = 0; k < 2; k++) {
			this.cmd("item replace entity @a weapon.mainhand with " + row[0] + (k == 0 ? "" : sharp));
			this.ctx.waitTicks(5);
			String tip = this.tooltip();
			dev.extinction.Extinction.LOGGER.info("[ench] tooltip: {}", tip);
			if (!tip.contains(row[1 + k])) throw new IllegalStateException("wanted" + row[1 + k] + " in " + tip);
		}
		this.cmd("item replace entity @a weapon.mainhand with extinction:iridium_sword" + sharp);
		this.ctx.runOnClient(mc -> mc.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)));
		this.ctx.waitTicks(5);
		// Point at the first hotbar slot.
		this.ctx.runOnClient(mc -> {
			int left = (mc.getWindow().getGuiScaledWidth() - 176) / 2, top = (mc.getWindow().getGuiScaledHeight() - 166) / 2;
			double scale = mc.getWindow().getGuiScale();
			org.joml.Vector2d at = new org.joml.Vector2d((left + 16) * scale, (top + 150) * scale);
			this.pointer = at;
		});
		this.ctx.getInput().setCursorPos(this.pointer.x, this.pointer.y);
		this.ctx.waitTicks(3);
		this.shot("tooltip_sharpness");
		this.ctx.runOnClient(mc -> mc.gui.setScreen(null));
		String[] slots = {"head", "chest", "legs", "feet"}, pieces = {"helmet", "chestplate", "leggings", "boots"};
		for (String tool : List.of("minecraft:netherite", "extinction:amber", "extinction:iridium")) for (String block : List.of("stone", "deepslate", "iron_ore", "obsidian")) {
			int[] took = new int[2];
			for (int k = 0; k < 2; k++) {
				// A row of three, mined without letting go, the way people do.
				int row = block.equals("obsidian") ? 1 : 3;
				this.cmd("tp @a 0.5 -60 0.5 0 40");
				this.cmd("fill 0 -59 2 0 -59 " + (1 + row) + " minecraft:" + block);
				this.cmd("item replace entity @a weapon.mainhand with " + tool + "_pickaxe" + (k == 0 ? "" : "[enchantments={efficiency:5}]"));
				this.ctx.waitTicks(10);
				this.ctx.getInput().lookAt(0, 3);
				this.ctx.waitTicks(2);
				this.ctx.getInput().holdKey(o -> o.keyAttack);
				while (!server.computeOnServer(s -> s.overworld().getBlockState(new BlockPos(0, -59, 1 + row)).isAir()) && took[k] < 400) {
					this.ctx.waitTick();
					took[k]++;
				}
				this.ctx.getInput().releaseKey(o -> o.keyAttack);
			}
			dev.extinction.Extinction.LOGGER.info("[ench] {} on {}: {} ticks plain, {} with Efficiency V", tool, block, took[0], took[1]);
		}

		for (int k = 0; k < 4; k++) this.cmd("item replace entity @a armor." + slots[k] + " with extinction:iridium_" + pieces[k]);
		this.ctx.waitTicks(25);
		for (String foe : List.of("minecraft:iron_golem", "extinction:broodmother", "extinction:stonehide", "extinction:skytyrant", "extinction:omega_rex", "extinction:red_giant")) {
			dev.extinction.Extinction.LOGGER.info("[ench] full iridium on {}: sword {} plain, {} with Sharpness V", foe, this.hit(foe, "extinction:iridium_sword"), this.hit(foe, "extinction:iridium_sword" + sharp));
		}

	}

	/** Every sword ability. */
	private void swords() {
		var server = this.world.getServer();
		this.cmd("gamemode survival @a");
		this.cmd("effect give @a minecraft:resistance infinite 4");
		for (String tier : List.of("amber", "cretacite", "pyrolite", "iridium")) {
			this.cmd("tp @a 0 -60 -20 0 0");
			server.runOnServer(s -> {
				Mob golem = net.minecraft.world.entity.EntityTypes.IRON_GOLEM.create(s.overworld(), EntitySpawnReason.COMMAND);
				golem.snapTo(0, -60, -14, 0, 0);
				golem.setNoAi(true);
				s.overworld().addFreshEntity(golem);
			});
			this.cmd("item replace entity @a weapon.mainhand with extinction:" + tier + "_sword");
			this.ctx.waitTicks(8);
			this.ctx.getInput().lookAt(0, 2);
			this.ctx.waitTicks(2);
			this.ctx.getInput().pressKey(o -> o.keyUse);
			this.ctx.waitTicks(tier.equals("iridium") ? 12 : 4);
			this.shot("play_sword_" + tier);
			this.ctx.waitTicks(25);
			float health = server.computeOnServer(s -> s.overworld().getEntitiesOfClass(net.minecraft.world.entity.animal.golem.IronGolem.class, new net.minecraft.world.phys.AABB(0, -60, -14, 1, -59, -13).inflate(20)).stream().map(Mob::getHealth).findFirst().orElse(0F));
			dev.extinction.Extinction.LOGGER.info("[play] {} sword left the golem at {}", tier, health);
			if (health >= 100) throw new IllegalStateException(tier + " ability did nothing");
			this.cmd("kill @e[type=!player]");
			this.ctx.waitTicks(3);
		}
	}

	/** How far is the nearest arena, next to the nearest village, from places all over a normal world? */
	private void rarity(String seed) {
		try (TestSingleplayerContext w = this.ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(ui -> {
			ui.setSeed(seed);
			ui.setGameMode(net.minecraft.client.gui.screens.worldselection.WorldCreationUiState.SelectedGameMode.CREATIVE);
		}).create()) {
			this.ctx.waitTicks(20);
			double[] sum = new double[2], worst = new double[2];
			int n = 49;
			for (int i = 0; i < n; i++) {
				BlockPos at = new BlockPos((i % 7 - 3) * 5000, 64, (i / 7 - 3) * 5000);
				double[] found = w.getServer().computeOnServer(s -> {
					ServerLevel level = s.overworld();
					var all = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.STRUCTURE);
					var arenas = net.minecraft.core.HolderSet.direct(all.listElements().filter(h -> h.key().identifier().getPath().startsWith("arena_")).toList());
					var villages = all.getOrThrow(net.minecraft.tags.StructureTags.VILLAGE);
					double[] d = new double[2];
					for (int k = 0; k < 2; k++) {
						var hit = level.getChunkSource().getGenerator().findNearestMapStructure(level, k == 0 ? villages : arenas, at, 100, false);
						d[k] = hit == null ? 5000 : Math.sqrt(Math.pow(hit.getFirst().getX() - at.getX(), 2) + Math.pow(hit.getFirst().getZ() - at.getZ(), 2));
					}
					return d;
				});
				for (int k = 0; k < 2; k++) {
					sum[k] += found[k];
					worst[k] = Math.max(worst[k], found[k]);
				}
			}
			// And how many there really are, in a square 24,000 blocks across.
			int[] count = w.getServer().computeOnServer(s -> {
				ServerLevel level = s.overworld();
				var sets = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.STRUCTURE_SET);
				int[] c = new int[2];
				for (int k = 0; k < 2; k++) {
					String name = k == 0 ? "villages" : "arenas";
					var found = sets.listElements().filter(h -> h.key().identifier().getPath().equals(name)).findFirst().orElseThrow().value();
					var grid = (net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement) found.placement();
					int reach = 750 / grid.spacing();
					for (int x = -reach; x < reach; x++) for (int z = -reach; z < reach; z++) {
						var at = grid.getPotentialStructureChunk(level.getSeed(), x * grid.spacing(), z * grid.spacing());
						var chunk = level.getChunk(at.x(), at.z(), net.minecraft.world.level.chunk.status.ChunkStatus.STRUCTURE_STARTS);
						if (found.structures().stream().anyMatch(e -> chunk.getStartForStructure(e.structure().value()) != null && chunk.getStartForStructure(e.structure().value()).isValid())) c[k]++;
					}
					// The grids do not divide the square evenly.
					c[k] = (int) Math.round(c[k] * Math.pow(750.0 / (reach * grid.spacing()), 2));
				}
				return c;
			});
			double times = count[0] / (double) count[1];
			dev.extinction.Extinction.LOGGER.info(String.format("[rarity] seed %s: %d villages, %d arenas, so %.2f times as rare; nearest village %.0f blocks on average, nearest arena %.0f, %.0f at worst", seed, count[0], count[1], times, sum[0] / n, sum[1] / n, worst[1]));
			if (times < 1.6 || times > 2.5) throw new IllegalStateException("arenas should be about twice as rare as villages, not " + times);
		}
	}

	/** A normal survival world: do ores, structures and creatures really generate? */
	private void worldgen() {
		try (TestSingleplayerContext w = this.ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(ui -> {
			ui.setSeed("66000000");
			ui.setGameMode(net.minecraft.client.gui.screens.worldselection.WorldCreationUiState.SelectedGameMode.CREATIVE);
		}).create()) {
			this.world = w;
			this.ctx.waitTicks(60);
			String report = w.getServer().computeOnServer(s -> {
				ServerLevel level = s.overworld();
				var counts = new java.util.TreeMap<String, Integer>();
				BlockPos c = s.getPlayerList().getPlayers().getFirst().blockPosition();
				for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) {
					var chunk = level.getChunk((c.getX() >> 4) + x, (c.getZ() >> 4) + z);
					for (BlockPos p : BlockPos.betweenClosed(chunk.getPos().getMinBlockX(), -64, chunk.getPos().getMinBlockZ(), chunk.getPos().getMaxBlockX(), 80, chunk.getPos().getMaxBlockZ())) {
						String id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(chunk.getBlockState(p).getBlock()).toString();
						if (id.startsWith("extinction") || id.endsWith("diamond_ore")) counts.merge(id, 1, Integer::sum);
					}
				}
				for (net.minecraft.world.entity.Entity e : level.getAllEntities()) if (e instanceof Dino d) counts.merge("entity " + d.species().id, 1, Integer::sum);
				for (var dim : List.of(net.minecraft.world.level.Level.NETHER, net.minecraft.world.level.Level.END)) {
					int from = dim == net.minecraft.world.level.Level.END ? 80 : 0;
					for (int x = from; x < from + 6; x++) for (int z = 0; z < 6; z++) {
						var chunk = s.getLevel(dim).getChunk(x, z);
						for (BlockPos p : BlockPos.betweenClosed(chunk.getPos().getMinBlockX(), 0, chunk.getPos().getMinBlockZ(), chunk.getPos().getMaxBlockX(), 127, chunk.getPos().getMaxBlockZ())) {
							String id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(chunk.getBlockState(p).getBlock()).toString();
							if (id.startsWith("extinction")) counts.merge(id, 1, Integer::sum);
						}
					}
				}
				for (var biome : List.of(net.minecraft.world.level.biome.Biomes.PLAINS, net.minecraft.world.level.biome.Biomes.FOREST, net.minecraft.world.level.biome.Biomes.JUNGLE)) {
					var where = level.findClosestBiome3d(b -> b.is(biome), c, 6400, 64, 64);
					if (where == null) continue;
					var spawns = level.environmentAttributes().getValue(net.minecraft.world.attribute.EnvironmentAttributes.NATURAL_MOB_SPAWNS, net.minecraft.world.phys.Vec3.atCenterOf(where.getFirst()));
					long ours = java.util.stream.Stream.of(net.minecraft.world.entity.MobCategory.MONSTER, net.minecraft.world.entity.MobCategory.CREATURE).flatMap(cat -> spawns.getMobsToSpawn(cat).unwrap().stream()).filter(x -> x.value().type() != null && ModEntities.speciesOf(x.value().type()) != null).count();
					counts.put("spawnlist " + biome.identifier().getPath(), (int) ours);
				}
				var access = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.STRUCTURE);
				for (String name : List.of("arena_verdant", "arena_scorched", "arena_frozen", "fossil_dig")) {
					var key = net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.STRUCTURE, dev.extinction.Extinction.id(name));
					var found = level.getChunkSource().getGenerator().findNearestMapStructure(level, net.minecraft.core.HolderSet.direct(access.getOrThrow(key)), c, 60, false);
					if (found != null) counts.put("structure " + name + " at " + found.getFirst().toShortString(), (int) Math.sqrt(found.getFirst().distSqr(c)));
				}
				return counts.toString();
			});
			dev.extinction.Extinction.LOGGER.info("[worldgen] {}", report);
			for (String need : List.of("extinction:amber_ore", "extinction:deepslate_amber_ore", "extinction:cretacite_ore", "extinction:pyrolite_ore", "extinction:iridium_ore", "structure arena", "structure fossil_dig", "spawnlist forest=4")) if (!report.contains(need)) throw new IllegalStateException("missing " + need + " in " + report);
			var m = java.util.regex.Pattern.compile("structure (arena_\\w+|fossil_dig) at (-?\\d+), (-?\\d+), (-?\\d+)").matcher(report);
			this.hideHud(true);
			int shots = 0;
			while (m.find() && shots++ < 4) {
				int x = Integer.parseInt(m.group(2)), z = Integer.parseInt(m.group(4));
				this.cmd("gamemode spectator @a");
				int ground = w.getServer().computeOnServer(s -> {
					s.overworld().getChunk(x + 8 >> 4, z + 8 >> 4);
					return s.overworld().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x + 8, z + 8);
				});
				this.cmd("tp @a " + (x + 8) + " " + (ground + 26) + " " + (z - 26) + " 0 38");
				this.ctx.waitTicks(40);
				this.ctx.waitTicks(80);
				this.shot("worldgen_" + m.group(1));
			}
		}
	}

	private void items() {
		this.cmd("gamemode creative @a");
		this.cmd("setblock 2 -60 4 extinction:primeval_altar");
		this.cmd("setblock 0 -60 4 extinction:amber_ore");
		this.cmd("setblock -1 -60 4 extinction:cretacite_ore");
		this.cmd("setblock -2 -60 4 extinction:pyrolite_ore");
		this.cmd("setblock -3 -60 4 extinction:iridium_ore");
		String[] tiers = {"amber", "cretacite", "pyrolite", "iridium"};
		for (int i = 0; i < 4; i++) {
			this.cmd("setblock " + (-i) + " -59 4 extinction:" + tiers[i] + "_block");
			this.cmd("summon armor_stand " + (-3 + i * 2) + ".5 -60 6 {Rotation:[180f,0f],ShowArms:1b,equipment:{head:{id:\"extinction:" + tiers[i] + "_helmet\"},chest:{id:\"extinction:" + tiers[i] + "_chestplate\"},legs:{id:\"extinction:" + tiers[i] + "_leggings\"},feet:{id:\"extinction:" + tiers[i] + "_boots\"},mainhand:{id:\"extinction:" + tiers[i] + "_sword\"}}}");
		}
		this.cmd("tp @a 0.5 -60 0.5 0 5");
		this.cmd("item replace entity @a weapon.mainhand with extinction:chicxulub");
		this.ctx.waitTicks(30);
		this.shot("items_world");
		this.ctx.runOnClient(mc -> mc.gui.setScreen(new net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen(mc.player, mc.player.connection.enabledFeatures(), false)));
		this.ctx.waitTicks(4);
		this.ctx.runOnClient(mc -> ((net.fabricmc.fabric.api.client.creativetab.v1.FabricCreativeModeInventoryScreen) mc.gui.screen()).setSelectedTab(net.minecraft.core.registries.BuiltInRegistries.CREATIVE_MODE_TAB.getValue(dev.extinction.Extinction.id("main"))));
		this.ctx.waitTicks(10);
		this.shot("items_creative");
		this.ctx.runOnClient(mc -> mc.gui.setScreen(null));
		// Structures place from their templates.
		this.cmd("gamemode spectator @a");
		this.cmd("place template extinction:arena_verdant 40 -61 40");
		this.cmd("place template extinction:arena_frozen 100 -61 40");
		this.cmd("place template extinction:fossil_dig 30 -61 10");
		this.cmd("tp @a 61 -40 32 0 40");
		this.ctx.waitTicks(40);
		this.shot("structure_verdant");
		this.cmd("tp @a 35 -52 5 0 45");
		this.ctx.waitTicks(30);
		this.shot("structure_fossil");
	}
}
