package dev.extinction.entity.boss;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import dev.extinction.ModEntities;
import dev.extinction.ModItems;
import dev.extinction.ModSounds;
import dev.extinction.entity.Anim;
import dev.extinction.entity.Boulder;
import dev.extinction.entity.Fx;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** The Omega Rex's rider. You killed his beast, and he takes it personally. */
public class RedGiant extends BossDino {
	private static final DustParticleOptions MARK = new DustParticleOptions(0xFF2010, 2.4F);
	/** Sideways speed while he is in the air: the jump off the rex, or a leap attack. */
	private @Nullable Vec3 flight;
	private int airTicks;
	private static final EntityDataAccessor<Integer> DATA_STAGE = SynchedEntityData.defineId(RedGiant.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_LIMIT = SynchedEntityData.defineId(RedGiant.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Long> DATA_SINCE = SynchedEntityData.defineId(RedGiant.class, EntityDataSerializers.LONG);
	/** Shares of his health at which the Last Dawn begins. */
	private static final float[] DAWNS = {0.6F, 0.25F};
	private @Nullable LastDawn dawn;
	private int dawnsDone, alone;
	private boolean metPlayers;

	public RedGiant(EntityType<? extends RedGiant> type, Level level) {
		super(type, level, BossEvent.BossBarColor.RED, 3000);
	}

	/** Jumps off the dying rex towards whoever killed it, then roars. */
	void dismount(@Nullable LivingEntity killer) {
		this.beginSummon();
		Vec3 to = killer == null ? this.position().add(this.forward().scale(9)) : killer.position();
		Vec3 d = to.subtract(this.position()).multiply(1, 0, 1);
		Vec3 dir = d.lengthSqr() < 0.01 ? this.forward() : d.normalize();
		this.setTarget(killer);
		this.launch(dir.scale(Mth.clamp(d.length() - 3, 6, 14)), 0.62, 21);
		this.playSound(ModSounds.GIANT_ROAR, 4, 1.2F);
	}

	private void launch(Vec3 distance, double up, int ticks) {
		this.flight = distance.scale(1.0 / ticks);
		this.airTicks = 0;
		this.setDeltaMovement(this.flight.x, up, this.flight.z);
	}

	/** The Chicxulub was his long before it was yours. */
	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
		if (!source.is(dev.extinction.strike.StrikeManager.METEOR)) return super.hurtServer(level, source, damage);
		if (source.getEntity() instanceof ServerPlayer caster) caster.sendOverlayMessage(net.minecraft.network.chat.Component.translatable("message.extinction.his_own").withStyle(net.minecraft.ChatFormatting.RED));
		this.playSound(ModSounds.GIANT_ROAR, 5, 1.1F);
		return false;
	}

	// ---- the Last Dawn -----------------------------------------------------------------------
	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
		super.defineSynchedData(data);
		data.define(DATA_STAGE, Dawn.NONE);
		data.define(DATA_SINCE, 0L);
		data.define(DATA_LIMIT, 300);
	}

	public int dawnStage() {
		return this.entityData.get(DATA_STAGE);
	}

	/** Ticks into the current stage, the same for everyone watching. */
	public int dawnAge() {
		return (int) (this.level().getGameTime() - this.entityData.get(DATA_SINCE));
	}

	/** How long the players have. */
	public int dawnLimit() {
		return this.entityData.get(DATA_LIMIT);
	}

	void limit(int ticks) {
		this.entityData.set(DATA_LIMIT, ticks);
	}

	public boolean isDooming() {
		return this.dawnStage() == Dawn.DOOM;
	}

	void stage(int stage) {
		this.entityData.set(DATA_SINCE, this.level().getGameTime());
		this.entityData.set(DATA_STAGE, stage);
	}

	/** Starts it right now, for tests and commands. */
	public void beginDawn(boolean runes) {
		if (this.dawn != null) this.dawn.end();
		this.flight = null;
		this.dawn = new LastDawn(this, this.server(), runes);
	}

	/** For tests: more time than the players would get. */
	public void grantTime(int ticks) {
		if (this.dawn != null) this.dawn.grant(ticks);
	}

