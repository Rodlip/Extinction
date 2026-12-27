package dev.extinction.entity;

import dev.extinction.ModEntities;
import dev.extinction.ModSounds;
import dev.extinction.entity.boss.BossDino;
import dev.extinction.gear.DinoSaddle;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PlayerRideableJumping;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.FollowOwnerGoal;
import net.minecraft.world.entity.ai.goal.FollowParentGoal;
import net.minecraft.world.entity.ai.goal.LeapAtTargetGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RangedAttackGoal;
import net.minecraft.world.entity.ai.goal.SitWhenOrderedToGoal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomFlyingGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NonTameRandomTargetGoal;
import net.minecraft.world.entity.ai.goal.target.OwnerHurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.OwnerHurtTargetGoal;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Every non-boss dinosaur. Behaviour comes from its {@link Species}. */
public class Dino extends TamableAnimal implements AnimHost, PlayerRideableJumping, RangedAttackMob {
	private static final EntityDataAccessor<Integer> DATA_ANIM = SynchedEntityData.defineId(Dino.class, EntityDataSerializers.INT);
	private int animStart, animTicks, mountCooldown, meals;
	/** Dodos only: what the owner last hit, and what they hit since. */
	private @Nullable LivingEntity prey, nextPrey;

	public Dino(EntityType<? extends Dino> type, Level level) {
		super(type, level);
		this.xpReward = this.species().mood == Species.Mood.HUNTER ? 8 : 4;
		if (this.flies()) this.moveControl = new FlyingMoveControl<>(this, 20, false);
	}

	public Species species() {
		return ModEntities.speciesOf(this.getType());
	}

	private boolean flies() {
		return this.species() == Species.PTERANODON;
	}

	private boolean isHuge() {
		return this.getBbWidth() > 2.5F;
	}

	public static AttributeSupplier.Builder attributes(Species s) {
		return Animal.createAnimalAttributes().add(Attributes.MAX_HEALTH, s.health).add(Attributes.ATTACK_DAMAGE, s.damage).add(Attributes.MOVEMENT_SPEED, s.speed)
			.add(Attributes.KNOCKBACK_RESISTANCE, s.sturdiness).add(Attributes.FOLLOW_RANGE, s.mood == Species.Mood.HUNTER ? 32 : 20).add(Attributes.STEP_HEIGHT, s.health > 50 ? 1.5 : 1.0)
			.add(Attributes.FLYING_SPEED, 0.5).add(Attributes.ATTACK_KNOCKBACK, s.damage / 9);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
		super.defineSynchedData(data);
		data.define(DATA_ANIM, 0);
	}

	@Override
	protected void registerGoals() {
		Species s = this.species();
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(1, new SitWhenOrderedToGoal(this));
		if (s.mood == Species.Mood.SHY) this.goalSelector.addGoal(2, new PanicGoal(this, 1.4));
		if (s == Species.VELOCIRAPTOR) this.goalSelector.addGoal(3, new LeapAtTargetGoal(this, 0.42F));
		if (s == Species.DILOPHOSAURUS) this.goalSelector.addGoal(4, new RangedAttackGoal(this, 1.1, 35, 55, 14));
		else if (s != Species.PTERANODON) this.goalSelector.addGoal(4, new MeleeAttackGoal(this, s == Species.TYRANNOSAURUS ? 1.15 : 1.3, true));
		this.goalSelector.addGoal(5, new BreedGoal(this, 1.0));
		this.goalSelector.addGoal(6, new FollowOwnerGoal(this, 1.2, 14, 5));
		if (s.mood != Species.Mood.HUNTER) this.goalSelector.addGoal(7, new TemptGoal(this, 1.1, this::isFood, false));
		this.goalSelector.addGoal(8, new FollowParentGoal(this, 1.1));
		this.goalSelector.addGoal(9, s == Species.PTERANODON ? new WaterAvoidingRandomFlyingGoal(this, 1.0) : new WaterAvoidingRandomStrollGoal(this, 0.8));
		this.goalSelector.addGoal(10, new LookAtPlayerGoal(this, Player.class, 10));
		this.goalSelector.addGoal(11, new RandomLookAroundGoal(this));

		this.targetSelector.addGoal(1, new OwnerHurtByTargetGoal(this));
		this.targetSelector.addGoal(2, new OwnerHurtTargetGoal(this));
		if (s.mood != Species.Mood.SHY) this.targetSelector.addGoal(3, new HurtByTargetGoal(this).setAlertOthers());
		if (s.mood == Species.Mood.HUNTER) {
			this.targetSelector.addGoal(4, new NonTameRandomTargetGoal<>(this, Player.class, true, null));
			this.targetSelector.addGoal(5, new NonTameRandomTargetGoal<>(this, Animal.class, true, (target, level) -> !(target instanceof Dino d) || d.species() == Species.DODO && !d.isTame() || this.species() == Species.TYRANNOSAURUS && d.species() != Species.TYRANNOSAURUS && d.species() != Species.BRACHIOSAURUS));
		}
	}

