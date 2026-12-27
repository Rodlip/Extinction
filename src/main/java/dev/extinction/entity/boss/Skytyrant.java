package dev.extinction.entity.boss;

import dev.extinction.ModSounds;
import dev.extinction.entity.Anim;
import dev.extinction.entity.Fx;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Boss 3. Circles out of reach; dodge the dive and it stays grounded long enough to punish. */
public class Skytyrant extends BossDino {
	private final List<Vec3> strikes = new ArrayList<>();
	private double orbit;

	public Skytyrant(EntityType<? extends Skytyrant> type, Level level) {
		super(type, level, BossEvent.BossBarColor.BLUE, 500);
	}

	@Override
	protected void defineAttacks() {
		this.attack("dive", Anim.DIVE, 60, 50, 0, 60, 12, 1, t -> {
			LivingEntity target = this.getTarget();
			if (t < 22) {
				this.setDeltaMovement(0, 0.12, 0);
				if (target != null && t < 18) {
					this.face(target, 20);
					this.mark = Fx.ground(this.level(), target.position().add(target.getDeltaMovement().multiply(5, 0, 5)));
				}
				if (t == 4) this.playSound(ModSounds.SKY_SCREAM, 4, 1.2F);
				if (this.mark != null && t % 2 == 0) this.warn(ParticleTypes.ELECTRIC_SPARK, this.mark, 5);
			} else if (this.mark != null) {
				Vec3 d = this.mark.subtract(this.position());
				if (d.length() < 2.2 || this.onGround() || t > 55) {
					this.slam(this.position(), 5, this.power(1.05), 3);
					this.wave(this.position(), 0.6, 12, this.power(0.4));
					this.mark = null;
					this.setDeltaMovement(Vec3.ZERO);
					this.stun(this.phase() == 3 ? 50 : 75);
				} else {
					Vec3 v = d.normalize().scale(1.5);
					this.setDeltaMovement(v);
					this.server().sendParticles(ParticleTypes.CLOUD, true, false, this.getX(), this.getY() + 1, this.getZ(), 6, 0.6, 0.4, 0.6, 0.02);
				}
			}
		});
		this.attack("gust", Anim.GUST, 44, 80, 0, 22, 8, 1, t -> {
			LivingEntity target = this.getTarget();
			if (target != null) this.face(target, 8);
			this.setDeltaMovement(this.getDeltaMovement().scale(0.7));
			if (t >= 12 && t % 8 == 0) {
				ServerLevel level = this.server();
				Vec3 f = this.forward();
				for (int i = 2; i < 20; i += 3) level.sendParticles(ParticleTypes.GUST, true, false, this.getX() + f.x * i, this.getY() - i * 0.35 + 1.5, this.getZ() + f.z * i, 1, 0.8, 0.5, 0.8, 0);
				this.playSound(net.minecraft.sounds.SoundEvents.ENDER_DRAGON_FLAP, 3, 0.7F);
				for (LivingEntity e : Fx.around(level, this.position(), 22)) {
					Vec3 d = e.position().subtract(this.position()).multiply(1, 0, 1).normalize();
					if (d.dot(f) < 0.55 || !Fx.canHurt(this, e) || !this.hasLineOfSight(e)) continue;
					e.hurtServer(level, this.blow(), this.power(0.4));
					Fx.fling(e, this.position(), 1.0, 0.35);
				}
			}
		});
		this.attack("lightning", Anim.ROAR, 56, 90, 0, 60, 11, 1, t -> {
			this.setDeltaMovement(this.getDeltaMovement().scale(0.8));
			ServerLevel level = this.server();
			if (t == 6) {
				this.playSound(ModSounds.SKY_SCREAM, 4, 0.9F);
				this.strikes.clear();
				for (ServerPlayer p : this.fighters(level)) {
					this.strikes.add(Fx.ground(level, p.position()));
					for (int i = 0; i < 2 + this.phase() * 2; i++) {
						double a = this.random.nextDouble() * Math.PI * 2, r = 3 + this.random.nextDouble() * 8;
						this.strikes.add(Fx.ground(level, p.position().add(Math.cos(a) * r, 0, Math.sin(a) * r)));
					}
				}
			}
			for (int i = 0; i < this.strikes.size(); i++) {
				int when = 30 + i % 6 * 4;
				Vec3 s = this.strikes.get(i);
				if (t > 6 && t < when && t % 3 == 0) this.warn(ParticleTypes.ELECTRIC_SPARK, s, 2.5);
				if (t == when) this.bolt(level, s);
			}
		});
	}

	private void bolt(ServerLevel level, Vec3 at) {
		LightningBolt bolt = EntityTypes.LIGHTNING_BOLT.create(level, EntitySpawnReason.TRIGGERED);
		if (bolt != null) {
			bolt.snapTo(at);
			bolt.setVisualOnly(true);
			level.addFreshEntity(bolt);
		}
		Fx.hurtAround(level, this, at, 2.7, this.power(1), 0.4);
		level.sendParticles(ParticleTypes.ELECTRIC_SPARK, true, false, at.x, at.y + 0.4, at.z, 40, 0.6, 0.6, 0.6, 0.5);
	}

	@Override
	protected void approach(ServerLevel level, LivingEntity target) {
		this.orbit += 0.022 + 0.006 * this.phase();
		Vec3 want = target.position().add(Math.cos(this.orbit) * 13, 9 + Math.sin(this.tickCount * 0.05) * 1.5, Math.sin(this.orbit) * 13);
		Vec3 d = want.subtract(this.position());
		this.setDeltaMovement(this.getDeltaMovement().scale(0.85).add(d.normalize().scale(Math.min(0.09, d.length() * 0.02))));
	}

	@Override
	protected void idle(ServerLevel level) {
		if (this.level().noCollision(this, this.getBoundingBox().expandTowards(0, -5, 0))) this.setDeltaMovement(this.getDeltaMovement().multiply(0.9, 0, 0.9).add(0, -0.05, 0));
		else this.setDeltaMovement(this.getDeltaMovement().multiply(0.9, 0.5, 0.9).add(0, 0.03, 0));
	}

	@Override
	protected void onPhase(ServerLevel level, int phase) {
		for (int i = 0; i < 6; i++) this.bolt(level, Fx.ground(level, this.position().add(Math.cos(i * 1.05) * 6, 0, Math.sin(i * 1.05) * 6)));
	}

	@Override
	public void aiStep() {
		if (!this.level().isClientSide()) this.setNoGravity(this.stunTicks <= 0 && !this.isDeadOrDying());
		super.aiStep();
	}

	@Override
	public void travel(Vec3 input) {
		if (this.isNoGravity()) {
			this.move(net.minecraft.world.entity.MoverType.SELF, this.getDeltaMovement());
			this.setDeltaMovement(this.getDeltaMovement().scale(0.96));
		} else super.travel(input);
	}

	@Override
	public boolean isAirborne() {
		return this.currentAnim() != Anim.STUN && !this.isDeadOrDying();
	}

	@Override
	protected SoundEvent roarSound() {
		return ModSounds.SKY_SCREAM;
	}
}