	@Override
	protected boolean ceremony(ServerLevel level) {
		if (this.dawn == null) {
			if (this.flight != null || !this.onGround() || this.dawnsDone >= DAWNS.length || this.getHealth() > this.getMaxHealth() * DAWNS[this.dawnsDone] || this.fighters(level).isEmpty()) return false;
			this.beginDawn(this.dawnsDone % 2 == 1);
		}
		if (this.dawn.tick()) return true;
		this.dawn = null;
		// A stun, or his next move, takes it from here.
		if (this.stunTicks <= 0) this.finish(20);
		return true;
	}

	@Override
	protected boolean warded() {
		return this.dawn != null;
	}

	/** They made it: the rock is gone and he is on his knees. */
	void survived() {
		this.dawnsDone++;
		this.stun(130);
	}

	/** Nobody left standing: every wound closes. */
	void triumph() {
		this.dawnsDone = 0;
		this.startOver();
		if (this.dawn == null) this.play(Anim.ROAR);
		this.server().sendParticles(ParticleTypes.TOTEM_OF_UNDYING, true, false, this.getX(), this.getY(0.5), this.getZ(), 120, 1.4, 2, 1.4, 0.4);
		this.playSound(ModSounds.GIANT_ROAR, 5, 0.8F);
	}

	void pulse(Vec3 center) {
		this.wave(center, 0.45, 23, this.power(0.68));
	}

	/** Three seconds without a living opponent in sight and he starts over. */
	private void checkAlone(ServerLevel level) {
		if (!this.fighters(level).isEmpty()) {
			this.metPlayers = true;
			this.alone = 0;
		} else if (this.metPlayers && this.dawn == null && !this.invulnerablePhase() && ++this.alone >= 60) {
			this.metPlayers = false;
			this.triumph();
		}
		if (this.dawnStage() == Dawn.SAVED && this.dawnAge() > Dawn.SAVED_TICKS) this.stage(Dawn.NONE);
	}

	@Override
	public void die(DamageSource source) {
		this.abandonDawn();
		super.die(source);
	}

	@Override
	public void remove(RemovalReason reason) {
		this.abandonDawn();
		super.remove(reason);
	}

	private void abandonDawn() {
		if (this.dawn == null) return;
		this.dawn.end();
		this.dawn = null;
		this.stage(Dawn.NONE);
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput out) {
		super.addAdditionalSaveData(out);
		out.putInt("Dawns", this.dawnsDone);
		out.putBoolean("MetPlayers", this.metPlayers);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput in) {
		super.readAdditionalSaveData(in);
		this.dawnsDone = in.getIntOr("Dawns", 0);
		this.metPlayers = in.getBooleanOr("MetPlayers", false);
	}

	@Override
	protected void customServerAiStep(ServerLevel level) {
		super.customServerAiStep(level);
		this.checkAlone(level);
		if (this.flight != null) {
			this.setDeltaMovement(this.flight.x, this.getDeltaMovement().y, this.flight.z);
			if (++this.airTicks > 4 && this.onGround()) this.land();
			else if (this.airTicks > 80) this.flight = null;
		}
		// He steams, then smoulders.
		if (this.phase() > 1 && this.tickCount % 5 == 0) {
			level.sendParticles(this.phase() > 2 ? ParticleTypes.FLAME : ParticleTypes.LARGE_SMOKE, this.getX(), this.getY() + 4.6, this.getZ(), 5, 1.0, 0.6, 1.0, 0.02);
		}
	}

	private void land() {
		boolean entrance = this.invulnerablePhase();
		this.flight = null;
		this.setDeltaMovement(Vec3.ZERO);
		this.slam(this.position(), entrance ? 4 : 5.5, this.power(entrance ? 0.4 : 1.08), 4);
		this.wave(this.position(), 0.65, entrance ? 12 : 20, this.power(entrance ? 0.25 : 0.68));
	}

	private void turn(int until, int t, float speed) {
		if (t < until && this.getTarget() != null) this.face(this.getTarget(), speed);
	}

