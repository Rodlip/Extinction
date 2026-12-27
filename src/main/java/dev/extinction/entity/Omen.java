package dev.extinction.entity;

import dev.extinction.ModSounds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** What the Last Dawn asks of the players: an anchor to break, or a rune to stand on. Lives only as long as the giant keeps it. */
public class Omen extends Entity {
	private static final EntityDataAccessor<Boolean> DATA_RUNE = SynchedEntityData.defineId(Omen.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Integer> DATA_LEFT = SynchedEntityData.defineId(Omen.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Float> DATA_FILL = SynchedEntityData.defineId(Omen.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Boolean> DATA_HELD = SynchedEntityData.defineId(Omen.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Integer> DATA_TOUGHNESS = SynchedEntityData.defineId(Omen.class, EntityDataSerializers.INT);
	private int kept, lastHit = -100;

	public Omen(EntityType<? extends Omen> type, Level level) {
		super(type, level);
		this.setNoGravity(true);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
		data.define(DATA_RUNE, false);
		data.define(DATA_LEFT, 1);
		data.define(DATA_TOUGHNESS, 1);
		data.define(DATA_FILL, 0F);
		data.define(DATA_HELD, false);
	}

	public boolean isRune() {
		return this.entityData.get(DATA_RUNE);
	}

	public void setRune() {
		this.entityData.set(DATA_RUNE, true);
	}

	/** Hits an anchor takes in all. */
	public int toughness() {
		return this.entityData.get(DATA_TOUGHNESS);
	}

	public void setToughness(int hits) {
		this.entityData.set(DATA_TOUGHNESS, hits);
		this.entityData.set(DATA_LEFT, hits);
	}

	/** Hits an anchor still takes. */
	public int left() {
		return this.entityData.get(DATA_LEFT);
	}

	/** How charged a rune is, 0 to 1. */
	public float fill() {
		return this.entityData.get(DATA_FILL);
	}

	public boolean isHeld() {
		return this.entityData.get(DATA_HELD);
	}

	public void charge(float fill, boolean held) {
		this.entityData.set(DATA_FILL, fill);
		this.entityData.set(DATA_HELD, held);
	}

	/** The giant calls this every tick; without him it fades. */
	public void keep() {
		this.kept = this.tickCount;
	}

	@Override
	public void tick() {
		super.tick();
		if (!this.level().isClientSide() && this.tickCount - this.kept > 20) this.discard();
	}

	@Override
	public boolean isPickable() {
		return !this.isRune() && !this.isRemoved();
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
		// Any player's hit counts the same, with any weapon, but not faster than two a second.
		if (this.isRune() || this.isRemoved() || !(source.getEntity() instanceof ServerPlayer) || this.tickCount - this.lastHit < 10) return false;
		this.lastHit = this.tickCount;
		int left = this.left() - 1;
		this.entityData.set(DATA_LEFT, left);
		double y = this.getY(0.5);
		level.sendParticles(ParticleTypes.LAVA, true, false, this.getX(), y, this.getZ(), left > 0 ? 8 : 50, 0.5, 0.6, 0.5, 0);
		level.playSound(null, this.getX(), y, this.getZ(), SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 1.5F, 1.8F - 0.9F * left / this.toughness());
		if (left <= 0) {
			level.sendParticles(ParticleTypes.EXPLOSION, true, false, this.getX(), y, this.getZ(), 6, 0.8, 0.8, 0.8, 0);
			level.playSound(null, this.getX(), y, this.getZ(), ModSounds.SLAM, SoundSource.HOSTILE, 3, 1.6F);
			this.discard();
		}
		return true;
	}

	@Override
	protected void readAdditionalSaveData(ValueInput in) {}

	@Override
	protected void addAdditionalSaveData(ValueOutput out) {}
}