	@Override
	protected PathNavigation createNavigation(Level level) {
		return ModEntities.speciesOf(this.getType()) == Species.PTERANODON ? new FlyingPathNavigation(this, level) : super.createNavigation(level);
	}

	// ---- animation -------------------------------------------------------------------------
	public void play(Anim anim, int ticks) {
		this.entityData.set(DATA_ANIM, Anim.pack(anim, this.entityData.get(DATA_ANIM)));
		this.animTicks = ticks;
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> accessor) {
		super.onSyncedDataUpdated(accessor);
		if (DATA_ANIM.equals(accessor)) this.animStart = this.tickCount;
	}

	@Override
	public Anim currentAnim() {
		return Anim.unpack(this.entityData.get(DATA_ANIM));
	}

	@Override
	public int animStart() {
		return this.animStart;
	}

	@Override
	public boolean isAirborne() {
		return this.flies() && !this.onGround();
	}

	@Override
	public boolean isResting() {
		return this.isInSittingPose();
	}

	@Override
	public void aiStep() {
		super.aiStep();
		if (this.mountCooldown > 0) this.mountCooldown--;
		if (!this.level().isClientSide()) {
			if (this.animTicks > 0 && --this.animTicks == 0) this.play(Anim.NONE, 0);
			if (this.flies() && !this.onGround() && this.getDeltaMovement().y < 0 && !this.isNoGravity()) this.setDeltaMovement(this.getDeltaMovement().multiply(1, 0.6, 1));
		}
		if (this.flies()) this.resetFallDistance();
	}

	// ---- combat ----------------------------------------------------------------------------
	@Override
	public boolean doHurtTarget(ServerLevel level, Entity target) {
		boolean tail = this.species() == Species.STEGOSAURUS || this.species() == Species.BRACHIOSAURUS;
		this.play(tail ? Anim.TAIL : this.species() == Species.TRICERATOPS ? Anim.CHARGE : Anim.BITE, 14);
		if (this.species() == Species.DODO && target instanceof LivingEntity victim && !(victim instanceof Player) && !(victim instanceof BossDino)) {
			// Hit immunity would make a flock peck no harder than a single dodo.
			int immunity = victim.damageCooldownTime;
			victim.damageCooldownTime = 0;
			boolean hit = super.doHurtTarget(level, target);
			victim.damageCooldownTime = immunity;
			return hit;
		}
		return super.doHurtTarget(level, target);
	}

	@Override
	public void performRangedAttack(LivingEntity target, float power) {
		if (!(this.level() instanceof ServerLevel level)) return;
		this.play(Anim.SPIT, 14);
		Venom venom = new Venom(ModEntities.VENOM, level);
		venom.launch(this, target.getEyePosition().add(target.getDeltaMovement().scale(6)), (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE));
		level.addFreshEntity(venom);
		this.playSound(ModSounds.VENOM_SPIT, 1.0F, 0.9F + this.random.nextFloat() * 0.2F);
	}

	// ---- dodo loyalty: whatever the owner hurts, by any means, gets hunted until it is dead -------
	public static void initLoyalty() {
		ServerLivingEntityEvents.AFTER_DAMAGE.register((victim, source, dealt, taken, blocked) -> {
			if (!(source.getEntity() instanceof ServerPlayer owner) || victim == owner || !victim.isAlive()) return;
			for (Dino dodo : owner.level().getEntitiesOfClass(Dino.class, owner.getBoundingBox().inflate(32), d -> d.species() == Species.DODO && d.isTame() && d.isOwnedBy(owner))) dodo.hunt(owner, victim);
		});
	}