	@Override
	protected void defineAttacks() {
		this.attack("punch", Anim.PUNCH, 32, 6, 0, 3.5, 11, 1, t -> {
			this.turn(20, t, 11);
			if (t == 8 || t == 20) this.setDeltaMovement(this.forward().scale(0.9));
			if (t == 10 || t == 22) {
				this.hitFront(1.8, 3.4, this.power(1), t == 10 ? 0.6 : 2.0);
				this.playSound(SoundEvents.PLAYER_ATTACK_KNOCKBACK, 3, 0.5F);
			}
		});
		this.attack("hammer", Anim.HAMMER, 40, 50, 0, 6.5, 8, 1, t -> {
			this.turn(6, t, 25);
			if (t == 6) {
				this.mark = Fx.ground(this.level(), this.position().add(this.forward().scale(4)));
				this.playSound(ModSounds.GIANT_GRUNT, 3, 0.8F);
			}
			if (this.mark == null) return;
			if (t < 17 && t % 3 == 0) this.warn(MARK, this.mark, 5);
			if (t == 18) {
				this.slam(this.mark, 5, this.power(1.08), 4);
				this.wave(this.mark, 0.7, 20, this.power(0.68));
			}
		});
		this.attack("boulder", Anim.THROW, 46, 60, 7, 45, 8, 1, t -> {
			this.turn(26, t, 14);
			if (t == 10) {
				Fx.crumble(this.server(), this.position().add(this.forward().scale(2.5)), 160, 1.2);
				this.playSound(ModSounds.SLAM, 2, 1.3F);
			}
			LivingEntity target = this.getTarget();
			if (target != null && t < 20) this.mark = Fx.ground(this.level(), target.position());
			if (this.mark == null) return;
			if (t < 26 && t % 3 == 0) this.warn(MARK, this.mark, 4);
			if (t == 26) {
				Vec3 from = this.position().add(this.forward().scale(3)).add(0, 6.5, 0), side = this.forward().yRot(Mth.HALF_PI);
				this.playSound(ModSounds.GIANT_GRUNT, 4, 0.9F);
				// The rage splits the rock: one, two, then three at once.
				for (int i = 0; i < this.phase(); i++) {
					int offset = i == 0 ? 0 : i == 1 ? 6 : -6;
					Boulder rock = new Boulder(ModEntities.BOULDER, this.server());
					rock.setup(this, from, Fx.ground(this.level(), this.mark.add(side.scale(offset))), 1.45, this.power(1.0), 4.2F);
					this.server().addFreshEntity(rock);
				}
			}
		});
		this.attack("leap", Anim.LEAP, 52, 80, 7, 34, 8, 1, t -> {
			this.turn(12, t, 16);
			LivingEntity target = this.getTarget();
			if (t == 12 && target != null) this.mark = Fx.ground(this.level(), target.position());
			if (this.mark == null) return;
			if (t % 3 == 0 && (t < 14 || this.flight != null)) this.warn(MARK, this.mark, 5.5);
			if (t == 14 && !this.overVoid(this.mark)) {
				this.launch(this.mark.subtract(this.position()).multiply(1, 0, 1), 0.95, 21);
				this.playSound(ModSounds.GIANT_GRUNT, 4, 0.7F);
			}
		});
		this.attack("rampage", Anim.CHARGE, 64, 130, 8, 45, 9, 2, t -> {
			if (t < 20) {
				this.turn(20, t, 16);
				this.heading = this.forward();
				if (t == 2) this.playSound(ModSounds.GIANT_ROAR, 4, 1.3F);
				for (int i = 2; t % 3 == 0 && i < 22; i += 2) {
					Vec3 p = Fx.ground(this.level(), this.position().add(this.heading.scale(i)));
					this.server().sendParticles(MARK, true, false, p.x, p.y + 0.2, p.z, 3, 0.8, 0, 0.8, 0);
				}
				return;
			}
			// Unlike the rex he steers, so a single sidestep is not enough.
			this.turn(58, t, 2.2F);
			this.heading = this.forward();
			double speed = this.voidAhead(this.heading) ? 0 : 0.95;
			this.setDeltaMovement(this.heading.x * speed, this.getDeltaMovement().y, this.heading.z * speed);
			this.ram(0.6, 3, this.power(1.08), 2.4);
			this.smash(this.server(), 3);
			if (t % 4 == 0) {
				Fx.crumble(this.server(), this.position(), 40, 0.8);
				this.playSound(ModSounds.STOMP, 3, 0.9F);
			}
		});
		this.attack("clap", Anim.CLAP, 36, 110, 0, 11, 6, 2, t -> {
			this.turn(10, t, 14);
			if (t != 16) return;
			ServerLevel level = this.server();
			Vec3 f = this.forward();
			this.playSound(ModSounds.SLAM, 5, 1.5F);
			for (int i = 3; i < 14; i += 2) for (int j = -i / 3; j <= i / 3; j++) {
				Vec3 p = this.position().add(f.yRot(j * 0.22F).scale(i));
				level.sendParticles(j == 0 ? ParticleTypes.SONIC_BOOM : ParticleTypes.CLOUD, true, false, p.x, p.y + 2, p.z, 1, 0.2, 0.4, 0.2, 0);
			}
			for (LivingEntity e : Fx.around(level, this.position(), 14)) {
				Vec3 d = e.position().subtract(this.position()).multiply(1, 0, 1);
				if (d.lengthSqr() > 4 && d.normalize().dot(f) < 0.55 || !Fx.canHurt(this, e) || Fx.sameSide(this, e)) continue;
				if (e.hurtServer(level, this.blow(), this.power(1))) {
					Fx.fling(e, this.position(), 2.4, 0.55);
					this.afflict(e, new MobEffectInstance(MobEffects.SLOWNESS, 50, 1));
				}
			}
		});
		// Phase 3 signature: he loses it completely, then has to catch his breath.
		this.attack("tantrum", Anim.POUND, 100, 420, 0, 16, 16, 3, t -> {
			ServerLevel level = this.server();
			if (t == 0) this.playSound(ModSounds.GIANT_ROAR, 5, 0.9F);
			if (t < 78 && t % 4 == 0) this.warn(MARK, this.position(), t < 64 ? 5 : 9);
			if (t >= 14 && t <= 62 && (t - 14) % 12 == 0) {
				this.turn(100, t, 40);
				Vec3 side = this.forward().yRot((t - 14) % 24 == 0 ? -0.5F : 0.5F);
				this.slam(this.position().add(side.scale(3)), 4.5, this.power(1), 4);
				this.wave(this.position(), 0.6, 24, this.power(0.68));
				for (ServerPlayer p : this.fighters(level)) {
					Vec3 to = Fx.ground(level, p.position().add(this.random.nextGaussian() * 3, 0, this.random.nextGaussian() * 3));
					this.warn(MARK, to, 3);
					Boulder rock = new Boulder(ModEntities.BOULDER, level);
					rock.setup(this, to.add(4, 30, 3), to, 1.2, this.power(1), 3);
					level.addFreshEntity(rock);
				}
			}
			if (t == 78) {
				this.slam(this.position(), 9, this.power(1.08), 6);
				this.wave(this.position(), 0.8, 28, this.power(0.68));
				level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, true, false, this.getX(), this.getY() + 1, this.getZ(), 3, 3, 0.3, 3, 0);
			}
			if (t == 98) this.stun(60);
		});
	}

	/** Angrier than everything before him: barely pauses. */
	@Override
	protected int restTicks() {
		return switch (this.phase()) {
			case 1 -> 18;
			case 2 -> 11;
			default -> 5;
		};
	}

	/** Worn out after a tantrum: the moment to hit back. */
	@Override
	protected float modifyDamage(DamageSource source, float damage) {
		return this.stunTicks > 0 ? damage * 1.5F : damage;
	}

	@Override
	protected void onPhase(ServerLevel level, int phase) {
		this.flight = null;
		level.sendParticles(ParticleTypes.LAVA, true, false, this.getX(), this.getY() + 4, this.getZ(), 90, 1.4, 1.4, 1.4, 0);
	}

	@Override
	public boolean isAirborne() {
		return !this.onGround();
	}

	/** The weapon must not blink out of existence while its owner is still falling over. */
	@Override
	public @Nullable ItemEntity spawnAtLocation(ServerLevel level, ItemStack stack, Vec3 offset) {
		ItemEntity drop = super.spawnAtLocation(level, stack, offset);
		if (drop != null && stack.is(ModItems.CHICXULUB)) {
			drop.setUnlimitedLifetime();
			drop.setGlowingTag(true);
		}
		return drop;
	}

	@Override
	protected SoundEvent roarSound() {
		return ModSounds.GIANT_ROAR;
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return ModSounds.GIANT_GRUNT;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return ModSounds.GIANT_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return ModSounds.GIANT_HURT;
	}

	@Override
	public float getVoicePitch() {
		return 0.9F + this.random.nextFloat() * 0.15F;
	}
}
