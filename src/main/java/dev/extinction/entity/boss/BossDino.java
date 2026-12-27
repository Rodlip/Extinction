package dev.extinction.entity.boss;

import dev.extinction.ModSounds;
import dev.extinction.entity.Anim;
import dev.extinction.entity.AnimHost;
import dev.extinction.entity.Fx;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.IntConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Boss brain: picks a telegraphed attack, runs it tick by tick, rests, repeats.
 * All decisions happen on the server; clients only replay the synced animation.
 */
public abstract class BossDino extends Monster implements AnimHost {
	private static final EntityDataAccessor<Integer> DATA_ANIM = SynchedEntityData.defineId(BossDino.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_PHASE = SynchedEntityData.defineId(BossDino.class, EntityDataSerializers.INT);
	private static final int SUMMON_TICKS = 70, PHASE_TICKS = 50;
	private static final float MIN_CAP = 36;
	private static final double PARTY_RANGE = 200, HEALTH_CAP = 1_000_000;

	public static final ResourceKey<DamageType> BLOW = ResourceKey.create(Registries.DAMAGE_TYPE, dev.extinction.Extinction.id("boss_blow")), ROCK = ResourceKey.create(Registries.DAMAGE_TYPE, dev.extinction.Extinction.id("boss_rock"));

	protected record Attack(String name, Anim anim, int length, int cooldown, double min, double max, int weight, int fromPhase, IntConsumer tick) {}

	/** A travelling ground ring: jump over it. */
	private record Wave(Vec3 center, double speed, double reach, float damage, int born, Set<Integer> hit) {}

	private final ServerBossEvent bar;
	private final List<Attack> attacks = new ArrayList<>();
	private final java.util.Map<String, Integer> readyAt = new java.util.HashMap<>();
	private final List<Wave> waves = new ArrayList<>();
	private final Set<Integer> rammed = new HashSet<>();
	private @Nullable Attack current;
	private int attackTick, rest = 20, lockTicks, idleTicks, animStart, playersScaled;
	private @Nullable BlockPos altar;
	protected int stunTicks;
	protected @Nullable Vec3 mark;
	protected Vec3 heading = Vec3.ZERO;

	protected BossDino(EntityType<? extends BossDino> type, Level level, BossEvent.BossBarColor color, int xp) {
		super(type, level);
		this.xpReward = xp;
		this.bar = new ServerBossEvent(Mth.createInsecureUUID(this.random), this.getDisplayName(), color, BossEvent.BossBarOverlay.NOTCHED_6);
		this.bar.setDarkenScreen(true).setCreateWorldFog(false);
		this.defineAttacks();
	}

	protected abstract void defineAttacks();

	protected abstract SoundEvent roarSound();

	/** Distance the boss tries to keep while it has nothing to do. */
	protected double preferredRange() {
		return this.getBbWidth() * 0.5 + 2.0;
	}

	protected void onPhase(ServerLevel level, int phase) {}

	protected final void attack(String name, Anim anim, int length, int cooldown, double min, double max, int weight, int fromPhase, IntConsumer tick) {
		this.attacks.add(new Attack(name, anim, length, cooldown, min, max, weight, fromPhase, tick));
	}

	public static AttributeSupplier.Builder attributes(double health, double damage, double speed) {
		return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, health).add(Attributes.ATTACK_DAMAGE, damage).add(Attributes.MOVEMENT_SPEED, speed)
			.add(Attributes.KNOCKBACK_RESISTANCE, 1.0).add(Attributes.FOLLOW_RANGE, 64).add(Attributes.ARMOR, 8).add(Attributes.STEP_HEIGHT, 2.1).add(Attributes.FLYING_SPEED, 0.6);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
		super.defineSynchedData(data);
		data.define(DATA_ANIM, 0);
		data.define(DATA_PHASE, 1);
	}

	@Override
	protected void registerGoals() {}

	// ---- animation sync --------------------------------------------------------------------
	protected final void play(Anim anim) {
		this.entityData.set(DATA_ANIM, Anim.pack(anim, this.entityData.get(DATA_ANIM)));
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> accessor) {
		super.onSyncedDataUpdated(accessor);
		if (DATA_ANIM.equals(accessor)) this.animStart = this.tickCount;
	}

