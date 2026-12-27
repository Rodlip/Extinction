package dev.extinction.entity.boss;

import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileDeflection;
import net.minecraft.util.Mth;
import java.util.List;
import dev.extinction.ModEntities;
import dev.extinction.ModSounds;
import dev.extinction.entity.Anim;
import dev.extinction.entity.Boulder;
import dev.extinction.entity.Fx;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Final boss. Three phases: hunter, furnace, extinction. The Red Giant rides him and takes over when he falls. */
public class OmegaRex extends BossDino {
	private static final DustParticleOptions MARK = new DustParticleOptions(0xFF3A10, 2.4F);

	private static final EntityDataAccessor<Boolean> DATA_RIDDEN = SynchedEntityData.defineId(OmegaRex.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Integer> DATA_RIDER = SynchedEntityData.defineId(OmegaRex.class, EntityDataSerializers.INT);
	/** Ticks into the death throes when the rider bails out, just before the body topples. */
	private static final int DISMOUNT = 20;
	private int riderStart, riderTick = -1, riderRest = 120;
	private @Nullable Vec3 riderAim;

	public OmegaRex(EntityType<? extends OmegaRex> type, Level level) {
		super(type, level, BossEvent.BossBarColor.RED, 1500);
	}

	@Override
	protected void defineAttacks() {
		this.attack("bite", Anim.BITE, 22, 10, 0, 5, 12, 1, t -> {
			if (t < 9 && this.getTarget() != null) this.face(this.getTarget(), 10);
			if (t == 8) this.setDeltaMovement(this.forward().scale(0.8));
			if (t == 11) this.hitFront(2.5, 4, this.power(1), 1.0);
		});
		this.attack("tail", Anim.TAIL, 34, 60, 0, 7, 8, 1, t -> {
			if (t < 15 && t % 3 == 0) this.warn(MARK, this.position(), 9);
			if (t == 17) {
				Fx.hurtAround(this.server(), this, this.position().add(0, 1, 0), 9, this.power(1.0), 2.0);
				this.server().sendParticles(ParticleTypes.SWEEP_ATTACK, true, false, this.getX(), this.getY() + 1.5, this.getZ(), 50, 5, 0.5, 5, 0);
				this.playSound(SoundEvents.ENDER_DRAGON_FLAP, 3, 0.5F);
			}
		});
		this.attack("stomp", Anim.STOMP, 40, 60, 0, 12, 9, 1, t -> {
			if (t < 14 && t % 3 == 0) this.warn(MARK, this.position(), 6);
			if (t == 16 || t == 30 && this.phase() > 1) {
				this.slam(this.position(), 6, this.power(1.0), 4);
				this.wave(this.position(), 0.65, 22, this.power(0.68));
			}
		});
		this.attack("charge", Anim.CHARGE, 60, 90, 8, 45, 9, 1, t -> {
			if (t < 22) {
				if (this.getTarget() != null) this.face(this.getTarget(), 14);
				this.heading = this.forward();
				if (t == 2) this.playSound(ModSounds.REX_ROAR, 4, 0.8F);
				for (int i = 3; t % 3 == 0 && i < 26; i += 2) {
					Vec3 p = Fx.ground(this.level(), this.position().add(this.heading.scale(i)));
					this.server().sendParticles(MARK, true, false, p.x, p.y + 0.2, p.z, 3, 1, 0, 1, 0);
				}
				return;
			}
			double speed = this.voidAhead(this.heading) ? 0 : 1.0;
			this.setDeltaMovement(this.heading.x * speed, this.getDeltaMovement().y, this.heading.z * speed);
			this.ram(1, 3.8, this.power(1.08), 2.0);
			this.smash(this.server(), 3);
			if (t % 5 == 0) this.playSound(ModSounds.STOMP, 3, 0.7F);
			if (this.phase() > 1) this.server().sendParticles(ParticleTypes.FLAME, this.getX(), this.getY() + 0.3, this.getZ(), 14, 1.4, 0.2, 1.4, 0.03);
		});
		this.attack("breath", Anim.BREATH, 72, 110, 0, 20, 12, 2, t -> {
			if (this.getTarget() != null) this.face(this.getTarget(), t < 18 ? 12 : 3.2F);
			ServerLevel level = this.server();
			Vec3 f = this.forward(), mouth = this.position().add(f.scale(5.2)).add(0, 5.2, 0);
			if (t < 18) level.sendParticles(ParticleTypes.FLAME, true, false, mouth.x, mouth.y, mouth.z, 6, 0.3, 0.3, 0.3, 0.02);
			if (t >= 18 && t < 64) {
				if (t % 6 == 0) this.playSound(SoundEvents.BLAZE_SHOOT, 3, 0.5F);
				Vec3 dir = f.scale(14).add(0, -4.6, 0).normalize();
				for (int i = 0; i < 26; i++) level.sendParticles(i % 5 == 0 ? ParticleTypes.LAVA : ParticleTypes.FLAME, true, false, mouth.x, mouth.y, mouth.z, 0,
					dir.x + this.random.nextGaussian() * 0.13, dir.y + this.random.nextGaussian() * 0.09, dir.z + this.random.nextGaussian() * 0.13, 0.9 + this.random.nextDouble() * 0.6);
				if (t % 5 == 0) for (LivingEntity e : Fx.around(level, this.position(), 21)) {
					Vec3 d = e.position().subtract(this.position()).multiply(1, 0, 1);
					if (d.normalize().dot(f) < 0.86 || !Fx.canHurt(this, e) || Fx.sameSide(this, e) || !this.hasLineOfSight(e)) continue;
					if (e.hurtServer(level, this.blow(), this.power(0.68))) e.igniteForSeconds(5);
				}
			}
		});
		this.attack("meteors", Anim.ROAR, 90, 160, 0, 60, 11, 2, t -> {
			ServerLevel level = this.server();
			if (t == 10) this.roar(level);
			int gapTicks = this.phase() == 3 ? 4 : 8;
			if (t >= 20 && t <= 80 && t % gapTicks == 0) for (ServerPlayer p : this.fighters(level)) {
				boolean aimed = t % (gapTicks * 2) == 0;
				double a = this.random.nextDouble() * Math.PI * 2, r = aimed ? 0 : 4 + this.random.nextDouble() * 9;
				Vec3 to = Fx.ground(level, p.position().add(Math.cos(a) * r, 0, Math.sin(a) * r));
				this.warn(MARK, to, 3.5);
				Boulder rock = new Boulder(ModEntities.BOULDER, level);
				rock.setup(this, to.add(9, 34, 6), to, 1.25, this.power(1), 3.5F);
				level.addFreshEntity(rock);
			}
		});
		// Keeping your distance is no way out: a warden's boom, but one you can see coming.
		this.attack("boom", Anim.ROAR, 52, 70, 6, 64, 11, 1, t -> {
			ServerLevel level = this.server();
			LivingEntity target = this.getTarget();
			if (target != null) this.face(target, 12);
			Vec3 mouth = this.position().add(this.forward().scale(4.6)).add(0, 6, 0);
			if (t == 2) this.playSound(SoundEvents.WARDEN_SONIC_CHARGE, 5, 0.6F);
			if (t < 22) for (int i = 0; i < 4; i++) {
				Vec3 p = mouth.add(this.random.nextGaussian() * 2, this.random.nextGaussian() * 2, this.random.nextGaussian() * 2);
				level.sendParticles(MARK, true, false, p.x, p.y, p.z, 1, 0, 0, 0, 0);
			}
			int shot = (t - 24) / 9;
			if (t < 24 || (t - 24) % 9 != 0 || shot >= this.phase()) return;
			// Follow-up shots look for whoever is hanging back.
			List<ServerPlayer> far = this.fighters(level).stream().filter(p -> this.gap(p) > 6).toList();
			LivingEntity prey = shot == 0 || far.isEmpty() ? target : far.get(this.random.nextInt(far.size()));
			if (prey == null) return;
			dev.extinction.entity.RoarBlast blast = new dev.extinction.entity.RoarBlast(ModEntities.ROAR_BLAST, level);
			blast.launch(this, mouth, prey, this.power(1));
			level.addFreshEntity(blast);
			this.playSound(SoundEvents.WARDEN_SONIC_BOOM, 5, 0.75F);
		});
		// Phase 3 signature: the whole arena burns except beside the beast.
		this.attack("extinction", Anim.SUMMON, 110, 420, 0, 60, 14, 3, t -> {
			ServerLevel level = this.server();
			if (t < 70 && t % 4 == 0) {
				this.warn(MARK, this.position(), 7);
				this.warn(ParticleTypes.SOUL_FIRE_FLAME, this.position(), 24 - t * 0.2);
			}
			if (t == 5) this.playSound(ModSounds.METEOR_CHARGE, 6, 1.1F);
			if (t == 74) {
				this.playSound(ModSounds.METEOR_IMPACT, 6, 1.2F);
				level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, true, false, this.getX(), this.getY() + 1, this.getZ(), 6, 8, 0.5, 8, 0);
				for (LivingEntity e : Fx.around(level, this.position(), 24)) {
					if (e.distanceTo(this) < 7.5 || !Fx.canHurt(this, e) || Fx.sameSide(this, e)) continue;
					if (e.hurtServer(level, this.blow(), this.power(1.08))) {
						e.igniteForSeconds(8);
						Fx.fling(e, this.position(), 1.6, 0.8);
					}
				}
			}
			if (t >= 74 && t < 92) this.warn(ParticleTypes.FLAME, this.position(), 7 + (t - 74));
		});
	}

