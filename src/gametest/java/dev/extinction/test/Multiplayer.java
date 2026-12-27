package dev.extinction.test;

import dev.extinction.Extinction;
import dev.extinction.ModEntities;
import dev.extinction.ModItems;
import dev.extinction.client.strike.ClientStrike;
import dev.extinction.client.strike.ClientStrikes;
import dev.extinction.entity.boss.BossDino;
import dev.extinction.strike.StrikeManager;
import dev.extinction.strike.StrikeTimeline;
import java.util.function.BooleanSupplier;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.core.BlockPos;
import dev.extinction.entity.boss.Dawn;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;

/** Two real game processes over a real socket: Tester hosts and casts, Guest watches. */
final class Multiplayer {
	private static final int PORT = 25631;

	/** Both processes tick in real time so their clocks can be compared. */
	private static void until(ClientGameTestContext ctx, int seconds, String what, BooleanSupplier done) {
		long end = System.currentTimeMillis() + seconds * 1000L, next = System.currentTimeMillis();
		while (!done.getAsBoolean()) {
			if (System.currentTimeMillis() > end) throw new IllegalStateException("timed out waiting for " + what);
			ctx.waitTick();
			next += 50;
			long nap = next - System.currentTimeMillis();
			if (nap > 0) {
				try {
					Thread.sleep(nap);
				} catch (InterruptedException e) {
					throw new IllegalStateException(e);
				}
			} else next = System.currentTimeMillis();
		}
	}

	private static void check(boolean ok, String what) {
		if (!ok) throw new IllegalStateException(what);
		Extinction.LOGGER.info("[mp] ok: {}", what);
	}