	private void hunt(ServerPlayer owner, LivingEntity victim) {
		// Never pets, never players the owner may not fight.
		if (this.isOrderedToSit() || this.isBaby() || victim == this || !Fx.canHurt(owner, victim)) return;
		if (this.isHuntable(this.prey)) {
			if (victim != this.prey) this.nextPrey = victim;
			return;
		}
		this.prey = victim;
		super.setTarget(victim);
		this.playSound(this.species().voice, 1.0F, 1.2F);
	}

	/** Gives up only if the prey is gone, or so far off that chasing it would lose the owner. */
	private boolean isHuntable(@Nullable LivingEntity e) {
		LivingEntity owner = this.getOwner();
		return e != null && e.isAlive() && !e.isRemoved() && e.level() == this.level() && !(e instanceof Player p && (p.isCreative() || p.isSpectator()))
			&& (owner == null || owner.level() == this.level() && owner.distanceToSqr(e) < 64 * 64);
	}

	/** Dodos saved before they were toned down keep their old numbers otherwise. */
	@Override
	protected void readAdditionalSaveData(net.minecraft.world.level.storage.ValueInput input) {
		super.readAdditionalSaveData(input);
		if (this.species() != Species.DODO) return;
		var damage = this.getAttribute(Attributes.ATTACK_DAMAGE);
		var speed = this.getAttribute(Attributes.MOVEMENT_SPEED);
		if (damage.getBaseValue() == 4) damage.setBaseValue(this.species().damage);
		if (speed.getBaseValue() == 0.33) speed.setBaseValue(this.species().speed);
	}

	private void callOff() {
		this.prey = this.nextPrey = null;
		super.setTarget(null);
	}

	@Override
	public void setOrderedToSit(boolean sit) {
		super.setOrderedToSit(sit);
		if (sit && !this.level().isClientSide()) this.callOff();
	}

	@Override
	protected void customServerAiStep(ServerLevel level) {
		super.customServerAiStep(level);
		if (this.prey == null) return;
		if (!this.isHuntable(this.prey)) {
			this.prey = this.isHuntable(this.nextPrey) ? this.nextPrey : null;
			this.nextPrey = null;
		}
		if (this.getTarget() != this.prey) super.setTarget(this.prey);
	}

	@Override
	public void setTarget(@Nullable LivingEntity target) {
		// Locked on: being hit by something else is not a reason to let go.
		if (this.prey != null && target != this.prey && this.isHuntable(this.prey)) return;
		if (target != null && this.getTarget() == null && !this.level().isClientSide() && this.species().mood == Species.Mood.HUNTER && this.currentAnim() == Anim.NONE) {
			boolean rex = this.species() == Species.TYRANNOSAURUS;
			if (rex || this.random.nextInt(3) == 0) {
				this.play(Anim.ROAR, rex ? 36 : 20);
				this.playSound(rex ? ModSounds.REX_ROAR : ModSounds.RAPTOR_SCREECH, rex ? 3.0F : 1.2F, 0.95F + this.random.nextFloat() * 0.1F);
			}
		}
		super.setTarget(target);
	}

	// ---- taming and riding -------------------------------------------------------------------
	@Override
	public boolean isFood(ItemStack stack) {
		return stack.is(this.species().food);
	}

