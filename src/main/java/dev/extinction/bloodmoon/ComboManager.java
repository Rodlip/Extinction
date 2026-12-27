package dev.extinction.bloodmoon;

import dev.extinction.Extinction;
import dev.extinction.ModItems;
import dev.extinction.ModSounds;
import dev.extinction.entity.Fx;
import dev.extinction.entity.boss.BossDino;
import dev.extinction.entity.boss.LastOwner;
import dev.extinction.entity.boss.RedGiant;
import dev.extinction.gleep.GleepManager;
import dev.extinction.strike.StrikeManager;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.boss.enderdragon.EnderDragonPart;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemCooldowns;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Server side of the scimitar: freezes the target, moves the wielder once, and settles the bill at the end. */
public final class ComboManager {
	public static final ResourceKey<DamageType> SEVERED = ResourceKey.create(Registries.DAMAGE_TYPE, Extinction.id("severed"));
	private static final DustParticleOptions BLOOD = new DustParticleOptions(0x8E0410, 1.7F), DARK = new DustParticleOptions(0x2A0008, 2.2F);
	private static final List<Combo> ACTIVE = new ArrayList<>();
	private static int nextId;

	private static final class Combo {
		final int id = nextId++;
		final ServerLevel level;
		final LivingEntity caster;
		final LivingEntity target;
		final Vec3 origin, held, spot;
		final float yaw;
		final boolean wasFrozen;
		int age;
		boolean let, freed;

		Combo(LivingEntity caster, LivingEntity target) {
			this.level = (ServerLevel) caster.level();
			this.caster = caster;
			this.target = target;
			this.origin = caster.position();
			this.held = target.position();
			this.wasFrozen = target instanceof Mob m && m.isNoAi();
			Vec3 through = this.held.subtract(this.origin).multiply(1, 0, 1);
			through = through.lengthSqr() < 0.01 ? Vec3.directionFromRotation(0, caster.getYRot()) : through.normalize();
			this.spot = this.landing(through);
			Vec3 away = this.spot.subtract(this.held).multiply(1, 0, 1);
			if (away.lengthSqr() < 0.01) away = through;
			this.yaw = (float) (Mth.atan2(away.z, away.x) * Mth.RAD_TO_DEG) - 90;
		}

		/** Past the target if there is room, else the next best place around it, else where they started. */
		private Vec3 landing(Vec3 through) {
			double r = this.target.getBbWidth() * 0.5 + 2.4;
			for (int turn : new int[] {0, 35, -35, 70, -70, 110, -110, 150, -150, 180}) {
				Vec3 p = this.held.add(through.yRot(turn * Mth.DEG_TO_RAD).scale(r));
				for (double dy : new double[] {0, 1, -1, 2, -2, 3, -3}) {
					Vec3 q = new Vec3(p.x, Math.floor(this.held.y) + dy, p.z);
					BlockPos below = BlockPos.containing(q).below();
					if (this.level.getBlockState(below).getCollisionShape(this.level, below).isEmpty()) continue;
					q = new Vec3(q.x, below.getY() + this.level.getBlockState(below).getCollisionShape(this.level, below).max(net.minecraft.core.Direction.Axis.Y), q.z);
					if (this.level.noCollision(this.caster, this.caster.getDimensions(net.minecraft.world.entity.Pose.STANDING).makeBoundingBox(q).deflate(1.0E-4))) return q;
				}
			}
			return this.origin;
		}

		ComboPayload payload(int age) {
			return new ComboPayload(this.id, this.caster.getId(), this.target.getId(), this.origin, this.held, this.spot, age);
		}
	}

