package dev.extinction.strike;

import dev.extinction.Extinction;
import dev.extinction.ModSounds;
import dev.extinction.entity.Fx;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityLevelChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.gamerule.v1.GameRuleBuilder;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Server side of every Chicxulub cast. */
public final class StrikeManager {
	public static final ResourceKey<DamageType> METEOR = ResourceKey.create(Registries.DAMAGE_TYPE, Extinction.id("meteor"));
	private static final Identifier ROOTED = Extinction.id("rooted");
	private static final int CRATER_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_SKIP_ALL_SIDEEFFECTS;
	private static final double CRATER = 23, DEPTH = 13, HEADROOM = 30;
	private static final List<Strike> ACTIVE = new ArrayList<>();
	private static int nextId;
	/** Server owners can keep the spectacle and the damage but protect terrain. */
	public static GameRule<Boolean> BREAKS_BLOCKS;

	private static final class Strike {
		final int id = nextId++;
		final ServerLevel level;
		final ServerPlayer caster;
		final Vec3 origin;
		final @Nullable Entity prey;
		Vec3 target;
		int age;
		boolean released;
		LongArrayList @Nullable [] shells;

		Strike(ServerPlayer caster, Vec3 target, @Nullable Entity prey) {
			this.level = caster.level();
			this.caster = caster;
			this.origin = caster.position();
			this.target = target;
			this.prey = prey;
		}

		StrikePayload payload(int age) {
			return new StrikePayload(this.id, this.caster.getId(), this.origin, this.target, age);
		}
	}