	@Override
	public InteractionResult mobInteract(Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (stack.getItem() instanceof DinoSaddle) {
			if (!this.level().isClientSide()) this.trySaddle(player, stack);
			return InteractionResult.SUCCESS;
		}
		if (this.isTame()) {
			if (this.isFood(stack) && this.getHealth() < this.getMaxHealth()) {
				if (!this.level().isClientSide()) {
					stack.consume(1, player);
					this.heal(this.getMaxHealth() * 0.15F);
				}
				return InteractionResult.SUCCESS;
			}
			InteractionResult result = super.mobInteract(player, hand);
			if (result.consumesAction() || !this.isOwnedBy(player) || hand != InteractionHand.MAIN_HAND) return result;
			if (!this.level().isClientSide()) {
				if (player.isSecondaryUseActive() || this.isBaby() || !this.species().rideable()) {
					this.setOrderedToSit(!this.isOrderedToSit());
					this.navigation.stop();
					this.setTarget(null);
				} else if (!this.isSaddled()) {
					player.sendOverlayMessage(Component.translatable("message.extinction.needs_saddle", Component.translatable("item.extinction." + this.species().id + "_saddle")));
				} else {
					this.setOrderedToSit(false);
					this.setInSittingPose(false);
					player.startRiding(this);
				}
			}
			return InteractionResult.SUCCESS;
		}
		if (this.isFood(stack)) {
			if (!this.level().isClientSide()) {
				stack.consume(1, player);
				// Every meal helps the next one along, and a badly hurt animal gives in twice as easily.
				float chance = this.species().tameChance * (1 + 0.25F * this.meals++);
				if (this.getHealth() <= this.getMaxHealth() * 0.4F) chance *= 2;
				if (this.random.nextFloat() < chance) {
					this.tame(player);
					this.navigation.stop();
					this.setTarget(null);
					this.heal(this.getMaxHealth());
					this.level().broadcastEntityEvent(this, (byte) 7);
					player.sendOverlayMessage(Component.translatable("message.extinction.tamed", this.getDisplayName()));
				} else this.level().broadcastEntityEvent(this, (byte) 6);
			}
			return InteractionResult.SUCCESS;
		}
		return InteractionResult.PASS;
	}

	private void trySaddle(Player player, ItemStack stack) {
		String problem = !this.isTame() || !this.isOwnedBy(player) || this.isBaby() ? "message.extinction.saddle_untamed"
			: this.isSaddled() || !this.isEquippableInSlot(stack, EquipmentSlot.SADDLE) ? "message.extinction.saddle_misfit" : null;
		if (problem != null) {
			player.sendOverlayMessage(Component.translatable(problem));
			return;
		}
		// Comes back when the dinosaur dies, or with shears.
		this.setItemSlotAndDropWhenKilled(EquipmentSlot.SADDLE, stack.copyWithCount(1));
		stack.consume(1, player);
		this.setPersistenceRequired();
	}

	@Override
	public boolean canUseSlot(EquipmentSlot slot) {
		return slot == EquipmentSlot.SADDLE ? this.isAlive() && this.isTame() && !this.isBaby() : super.canUseSlot(slot);
	}

	@Override
	protected boolean canShearEquipment(Player player) {
		return super.canShearEquipment(player) && this.isOwnedBy(player);
	}

	@Override
	public @Nullable LivingEntity getControllingPassenger() {
		return this.isTame() && this.isSaddled() && this.getFirstPassenger() instanceof Player player && this.isOwnedBy(player) ? player : null;
	}

	@Override
	protected Vec3 getRiddenInput(Player rider, Vec3 input) {
		if (!this.flies()) return new Vec3(rider.xxa * 0.4F, 0, rider.zza > 0 ? rider.zza : rider.zza * 0.3F);
		double forward = 0, up = 0;
		if (rider.zza != 0) {
			forward = Mth.cos(rider.getXRot() * Mth.DEG_TO_RAD);
			up = -Mth.sin(rider.getXRot() * Mth.DEG_TO_RAD);
			if (rider.zza < 0) {
				forward *= -0.4;
				up *= -0.4;
			}
		}
		if (rider.isJumping()) up += 0.6;
		return new Vec3(rider.xxa * 0.4, up, forward);
	}

	@Override
	protected void tickRidden(Player rider, Vec3 input) {
		super.tickRidden(rider, input);
		float turn = this.isHuge() ? 0.16F : 0.4F;
		this.setRot(this.getYRot() + Mth.wrapDegrees(rider.getYRot() - this.getYRot()) * turn, rider.getXRot() * 0.5F);
		this.yRotO = this.yBodyRot = this.yHeadRot = this.getYRot();
	}

	@Override
	protected float getRiddenSpeed(Player rider) {
		return (float) this.getAttributeValue(Attributes.MOVEMENT_SPEED) * (rider.isSprinting() ? 1.1F : 0.8F);
	}

