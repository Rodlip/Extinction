package dev.extinction.gear;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import dev.extinction.ModEntities;
import dev.extinction.ModSounds;
import dev.extinction.entity.Boulder;
import dev.extinction.entity.Fx;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Swords whose right-click ability grows with the tier. */
public class AbilitySword extends LoreItem {
	private final Tier tier;

	public AbilitySword(Tier tier, Properties properties) {
		super(properties, "tooltip.extinction." + tier.id + "_sword");
		this.tier = tier;
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (this.tier == Tier.CRETACITE) {
			// Runs on both sides: movement belongs to the client, damage to the server.
			Vec3 look = player.getLookAngle();
			player.setDeltaMovement(look.x * 1.7, Math.max(0.35, look.y * 1.1 + 0.3), look.z * 1.7);
			player.resetFallDistance();
		}
		if (level instanceof ServerLevel server) {
			if (!this.cast(server, player, stack)) return InteractionResult.FAIL;
			server.playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.ABILITY, SoundSource.PLAYERS, 1.0F, 1.3F - this.tier.ordinal() * 0.15F);
			stack.hurtAndBreak(4, player, hand.asEquipmentSlot());
			player.getCooldowns().addCooldown(stack, switch (this.tier) {
				case AMBER -> 240;
				case CRETACITE -> 70;
				case PYROLITE -> 140;
				case IRIDIUM -> 200;
			});
		}
		return InteractionResult.SUCCESS;
	}

	/** A blow with everything the sword is enchanted with: Sharpness and its kin, Fire Aspect, Knockback effects. */
	public static boolean strike(ServerLevel level, LivingEntity target, DamageSource source, ItemStack sword, float power) {
		if (!target.hurtServer(level, source, EnchantmentHelper.modifyDamage(level, sword, target, source, power))) return false;
		EnchantmentHelper.doPostAttackEffectsWithItemSource(level, target, source, sword);
		return true;
	}

	private boolean cast(ServerLevel level, Player player, ItemStack sword) {
		DamageSource source = level.damageSources().playerAttack(player);
		float power = this.tier == Tier.AMBER ? 4 : 6 + 5 * this.tier.ordinal();
		switch (this.tier) {
			case AMBER -> {
				HitResult hit = ProjectileUtil.getHitResultOnViewVector(player, e -> e instanceof LivingEntity && e.isAlive() && Fx.canHurt(player, e), 14);
				if (!(hit instanceof EntityHitResult entityHit) || !(entityHit.getEntity() instanceof LivingEntity target)) return false;
				strike(level, target, source, sword, power);
				target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 50, 9), player);
				target.addEffect(new MobEffectInstance(MobEffects.GLOWING, 50), player);
				level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.HONEY_BLOCK.defaultBlockState()), target.getX(), target.getY(0.5), target.getZ(), 80, target.getBbWidth() * 0.5, target.getBbHeight() * 0.4, target.getBbWidth() * 0.5, 0.05);
			}
			case CRETACITE -> {
				Vec3 look = player.getLookAngle();
				Vec3 center = player.position().add(look.x * 3.5, 1, look.z * 3.5);
				for (LivingEntity e : Fx.around(level, center, 3.8)) if (Fx.canHurt(player, e) && strike(level, e, source, sword, power)) Fx.fling(e, center, 0.6, 0.27);
				level.sendParticles(ParticleTypes.SWEEP_ATTACK, center.x, center.y, center.z, 8, 1.5, 0.6, 1.5, 0);
			}
			case PYROLITE -> {
				Vec3 dir = new Vec3(player.getLookAngle().x, 0, player.getLookAngle().z).normalize();
				for (int i = 2; i <= 14; i += 2) {
					Vec3 p = Fx.ground(level, player.position().add(dir.scale(i)));
					level.sendParticles(ParticleTypes.LAVA, p.x, p.y + 0.2, p.z, 6, 0.6, 0.1, 0.6, 0);
					level.sendParticles(ParticleTypes.FLAME, p.x, p.y + 0.6, p.z, 26, 0.5, 0.9, 0.5, 0.06);
					for (LivingEntity e : Fx.around(level, p, 2.2)) {
						if (e != player && Fx.canHurt(player, e) && strike(level, e, source, sword, power)) e.igniteForSeconds(6);
					}
				}
				level.playSound(null, player.blockPosition(), ModSounds.SLAM, SoundSource.PLAYERS, 0.8F, 1.3F);
			}
			case IRIDIUM -> {
				HitResult hit = ProjectileUtil.getHitResultOnViewVector(player, e -> e instanceof LivingEntity && e.isAlive() && Fx.canHurt(player, e), 48);
				if (hit.getType() == HitResult.Type.MISS) return false;
				Boulder star = new Boulder(ModEntities.BOULDER, level);
				star.setup(player, hit.getLocation().add(player.getLookAngle().x * -10, 26, player.getLookAngle().z * -10), hit.getLocation(), 1.7, power + 6, 4.5F);
				star.setWeapon(sword);
				level.addFreshEntity(star);
				Fx.ring(level, ParticleTypes.END_ROD, hit.getLocation(), 4.5, 40);
			}
		}
		return true;
	}
}
