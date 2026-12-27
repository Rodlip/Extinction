package dev.extinction.entity;

import dev.extinction.ModSounds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Burning rock used by bosses and the Iridium Starblade. Bursts on impact without breaking blocks. */
public class Boulder extends Projectile {
	private static final EntityDataAccessor<Float> DATA_BLAST = SynchedEntityData.defineId(Boulder.class, EntityDataSerializers.FLOAT);
	private float damage = 8;
	/** The sword that called it down, if any: its enchantments count. */
	private net.minecraft.world.item.ItemStack weapon = net.minecraft.world.item.ItemStack.EMPTY;
	private double gravity;

	public Boulder(EntityType<? extends Boulder> type, Level level) {
		super(type, level);
	}

	public void setWeapon(net.minecraft.world.item.ItemStack sword) {
		this.weapon = sword.copy();
	}

	/** Straight shot from a point to a target. */
	public void setup(LivingEntity owner, Vec3 from, Vec3 to, double speed, float damage, float blast) {
		this.setOwner(owner);
		this.damage = damage;
		this.entityData.set(DATA_BLAST, blast);
		this.setPos(from);
		this.setDeltaMovement(to.subtract(from).normalize().scale(speed));
	}

	/** Lobbed shot that lands on the target after the given number of ticks. */
	public void lob(LivingEntity owner, Vec3 from, Vec3 to, int ticks, float damage, float blast) {
		this.setup(owner, from, to, 1, damage, blast);
		this.gravity = 0.05;
		Vec3 d = to.subtract(from);
		this.setDeltaMovement(d.x / ticks, d.y / ticks + 0.5 * this.gravity * ticks, d.z / ticks);
	}

	public float size() {
		return this.entityData.get(DATA_BLAST) / 3.0F;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
		data.define(DATA_BLAST, 3.0F);
	}

	@Override
	protected boolean canHitEntity(Entity e) {
		return super.canHitEntity(e) && !(this.getOwner() instanceof LivingEntity o && e instanceof LivingEntity l && Fx.sameSide(o, l));
	}

	@Override
	public void tick() {
		super.tick();
		HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
		if (hit.getType() != HitResult.Type.MISS && !this.level().isClientSide()) {
			this.burst((ServerLevel) this.level(), hit.getLocation());
			return;
		}
		Vec3 v = this.getDeltaMovement();
		this.setPos(this.position().add(v));
		if (!this.level().isClientSide()) {
			if (this.gravity > 0) {
				this.setDeltaMovement(v.add(0, -this.gravity, 0));
				this.needsSync = true;
			}
			if (this.tickCount > 160) this.discard();
		} else {
			for (int i = 0; i < 4; i++) {
				double s = this.size() * 0.5;
				this.level().addParticle(i == 0 ? ParticleTypes.LARGE_SMOKE : ParticleTypes.FLAME, true, true, this.getX() + this.random.nextGaussian() * s, this.getY() + 0.3 + this.random.nextGaussian() * s, this.getZ() + this.random.nextGaussian() * s, -v.x * 0.1, -v.y * 0.1, -v.z * 0.1);
			}
		}
	}

	private void burst(ServerLevel level, Vec3 at) {
		float blast = this.entityData.get(DATA_BLAST);
		LivingEntity owner = this.getOwner() instanceof LivingEntity l ? l : null;
		for (LivingEntity e : Fx.around(level, at, blast)) {
			if (owner != null && (!Fx.canHurt(owner, e) || Fx.sameSide(owner, e))) continue;
			var source = owner instanceof dev.extinction.entity.boss.BossDino b ? b.blow(this) : this.damageSources().mobProjectile(this, owner);
			if (this.weapon.isEmpty() ? e.hurtServer(level, source, this.damage) : dev.extinction.gear.AbilitySword.strike(level, e, source, this.weapon, this.damage)) {
				e.igniteForSeconds(3);
				Fx.fling(e, at, 0.7, 0.35);
			}
		}
		level.sendParticles(ParticleTypes.EXPLOSION, true, false, at.x, at.y + 0.5, at.z, 4, blast * 0.3, 0.3, blast * 0.3, 0);
		level.sendParticles(ParticleTypes.LAVA, at.x, at.y + 0.3, at.z, 16, blast * 0.3, 0.2, blast * 0.3, 0);
		level.sendParticles(ParticleTypes.FLAME, at.x, at.y + 0.3, at.z, 40, 0.3, 0.3, 0.3, 0.16);
		level.playSound(null, at.x, at.y, at.z, ModSounds.SLAM, SoundSource.HOSTILE, 1.6F, 1.1F + this.random.nextFloat() * 0.2F);
		this.discard();
	}
}