	@Override
	public void travel(Vec3 input) {
		if (this.flies() && this.getControllingPassenger() instanceof Player) {
			this.setNoGravity(true);
			if (this.isLocalInstanceAuthoritative()) this.travelFlying(input, 0.09F, 0.05F, 0.11F);
			return;
		}
		super.travel(input);
	}

	@Override
	protected void removePassenger(Entity passenger) {
		super.removePassenger(passenger);
		this.setNoGravity(false);
	}

	/** Space while riding attacks (fliers climb instead). */
	@Override
	public void onPlayerJump(int power) {}

	@Override
	public boolean canJump() {
		return this.isTame() && this.isSaddled() && !this.flies();
	}

	@Override
	public int getJumpCooldown() {
		return this.mountCooldown;
	}

	@Override
	public void handleStartJump(int power) {
		if (this.mountCooldown > 0 || !(this.level() instanceof ServerLevel level) || !(this.getControllingPassenger() instanceof Player rider)) return;
		this.mountCooldown = 25;
		Species s = this.species();
		this.play(s == Species.TRICERATOPS ? Anim.CHARGE : s == Species.STEGOSAURUS ? Anim.TAIL : s == Species.BRACHIOSAURUS ? Anim.STOMP : Anim.BITE, 14);
		Vec3 look = Vec3.directionFromRotation(0, this.getYRot());
		double reach = this.getBbWidth() * 0.8 + 2;
		float damage = (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE) * (0.8F + Math.min(power, 100) / 100F);
		for (LivingEntity e : Fx.around(level, this.position().add(look.scale(reach)).add(0, this.getBbHeight() * 0.3, 0), reach)) {
			if (e != this && Fx.canHurt(rider, e) && e.hurtServer(level, level.damageSources().mobAttack(this), damage)) Fx.fling(e, this.position(), 0.9, 0.4);
		}
		level.sendParticles(ParticleTypes.SWEEP_ATTACK, this.getX() + look.x * reach, this.getY(0.5), this.getZ() + look.z * reach, 4, 0.8, 0.4, 0.8, 0);
		this.playSound(s.voice, 1.4F, s.voicePitch * 1.1F);
	}

	@Override
	public void handleStopJump() {}

	@Override
	public @Nullable AgeableMob getBreedOffspring(ServerLevel level, AgeableMob partner) {
		AgeableMob baby = (AgeableMob) this.getType().create(level, EntitySpawnReason.BREEDING);
		if (baby instanceof Dino d && this.isTame()) {
			d.setOwnerReference(this.getOwnerReference());
			d.setTame(true, true);
		}
		return baby;
	}

	// ---- world -----------------------------------------------------------------------------
	public static boolean checkHunterSpawn(EntityType<Dino> type, ServerLevelAccessor level, EntitySpawnReason reason, BlockPos pos, RandomSource random) {
		if (EntitySpawnReason.isSpawner(reason)) return true;
		// Hunters roam in daylight, when nothing else competes for the mob cap, so keep them rare.
		if (random.nextInt(level.getRawBrightness(pos, 0) > 7 ? 40 : 4) != 0 || !level.canSeeSky(pos)) return false;
		return Mob.checkMobSpawnRules(type, level, reason, pos, random) && level.getEntitiesOfClass(Dino.class, new AABB(pos).inflate(56), d -> d.species().mood == Species.Mood.HUNTER).size() < 6;
	}

	@Override
	public boolean removeWhenFarAway(double distance) {
		return this.species().mood == Species.Mood.HUNTER && !this.isTame() && !this.hasCustomName();
	}

	@Override
	public int getMaxSpawnClusterSize() {
		return this.species() == Species.VELOCIRAPTOR ? 5 : 3;
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return this.species() == Species.TYRANNOSAURUS ? ModSounds.DINO_GRUNT : this.species().voice;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return ModSounds.DINO_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return ModSounds.DINO_DEATH;
	}

	@Override
	public float getVoicePitch() {
		return (this.species() == Species.TYRANNOSAURUS ? 0.6F : this.species().voicePitch) * super.getVoicePitch();
	}

	@Override
	public int getAmbientSoundInterval() {
		return 220;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
		if (this.isHuge()) this.playSound(ModSounds.STOMP, 0.7F, this.species() == Species.TYRANNOSAURUS ? 1.0F : 0.8F);
		else super.playStepSound(pos, state);
	}
}
