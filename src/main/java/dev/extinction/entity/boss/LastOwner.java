package dev.extinction.entity.boss;

import dev.extinction.ModItems;
import dev.extinction.ModSounds;
import dev.extinction.bloodmoon.ComboManager;
import dev.extinction.bloodmoon.Duels;
import dev.extinction.entity.Anim;
import dev.extinction.entity.Fx;
import dev.extinction.gleep.GleepManager;
import dev.extinction.strike.StrikeManager;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileDeflection;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Whoever carried Bloodmoon before you. Fights one player, with that player's own future moves: the four cuts, and the combo.
 * Every cut is held back for a moment first, on the side it will come from. Blocking one with a shield staggers him.
 */
public class LastOwner extends BossDino {
	public static final double RING = 13;
	/** How far a cut reaches, and how far he crosses in one dash. */
	private static final double REACH = 3.0, DASH = 12;
	private static final DustParticleOptions RED = new DustParticleOptions(0xB0061A, 1.6F), DARK = new DustParticleOptions(0x2A0008, 2.0F);
	/** Counter, wind-up in ticks, and which cut. SHEATHE puts the blade away. */
	private static final EntityDataAccessor<Integer> DATA_CUT = SynchedEntityData.defineId(LastOwner.class, EntityDataSerializers.INT);
	public static final int SHEATHE = 7;

	private @Nullable UUID challenger;
	private @Nullable Vec3 center;
	private final Set<Integer> cut = new HashSet<>();
	private int lastStroke = -1, left, next, lands, stopAt, backOff, side = 1;
	private boolean over;

