package dev.extinction.gleep;

import dev.extinction.Extinction;
import dev.extinction.ModSounds;
import dev.extinction.entity.Fx;
import dev.extinction.entity.boss.BossDino;
import dev.extinction.strike.StrikeManager;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityLevelChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Server side of every press of the button. */
public final class GleepManager {
	public static final ResourceKey<DamageType> GLEEPED = ResourceKey.create(Registries.DAMAGE_TYPE, Extinction.id("gleeped")), SHATTERED = ResourceKey.create(Registries.DAMAGE_TYPE, Extinction.id("shattered"));
	private static final int CRATER_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_SKIP_ALL_SIDEEFFECTS;
	private static final AttributeModifier WEIGHTLESS = new AttributeModifier(Extinction.id("weightless"), -1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
	private static final Block[] CRUST = {Blocks.OBSIDIAN, Blocks.OBSIDIAN, Blocks.CRYING_OBSIDIAN, Blocks.CRYING_OBSIDIAN, Blocks.MAGMA_BLOCK, Blocks.MAGMA_BLOCK, Blocks.BLACKSTONE, Blocks.BLACKSTONE, Blocks.BLACKSTONE, Blocks.AMETHYST_BLOCK, Blocks.SMOOTH_BASALT, Blocks.SMOOTH_BASALT};
	private static final Block[] SHARDS = {Blocks.OBSIDIAN, Blocks.CRYING_OBSIDIAN, Blocks.MAGMA_BLOCK, Blocks.BLACKSTONE, Blocks.BLACKSTONE, Blocks.SMOOTH_BASALT, Blocks.SMOOTH_BASALT, Blocks.SMOOTH_BASALT, Blocks.AMETHYST_BLOCK, Blocks.BLUE_ICE, Blocks.PRISMARINE, Blocks.TINTED_GLASS};
	private static final List<Press> ACTIVE = new ArrayList<>();
	private static int nextId;

	private static final class Press {
		final int id = nextId++;
		final Show show;
		final ServerLevel level;
		final ServerPlayer caster;
		final Vec3 origin, target;
		int age;
		boolean released, digs;
		@Nullable CompletableFuture<LongArrayList[]> plan;
		LongArrayList @Nullable [] shells;

		Press(Show show, ServerPlayer caster, Vec3 target) {
			this.show = show;
			this.level = caster.level();
			this.caster = caster;
			this.origin = caster.position();
			this.target = target;
		}

		GleepPayload payload(int age) {
			return new GleepPayload(this.show, this.id, this.caster.getId(), this.origin, this.target, age);
		}
	}

	public static void init() {
		PayloadTypeRegistry.clientboundPlay().register(GleepPayload.TYPE, GleepPayload.CODEC);
		ServerTickEvents.END_SERVER_TICK.register(server -> ACTIVE.removeIf(p -> p.level.getServer() == server && tick(p)));
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> ACTIVE.clear());
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> catchUp(handler.player));
		ServerEntityLevelChangeEvents.AFTER_PLAYER_CHANGE_LEVEL.register((player, from, to) -> catchUp(player));
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || !isPressing(entity));
	}

	/** Killed by a button: nothing survives that. */
	public static boolean isButton(DamageSource source) {
		return source.is(GLEEPED) || source.is(SHATTERED);
	}

	/** Away in space: nothing on the ground can hurt them. */
	public static boolean isPressing(Entity entity) {
		for (Press p : ACTIVE) if (p.caster == entity && !p.released) return true;
		return false;
	}

	public static int age(Entity entity) {
		for (Press p : ACTIVE) if (p.caster == entity) return p.age;
		return -1;
	}

	/** Starts it, or returns a message key saying why not. */
	public static @Nullable String begin(ServerPlayer caster, Show show) {
		if (age(caster) >= 0 || StrikeManager.castAge(caster) >= 0) return "message.extinction." + show + "_busy";
		HitResult hit = ProjectileUtil.getHitResultOnViewVector(caster, e -> e.isAlive() && e.isPickable() && !e.isSpectator(), GleepTimeline.RANGE);
		if (hit.getType() == HitResult.Type.MISS) return "message.extinction.no_target";
		ServerLevel level = caster.level();
		Vec3 target = Fx.ground(level, hit instanceof EntityHitResult e ? e.getEntity().position() : hit.getLocation());
		caster.stopRiding();
		Press p = new Press(show, caster, target);
		p.digs = !show.harmless() && level.getGameRules().get(StrikeManager.BREAKS_BLOCKS) && caster.mayBuild();
		ACTIVE.add(p);
		hold(caster, true);
		send(p, 0);
		// Only geometry, so another thread can work it out during the show.
		if (p.digs) {
			BlockPos c = BlockPos.containing(target);
			int bottom = level.getMinY(), top = level.getMaxY();
			p.plan = CompletableFuture.supplyAsync(() -> plan(c, bottom, top, show.craterDone - show.impact));
		}
		return null;
	}

	private static void send(Press p, int age) {
		GleepPayload payload = p.payload(age);
		for (ServerPlayer s : p.level.players()) if (ServerPlayNetworking.canSend(s, GleepPayload.TYPE)) ServerPlayNetworking.send(s, payload);
	}

	private static void catchUp(ServerPlayer player) {
		for (Press p : ACTIVE) if (p.level == player.level() && ServerPlayNetworking.canSend(player, GleepPayload.TYPE)) ServerPlayNetworking.send(player, p.payload(p.age));
	}

	/** The caster's body stays behind, frozen, even when the ground under it goes. */
	private static void hold(ServerPlayer player, boolean on) {
		StrikeManager.root(player, on);
		var gravity = player.getAttribute(Attributes.GRAVITY);
		if (gravity == null) return;
		if (on) gravity.addOrUpdateTransientModifier(WEIGHTLESS);
		else gravity.removeModifier(WEIGHTLESS.id());
	}

	private static void release(Press p) {
		if (p.released) return;
		p.released = true;
		hold(p.caster, false);
		p.caster.resetFallDistance();
		if (!p.show.harmless() && p.caster.isAlive() && p.age >= p.show.impact) p.caster.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 20 * 25, 0, false, false, true));
	}

	private static void sound(Press p, SoundEvent sound, float volume, float pitch) {
		p.level.playSound(null, p.target.x, p.target.y + 10, p.target.z, sound, SoundSource.PLAYERS, volume, pitch);
	}

	private static boolean tick(Press p) {
		if (p.caster.isRemoved() || !p.caster.isAlive() || p.caster.level() != p.level) {
			release(p);
			// Once John has pressed his, or fist has met fist, there is no calling it off.
			if (p.age < p.show.noReturn) {
				send(p, -1);
				return true;
			}
		}
		int age = ++p.age;
		if (!p.released && p.caster.position().distanceToSqr(p.origin) > 0.6) p.caster.teleportTo(p.origin.x, p.origin.y, p.origin.z);
		if (!p.show.harmless() && age % 20 == 1 && age < p.show.craterDone) p.level.getChunkSource().addTicketWithRadius(TicketType.PORTAL, ChunkPos.containing(BlockPos.containing(p.target)), 6);
		if (age == 1) p.level.playSound(null, p.origin.x, p.origin.y, p.origin.z, ModSounds.BUTTON, SoundSource.PLAYERS, 2, 1);
		if (p.show == Show.GLEEP) {
			if (age == GleepTimeline.GALAXIES) sound(p, ModSounds.GALAXIES, 16, 1);
			if (age == GleepTimeline.BEAM) sound(p, ModSounds.METEOR_BEAM, 16, 0.6F);
		} else if (p.show == Show.CLASH) {
			// Thunder from a clear sky, for everyone who stayed down here.
			if (age == ClashTimeline.MEET || age == ClashTimeline.SMASH || age == ClashTimeline.KICK_HIT) sound(p, ModSounds.FISTS, 10, 1.3F);
			if (age == ClashTimeline.FISTS || age == ClashTimeline.LAST) sound(p, ModSounds.FISTS, 16, 0.8F);
			if (age == ClashTimeline.SHATTER) sound(p, ModSounds.GLASS, 16, 0.8F);
			if (age == ClashTimeline.FALL) sound(p, ModSounds.METEOR_FALL, 16, 1.6F);
		}
		if (age == p.show.impact && !p.show.harmless()) {
			sound(p, ModSounds.COSMIC_IMPACT, 20, 1);
			obliterate(p);
			if (p.plan != null) p.shells = p.plan.join();
			p.plan = null;
		}
		if (p.shells != null && age >= p.show.impact && age - p.show.impact < p.shells.length) {
			dig(p, p.shells[age - p.show.impact]);
			p.shells[age - p.show.impact] = null;
		}
		if (age == p.show.release) release(p);
		return age >= p.show.end;
	}

	private static void obliterate(Press p) {
		Vec3 c = p.target;
		DamageSource source = p.level.damageSources().source(p.show == Show.GLEEP ? GLEEPED : SHATTERED, p.caster);
		List<Entity> all = p.level.getEntities((Entity) null, new AABB(c, c).inflate(GleepTimeline.SHOCK_RADIUS), e -> e != p.caster && !e.isSpectator());
		// Loose items burn first, so whatever the dead drop survives.
		for (Entity e : all) if (e instanceof ItemEntity && e.position().distanceTo(c) < GleepTimeline.CRATER) e.discard();
		for (Entity e : all) {
			if (e.isRemoved() || e instanceof ItemEntity || !Fx.canHurt(p.caster, e)) continue;
			if (e instanceof Player other && !p.caster.canHarmPlayer(other)) continue;
			double d = Math.sqrt(e.getBoundingBox().distanceToSqr(c));
			if (d < GleepTimeline.KILL_RADIUS) {
				e.hurtServer(p.level, source, 1_000_000F);
				if (e instanceof BossDino boss) boss.vaporize();
			} else if (d < GleepTimeline.SHOCK_RADIUS && e instanceof LivingEntity) {
				double k = 1 - (d - GleepTimeline.KILL_RADIUS) / (GleepTimeline.SHOCK_RADIUS - GleepTimeline.KILL_RADIUS);
				e.hurtServer(p.level, source, (float) (4 + 14 * k));
				Fx.fling(e, c, 0.8 + 3 * k, 0.5 + 0.8 * k);
			}
		}
	}

	/** Every block of the crater, sorted into one shell per tick from the inside out, with about the same work in each. */
	private static LongArrayList[] plan(BlockPos c, int bottom, int top, int ticks) {
		int r = (int) GleepTimeline.CRATER + 8, low = Math.max(bottom, c.getY() - (int) GleepTimeline.DEPTH - 5), high = Math.min(top, c.getY() + (int) GleepTimeline.HEADROOM);
		LongArrayList[] shells = new LongArrayList[ticks];
		for (int i = 0; i < ticks; i++) shells[i] = new LongArrayList();
		for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
			double rough = rough(x, z);
			for (int y = low; y <= high; y++) {
				double d = shape(x, y - c.getY(), z) * rough;
				// Volume grows with the cube, so this keeps the shells even.
				if (d < 1.06) shells[Mth.clamp((int) (d * d * d / 1.2 * ticks), 0, ticks - 1)].add(BlockPos.asLong(c.getX() + x, y, c.getZ() + z));
			}
		}
		return shells;
	}

	private static double rough(int x, int z) {
		return 1 + 0.05 * Math.sin(x * 0.27 + z * 0.16) + 0.045 * Math.cos(z * 0.33 - x * 0.12) + 0.02 * Math.sin(x * 0.9 - z * 0.7);
	}

	private static double shape(double x, double y, double z) {
		double h = y < 0 ? GleepTimeline.DEPTH : GleepTimeline.HEADROOM;
		return Math.sqrt((x * x + z * z) / (GleepTimeline.CRATER * GleepTimeline.CRATER) + y * y / (h * h));
	}

	private static void dig(Press p, LongArrayList shell) {
		ServerLevel level = p.level;
		BlockPos c = BlockPos.containing(p.target);
		Block[] crust = p.show == Show.GLEEP ? CRUST : SHARDS;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int i = 0; i < shell.size(); i++) {
			pos.set(shell.getLong(i));
			if (!level.isLoaded(pos)) continue;
			BlockState state = level.getBlockState(pos);
			// Bedrock, barriers and spawn protection hold.
			if (state.isAir() || state.getDestroySpeed(level, pos) < 0 || !level.mayInteract(p.caster, pos)) continue;
			int x = pos.getX() - c.getX(), y = pos.getY() - c.getY(), z = pos.getZ() - c.getZ();
			boolean lining = y < 1 && shape(x, y, z) * rough(x, z) > 0.965;
			if (!lining) level.setBlock(pos, Blocks.AIR.defaultBlockState(), CRATER_FLAGS);
			else if (!state.getFluidState().isEmpty()) level.scheduleTick(pos.immutable(), state.getFluidState().getType(), 40);
			else if (state.isCollisionShapeFullBlock(level, pos)) level.setBlock(pos, crust[level.getRandom().nextInt(crust.length)].defaultBlockState(), CRATER_FLAGS);
		}
	}

	private GleepManager() {}
}