	// ---- against archers -----------------------------------------------------------------------
	private record Rebound(Projectile shot, LivingEntity shooter, int since) {}

	private final List<Rebound> rebounds = new java.util.ArrayList<>();
	private boolean announced;
	private int outOfReach;

	/** Below half health, like the wither: nothing thrown or shot gets through. Works on both sides, health is synced. */
	public boolean isHardened() {
		return this.isAlive() && this.getHealth() <= this.getMaxHealth() * 0.5F;
	}

	@Override
	public ProjectileDeflection deflection(Projectile shot) {
		if (!this.isHardened() || shot.getOwner() == this) return super.deflection(shot);
		if (!(shot.getOwner() instanceof LivingEntity shooter) || !(this.level() instanceof ServerLevel)) return ProjectileDeflection.REVERSE;
		return (projectile, by, random, at) -> {
			Vec3 d = shooter.position().add(0, shooter.getBbHeight() * 0.6, 0).subtract(projectile.position());
			double speed = Mth.clamp(projectile.getDeltaMovement().length(), 1.6, 3), time = d.length() / speed;
			projectile.setDeltaMovement(d.normalize().scale(speed).add(0, 0.5 * projectile.getGravity() * time, 0));
			projectile.needsSync = true;
			this.rebounds.add(new Rebound(projectile, shooter, this.tickCount));
			this.clang();
		};
	}