	public static void init() {
		PayloadTypeRegistry.clientboundPlay().register(ComboPayload.TYPE, ComboPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(QuickenPayload.TYPE, QuickenPayload.CODEC);
		ServerTickEvents.END_SERVER_TICK.register(server -> ACTIVE.removeIf(c -> c.level.getServer() == server && tick(c)));
		// Before anything is saved: a frozen mob must not stay frozen.
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			ACTIVE.forEach(ComboManager::letGo);
			ACTIVE.clear();
		});
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || !isWielding(entity));
		// Ahead of whatever the creature would do with a right-click: trading, riding, sitting.
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (hand != InteractionHand.MAIN_HAND || player.isSpectator() || !player.getItemInHand(hand).is(ModItems.BLOODMOON)) return InteractionResult.PASS;
			if (player instanceof ServerPlayer) player.getItemInHand(hand).use(level, player, hand);
			return InteractionResult.SUCCESS;
		});
	}

	public static boolean isWielding(Entity entity) {
		for (Combo c : ACTIVE) if (c.caster == entity && !c.freed) return true;
		return false;
	}

	/** Ticks since this entity was seized, or -1. */
	public static int heldFor(Entity target) {
		for (Combo c : ACTIVE) if (c.target == target && !c.let) return c.age;
		return -1;
	}

	/** Starts it, or returns a message key saying why not. */
	public static @Nullable String begin(ServerPlayer caster) {
		if (isWielding(caster) || StrikeManager.isCasting(caster) || GleepManager.isPressing(caster)) return "message.extinction.combo_busy";
		HitResult hit = ProjectileUtil.getHitResultOnViewVector(caster, e -> e.isAlive() && e.isPickable() && !e.isSpectator() && (e instanceof LivingEntity || e instanceof EnderDragonPart), ComboTimeline.RANGE);
		if (!(hit instanceof EntityHitResult found)) return "message.extinction.combo_none";
		Entity e = found.getEntity() instanceof EnderDragonPart part ? part.parentMob : found.getEntity();
		if (!(e instanceof LivingEntity target)) return "message.extinction.combo_none";
		if (!Fx.canHurt(caster, target) || heldFor(target) >= 0 || isWielding(target) || target instanceof ServerPlayer p && (p.isCreative() || !caster.canHarmPlayer(p)) || target instanceof BossDino boss && boss.isUntouchable()) return "message.extinction.combo_no";
		// He has seen this done before, and with this very sword.
		if (!caster.isCreative() && (target instanceof RedGiant || target instanceof LastOwner)) {
			caster.level().playSound(null, target.getX(), target.getY() + 1, target.getZ(), net.minecraft.sounds.SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 1.2F, 1.5F);
			return "message.extinction.combo_parried";
		}
		start(caster, target);
		return null;
	}

	/** For a wielder who is not a player. False if either of them is already part of one. */
	public static boolean launch(LivingEntity caster, LivingEntity target) {
		if (isWielding(caster) || isWielding(target) || heldFor(target) >= 0 || !Fx.canHurt(caster, target) || target instanceof ServerPlayer p && (p.isCreative() || StrikeManager.isCasting(p) || GleepManager.isPressing(p))) return false;
		start(caster, target);
		return true;
	}

	private static void start(LivingEntity caster, LivingEntity target) {
		target.stopRiding();
		caster.stopRiding();
		Combo c = new Combo(caster, target);
		ACTIVE.add(c);
		root(caster, true);
		seize(c);
		ComboPayload payload = c.payload(0);
		for (ServerPlayer p : c.level.players()) if (ServerPlayNetworking.canSend(p, ComboPayload.TYPE)) ServerPlayNetworking.send(p, payload);
		sound(c, ModSounds.SHEATHE, 1, 1.5F);
	}

	private static void root(LivingEntity e, boolean on) {
		if (e instanceof ServerPlayer p) StrikeManager.root(p, on);
	}

	public static boolean isHeld(Entity entity) {
		return heldFor(entity) >= 0;
	}

	/** Somebody died of an ordinary cut: the combo comes back a little sooner. */
	static void quicken(ServerPlayer player, ItemStack blade) {
		if (!player.getCooldowns().isOnCooldown(blade)) return;
		shorten(player.getCooldowns(), blade, ComboTimeline.PER_KILL);
		if (ServerPlayNetworking.canSend(player, QuickenPayload.TYPE)) ServerPlayNetworking.send(player, new QuickenPayload(ComboTimeline.PER_KILL));
	}

	/** Moves a running cooldown forward in time, so that what is left of it on screen stays true. */
	public static void shorten(ItemCooldowns cooldowns, ItemStack stack, int ticks) {
		cooldowns.cooldowns.computeIfPresent(cooldowns.getCooldownGroup(stack), (id, c) -> new ItemCooldowns.CooldownInstance(c.startTime() - ticks, c.endTime() - ticks));
	}

	private static void seize(Combo c) {
		c.target.setDeltaMovement(Vec3.ZERO);
		if (c.target instanceof Mob mob) mob.setNoAi(true);
		else if (c.target instanceof ServerPlayer p) StrikeManager.root(p, true);
		if (c.target instanceof net.minecraft.world.entity.monster.Creeper creeper) creeper.setSwellDir(-1);
	}

	private static int fall(Combo c) {
		return c.target instanceof ServerPlayer ? ComboTimeline.PLAYER_FALLS : ComboTimeline.FINISH;
	}

	private static void letGo(Combo c) {
		if (!c.let) {
			c.let = true;
			if (c.target instanceof Mob mob) mob.setNoAi(c.wasFrozen);
			else if (c.target instanceof ServerPlayer p) StrikeManager.root(p, false);
		}
		if (!c.freed) {
			c.freed = true;
			root(c.caster, false);
			c.caster.resetFallDistance();
		}
	}

	private static void sound(Combo c, SoundEvent sound, float volume, float pitch) {
		c.level.playSound(null, c.held.x, c.held.y + 1, c.held.z, sound, SoundSource.PLAYERS, volume, pitch);
	}

	private static boolean tick(Combo c) {
		boolean gone = c.caster.isRemoved() || !c.caster.isAlive() || c.caster.level() != c.level;
		if (gone || c.age < fall(c) && (c.target.isRemoved() || !c.target.isAlive() || c.target.level() != c.level)) {
			letGo(c);
			ComboPayload payload = c.payload(-1);
			for (ServerPlayer p : c.level.players()) if (ServerPlayNetworking.canSend(p, ComboPayload.TYPE)) ServerPlayNetworking.send(p, payload);
			return true;
		}
		int age = ++c.age;
		if (age < fall(c)) {
			// Nothing moves it, not even gravity.
			c.target.setDeltaMovement(Vec3.ZERO);
			c.target.resetFallDistance();
			if (c.target.position().distanceToSqr(c.held) > (c.target instanceof ServerPlayer ? 0.2 : 1.0E-4)) {
				if (c.target instanceof ServerPlayer p) p.teleportTo(c.held.x, c.held.y, c.held.z);
				else c.target.setPos(c.held);
			}
		}
		if (age == ComboTimeline.DASH) c.caster.teleportTo(c.level, c.spot.x, c.spot.y, c.spot.z, Set.of(), c.yaw, 4, true);
		if (!c.freed && c.caster.position().distanceToSqr(age < ComboTimeline.DASH ? c.origin : c.spot) > 0.6) {
			Vec3 at = age < ComboTimeline.DASH ? c.origin : c.spot;
			c.caster.teleportTo(at.x, at.y, at.z);
		}
		DamageSource source = new DamageSource(c.level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(SEVERED), c.caster);
		double w = c.target.getBbWidth() * 0.35, h = c.target.getBbHeight();
		for (int i = 0; i < ComboTimeline.SLASHES.length; i++) if (age == ComboTimeline.SLASHES[i]) {
			sound(c, ModSounds.SLASH, 1.6F, 0.85F + 0.035F * i + c.level.getRandom().nextFloat() * 0.12F);
			// The flinch without the damage: that is still owed.
			c.level.broadcastDamageEvent(c.target, source);
			c.level.sendParticles(BLOOD, true, false, c.held.x, c.held.y + h * 0.6, c.held.z, 16, w, h * 0.25, w, 0);
			c.level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.REDSTONE_BLOCK.defaultBlockState()), c.held.x, c.held.y + h * 0.6, c.held.z, 12, w, h * 0.2, w, 0.2);
		}
		if (age == ComboTimeline.HUSH) sound(c, ModSounds.SHEATHE, 1.4F, 0.8F);
		if (age == ComboTimeline.CLICK) sound(c, net.minecraft.sounds.SoundEvents.IRON_TRAPDOOR_CLOSE, 0.8F, 1.9F);
		if (age == ComboTimeline.FINISH) {
			sound(c, ModSounds.SEVER, 3, 1);
			int amount = (int) Mth.clamp(60 * (1 + w * h), 60, 400);
			c.level.sendParticles(BLOOD, true, false, c.held.x, c.held.y + h * 0.55, c.held.z, amount, w * 2 + 0.5, h * 0.35, w * 2 + 0.5, 0);
			c.level.sendParticles(DARK, true, false, c.held.x, c.held.y + h * 0.5, c.held.z, amount / 2, w * 2 + 0.7, h * 0.3, w * 2 + 0.7, 0);
			c.level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.REDSTONE_BLOCK.defaultBlockState()), c.held.x, c.held.y + h * 0.55, c.held.z, amount, w + 0.3, h * 0.3, w + 0.3, 0.45);
		}
		if (age == fall(c)) {
			c.let = true;
			if (c.target instanceof Mob mob) mob.setNoAi(c.wasFrozen);
			else if (c.target instanceof ServerPlayer p) StrikeManager.root(p, false);
			// From the last owner it is one heavy blow. From you everything falls over, except that bosses only lose a share. That damage type goes past armor, so armor takes none of it.
			if (c.caster instanceof LastOwner owner) c.target.hurtServer(c.level, owner.blow(), owner.comboDamage());
			else c.target.hurtServer(c.level, source, c.target instanceof BossDino ? c.target.getMaxHealth() * (c.caster instanceof ServerPlayer p && p.isCreative() ? ComboTimeline.CREATIVE_BOSS_SHARE : ComboTimeline.BOSS_SHARE) : 1_000_000F);
		}
		if (age == ComboTimeline.RELEASE) letGo(c);
		return age >= ComboTimeline.END;
	}

	private ComboManager() {}
}
