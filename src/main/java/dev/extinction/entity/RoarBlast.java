package dev.extinction.entity;

import dev.extinction.entity.boss.BossDino;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** The Omega Rex's roar made solid. Like the warden's boom it ignores walls, but it travels, and a late sidestep beats it. */
public class RoarBlast extends Projectile {
	private static final double SPEED = 1.5, TURN = Math.toRadians(1.6), REACH = 1.3;
	private static final DustParticleOptions RED = new DustParticleOptions(0xFF3A10, 2);
	private final Set<Integer> hit = new HashSet<>();
	private @Nullable LivingEntity prey;
	private float damage;

	public RoarBlast(EntityType<? extends RoarBlast> type, Level level) {
		super(type, level);
		this.noPhysics = true;
	}

	public void launch(BossDino owner, Vec3 from, LivingEntity prey, float damage) {
		this.setOwner(owner);
		this.prey = prey;
		this.damage = damage;
		this.setPos(from);
		this.setDeltaMovement(prey.position().add(0, prey.getBbHeight() * 0.5, 0).subtract(from).normalize().scale(SPEED));
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {}

	@Override
	public void tick() {
		super.tick();
		Vec3 v = this.getDeltaMovement(), from = this.position();
		if (this.level() instanceof ServerLevel level) {
			if (this.tickCount > 48 || !(this.getOwner() instanceof BossDino boss)) {
				this.discard();
				return;
			}
			if (this.prey != null && this.prey.isAlive() && this.prey.level() == level) {
				Vec3 want = this.prey.position().add(0, this.prey.getBbHeight() * 0.5, 0).subtract(from).normalize(), now = v.normalize();
				double angle = Math.acos(Math.clamp(now.dot(want), -1, 1));
				// Once it is past you it stays past you.
				if (angle > Math.PI / 3) this.prey = null;
				else if (angle > 1.0E-3) v = now.lerp(want, Math.min(1, TURN / angle)).normalize().scale(SPEED);
				this.setDeltaMovement(v);
				this.needsSync = true;
			}
			for (int i = 0; i < 2; i++) for (LivingEntity e : Fx.around(level, from.add(v.scale(i * 0.5)), REACH)) {
				if (this.hit.contains(e.getId()) || !Fx.canHurt(boss, e) || Fx.sameSide(boss, e)) continue;
				this.hit.add(e.getId());
				if (e.hurtServer(level, boss.blow(this), this.damage)) Fx.fling(e, e.position().subtract(v), 1.3, 0.4);
			}
		} else {
			this.level().addParticle(ParticleTypes.SONIC_BOOM, true, true, from.x, from.y, from.z, 0, 0, 0);
			Vec3 side = v.cross(new Vec3(0, 1, 0)).normalize(), up = side.cross(v).normalize();
			for (int i = 0; i < 14; i++) {
				double a = Math.PI * 2 * i / 14;
				Vec3 p = from.add(side.scale(Math.cos(a) * REACH)).add(up.scale(Math.sin(a) * REACH));
				this.level().addParticle(RED, true, true, p.x, p.y, p.z, 0, 0, 0);
			}
		}
		this.setPos(from.add(v));
	}

	@Override
	protected boolean canHitEntity(Entity e) {
		return false;
	}
}