	private void clang() {
		this.playSound(SoundEvents.SHIELD_BLOCK.value(), 3, 0.6F);
		if (this.level() instanceof ServerLevel level) level.sendParticles(ParticleTypes.ENCHANTED_HIT, true, false, this.getX(), this.getY(0.6), this.getZ(), 20, 1.6, 1.4, 1.6, 0.3);
	}

	/** Watches shots on their way back, so they hurt even where players cannot hurt themselves. */
	private void tickRebounds(ServerLevel level) {
		this.rebounds.removeIf(r -> {
			if (r.shot.isRemoved() || !r.shooter.isAlive() || r.shooter.level() != level || this.tickCount - r.since > 60) return true;
			Vec3 at = r.shot.position(), v = r.shot.getDeltaMovement();
			var body = r.shooter.getBoundingBox().inflate(0.5);
			if (!body.contains(at) && body.clip(at, at.add(v)).isEmpty()) return false;
			if (r.shooter.hurtServer(level, this.blow(r.shot), this.power(0.8))) Fx.fling(r.shooter, this.position(), 0.6, 0.3);
			// Arrows and tridents drop at their feet; the rest is spent.
			if (r.shot instanceof net.minecraft.world.entity.projectile.arrow.AbstractArrow) r.shot.setDeltaMovement(v.scale(-0.05));
			else r.shot.discard();
			return true;
		});
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
		if (this.isHardened() && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY) && !dev.extinction.strike.StrikeManager.isCataclysm(source)) {
			boolean shot = source.getDirectEntity() instanceof Projectile || source.is(net.minecraft.tags.DamageTypeTags.IS_PROJECTILE);
			boolean far = source.getEntity() instanceof net.minecraft.world.entity.player.Player p && p.distanceTo(this) - this.getBbWidth() * 0.5 > 8;
			if (shot || far) {
				this.clang();
				// The Starblade's falling star comes back too.
				if (source.getDirectEntity() instanceof Boulder && source.getEntity() instanceof LivingEntity shooter) {
					Boulder rock = new Boulder(ModEntities.BOULDER, level);
					rock.setup(this, this.position().add(0, this.getBbHeight() + 1, 0), shooter.position(), 1.5, this.power(0.8), 3);
					level.addFreshEntity(rock);
				}
				return false;
			}
		}
		return super.hurtServer(level, source, damage);
	}

	private void punishDistance(ServerLevel level) {
		if (this.isHardened() && !this.announced) {
			this.announced = true;
			this.playSound(ModSounds.OMEGA_ROAR, 5, 1.2F);
			for (ServerPlayer p : this.fighters(level)) p.sendOverlayMessage(net.minecraft.network.chat.Component.translatable("message.extinction.hardened").withStyle(net.minecraft.ChatFormatting.RED));
		}
		LivingEntity target = this.getTarget();
		if (target == null || this.invulnerablePhase() || this.stunTicks > 0 || !this.currentAttack().isEmpty()) return;
		// Up on a pillar, out on a cliff or in the air.
		boolean away = this.gap(target) > 9 || target.getY() > this.getY() + 6 || target.getY() < this.getY() - 5;
		this.outOfReach = away ? this.outOfReach + 1 : 0;
		if (this.outOfReach > 45) {
			this.outOfReach = 0;
			this.forceAttack("boom");
		}
	}

	// ---- the rider ---------------------------------------------------------------------------
	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
		super.defineSynchedData(data);
		data.define(DATA_RIDDEN, true);
		data.define(DATA_RIDER, 0);
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> accessor) {
		super.onSyncedDataUpdated(accessor);
		if (DATA_RIDER.equals(accessor)) this.riderStart = this.tickCount;
	}

	/** While mounted the giant is part of the beast; he becomes his own boss when he jumps off. */
	public boolean isRidden() {
		return this.entityData.get(DATA_RIDDEN);
	}

	public void setRidden(boolean ridden) {
		this.entityData.set(DATA_RIDDEN, ridden);
	}

	public Anim riderAnim() {
		return Anim.unpack(this.entityData.get(DATA_RIDER));
	}

	public int riderAnimStart() {
		return this.riderStart;
	}

	private void playRider(Anim anim) {
		this.entityData.set(DATA_RIDER, Anim.pack(anim, this.entityData.get(DATA_RIDER)));
	}

	/** Matches the 'seat' bone of the model while the beast stands still. */
	private Vec3 seat() {
		return this.position().add(this.forward().scale(1.4)).add(0, 7.4, 0);
	}

	@Override
	protected void customServerAiStep(ServerLevel level) {
		super.customServerAiStep(level);
		this.tickRebounds(level);
		this.punishDistance(level);
		LivingEntity target = this.getTarget();
		if (!this.isRidden() || this.invulnerablePhase() || target == null) {
			this.riderTick = -1;
			return;
		}
		if (this.riderTick < 0) {
			if (--this.riderRest <= 0 && this.gap(target) > 5) {
				this.riderTick = 0;
				this.playRider(Anim.THROW);
			}
			return;
		}
		int t = this.riderTick++;
		if (t < 18) this.riderAim = Fx.ground(level, target.position());
		if (t < 26 && t % 3 == 0 && this.riderAim != null) this.warn(MARK, this.riderAim, 3);
		if (t == 26 && this.riderAim != null) {
			Boulder rock = new Boulder(ModEntities.BOULDER, level);
			rock.setup(this, this.seat().add(0, 5, 0), this.riderAim, 1.3, this.power(1), 3);
			level.addFreshEntity(rock);
			this.playSound(ModSounds.GIANT_GRUNT, 3, 0.8F);
		}
		if (t >= 46) {
			this.riderTick = -1;
			this.riderRest = 170 - 35 * this.phase();
		}
	}

	private RedGiant releaseRider(ServerLevel level) {
		this.setRidden(false);
		RedGiant giant = new RedGiant(ModEntities.RED_GIANT, level);
		Vec3 at = this.seat().add(0, -2.6, 0);
		giant.snapTo(at.x, at.y, at.z, this.getYRot(), 0);
		giant.inheritParty(this);
		giant.dismount(this.getTarget());
		level.addFreshEntity(giant);
		return giant;
	}

	@Override
	public void die(DamageSource source) {
		super.die(source);
		if (!(this.level() instanceof ServerLevel level) || !this.isRidden()) return;
		this.playRider(Anim.ROAR);
	}

	@Override
	protected void tickDeath() {
		super.tickDeath();
		if (this.deathTime >= DISMOUNT && this.isRidden() && this.level() instanceof ServerLevel level) this.releaseRider(level);
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput out) {
		super.addAdditionalSaveData(out);
		out.putBoolean("Ridden", this.isRidden());
	}

	@Override
	protected void readAdditionalSaveData(ValueInput in) {
		super.readAdditionalSaveData(in);
		this.setRidden(in.getBooleanOr("Ridden", true));
	}

	@Override
	protected void onPhase(ServerLevel level, int phase) {
		if (this.isRidden()) {
			this.playRider(Anim.ROAR);
			this.playSound(ModSounds.GIANT_ROAR, 4, 1.0F);
		}
		for (ServerPlayer p : this.fighters(level)) this.afflict(p, new MobEffectInstance(MobEffects.DARKNESS, 60));
		level.sendParticles(ParticleTypes.LAVA, true, false, this.getX(), this.getY() + 4, this.getZ(), 120, 2, 2, 2, 0);
	}

	@Override
	protected SoundEvent roarSound() {
		return ModSounds.OMEGA_ROAR;
	}
}