	@Override
	public Anim currentAnim() {
		return Anim.unpack(this.entityData.get(DATA_ANIM));
	}

	@Override
	public int animStart() {
		return this.animStart;
	}

	@Override
	public int phase() {
		return this.entityData.get(DATA_PHASE);
	}

	/** For tests and commands: what the boss is doing right now. */
	public String currentAttack() {
		return this.current == null ? "" : this.current.name;
	}

	/** Starts a named attack immediately. */
	public boolean forceAttack(String name) {
		for (Attack a : this.attacks) {
			if (a.name.equals(name)) {
				this.lockTicks = 0;
				this.stunTicks = 0;
				this.start(a);
				return true;
			}
		}
		return false;
	}

	public List<String> attackNames() {
		return this.attacks.stream().map(Attack::name).toList();
	}

	// ---- lifecycle -------------------------------------------------------------------------
	public void beginSummon() {
		this.lockTicks = SUMMON_TICKS;
		this.play(Anim.SUMMON);
		this.setPersistenceRequired();
	}

	/** Entrances and phase changes: untouchable, and not attacking. */
	protected final boolean invulnerablePhase() {
		return this.lockTicks > 0;
	}

	/** Lifts vanilla's 1024 limit, which would silently swallow the extra health. */
	public static void raiseHealthCap() {
		var health = (dev.extinction.mixin.RangedAttributeAccessor) Attributes.MAX_HEALTH.value();
		if (health.extinction$getMaxValue() < HEALTH_CAP) health.extinction$setMaxValue(HEALTH_CAP);
	}

	/** Ties the boss to the altar that woke it: players around that spot decide its health. */
	public void bindTo(ServerLevel level, BlockPos altar) {
		this.altar = altar.immutable();
		this.scaleForPlayers(level);
	}

	/** For a boss that takes over from another one: same altar, same party. */
	protected final void inheritParty(BossDino from) {
		this.altar = from.altar;
		this.setParty(from.playersScaled);
	}

	/** Health is multiplied by the players near the altar. Latecomers add to it, but dying or leaving never lowers it. */
	private void scaleForPlayers(ServerLevel level) {
		if (!this.scalesWithParty()) return;
		if (this.altar == null) this.altar = this.blockPosition();
		Vec3 center = Vec3.atCenterOf(this.altar);
		int players = (int) level.players().stream().filter(p -> p.isAlive() && !p.isCreative() && !p.isSpectator() && p.distanceToSqr(center) <= PARTY_RANGE * PARTY_RANGE).count();
		this.setParty(Math.max(players, this.playersScaled));
	}

	protected boolean scalesWithParty() {
		return true;
	}