	public static void init() {
		PayloadTypeRegistry.clientboundPlay().register(StrikePayload.TYPE, StrikePayload.CODEC);
		BREAKS_BLOCKS = GameRuleBuilder.forBoolean(true).buildAndRegister(Extinction.id("chicxulub_breaks_blocks"));
		ServerTickEvents.END_SERVER_TICK.register(server -> ACTIVE.removeIf(s -> s.level.getServer() == server && tick(s)));
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> ACTIVE.clear());
		// Anyone arriving mid-cast joins the show at the right moment.
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> catchUp(handler.player));
		ServerEntityLevelChangeEvents.AFTER_PLAYER_CHANGE_LEVEL.register((player, from, to) -> catchUp(player));
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || source.getEntity() instanceof dev.extinction.entity.boss.RedGiant g && g.isDooming() || !isCasting(entity));
	}

	/** Damage that ends anything it reaches, bosses included. */
	public static boolean isCataclysm(DamageSource source) {
		return source.is(METEOR) || dev.extinction.gleep.GleepManager.isButton(source);
	}

	public static boolean isCasting(Entity entity) {
		for (Strike s : ACTIVE) if (s.caster == entity && !s.released) return true;
		return false;
	}

	/** Ticks since the player's cast began, or -1. */
	public static int castAge(Entity entity) {
		for (Strike s : ACTIVE) if (s.caster == entity) return s.age;
		return -1;
	}

	/** Validates and starts a cast; returns a message key when it cannot start. */
	public static @Nullable String begin(ServerPlayer caster) {
		if (castAge(caster) >= 0) return "message.extinction.active";
		// Eight seconds of being untouchable have no place in a duel.
		if (dev.extinction.bloodmoon.Duels.foe(caster) != null) return "message.extinction.duel_blade_only";
		HitResult hit = ProjectileUtil.getHitResultOnViewVector(caster, e -> e.isAlive() && e.isPickable() && !e.isSpectator() && Fx.canHurt(caster, e), StrikeTimeline.RANGE);
		if (hit.getType() == HitResult.Type.MISS) return "message.extinction.no_target";
		Entity prey = hit instanceof EntityHitResult e ? e.getEntity() : null;
		Vec3 target = prey != null ? prey.position() : hit.getLocation();
		if (target.distanceTo(caster.position()) < StrikeTimeline.MIN_RANGE) return "message.extinction.too_close";
		caster.stopRiding();
		Strike s = new Strike(caster, target, prey);
		ACTIVE.add(s);
		root(caster, true);
		send(s, 0);
		sound(s.level, s.origin, ModSounds.METEOR_CHARGE, 5);
		return null;
	}

	private static void send(Strike s, int age) {
		StrikePayload payload = s.payload(age);
		for (ServerPlayer p : s.level.players()) if (ServerPlayNetworking.canSend(p, StrikePayload.TYPE)) ServerPlayNetworking.send(p, payload);
	}

	private static void catchUp(ServerPlayer player) {
		for (Strike s : ACTIVE) if (s.level == player.level() && ServerPlayNetworking.canSend(player, StrikePayload.TYPE)) ServerPlayNetworking.send(player, s.payload(s.age));
	}

	private static void sound(ServerLevel level, Vec3 at, SoundEvent sound, float volume) {
		level.playSound(null, at.x, at.y, at.z, sound, SoundSource.PLAYERS, volume, 1.0F);
	}

	/** Pins the caster in place through synced attributes, so no client trust is needed. */
	public static void root(ServerPlayer player, boolean on) {
		for (var attribute : List.of(Attributes.MOVEMENT_SPEED, Attributes.JUMP_STRENGTH, Attributes.FLYING_SPEED)) {
			AttributeInstance instance = player.getAttribute(attribute);
			if (instance == null) continue;
			if (on) instance.addOrUpdateTransientModifier(new AttributeModifier(ROOTED, -1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
			else instance.removeModifier(ROOTED);
		}
	}

	private static void release(Strike s) {
		if (s.released) return;
		s.released = true;
		root(s.caster, false);
	}

	private static boolean tick(Strike s) {
		boolean gone = s.caster.isRemoved() || !s.caster.isAlive() || s.caster.level() != s.level;
		if (gone) {
			release(s);
			if (s.age < StrikeTimeline.BEAM) {
				send(s, -1);
				return true;
			}
		}
		int age = ++s.age;
		if (!s.released && s.caster.position().distanceToSqr(s.origin) > 0.6) s.caster.teleportTo(s.origin.x, s.origin.y, s.origin.z);
		if (age == StrikeTimeline.BEAM) sound(s.level, s.origin, ModSounds.METEOR_BEAM, 8);
		if (age <= StrikeTimeline.FALL && s.prey != null && s.prey.isAlive() && s.prey.level() == s.level) s.target = s.prey.position();
		if (age == StrikeTimeline.FALL) {
			s.target = Fx.ground(s.level, s.target);
			send(s, age);
			sound(s.level, s.target, ModSounds.METEOR_FALL, 12);
		}
		if (age == StrikeTimeline.IMPACT) {
			sound(s.level, s.target, ModSounds.METEOR_IMPACT, 16);
			obliterate(s);
			if (s.level.getGameRules().get(BREAKS_BLOCKS) && s.caster.mayBuild()) s.shells = planCrater(s);
		}
		if (s.shells != null && age >= StrikeTimeline.IMPACT && age < StrikeTimeline.CRATER_DONE) dig(s, s.shells[age - StrikeTimeline.IMPACT]);
		if (age == StrikeTimeline.CRATER_DONE) s.shells = null;
		if (age == StrikeTimeline.RELEASE) release(s);
		return age >= StrikeTimeline.END;
	}

	private static void obliterate(Strike s) {
		Vec3 c = s.target;
		DamageSource source = s.level.damageSources().source(METEOR, s.caster);
		List<Entity> all = s.level.getEntities((Entity) null, new AABB(c, c).inflate(StrikeTimeline.SHOCK_RADIUS), e -> e != s.caster && !e.isSpectator());
		// Loose items burn first, so whatever the target drops survives in the crater.
		for (Entity e : all) if (e instanceof ItemEntity && e.position().distanceTo(c) < CRATER) e.discard();
		for (Entity e : all) {
			if (e.isRemoved() || e instanceof ItemEntity || e.isPassengerOfSameVehicle(s.caster)) continue;
			if (e instanceof Player p && !s.caster.canHarmPlayer(p) || !Fx.canHurt(s.caster, e)) continue;
			double d = Math.sqrt(e.getBoundingBox().distanceToSqr(c));
			if (d < StrikeTimeline.KILL_RADIUS) {
				e.hurtServer(s.level, source, 1_000_000F);
				if (e instanceof dev.extinction.entity.boss.BossDino boss) boss.vaporize();
			}
			else if (d < StrikeTimeline.SHOCK_RADIUS && e instanceof LivingEntity) {
				double k = 1 - (d - StrikeTimeline.KILL_RADIUS) / (StrikeTimeline.SHOCK_RADIUS - StrikeTimeline.KILL_RADIUS);
				e.hurtServer(s.level, source, (float) (4 + 12 * k));
				Fx.fling(e, c, 0.6 + 2.2 * k, 0.4 + 0.6 * k);
			}
		}
	}

	/** Sorts the crater into one shell per tick so the blast visibly expands and no tick does all the work. */
	private static LongArrayList[] planCrater(Strike s) {
		int ticks = StrikeTimeline.CRATER_DONE - StrikeTimeline.IMPACT;
		LongArrayList[] shells = new LongArrayList[ticks];
		for (int i = 0; i < ticks; i++) shells[i] = new LongArrayList();
		BlockPos c = BlockPos.containing(s.target);
		int r = (int) CRATER + 4;
		for (int x = -r; x <= r; x++) {
			for (int z = -r; z <= r; z++) {
				double rough = 1 + 0.07 * Math.sin(x * 0.7 + z * 0.4) + 0.06 * Math.cos(z * 0.9 - x * 0.3);
				for (int y = (int) -DEPTH - 3; y <= HEADROOM; y++) {
					double d = shape(x, y, z) * rough;
					if (d < 1.13) shells[Mth.clamp((int) (d * (ticks - 3)), 0, ticks - 1)].add(BlockPos.asLong(c.getX() + x, c.getY() + y, c.getZ() + z));
				}
			}
		}
		return shells;
	}

	private static double shape(double x, double y, double z) {
		return Math.sqrt((x * x + z * z) / (CRATER * CRATER) + y * y / (y < 0 ? DEPTH * DEPTH : HEADROOM * HEADROOM));
	}

	private static void dig(Strike s, LongArrayList shell) {
		ServerLevel level = s.level;
		BlockPos c = BlockPos.containing(s.target);
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int i = 0; i < shell.size(); i++) {
			pos.set(shell.getLong(i));
			if (level.isOutsideBuildHeight(pos) || !level.isLoaded(pos)) continue;
			BlockState state = level.getBlockState(pos);
			// Bedrock, barriers and spawn protection hold.
			if (state.isAir() || state.getDestroySpeed(level, pos) < 0 || !level.mayInteract(s.caster, pos)) continue;
			int x = pos.getX() - c.getX(), y = pos.getY() - c.getY(), z = pos.getZ() - c.getZ();
			boolean lining = y < 1 && shape(x, y, z) > 0.93;
			if (!lining) level.setBlock(pos, Blocks.AIR.defaultBlockState(), CRATER_FLAGS);
			else if (!state.getFluidState().isEmpty()) level.scheduleTick(pos.immutable(), state.getFluidState().getType(), 40);
			else if (state.isCollisionShapeFullBlock(level, pos)) {
				int roll = level.getRandom().nextInt(20);
				Block crust = roll < 5 ? Blocks.MAGMA_BLOCK : roll < 9 ? Blocks.BLACKSTONE : roll < 13 ? Blocks.BASALT : roll < 15 ? Blocks.OBSIDIAN : roll < 17 ? Blocks.NETHERRACK : Blocks.TUFF;
				level.setBlock(pos, crust.defaultBlockState(), CRATER_FLAGS);
				if (crust == Blocks.NETHERRACK && level.getBlockState(pos.above()).isAir()) level.setBlock(pos.above(), Blocks.FIRE.defaultBlockState(), Block.UPDATE_ALL);
			}
		}
	}
}