	static void host(ClientGameTestContext ctx, TestSingleplayerContext world) {
		var server = world.getServer();
		server.runOnServer(s -> {
			s.setUsesAuthentication(false);
			if (!s.publishServer(MinecraftServer.MultiplayerScope.LAN, true, PORT)) throw new IllegalStateException("could not open to LAN");
		});
		until(ctx, 80, "the guest", () -> server.computeOnServer(s -> s.getPlayerList().getPlayers().size()) == 2);
		server.runCommand("gamemode survival @a");
		// The staff spares the giant, who then comes for them. The meteor itself ignores this.
		server.runCommand("effect give @a minecraft:resistance infinite 4 true");
		server.runCommand("tp Tester 0 -60 0 0 0");
		server.runCommand("tp Guest 7 -60 -5 40 -5");
		server.runOnServer(s -> {
			for (ServerPlayer p : s.getPlayerList().getPlayers()) if (p.getPlainTextName().equals("Tester")) p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(ModItems.CHICXULUB));
			BossDino boss = ModEntities.OMEGA_REX.create(s.overworld(), EntitySpawnReason.TRIGGERED);
			boss.snapTo(0.5, -60, 60.5, 180, 0);
			boss.setNoAi(true);
			s.overworld().addFreshEntity(boss);
			for (ServerPlayer p : s.getPlayerList().getPlayers()) if (p.getPlainTextName().equals("Tester")) {
				var mount = ModEntities.TRICERATOPS.create(s.overworld(), EntitySpawnReason.COMMAND);
				mount.snapTo(4.5, -60, 2.5, 200, 0);
				mount.setNoAi(true);
				mount.tame(p);
				mount.setItemSlot(net.minecraft.world.entity.EquipmentSlot.SADDLE, new ItemStack(ModItems.ALL.get("triceratops_saddle")));
				s.overworld().addFreshEntity(mount);
			}
		});
		long settle = System.currentTimeMillis() + 3000;
		until(ctx, 10, "settling", () -> System.currentTimeMillis() > settle);
		ctx.getInput().lookAt(0, -3);
		ctx.waitTicks(2);
		ctx.getInput().pressKey(o -> o.keyUse);
		until(ctx, 5, "the cast", () -> !ClientStrikes.active().isEmpty());
		until(ctx, 30, "the strike to finish", () -> ClientStrikes.active().isEmpty());
		String left = server.computeOnServer(s -> {
			var all = s.overworld().getEntitiesOfClass(BossDino.class, new net.minecraft.world.phys.AABB(0, -60, 30, 1, -59, 31).inflate(90));
			String out = all.stream().map(b -> b.getType() + (b.getHealth() == b.getMaxHealth() ? " unhurt" : " hurt")).toList().toString();
			all.forEach(net.minecraft.world.entity.Entity::discard);
			return out;
		});
		check(left.equals("[" + ModEntities.RED_GIANT + " unhurt]"), "the staff killed the rex and not the giant: " + left);
		// Now the giant's own meteor, on both of them.
		server.runCommand("effect clear @a");
		server.runCommand("effect give @a minecraft:resistance infinite 4 true");
		server.runCommand("gamemode survival @a");
		server.runOnServer(s -> {
			var giant = ModEntities.RED_GIANT.create(s.overworld(), EntitySpawnReason.TRIGGERED);
			giant.snapTo(0.5, -60, -18.5, 0, 0);
			s.overworld().addFreshEntity(giant);
			giant.setHealth(giant.getMaxHealth() * 0.55F);
		});
		until(ctx, 10, "the ritual", () -> server.computeOnServer(s -> giant(s) != null && giant(s).dawnStage() == Dawn.TRIAL));
		// Spawned without an altar, he counts heads once a second.
		until(ctx, 3, "double health for two players", () -> server.computeOnServer(s -> giant(s).getMaxHealth()) == 2400);
		check(server.computeOnServer(s -> giant(s).getHealth() < 2400 * 0.6F), "giant has double health for two players");
		until(ctx, 40, "the doom", () -> server.computeOnServer(s -> giant(s).dawnStage() == Dawn.DOOM && giant(s).dawnAge() > Dawn.KILL + 1));
		check(server.computeOnServer(s -> s.getPlayerList().getPlayers().stream().allMatch(ServerPlayer::isDeadOrDying)), "both players died");
		check(server.computeOnServer(s -> giant(s).getHealth() == 2400), "giant healed in full");
		// Stay up until the guest has finished looking and left.
		until(ctx, 60, "the guest to leave", () -> server.computeOnServer(s -> s.getPlayerList().getPlayers().size()) == 1);
	}

	private static int combo(ClientGameTestContext ctx) {
		return ctx.computeOnClient(mc -> dev.extinction.client.strike.ClientCombo.age());
	}

	/** No waiting a minute between two combos. */
	static void rested(MinecraftServer s) {
		for (ServerPlayer p : s.getPlayerList().getPlayers()) p.getCooldowns().removeCooldown(p.getCooldowns().getCooldownGroup(new net.minecraft.world.item.ItemStack(dev.extinction.ModItems.BLOODMOON)));
	}

	private static dev.extinction.entity.boss.LastOwner owner(MinecraftServer s) {
		return s.overworld().getEntitiesOfClass(dev.extinction.entity.boss.LastOwner.class, new net.minecraft.world.phys.AABB(0, -60, 0, 1, -59, 1).inflate(40)).stream().findFirst().orElse(null);
	}

	private static ServerPlayer named(MinecraftServer s, String name) {
		return s.getPlayerList().getPlayers().stream().filter(p -> p.getPlainTextName().equals(name)).findFirst().orElseThrow();
	}

	/** The host fights for the blade with the guest hitting him too, for all the good it does. */
	private static void duelHost(ClientGameTestContext ctx, TestSingleplayerContext world) {
		var server = world.getServer();
		server.runCommand("time set 18000");
		server.runCommand("attribute Tester minecraft:max_health base set 1000");
		server.runCommand("effect give Tester minecraft:instant_health 1 10 true");
		server.runCommand("item replace entity Tester weapon.mainhand with extinction:broken_bloodmoon[extinction:blood=15]");
		server.runCommand("item replace entity Guest weapon.mainhand with extinction:iridium_sword");
		server.runCommand("tp Tester 0.5 -60 0.5 0 3");
		server.runCommand("tp Guest 7.5 -60 6.5 90 4");
		long settle = System.currentTimeMillis() + 1800;
		until(ctx, 10, "settling", () -> System.currentTimeMillis() > settle);
		ctx.getInput().pressKey(o -> o.keyUse);
		until(ctx, 5, "the last owner", () -> server.computeOnServer(s -> owner(s) != null));
		ctx.waitTicks(80);
		check(server.computeOnServer(s -> {
			var foe = owner(s);
			ServerPlayer guest = named(s, "Guest");
			float before = foe.getHealth();
			guest.teleportTo(foe.getX() + 1.5, foe.getY(), foe.getZ());
			guest.attack(foe);
			guest.teleportTo(7.5, -60, 6.5);
			return foe.getHealth() == before && before == 400;
		}), "the guest cannot hurt him, and he is no stronger for it");
		server.runOnServer(s -> {
			ServerPlayer p = named(s, "Tester");
			p.setHealth(1000);
			p.teleportTo(0.5, -60, 0.5);
			owner(s).snapTo(0.5, -60, 8.5, 180, 0);
			owner(s).setTarget(p);
			owner(s).forceAttack("moon");
		});
		until(ctx, 8, "his combo", () -> combo(ctx) >= 20);
		check(ctx.computeOnClient(mc -> dev.extinction.client.strike.ClientCombo.isInk(20)), "whoever he cuts sees ink");
		until(ctx, 20, "the end of it", () -> combo(ctx) < 0);
		check(server.computeOnServer(s -> named(s, "Tester").isAlive() && named(s, "Tester").getHealth() < 1000), "one heavy hit, not the end");
		server.runOnServer(s -> {
			ServerPlayer p = named(s, "Tester");
			var foe = owner(s);
			foe.stunFor(40);
			foe.setHealth(1);
			p.teleportTo(foe.getX(), foe.getY(), foe.getZ() - 2);
			p.attack(foe);
		});
		check(server.computeOnServer(s -> named(s, "Tester").getMainHandItem().is(dev.extinction.ModItems.BLOODMOON)), "the challenger wins the blade");
		until(ctx, 10, "him to fade", () -> server.computeOnServer(s -> owner(s) == null));
		server.runCommand("attribute Tester minecraft:max_health base reset");
		server.runCommand("time set noon");
	}

	private static void duelGuest(ClientGameTestContext ctx) {
		until(ctx, 60, "his combo", () -> combo(ctx) >= 19);
		check(ctx.computeOnClient(mc -> !dev.extinction.client.strike.ClientCombo.filming() && !dev.extinction.client.strike.ClientCombo.isInk(19)), "only in the way, the guest keeps camera and colours");
		ctx.runOnClient(mc -> mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, new net.minecraft.world.phys.Vec3(0.5, -59, 0.5)));
		for (int at : new int[] {27, 40, 84}) {
			until(ctx, 10, "age " + at, () -> combo(ctx) >= at);
			ctx.takeScreenshot("cguest_duel_" + at);
		}
		until(ctx, 20, "the end of it", () -> combo(ctx) < 0);
	}

	static void comboHost(ClientGameTestContext ctx, TestSingleplayerContext world) {
		var server = world.getServer();
		server.runOnServer(s -> {
			s.setUsesAuthentication(false);
			if (!s.publishServer(MinecraftServer.MultiplayerScope.LAN, true, PORT + 2)) throw new IllegalStateException("could not open to LAN");
		});
		until(ctx, 80, "the guest", () -> server.computeOnServer(s -> s.getPlayerList().getPlayers().size()) == 2);
		server.runCommand("gamemode survival @a");
		duelHost(ctx, world);
		server.runCommand("item replace entity Tester weapon.mainhand with extinction:bloodmoon");
		// First a mob, with the guest looking on. Then the guest.
		for (int round = 0; round < 2; round++) {
			server.runOnServer(Multiplayer::rested);
			server.runCommand("tp Tester 0.5 -60 0.5 0 3");
			if (round == 0) {
				server.runCommand("tp Guest 7.5 -60 9.5 90 4");
				server.runCommand("summon minecraft:husk 0.5 -60 9.5 {Rotation:[180f,0f],NoAI:1b}");
			} else server.runCommand("tp Guest 0.5 -60 10.5 180 0");
			long settle = System.currentTimeMillis() + 1800;
			until(ctx, 10, "settling", () -> System.currentTimeMillis() > settle);
			server.runCommand("tp Tester 0.5 -60 0.5 0 3");
			ctx.waitTicks(4);
			ctx.getInput().lookAt(0, 2);
			ctx.waitTicks(2);
			ctx.getInput().pressKey(o -> o.keyUse);
			until(ctx, 5, "the combo", () -> combo(ctx) >= 0);
			until(ctx, 5, "the page", () -> combo(ctx) >= 20);
			check(ctx.computeOnClient(mc -> dev.extinction.client.strike.ClientCombo.isInk(20)), "the wielder sees ink");
			until(ctx, 20, "the end", () -> combo(ctx) < 0);
			if (round == 0) check(server.computeOnServer(s -> s.overworld().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, new net.minecraft.world.phys.AABB(0, -60, 9, 1, -59, 10).inflate(20), net.minecraft.world.entity.LivingEntity::isAlive).isEmpty()), "the husk is dead");
			else check(server.computeOnServer(s -> s.getPlayerList().getPlayers().stream().filter(p -> p.getPlainTextName().equals("Guest")).allMatch(ServerPlayer::isDeadOrDying)), "players can be cut too");
		}
		until(ctx, 60, "the guest to leave", () -> server.computeOnServer(s -> s.getPlayerList().getPlayers().size()) == 1);
	}

	static void comboGuest(ClientGameTestContext ctx) {
		long deadline = System.currentTimeMillis() + 80_000;
		until(ctx, 85, "the host's port", () -> {
			try (var socket = new java.net.Socket("127.0.0.1", PORT + 2)) {
				return true;
			} catch (java.io.IOException e) {
				return System.currentTimeMillis() > deadline;
			}
		});
		ctx.runOnClient(mc -> ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString("127.0.0.1:" + (PORT + 2)), new ServerData("host", "127.0.0.1:" + (PORT + 2), ServerData.Type.LAN), false, null));
		until(ctx, 40, "joining", () -> ctx.computeOnClient(mc -> mc.level != null && mc.player != null));
		duelGuest(ctx);
		for (int round = 0; round < 2; round++) {
			int now = round;
			until(ctx, 40, "the combo", () -> combo(ctx) >= 0);
			for (int at : round == 0 ? new int[] {7, 9, 14, 18, 19, 23, 27, 31, 34, 37, 40, 43, 46, 49, 60, 80, 83, 86, 92} : new int[] {5, 9, 19, 27, 31, 34, 43, 60, 79, 82, 86, 91, 100}) {
				until(ctx, 10, "age " + at, () -> combo(ctx) >= at);
				ctx.takeScreenshot("cguest_" + now + "_" + String.format("%03d", at));
				if (at == 19 && now == 0) check(ctx.computeOnClient(mc -> !dev.extinction.client.strike.ClientCombo.filming() && !dev.extinction.client.strike.ClientCombo.isInk(19)), "watching, the guest keeps camera and colours");
				if (at == 19 && now == 1) check(ctx.computeOnClient(mc -> dev.extinction.client.strike.ClientCombo.isInk(19)), "being cut, the guest sees ink too");
				if (at == 86 && now == 1) check(ctx.computeOnClient(mc -> !mc.player.isDeadOrDying()), "the guest sees the finish before dropping");
			}
			until(ctx, 20, "the end", () -> combo(ctx) < 0);
		}
		check(ctx.computeOnClient(mc -> mc.player.isDeadOrDying()), "guest was cut down");
		ctx.runOnClient(mc -> mc.disconnectFromWorld(net.minecraft.network.chat.Component.literal("done")));
		ctx.waitTicks(20);
		ctx.setScreen(TitleScreen::new);
	}

	static void gleepHost(ClientGameTestContext ctx, TestSingleplayerContext world, boolean clash) {
		var server = world.getServer();
		server.runOnServer(s -> {
			s.setUsesAuthentication(false);
			if (!s.publishServer(MinecraftServer.MultiplayerScope.LAN, true, PORT + (clash ? 3 : 1))) throw new IllegalStateException("could not open to LAN");
		});
		until(ctx, 80, "the guest", () -> server.computeOnServer(s -> s.getPlayerList().getPlayers().size()) == 2);
		server.runCommand("gamemode survival @a");
		server.runCommand("tp Tester 0 -60 0 0 1");
		server.runCommand("tp Guest 14 -60 -6 8 -18");
		server.runCommand("item replace entity Tester weapon.mainhand with extinction:" + (clash ? "clash" : "red") + "_button");
		server.runCommand("setblock 0 -60 90 stone");
		long settle = System.currentTimeMillis() + 3000;
		until(ctx, 10, "settling", () -> System.currentTimeMillis() > settle);
		ctx.getInput().lookAt(0, 1);
		ctx.waitTicks(2);
		ctx.getInput().pressKey(o -> o.keyUse);
		until(ctx, 5, "the press", () -> ctx.computeOnClient(mc -> showAge(clash)) >= 0);
		until(ctx, 60, "the end", () -> ctx.computeOnClient(mc -> showAge(clash)) > (clash ? dev.extinction.gleep.Show.CLASH : dev.extinction.gleep.Show.GLEEP).release + 10);
		check(server.computeOnServer(s -> s.getPlayerList().getPlayers().stream().allMatch(ServerPlayer::isAlive)), "both players outside the ring live");
		until(ctx, 60, "the guest to leave", () -> server.computeOnServer(s -> s.getPlayerList().getPlayers().size()) == 1);
	}

	static void gleepGuest(ClientGameTestContext ctx, boolean clash) {
		long deadline = System.currentTimeMillis() + 80_000;
		until(ctx, 85, "the host's port", () -> {
			try (var socket = new java.net.Socket("127.0.0.1", PORT + (clash ? 3 : 1))) {
				return true;
			} catch (java.io.IOException e) {
				return System.currentTimeMillis() > deadline;
			}
		});
		ctx.runOnClient(mc -> ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString("127.0.0.1:" + (PORT + (clash ? 3 : 1))), new ServerData("host", "127.0.0.1:" + (PORT + (clash ? 3 : 1)), ServerData.Type.LAN), false, null));
		until(ctx, 40, "joining", () -> ctx.computeOnClient(mc -> mc.level != null && mc.player != null));
		until(ctx, 40, "the press", () -> ctx.computeOnClient(mc -> showAge(clash)) >= 0);
		check(ctx.computeOnClient(mc -> !dev.extinction.client.strike.ClientGleep.filming() && !dev.extinction.client.strike.ClientClash.filming()), "guest keeps their own camera");
		for (int at : clash ? new int[] {16, 190, 240, 275, 330, 387, 400, 414, 420, 432, 480, 505, 516, 528, 560, 600} : new int[] {16, 230, 310, 372, 416, 450, 480, 540}) {
			until(ctx, 40, "age " + at, () -> ctx.computeOnClient(mc -> showAge(clash)) >= at);
			if (at == (clash ? 190 : 310)) ctx.runOnClient(mc -> mc.player.setXRot(clash ? -60 : -48));
			if (at == (clash ? 505 : 416)) ctx.runOnClient(mc -> mc.player.setXRot(-20));
			ctx.waitTicks(1);
			ctx.takeScreenshot((clash ? "kguest_" : "gguest_") + at);
		}
		check(ctx.computeOnClient(mc -> mc.level.getBlockState(new BlockPos(0, -61, 60)).isAir()), "guest sees the crater");
		ctx.runOnClient(mc -> mc.disconnectFromWorld(net.minecraft.network.chat.Component.literal("done")));
		ctx.waitTicks(20);
		ctx.setScreen(TitleScreen::new);
	}

	private static int showAge(boolean clash) {
		return clash ? dev.extinction.client.strike.ClientClash.age() : dev.extinction.client.strike.ClientGleep.age();
	}

	private static dev.extinction.entity.boss.RedGiant giant(MinecraftServer s) {
		return s.overworld().getEntitiesOfClass(dev.extinction.entity.boss.RedGiant.class, new net.minecraft.world.phys.AABB(0, -60, -19, 1, -59, -18).inflate(60)).stream().findFirst().orElse(null);
	}

	private static int dawn(net.minecraft.client.Minecraft mc, int stage) {
		return mc.level.getEntitiesOfClass(dev.extinction.entity.boss.RedGiant.class, new net.minecraft.world.phys.AABB(0, -60, -19, 1, -59, -18).inflate(60)).stream().filter(g -> g.dawnStage() == stage).map(dev.extinction.entity.boss.RedGiant::dawnAge).findFirst().orElse(-1);
	}

	static void guest(ClientGameTestContext ctx) {
		long deadline = System.currentTimeMillis() + 80_000;
		until(ctx, 85, "the host's port", () -> {
			try (var socket = new java.net.Socket("127.0.0.1", PORT)) {
				return true;
			} catch (java.io.IOException e) {
				return System.currentTimeMillis() > deadline;
			}
		});
		ctx.runOnClient(mc -> ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString("127.0.0.1:" + PORT), new ServerData("host", "127.0.0.1:" + PORT, ServerData.Type.LAN), false, null));
		until(ctx, 40, "joining", () -> ctx.computeOnClient(mc -> mc.level != null && mc.player != null));
		until(ctx, 40, "the host's cast", () -> !ClientStrikes.active().isEmpty());
		ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
		ClientStrike strike = ctx.computeOnClient(mc -> ClientStrikes.active().getFirst());
		check(ctx.computeOnClient(mc -> strike.casterId != mc.player.getId() && mc.level.getEntity(strike.casterId) instanceof net.minecraft.world.entity.player.Player), "guest sees another player as the caster");
		check(ctx.computeOnClient(mc -> ClientStrikes.cinematic() == null), "guest keeps their own camera");
		check(ctx.computeOnClient(mc -> mc.level.getBlockState(new BlockPos(0, -61, 60)).isAir()) == false, "ground intact before impact");
		check(ctx.computeOnClient(mc -> !mc.level.getEntitiesOfClass(dev.extinction.entity.Dino.class, mc.player.getBoundingBox().inflate(30), d -> d.isSaddled()).isEmpty()), "guest sees another player's saddled mount");
		check(ctx.computeOnClient(mc -> mc.level.getEntitiesOfClass(dev.extinction.entity.boss.OmegaRex.class, mc.player.getBoundingBox().inflate(100), r -> r.isRidden()).size() == 1), "guest sees the giant riding the rex");
		int from = strike.age;
		long began = System.currentTimeMillis();
		for (int at : new int[] {48, 72, 130, 156, 168, 200}) {
			until(ctx, 20, "age " + at, () -> strike.age >= at);
			if (at == 130) ctx.runOnClient(mc -> { mc.player.setYRot(8); mc.player.setXRot(-32); });
			if (at == 156) ctx.runOnClient(mc -> { mc.player.setYRot(6); mc.player.setXRot(-8); });
			ctx.waitTicks(1);
			ctx.takeScreenshot("mp_guest_" + at);
		}
		double ticks = (System.currentTimeMillis() - began) / 50.0;
		Extinction.LOGGER.info("[mp] guest clock: {} strike ticks in {} real ticks", strike.age - from, ticks);
		check(ctx.computeOnClient(mc -> mc.level.getBlockState(new BlockPos(0, -61, 60)).isAir()), "guest sees the crater");
		check(ctx.computeOnClient(mc -> mc.player.isAlive()), "bystander outside the ring survives");
		until(ctx, 60, "the giant's ritual", () -> ctx.computeOnClient(mc -> dawn(mc, Dawn.TRIAL)) > 40);
		check(ctx.computeOnClient(mc -> mc.level.getEntitiesOfClass(dev.extinction.entity.Omen.class, mc.player.getBoundingBox().inflate(80)).stream().map(dev.extinction.entity.Omen::left).toList().toString()).equals("[10, 10, 10]"), "guest sees three anchors of ten hits for two players");
		ctx.takeScreenshot("mp_guest_dawn_trial");
		for (int at : new int[] {20, 34, 60, 88, 140}) {
			until(ctx, 40, "doom " + at, () -> ctx.computeOnClient(mc -> dawn(mc, Dawn.DOOM)) >= at);
			ctx.takeScreenshot("mp_guest_doom_" + at);
			if (at == 34) check(ctx.computeOnClient(mc -> dev.extinction.client.strike.ClientDawn.filming() && mc.level.players().size() == 2 && mc.level.players().get(0).distanceTo(mc.level.players().get(1)) > 13), "guest watches both players held on opposite sides of him");
		}
		until(ctx, 10, "death", () -> ctx.computeOnClient(mc -> mc.player.isDeadOrDying()));
		ctx.runOnClient(mc -> mc.disconnectFromWorld(net.minecraft.network.chat.Component.literal("done")));
		ctx.waitTicks(20);
		ctx.setScreen(TitleScreen::new);
	}
}