	private void setParty(int players) {
		this.playersScaled = players;
		var id = dev.extinction.Extinction.id("party");
		var health = this.getAttribute(Attributes.MAX_HEALTH);
		double extra = Math.max(0, players - 1);
		var now = health.getModifier(id);
		if ((now == null ? 0 : now.amount()) == extra) return;
		float before = this.getHealth() / this.getMaxHealth();
		health.addOrReplacePermanentModifier(new AttributeModifier(id, extra, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
		this.setHealth(this.getMaxHealth() * before);
	}

	protected List<ServerPlayer> fighters(ServerLevel level) {
		return level.players().stream().filter(p -> p.isAlive() && !p.isCreative() && !p.isSpectator() && p.distanceToSqr(this) < 64 * 64).toList();
	}

	@Override
	protected void customServerAiStep(ServerLevel level) {
		super.customServerAiStep(level);
		this.bar.setProgress(this.lockTicks > 0 && this.currentAnim() == Anim.SUMMON ? 1 - this.lockTicks / (float) SUMMON_TICKS : this.getHealth() / this.getMaxHealth());
		if (this.tickCount % 20 == 0) this.scaleForPlayers(level);
		this.tickWaves(level);

		if (this.lockTicks > 0) {
			this.getNavigation().stop();
			this.setDeltaMovement(0, this.getDeltaMovement().y, 0);
			if (--this.lockTicks == 30) this.roar(level);
			if (this.lockTicks == 0) this.finish(10);
			return;
		}
		if (this.stunTicks > 0) {
			this.setDeltaMovement(0, Math.min(0, this.getDeltaMovement().y), 0);
			if (this.tickCount % 4 == 0) level.sendParticles(ParticleTypes.ENCHANTED_HIT, this.getX(), this.getY() + this.getBbHeight() + 0.4, this.getZ(), 6, 0.8, 0.2, 0.8, 0.1);
			if (--this.stunTicks == 0) this.finish(10);
			return;
		}

		if (this.ceremony(level)) {
			this.current = null;
			return;
		}

		int wanted = this.getHealth() < this.getMaxHealth() * 0.33F ? 3 : this.getHealth() < this.getMaxHealth() * 0.66F ? 2 : 1;
		if (wanted > this.phase()) {
			this.entityData.set(DATA_PHASE, wanted);
			this.current = null;
			this.lockTicks = PHASE_TICKS;
			this.play(Anim.ROAR);
			this.onPhase(level, wanted);
			return;
		}

		LivingEntity target = this.pickTarget(level);
		if (target == null) {
			this.current = null;
			if (++this.idleTicks > 200 && this.idleTicks % 20 == 0) this.heal(this.getMaxHealth() * 0.02F);
			this.idle(level);
			return;
		}
		this.idleTicks = 0;

		if (this.current != null) {
			Attack a = this.current;
			a.tick.accept(this.attackTick++);
			// The attack may have ended itself (stun, phase change).
			if (this.current == a && this.attackTick > a.length) this.finish(0);
			return;
		}
		this.face(target, 12);
		this.approach(level, target);
		if (--this.rest <= 0) this.choose(target);
	}

	protected void idle(ServerLevel level) {}

	/** A set piece that takes the place of normal behaviour for as long as it returns true. */
	protected boolean ceremony(ServerLevel level) {
		return false;
	}

	public final boolean isUntouchable() {
		return this.invulnerablePhase() || this.warded();
	}

	/** Untouchable for reasons of its own. */
	protected boolean warded() {
		return false;
	}

	/** Back to a full bar and the first phase, with a roar. */
	protected final void startOver() {
		this.setHealth(this.getMaxHealth());
		this.entityData.set(DATA_PHASE, 1);
		this.readyAt.clear();
		this.current = null;
		this.stunTicks = 0;
	}

	protected void finish(int extraRest) {
		this.current = null;
		this.mark = null;
		this.rest = extraRest + this.restTicks();
		this.play(Anim.NONE);
	}

	/** Breather between attacks. */
	protected int restTicks() {
		return switch (this.phase()) {
			case 1 -> 26;
			case 2 -> 17;
			default -> 9;
		};
	}

	private void start(Attack a) {
		this.current = a;
		this.attackTick = 0;
		this.rammed.clear();
		this.mark = null;
		this.readyAt.put(a.name, this.tickCount + a.length + a.cooldown);
		this.play(a.anim);
		this.getNavigation().stop();
	}

	private void choose(LivingEntity target) {
		double d = this.gap(target);
		List<Attack> options = this.attacks.stream().filter(a -> a.fromPhase <= this.phase() && d >= a.min && d <= a.max && this.readyAt.getOrDefault(a.name, 0) <= this.tickCount).toList();
		int total = options.stream().mapToInt(Attack::weight).sum();
		if (total == 0) return;
		int roll = this.random.nextInt(total);
		for (Attack a : options) {
			if ((roll -= a.weight) < 0) {
				this.start(a);
				return;
			}
		}
	}

	private @Nullable LivingEntity pickTarget(ServerLevel level) {
		LivingEntity now = this.getTarget();
		boolean valid = now != null && now.isAlive() && now.distanceToSqr(this) < 64 * 64 && !(now instanceof Player p && (p.isCreative() || p.isSpectator()));
		if (!valid || this.current == null && this.tickCount % 100 == 0) {
			List<ServerPlayer> fighters = this.fighters(level);
			if (!fighters.isEmpty()) now = fighters.get(this.random.nextInt(fighters.size()));
			else if (!valid) now = null;
			this.setTarget(now);
		}
		return now;
	}

	// ---- building blocks for attacks ---------------------------------------------------------
	protected final ServerLevel server() {
		return (ServerLevel) this.level();
	}

	/**
	 * The attack attribute is set so that a multiplier of 1 to 1.08 kills in two hits, in full armor of the tier the boss is fought in.
	 * For the Omega Rex and the giant that armor needs Protection IV throughout; anything less dies to one.
	 * Armor stops working against big numbers, so go by the bossesTwoShot test, not by feel. Glancing damage (waves, fire, wind) takes about a quarter of a life.
	 */
	protected final float power(double multiplier) {
		return (float) (this.getAttributeValue(Attributes.ATTACK_DAMAGE) * multiplier);
	}

	/** Same strength on every difficulty: Hard would turn two hits into one. */
	public final DamageSource blow() {
		return new DamageSource(this.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(BLOW), this);
	}

	public final DamageSource blow(Entity thrown) {
		return new DamageSource(this.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(ROCK), thrown, this);
	}

	/** Shields get knocked aside, as with the warden. */
	@Override
	public float getSecondsToDisableBlocking() {
		return 5;
	}

	/** Horizontal distance from hull to hull. */
	protected final double gap(Entity e) {
		return Math.max(0, Math.sqrt(Mth.square(e.getX() - this.getX()) + Mth.square(e.getZ() - this.getZ())) - (this.getBbWidth() + e.getBbWidth()) * 0.5);
	}

	protected final Vec3 forward() {
		return Vec3.directionFromRotation(0, this.getYRot());
	}

	protected final void face(Entity e, float maxTurn) {
		this.faceYaw((float) (Mth.atan2(e.getZ() - this.getZ(), e.getX() - this.getX()) * Mth.RAD_TO_DEG) - 90, maxTurn);
		this.getLookControl().setLookAt(e, 30, 30);
	}

	protected final void faceYaw(float yaw, float maxTurn) {
		float y = this.getYRot() + Mth.clamp(Mth.wrapDegrees(yaw - this.getYRot()), -maxTurn, maxTurn);
		this.setYRot(y);
		this.yBodyRot = y;
	}

	/** True when the next few steps lead over the bottomless void, where a boss and its loot would be lost. */
	protected final boolean voidAhead(Vec3 direction) {
		Vec3 flat = direction.multiply(1, 0, 1);
		if (flat.lengthSqr() < 1.0E-6) return false;
		Vec3 p = this.position().add(flat.normalize().scale(this.getBbWidth() * 0.5 + 2));
		return this.overVoid(p) && !this.overVoid(this.position());
	}

	protected final boolean overVoid(Vec3 p) {
		return this.level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, Mth.floor(p.x), Mth.floor(p.z)) <= this.level().getMinY();
	}

	protected void approach(ServerLevel level, LivingEntity target) {
		if (this.voidAhead(target.position().subtract(this.position())) && !this.isAirborne()) {
			this.getMoveControl().setWait();
			this.setDeltaMovement(0, this.getDeltaMovement().y, 0);
			return;
		}
		if (this.gap(target) > this.preferredRange()) this.getMoveControl().setWantedPosition(target.getX(), target.getY(), target.getZ(), 1.0 + 0.12 * (this.phase() - 1));
		else this.getMoveControl().setWait();
		if (this.horizontalCollision) {
			this.smash(level, 1.0F);
			if (this.onGround() && this.tickCount % 12 == 0) this.setDeltaMovement(this.getDeltaMovement().add(0, 0.55, 0));
		}
	}

	/** Pushes through soft terrain so the arena cannot be cheesed. Respects mobGriefing. Returns blocks broken. */
	protected final int smash(ServerLevel level, float hardness) {
		if (!level.getGameRules().get(GameRules.MOB_GRIEFING)) return 0;
		int broken = 0;
		AABB box = this.getBoundingBox().inflate(0.6, 0, 0.6).move(this.forward().scale(0.5));
		for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY + 0.6, box.minZ), BlockPos.containing(box.maxX, box.maxY, box.maxZ))) {
			BlockState state = level.getBlockState(pos);
			float h = state.getDestroySpeed(level, pos);
			if (!state.isAir() && h >= 0 && h <= hardness && level.destroyBlock(pos, false, this)) broken++;
		}
		return broken;
	}

	protected final void hitFront(double reach, double radius, float damage, double knockback) {
		Vec3 c = this.position().add(this.forward().scale(this.getBbWidth() * 0.5 + reach)).add(0, 1, 0);
		Fx.hurtAround(this.server(), this, c, radius, damage, knockback);
	}

	/** For charges: runs every tick, but one charge hits each victim only once. */
	protected final void ram(double reach, double radius, float damage, double knockback) {
		Vec3 c = this.position().add(this.forward().scale(this.getBbWidth() * 0.5 + reach)).add(0, 1, 0);
		for (LivingEntity e : Fx.around(this.server(), c, radius)) {
			if (this.rammed.contains(e.getId()) || !Fx.canHurt(this, e) || Fx.sameSide(this, e) || !e.hurtServer(this.server(), this.blow(), damage)) continue;
			this.rammed.add(e.getId());
			Fx.fling(e, c, knockback, knockback * 0.45);
		}
	}

	protected final void warn(ParticleOptions particle, Vec3 at, double radius) {
		Fx.ring(this.server(), particle, at, radius, (int) (radius * 9));
	}

	protected final void slam(Vec3 at, double radius, float damage, float volume) {
		ServerLevel level = this.server();
		Fx.hurtAround(level, this, at, radius, damage, 1.1);
		Fx.crumble(level, at, 140, radius * 0.45);
		level.sendParticles(ParticleTypes.EXPLOSION, true, false, at.x, at.y + 0.4, at.z, 5, radius * 0.3, 0.2, radius * 0.3, 0);
		level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, true, false, at.x, at.y + 0.3, at.z, 24, radius * 0.4, 0.2, radius * 0.4, 0.02);
		level.playSound(null, at.x, at.y, at.z, ModSounds.SLAM, this.getSoundSource(), volume, 0.85F + this.random.nextFloat() * 0.2F);
	}

	protected final void wave(Vec3 center, double speed, double reach, float damage) {
		this.waves.add(new Wave(center, speed, reach, damage, this.tickCount, new HashSet<>()));
	}

	private void tickWaves(ServerLevel level) {
		this.waves.removeIf(w -> {
			double r = (this.tickCount - w.born) * w.speed + 1;
			int n = (int) (r * 5);
			for (int i = 0; i < n; i++) {
				double a = Math.PI * 2 * i / n;
				Fx.crumble(level, new Vec3(w.center.x + Math.cos(a) * r, w.center.y, w.center.z + Math.sin(a) * r), 3, 0.15);
			}
			for (LivingEntity e : Fx.around(level, w.center, r + 1.5)) {
				double d = Math.sqrt(Mth.square(e.getX() - w.center.x) + Mth.square(e.getZ() - w.center.z));
				if (Math.abs(d - r) > 1.0 || e.getY() > w.center.y + 0.7 || !Fx.canHurt(this, e) || Fx.sameSide(this, e) || !w.hit.add(e.getId())) continue;
				// The blow that made the wave already got this one.
				if (e.getLastHurtByMob() == this && e.tickCount - e.getLastHurtByMobTimestamp() < 25) continue;
				if (e.hurtServer(level, this.blow(), w.damage)) Fx.heave(e, w.center, 0.5, 0.55);
			}
			return r > w.reach;
		});
	}

	protected void roar(ServerLevel level) {
		this.playSound(this.roarSound(), 5.0F, 1.0F);
		Vec3 mouth = this.position().add(this.forward().scale(this.getBbWidth() * 0.7)).add(0, this.getBbHeight() * 0.8, 0);
		level.sendParticles(ParticleTypes.SONIC_BOOM, true, false, mouth.x, mouth.y, mouth.z, 1, 0, 0, 0, 0);
		for (LivingEntity e : Fx.around(level, this.position(), 9)) if (Fx.canHurt(this, e) && !Fx.sameSide(this, e)) Fx.fling(e, this.position(), 1.3, 0.4);
	}

	protected final void stun(int ticks) {
		this.current = null;
		this.stunTicks = ticks;
		this.play(Anim.STUN);
	}

	/** For tests and commands. */
	public final void stunFor(int ticks) {
		this.stun(ticks);
	}

	protected final void afflict(LivingEntity e, MobEffectInstance effect) {
		e.addEffect(effect, this);
	}

	// ---- damage ------------------------------------------------------------------------------
	protected float modifyDamage(DamageSource source, float damage) {
		return damage;
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
		if (!source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && !dev.extinction.strike.StrikeManager.isCataclysm(source)) {
			if (this.invulnerablePhase() || this.warded() || source.is(DamageTypeTags.IS_FALL) || source.is(DamageTypeTags.IS_DROWNING) || source.is(net.minecraft.world.damagesource.DamageTypes.IN_WALL)) return false;
			if (source.getEntity() instanceof LivingEntity attacker && Fx.sameSide(this, attacker)) return false;
			// No one-shots: a single hit is worth at most 6% of the bar, but never less than a good sword with Sharpness deals.
			if (!source.is(dev.extinction.bloodmoon.ComboManager.SEVERED)) damage = Math.min(this.modifyDamage(source, damage), Math.max(MIN_CAP, this.getMaxHealth() * 0.06F));
		}
		boolean hurt = super.hurtServer(level, source, damage);
		if (hurt && this.getTarget() == null && source.getEntity() instanceof ServerPlayer p && !p.isCreative()) this.setTarget(p);
		return hurt;
	}

	@Override
	public void die(DamageSource source) {
		super.die(source);
		if (this.level() instanceof ServerLevel) {
			this.play(Anim.DEATH);
			this.setDeltaMovement(Vec3.ZERO);
			this.bar.setProgress(0);
			this.playSound(this.roarSound(), 5.0F, 0.7F);
		}
	}

	/** Erased by the asteroid: no lingering death scene. */
	public void vaporize() {
		if (this.isDeadOrDying()) this.deathTime = Math.max(this.deathTime, 84);
	}

	@Override
	protected void tickDeath() {
		this.deathTime++;
		if (!(this.level() instanceof ServerLevel level)) return;
		if (this.deathTime > 40 && this.deathTime % 5 == 0) {
			level.sendParticles(ParticleTypes.EXPLOSION, true, false, this.getX(), this.getY(0.4), this.getZ(), 3, this.getBbWidth() * 0.6, this.getBbHeight() * 0.25, this.getBbWidth() * 0.6, 0);
			this.playSound(ModSounds.SLAM, 1.5F, 1.2F);
		}
		if (this.deathTime >= 90 && !this.isRemoved()) {
			level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, true, false, this.getX(), this.getY(0.3), this.getZ(), 2, 1, 1, 1, 0);
			level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, true, false, this.getX(), this.getY(0.5), this.getZ(), 160, 1.5, 1.5, 1.5, 0.5);
			this.remove(RemovalReason.KILLED);
		}
	}

	// ---- plumbing ----------------------------------------------------------------------------
	@Override
	public void startSeenByPlayer(ServerPlayer player) {
		super.startSeenByPlayer(player);
		this.bar.addPlayer(player);
	}

	@Override
	public void stopSeenByPlayer(ServerPlayer player) {
		super.stopSeenByPlayer(player);
		this.bar.removePlayer(player);
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput out) {
		super.addAdditionalSaveData(out);
		out.putInt("Phase", this.phase());
		out.putInt("PlayersScaled", this.playersScaled);
		out.storeNullable("Altar", BlockPos.CODEC, this.altar);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput in) {
		super.readAdditionalSaveData(in);
		this.entityData.set(DATA_PHASE, in.getIntOr("Phase", 1));
		this.playersScaled = in.getIntOr("PlayersScaled", 0);
		this.altar = in.read("Altar", BlockPos.CODEC).orElse(null);
		this.bar.setName(this.getDisplayName());
	}

	@Override
	public boolean removeWhenFarAway(double distance) {
		return false;
	}

	@Override
	public boolean canUsePortal(boolean ignorePassenger) {
		return false;
	}

	@Override
	protected boolean canRide(Entity vehicle) {
		return false;
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	protected @Nullable SoundEvent getAmbientSound() {
		return ModSounds.DINO_GRUNT;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return ModSounds.DINO_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return ModSounds.DINO_DEATH;
	}

	@Override
	protected float getSoundVolume() {
		return 2.0F;
	}

	@Override
	public float getVoicePitch() {
		return 0.55F + this.random.nextFloat() * 0.1F;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
		this.playSound(ModSounds.STOMP, 1.3F, 0.8F + this.random.nextFloat() * 0.15F);
	}
}
