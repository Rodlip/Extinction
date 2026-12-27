package dev.extinction.entity.boss;

import dev.extinction.ModEntities;
import dev.extinction.ModSounds;
import dev.extinction.entity.Anim;
import dev.extinction.entity.Dino;
import dev.extinction.entity.Fx;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.BossEvent;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Boss 1. Fast and never alone. Watch for the crouch before she pounces. */
public class Broodmother extends BossDino {
	private static final DustParticleOptions MARK = new DustParticleOptions(0xE0408A, 1.8F);

	public Broodmother(EntityType<? extends Broodmother> type, Level level) {
		super(type, level, BossEvent.BossBarColor.PINK, 200);
	}

	@Override
	protected void defineAttacks() {
		this.attack("bite", Anim.BITE, 14, 8, 0, 3.5, 10, 1, t -> {
			LivingEntity target = this.getTarget();
			if (t < 6 && target != null) this.face(target, 14);
			if (t == 5) this.setDeltaMovement(this.forward().scale(0.7));
			if (t == 7) this.hitFront(1.3, 2.6, this.power(1), 0.7);
		});
		this.attack("tail", Anim.TAIL, 22, 50, 0, 4, 6, 1, t -> {
			if (t < 10 && t % 3 == 0) this.warn(MARK, this.position(), 5.5);
			if (t == 11) {
				Fx.hurtAround(this.server(), this, this.position().add(0, 1, 0), 5.5, this.power(1), 1.4);
				this.server().sendParticles(ParticleTypes.SWEEP_ATTACK, this.getX(), this.getY() + 1.2, this.getZ(), 24, 3, 0.3, 3, 0);
			}
		});
		this.attack("pounce", Anim.LEAP, 46, 60, 4, 26, 12, 1, t -> this.pounce(t, 16, 14));
		this.attack("brood", Anim.ROAR, 40, 320, 0, 40, 9, 1, t -> {
			if (t == 12) {
				this.playSound(ModSounds.BROOD_ROAR, 4, 1.2F);
				ServerLevel level = this.server();
				long alive = level.getEntitiesOfClass(Dino.class, this.getBoundingBox().inflate(40), d -> !d.isTame() && d.getType() == ModEntities.VELOCIRAPTOR).size();
				int count = (int) Math.min(2 + this.phase(), 7 - alive);
				for (int i = 0; i < count; i++) {
					double a = this.random.nextDouble() * Math.PI * 2;
					Vec3 p = Fx.ground(level, this.position().add(Math.cos(a) * 7, 0, Math.sin(a) * 7));
					Dino raptor = ModEntities.VELOCIRAPTOR.create(level, EntitySpawnReason.MOB_SUMMONED);
					if (raptor == null) continue;
					raptor.snapTo(p.x, p.y, p.z, this.random.nextFloat() * 360, 0);
					if (!level.noCollision(raptor)) continue;
					raptor.setTarget(this.getTarget());
					level.addFreshEntity(raptor);
					level.sendParticles(MARK, p.x, p.y + 0.8, p.z, 30, 0.4, 0.6, 0.4, 0);
				}
			}
		});
		// Phase 3: three pounces back to back.
		this.attack("frenzy", Anim.LEAP, 92, 160, 0, 30, 12, 3, t -> {
			int part = t % 31;
			if (part == 0 && t > 0) this.play(Anim.LEAP);
			this.pounce(part, 9, 11);
		});
	}

	/** crouch and mark, fly, land. */
	private void pounce(int t, int windup, int flight) {
		LivingEntity target = this.getTarget();
		if (t < windup) {
			if (target == null) return;
			this.face(target, 20);
			if (t < windup - 4) this.mark = Fx.ground(this.level(), target.position().add(target.getDeltaMovement().multiply(4, 0, 4)));
			if (this.mark != null && t % 2 == 0) this.warn(MARK, this.mark, 4);
		} else if (t == windup && this.mark != null) {
			Vec3 d = this.mark.subtract(this.position());
			this.setDeltaMovement(d.x / flight * 1.12, 0.08 * flight / 2 + d.y / flight, d.z / flight * 1.12);
			this.needsSync = true;
			this.playSound(ModSounds.RAPTOR_SCREECH, 2.5F, 0.6F);
		} else if (t > windup + 3 && this.mark != null) {
			if (this.onGround() || t >= windup + flight + 6) {
				this.setDeltaMovement(Vec3.ZERO);
				this.slam(this.position(), 4, this.power(1.08), 2);
				this.mark = null;
			} else {
				Vec3 d = this.mark.subtract(this.position());
				int left = Math.max(1, windup + flight - t);
				this.setDeltaMovement(d.x / left, this.getDeltaMovement().y, d.z / left);
			}
		}
	}

	@Override
	protected void onPhase(ServerLevel level, int phase) {
		this.addEffect(new MobEffectInstance(MobEffects.SPEED, -1, phase - 2, true, false));
	}

	@Override
	protected SoundEvent roarSound() {
		return ModSounds.BROOD_ROAR;
	}
}