	public LastOwner(EntityType<? extends LastOwner> type, Level level) {
		super(type, level, BossEvent.BossBarColor.RED, 300);
		this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.BLOODMOON));
		this.setDropChance(EquipmentSlot.MAINHAND, 0);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
		super.defineSynchedData(data);
		data.define(DATA_CUT, SHEATHE);
	}

	// ---- what the client sees ----------------------------------------------------------------
	/** Changes with every new cut. */
	public int cutCode() {
		return this.entityData.get(DATA_CUT);
	}

	public static int stroke(int code) {
		return code & 7;
	}

	public static int windup(int code) {
		return code >> 3 & 63;
	}

	private void show(int stroke, int windup) {
		this.entityData.set(DATA_CUT, ((this.entityData.get(DATA_CUT) >> 9) + 1 & 0xFFFF) << 9 | windup << 3 | stroke);
	}

	// ---- the duel ------------------------------------------------------------------------------
	public void challenge(ServerPlayer player, Vec3 center) {
		this.challenger = player.getUUID();
		this.center = center;
		this.setTarget(player);
		Duels.enter(player, this);
		player.connection.send(new ClientboundSetTitlesAnimationPacket(8, 46, 14));
		player.connection.send(new ClientboundSetSubtitleTextPacket(Component.translatable("message.extinction.duel_begins").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC)));
		player.connection.send(new ClientboundSetTitleTextPacket(Component.translatable("title.extinction.last_owner").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD)));
	}

	public @Nullable ServerPlayer challenger() {
		return this.challenger != null && this.level() instanceof ServerLevel level && level.getPlayerByUUID(this.challenger) instanceof ServerPlayer p ? p : null;
	}

	/** Two hits, as from every other titan. */
	public float comboDamage() {
		return this.power(1);
	}

	@Override
	protected List<ServerPlayer> fighters(ServerLevel level) {
		if (this.challenger == null) return super.fighters(level);
		ServerPlayer p = this.challenger();
		return p == null || !p.isAlive() ? List.of() : List.of(p);
	}

	/** Never more than one on one, however many are watching. */
	@Override
	protected boolean scalesWithParty() {
		return false;
	}

	@Override
	protected void customServerAiStep(ServerLevel level) {
		if (this.over) {
			this.fade(level);
			return;
		}
		// Brought here by an egg: whoever is closest will do.
		if (this.challenger == null) {
			this.fighters(level).stream().filter(p -> p.distanceToSqr(this) < 24 * 24 && Duels.foe(p) == null).min(java.util.Comparator.comparingDouble(p -> p.distanceToSqr(this))).ifPresent(p -> this.challenge(p, this.position()));
		} else {
			ServerPlayer p = this.challenger();
			if (p == null || !p.isAlive() || p.isCreative() || p.isSpectator()) {
				// Lost, or gone. He lets them keep it.
				if (p != null) p.sendSystemMessage(Component.translatable("message.extinction.duel_lost").withStyle(ChatFormatting.DARK_RED));
				this.over = true;
				this.show(SHEATHE, 0);
				Duels.leave(this.challenger, this);
				this.stopAt = this.tickCount + 40;
				return;
			}
			this.ring(level, p);
		}
		// The combo moves him; nothing else may.
		if (ComboManager.isWielding(this)) {
			this.getNavigation().stop();
			this.setDeltaMovement(Vec3.ZERO);
			return;
		}
		super.customServerAiStep(level);
	}

	private void fade(ServerLevel level) {
		this.getNavigation().stop();
		this.setDeltaMovement(0, Math.min(0, this.getDeltaMovement().y), 0);
		if (this.tickCount < this.stopAt) return;
		this.scatter(level);
		this.discard();
	}

	private void scatter(ServerLevel level) {
		level.sendParticles(RED, true, false, this.getX(), this.getY() + 1, this.getZ(), 120, 0.35, 0.7, 0.35, 0);
		level.sendParticles(ParticleTypes.LARGE_SMOKE, true, false, this.getX(), this.getY() + 1, this.getZ(), 40, 0.3, 0.6, 0.3, 0.02);
	}

	/** Nobody leaves, and nothing from the night outside joins in. */
	private void ring(ServerLevel level, ServerPlayer p) {
		Vec3 c = this.center;
		if (this.tickCount % 3 == 0) for (int i = 0; i < 44; i++) {
			double a = Math.PI * 2 * (i + this.random.nextDouble()) / 44, x = c.x + Math.cos(a) * RING, z = c.z + Math.sin(a) * RING;
			Vec3 floor = Fx.ground(level, new Vec3(x, c.y, z));
			level.sendParticles(i % 2 == 0 ? RED : DARK, true, false, x, floor.y + 0.1 + this.random.nextDouble() * 1.4, z, 1, 0, 0, 0, 0);
		}
		if (this.outside(p.position(), RING + 0.8) && !ComboManager.isHeld(p)) {
			p.stopRiding();
			Vec3 to = this.inward(p.position(), RING - 2);
			p.teleportTo(to.x, to.y, to.z);
			p.setDeltaMovement(Vec3.ZERO);
			p.resetFallDistance();
			level.playSound(null, to.x, to.y, to.z, SoundEvents.ENDERMAN_TELEPORT, this.getSoundSource(), 1, 0.6F);
		}
		if (this.outside(this.position(), RING + 0.8) && !ComboManager.isWielding(this)) {
			Vec3 to = this.inward(this.position(), RING - 2);
			this.teleportTo(to.x, to.y, to.z);
		}
		if (this.tickCount % 5 == 0) for (Mob m : level.getEntitiesOfClass(Mob.class, new net.minecraft.world.phys.AABB(c, c).inflate(RING + 3, 8, RING + 3), m -> m instanceof Enemy && !(m instanceof BossDino) && m.isAlive())) {
			m.setTarget(null);
			Fx.heave(m, c, 0.7, 0.25);
		}
	}

	private boolean outside(Vec3 p, double radius) {
		return p.subtract(this.center).horizontalDistance() > radius || p.y > this.center.y + 12 || p.y < this.center.y - 8;
	}

	private Vec3 inward(Vec3 p, double radius) {
		Vec3 d = p.subtract(this.center).multiply(1, 0, 1);
		if (d.length() > radius) d = d.normalize().scale(radius);
		return Fx.ground(this.level(), this.center.add(d));
	}

	// ---- fighting -------------------------------------------------------------------------------
	private int pick() {
		int s = this.random.nextInt(4);
		if (s == this.lastStroke) s = (s + 1 + this.random.nextInt(3)) % 4;
		return this.lastStroke = s;
	}

	private int windup() {
		return switch (this.phase()) {
			case 1 -> 15;
			case 2 -> 12;
			default -> 10;
		};
	}

	@Override
	protected void defineAttacks() {
		// One to four cuts, each held back before it falls. The first that lands is enough: he steps away and waits.
		this.attack("cuts", Anim.BITE, 110, 8, 0, 4.5, 40, 1, t -> {
			LivingEntity target = this.getTarget();
			if (t == 0) {
				this.left = this.phase() + this.random.nextInt(2);
				this.next = 0;
				this.lands = this.stopAt = -1;
			}
			if (target == null || t == this.stopAt) {
				this.finish(0);
				return;
			}
			if (t == this.next) {
				this.show(this.pick(), this.windup());
				this.lands = t + this.windup();
				this.playSound(ModSounds.SHEATHE, 0.5F, 1.9F);
			}
			if (t < this.lands) {
				// Follows you, but not for the last few ticks: that is when to move.
				if (t < this.lands - 3) this.face(target, 16);
				if (this.gap(target) > 1.6) this.getMoveControl().setWantedPosition(target.getX(), target.getY(), target.getZ(), 0.9);
				else this.getMoveControl().setWait();
			}
			if (t == this.lands) {
				this.getMoveControl().setWait();
				Vec3 f = this.forward();
				if (this.gap(target) > 1.2 && !this.voidAhead(f)) this.setDeltaMovement(f.x * 0.55, this.getDeltaMovement().y, f.z * 0.55);
				this.playSound(ModSounds.SLASH, 1.3F, 0.9F + this.random.nextFloat() * 0.15F);
			}
			if (t == this.lands + 2) {
				this.cut.clear();
				Vec3 f = this.forward();
				boolean landed = false;
				for (LivingEntity e : Fx.around(this.server(), this.position().add(0, 1, 0), REACH)) {
					Vec3 d = e.position().subtract(this.position()).multiply(1, 0, 1);
					if (d.length() > 0.9 && d.normalize().dot(f) < 0.15) continue;
					landed |= this.hit(e);
				}
				// A blocked cut ended the attack already.
				if (this.stunTicks > 0) return;
				if (landed || --this.left <= 0) this.stopAt = t + 8;
				else this.next = t + 5;
			}
		});
		// A line on the ground, then he is at the other end of it.
		this.attack("dash", Anim.CHARGE, 44, 110, 3, 13, 26, 1, t -> {
			LivingEntity target = this.getTarget();
			int go = 24 - 3 * (this.phase() - 1);
			if (t == 0) {
				this.cut.clear();
				this.show(3, go);
				this.playSound(ModSounds.SHEATHE, 0.9F, 1.3F);
			}
			if (t < go - 6 && target != null) this.face(target, 20);
			if (t < go) {
				this.getMoveControl().setWait();
				this.line(0.45, t % 2 == 0);
			}
			if (t == go) this.playSound(ModSounds.SLASH, 1.6F, 0.75F);
			if (t >= go && t < go + 6) {
				Vec3 f = this.forward(), step = f.scale(DASH / 6);
				if (this.stopsAt(this.position().add(step))) this.setDeltaMovement(0, this.getDeltaMovement().y, 0);
				else this.setDeltaMovement(step.x, this.getDeltaMovement().y, step.z);
				this.server().sendParticles(DARK, true, false, this.getX(), this.getY() + 1, this.getZ(), 8, 0.2, 0.5, 0.2, 0);
				for (LivingEntity e : Fx.around(this.server(), this.position().add(f.scale(0.8)).add(0, 1, 0), 1.9)) if (!this.cut.contains(e.getId())) this.hit(e);
			}
			if (t == go + 6) this.setDeltaMovement(0, this.getDeltaMovement().y, 0);
			if (t == go + 16) this.finish(6);
		});
		// The combo. He puts the blade away first, which is all the warning there is.
		this.attack("moon", Anim.POUND, 72, 360, 2.5, 14, 30, 2, t -> {
			LivingEntity target = this.getTarget();
			int go = 40;
			if (t == 0) {
				this.cut.clear();
				this.show(SHEATHE, 0);
				this.playSound(ModSounds.SHEATHE, 1.6F, 0.7F);
			}
			if (t == 14 || t == 26) this.playSound(SoundEvents.BELL_BLOCK, 2, t == 14 ? 0.5F : 0.7F);
			if (t < go - 9 && target != null) this.face(target, 12);
			if (t < go) {
				this.getMoveControl().setWait();
				this.setDeltaMovement(0, this.getDeltaMovement().y, 0);
				this.line(1.25, true);
			}
			if (t == go) {
				LivingEntity caught = this.onLine(target);
				if (caught != null && caught.isBlocking() && this.facedBy(caught)) {
					this.parried(caught);
					return;
				}
				if (caught != null && ComboManager.launch(this, caught)) return;
				// Nobody there. He goes the whole way, and has his back to you.
				Vec3 f = this.forward(), to = this.position();
				for (double d = 1; d <= DASH; d++) if (!this.stopsAt(this.position().add(f.scale(d)))) to = this.position().add(f.scale(d));
				this.scatter(this.server());
				Vec3 floor = Fx.ground(this.level(), to);
				this.teleportTo(floor.x, floor.y, floor.z);
				this.playSound(ModSounds.SLASH, 1.6F, 0.7F);
			}
			if (t == go + 30) this.finish(10);
		});
	}

	/** The ring's edge, a wall or the void. */
	private boolean stopsAt(Vec3 p) {
		if (this.center != null && p.subtract(this.center).horizontalDistance() > RING - 0.6) return true;
		return this.overVoid(p) || !this.level().noCollision(this, this.getBoundingBox().move(p.subtract(this.position())).move(0, 1.1, 0));
	}

	/** Red on the ground where he is about to pass. */
	private void line(double width, boolean on) {
		if (!on) return;
		Vec3 f = this.forward(), side = new Vec3(-f.z, 0, f.x);
		for (double d = 1; d < DASH + 1; d += 0.55) for (int s = -1; s <= 1; s += 2) {
			Vec3 at = Fx.ground(this.level(), this.position().add(f.scale(d)).add(side.scale(s * width)));
			this.server().sendParticles(RED, true, false, at.x, at.y + 0.08, at.z, 1, 0, 0, 0, 0);
		}
	}

	private @Nullable LivingEntity onLine(@Nullable LivingEntity target) {
		if (target == null || !target.isAlive()) return null;
		Vec3 f = this.forward(), d = target.position().subtract(this.position());
		double along = d.x * f.x + d.z * f.z, off = Math.abs(d.x * -f.z + d.z * f.x);
		return along > -0.5 && along < DASH + 1 && off < 1.25 + target.getBbWidth() * 0.5 && Math.abs(d.y) < 2.6 && this.hasLineOfSight(target) ? target : null;
	}

	private boolean facedBy(LivingEntity e) {
		Vec3 look = Vec3.directionFromRotation(0, e.getYRot()), to = this.position().subtract(e.position()).multiply(1, 0, 1).normalize();
		return look.dot(to) > 0;
	}

	/** One cut into one creature. True if it drew blood from the one he is here for. */
	private boolean hit(LivingEntity e) {
		if (!Fx.canHurt(this, e) || Fx.sameSide(this, e)) return false;
		this.cut.add(e.getId());
		float before = e.getHealth() + e.getAbsorptionAmount();
		boolean guarded = e.isBlocking() && this.facedBy(e);
		boolean hurt = e.hurtServer(this.server(), this.blow(), this.power(1));
		if (guarded && e.getHealth() + e.getAbsorptionAmount() >= before) {
			this.parried(e);
			return false;
		}
		if (!hurt) return false;
		Fx.fling(e, this.position(), 0.9, 0.3);
		if (e != this.getTarget()) return false;
		this.backOff = this.tickCount + 45;
		return true;
	}

	private void parried(LivingEntity by) {
		this.server().playSound(null, by.getX(), by.getY() + 1, by.getZ(), SoundEvents.ANVIL_LAND, this.getSoundSource(), 0.8F, 1.7F);
		this.server().sendParticles(ParticleTypes.CRIT, true, false, (this.getX() + by.getX()) / 2, by.getY() + 1.2, (this.getZ() + by.getZ()) / 2, 30, 0.2, 0.2, 0.2, 0.5);
		this.setDeltaMovement(this.forward().scale(-0.5));
		this.stun(45);
	}

	@Override
	protected double preferredRange() {
		return 3;
	}

	/** Circles just out of reach, and gives ground after he has hit you. */
	@Override
	protected void approach(ServerLevel level, LivingEntity target) {
		double d = this.gap(target);
		if (this.tickCount % 50 == 0 && this.random.nextInt(2) == 0) this.side = -this.side;
		if (d > 5.5 && this.tickCount >= this.backOff) super.approach(level, target);
		else this.getMoveControl().strafe(this.tickCount < this.backOff || d < 2.4 ? -1 : d > 3.6 ? 0.8F : 0, this.side * 0.9F);
	}

	@Override
	protected int restTicks() {
		int more = Math.max(0, this.backOff - this.tickCount);
		return more + switch (this.phase()) {
			case 1 -> 30;
			case 2 -> 22;
			default -> 14;
		};
	}

	@Override
	protected void onPhase(ServerLevel level, int phase) {
		this.show(this.pick(), 14);
		this.playSound(SoundEvents.BELL_BLOCK, 3, 0.5F);
		level.sendParticles(RED, true, false, this.getX(), this.getY() + 1, this.getZ(), 150, 1.6, 0.8, 1.6, 0);
	}

	// ---- being hit --------------------------------------------------------------------------------
	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
		if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || GleepManager.isButton(source)) return super.hurtServer(level, source, damage);
		if (source.is(StrikeManager.METEOR) || source.is(DamageTypeTags.IS_PROJECTILE) || ComboManager.isWielding(this)) return false;
		// Only one player is in this fight. Their friends, pets and accidents are not.
		if (this.challenger != null && (source.getEntity() == null || !this.challenger.equals(source.getEntity().getUUID()))) return false;
		return super.hurtServer(level, source, damage);
	}

	/** He cuts arrows out of the air. */
	@Override
	public ProjectileDeflection deflection(Projectile projectile) {
		if (this.level() instanceof ServerLevel && this.isAlive()) this.playSound(ModSounds.SLASH, 0.8F, 1.6F);
		return this.isAlive() ? ProjectileDeflection.REVERSE : ProjectileDeflection.NONE;
	}

	@Override
	public void die(DamageSource source) {
		super.die(source);
		if (!(this.level() instanceof ServerLevel) || this.challenger == null || this.over) return;
		this.over = true;
		ServerPlayer p = this.challenger();
		Duels.leave(this.challenger, this);
		if (p == null || !p.isAlive()) return;
		boolean whole = Duels.award(p);
		p.connection.send(new ClientboundSetTitlesAnimationPacket(10, 60, 20));
		p.connection.send(new ClientboundSetSubtitleTextPacket(Component.translatable(whole ? "message.extinction.duel_won" : "message.extinction.duel_no_blade").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC)));
		p.connection.send(new ClientboundSetTitleTextPacket((whole ? Component.translatable("item.extinction.bloodmoon") : Component.empty()).withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD)));
	}

	@Override
	protected void tickDeath() {
		this.deathTime++;
		if (!(this.level() instanceof ServerLevel level)) return;
		if (this.deathTime > 24) level.sendParticles(RED, true, false, this.getX(), this.getY() + 0.7, this.getZ(), 5, 0.3, 0.5, 0.3, 0);
		if (this.deathTime >= 70 && !this.isRemoved()) {
			this.scatter(level);
			this.remove(RemovalReason.KILLED);
		}
	}

	@Override
	public void remove(RemovalReason reason) {
		super.remove(reason);
		if (this.challenger != null) Duels.leave(this.challenger, this);
	}

	// ---- a person, not a dinosaur ------------------------------------------------------------------
	@Override
	protected void roar(ServerLevel level) {
		level.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.BELL_BLOCK, this.getSoundSource(), 3, 0.5F);
	}

	@Override
	protected SoundEvent roarSound() {
		return ModSounds.SEVER;
	}

	@Override
	protected @Nullable SoundEvent getAmbientSound() {
		return null;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.PLAYER_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.PLAYER_DEATH;
	}

	@Override
	protected float getSoundVolume() {
		return 1;
	}

	@Override
	public float getVoicePitch() {
		return 0.75F + this.random.nextFloat() * 0.1F;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
		this.playSound(state.getSoundType().getStepSound(), 0.15F, 1);
	}
}
