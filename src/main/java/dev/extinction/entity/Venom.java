package dev.extinction.entity;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public class Venom extends Projectile {
	private float damage = 4;

	public Venom(EntityType<? extends Venom> type, Level level) {
		super(type, level);
	}

	public void launch(LivingEntity owner, Vec3 at, float damage) {
		this.setOwner(owner);
		this.damage = damage;
		Vec3 look = Vec3.directionFromRotation(0, owner.yBodyRot);
		this.setPos(owner.getX() + look.x * 1.1, owner.getEyeY() - 0.1, owner.getZ() + look.z * 1.1);
		Vec3 d = at.subtract(this.position());
		this.shoot(d.x, d.y + d.horizontalDistance() * 0.12, d.z, 1.15F, 3.0F);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {}

	@Override
	protected double getDefaultGravity() {
		return 0.035;
	}

	@Override
	public void tick() {
		super.tick();
		HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
		if (hit.getType() != HitResult.Type.MISS) this.hitTargetOrDeflectSelf(hit);
		if (this.isRemoved()) return;
		Vec3 v = this.getDeltaMovement();
		this.setPos(this.position().add(v));
		this.updateRotation();
		this.applyGravity();
		if (this.level().isClientSide()) this.level().addParticle(new DustParticleOptions(0x7EDB3A, 1.1F), this.getX(), this.getY(), this.getZ(), 0, 0, 0);
		else if (this.tickCount > 100) this.discard();
	}

	@Override
	protected void onHitEntity(EntityHitResult hit) {
		super.onHitEntity(hit);
		if (this.level() instanceof ServerLevel level && hit.getEntity() instanceof LivingEntity target) {
			if (target.hurtServer(level, this.damageSources().spit(this, this.getOwner() instanceof LivingEntity o ? o : null), this.damage)) {
				target.addEffect(new MobEffectInstance(MobEffects.POISON, 80), this.getOwner());
				if (this.random.nextInt(3) == 0) target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 50), this.getOwner());
			}
		}
	}

	@Override
	protected void onHit(HitResult hit) {
		super.onHit(hit);
		if (this.level() instanceof ServerLevel level) {
			level.sendParticles(new DustParticleOptions(0x7EDB3A, 1.6F), this.getX(), this.getY(), this.getZ(), 18, 0.25, 0.25, 0.25, 0.1);
			this.discard();
		}
	}
}
