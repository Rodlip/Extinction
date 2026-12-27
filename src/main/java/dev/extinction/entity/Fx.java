package dev.extinction.entity;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Shared combat and particle helpers. */
public final class Fx {
	public static List<LivingEntity> around(Level level, Vec3 c, double radius) {
		return level.getEntitiesOfClass(LivingEntity.class, new AABB(c, c).inflate(radius), e -> e.isAlive() && !e.isSpectator() && e.getBoundingBox().distanceToSqr(c) <= radius * radius);
	}

	/** Respects PvP rules, tamed pets and mounts. */
	public static boolean canHurt(LivingEntity attacker, Entity target) {
		if (target == attacker || attacker.isPassengerOfSameVehicle(target)) return false;
		if (target instanceof TamableAnimal pet && pet.isTame() && pet.isOwnedBy(attacker)) return false;
		return !(attacker instanceof ServerPlayer a && target instanceof Player b) || a.canHarmPlayer(b);
	}

	public static void hurtAround(ServerLevel level, LivingEntity attacker, Vec3 center, double radius, float damage, double knockback) {
		DamageSource source = attacker instanceof Player p ? level.damageSources().playerAttack(p) : attacker instanceof dev.extinction.entity.boss.BossDino b ? b.blow() : level.damageSources().mobAttack(attacker);
		for (LivingEntity e : around(level, center, radius)) {
			if (canHurt(attacker, e) && !sameSide(attacker, e) && e.hurtServer(level, source, damage)) fling(e, center, knockback, knockback * 0.45);
		}
	}

	/** Bosses and their summoned packs never hurt each other. */
	public static boolean sameSide(LivingEntity a, LivingEntity b) {
		return a instanceof dev.extinction.entity.boss.BossDino && (b instanceof dev.extinction.entity.boss.BossDino || b instanceof Dino d && !d.isTame());
	}

	/** Throws something away from a point. Heavy armor holds its ground, as it does against any other hit. */
	public static void fling(Entity e, Vec3 from, double strength, double up) {
		double give = e instanceof LivingEntity l ? 1 - Math.clamp(l.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE), 0, 1) : 1;
		heave(e, from, strength * give, up * give);
	}

	/** The same, but the ground itself does it: no armor helps. */
	public static void heave(Entity e, Vec3 from, double strength, double up) {
		Vec3 d = new Vec3(e.getX() - from.x, 0, e.getZ() - from.z);
		d = d.lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : d.normalize();
		e.push(d.x * strength, up, d.z * strength);
		e.syncVelocity = true;
	}

	public static void ring(ServerLevel level, ParticleOptions particle, Vec3 c, double radius, int count) {
		for (int i = 0; i < count; i++) {
			double a = Math.PI * 2 * i / count;
			level.sendParticles(particle, true, false, c.x + Math.cos(a) * radius, c.y + 0.15, c.z + Math.sin(a) * radius, 1, 0, 0, 0, 0);
		}
	}

	/** Drops a point onto the floor beneath (or just above) it. */
	public static Vec3 ground(Level level, Vec3 p) {
		BlockPos.MutableBlockPos pos = BlockPos.containing(p).mutable().move(0, 3, 0);
		for (int i = 0; i < 16; i++) {
			BlockPos below = pos.below();
			if (level.getBlockState(pos).getCollisionShape(level, pos).isEmpty() && !level.getBlockState(below).getCollisionShape(level, below).isEmpty()) return new Vec3(p.x, pos.getY(), p.z);
			pos.move(0, -1, 0);
		}
		return p;
	}

	public static void crumble(ServerLevel level, Vec3 at, int count, double spread) {
		BlockState state = level.getBlockState(BlockPos.containing(at.x, at.y - 0.5, at.z));
		if (!state.isAir()) level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), at.x, at.y + 0.2, at.z, count, spread, 0.2, spread, 0.15);
	}
}
