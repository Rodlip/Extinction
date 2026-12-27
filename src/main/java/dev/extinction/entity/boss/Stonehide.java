package dev.extinction.entity.boss;

import dev.extinction.ModEntities;
import dev.extinction.ModSounds;
import dev.extinction.entity.Anim;
import dev.extinction.entity.Boulder;
import dev.extinction.entity.Fx;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Boss 2. Armor shrugs off most damage until it rams a wall and stuns itself. */
public class Stonehide extends BossDino {
	private static final DustParticleOptions MARK = new DustParticleOptions(0xFF8A1C, 1.8F);

	public Stonehide(EntityType<? extends Stonehide> type, Level level) {
		super(type, level, BossEvent.BossBarColor.YELLOW, 350);
	}

	@Override
	protected void defineAttacks() {
		this.attack("club", Anim.TAIL, 34, 40, 0, 6, 10, 1, t -> {
			Vec3 at = this.position().subtract(this.forward().scale(4.5));
			LivingEntity target = this.getTarget();
			// Turns its back: the club is the weapon.
			if (t < 14 && target != null) this.faceYaw((float) (Math.toDegrees(Math.atan2(target.getZ() - this.getZ(), target.getX() - this.getX())) + 90), 18);
			if (t < 18 && t % 3 == 0) this.warn(MARK, at, 4.5);
			if (t == 19) {
				this.slam(at, 4.5, this.power(1.08), 3);
				this.wave(at, 0.55, this.phase() > 1 ? 16 : 11, this.power(0.53));
			}
		});
		this.attack("stomp", Anim.STOMP, 28, 60, 0, 8, 7, 1, t -> {
			if (t == 13 || this.phase() == 3 && t == 24) {
				this.slam(this.position(), 5, this.power(1), 2.5F);
				this.wave(this.position(), 0.6, 15, this.power(0.53));
			}
		});
		this.attack("charge", Anim.CHARGE, 74, 70, 5, 40, 13, 1, t -> {
			LivingEntity target = this.getTarget();
			if (t < 24) {
				if (target != null) this.face(target, 16);
				this.heading = this.forward();
				if (t % 3 == 0) {
					Fx.crumble(this.server(), this.position().subtract(this.heading.scale(2)), 14, 0.8);
					for (int i = 2; i < 18; i += 2) {
						Vec3 p = Fx.ground(this.level(), this.position().add(this.heading.scale(i)));
						this.server().sendParticles(MARK, p.x, p.y + 0.2, p.z, 2, 0.5, 0, 0.5, 0);
					}
				}
				return;
			}
			this.setDeltaMovement(this.heading.x * 0.85, this.getDeltaMovement().y, this.heading.z * 0.85);
			this.faceYaw((float) Math.toDegrees(Math.atan2(this.heading.z, this.heading.x)) - 90, 30);
			this.ram(0.4, 2.8, this.power(1.08), 1.8);
			if (t % 4 == 0) this.playSound(ModSounds.STOMP, 2, 0.9F);
			if (this.horizontalCollision && t > 26) {
				this.slam(this.position().add(this.heading.scale(2.5)), 4, this.power(0.25), 3);
				this.smash(this.server(), 2.5F);
				this.setDeltaMovement(this.heading.scale(-0.4));
				this.playSound(SoundEvents.ANVIL_LAND, 1.5F, 0.6F);
				this.stun(90);
			}
		});
		this.attack("barrage", Anim.ROAR, 50, 130, 7, 40, 9, 2, t -> {
			if (t >= 12 && t <= 40 && t % (this.phase() == 3 ? 4 : 7) == 0 && this.getTarget() != null) {
				Vec3 to = Fx.ground(this.level(), this.getTarget().position().add(this.random.nextGaussian() * 2.5, 0, this.random.nextGaussian() * 2.5));
				this.warn(MARK, to, 3);
				Boulder rock = new Boulder(ModEntities.BOULDER, this.level());
				rock.lob(this, this.position().add(0, this.getBbHeight() + 0.8, 0), to, 28, this.power(0.95), 3);
				this.level().addFreshEntity(rock);
				this.server().sendParticles(ParticleTypes.LAVA, this.getX(), this.getY() + this.getBbHeight(), this.getZ(), 10, 0.8, 0.2, 0.8, 0);
			}
		});
	}

	@Override
	protected float modifyDamage(DamageSource source, float damage) {
		if (this.stunTicks > 0) return damage * 1.6F;
		if (source.getDirectEntity() != null) this.playSound(SoundEvents.ANVIL_PLACE, 0.5F, 1.6F);
		return damage * 0.35F;
	}

	@Override
	protected void onPhase(ServerLevel level, int phase) {
		level.sendParticles(ParticleTypes.LAVA, this.getX(), this.getY() + 2, this.getZ(), 60, 1.6, 1, 1.6, 0);
	}

	@Override
	protected SoundEvent roarSound() {
		return ModSounds.STONE_ROAR;
	}
}
