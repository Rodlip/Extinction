package dev.extinction;

import dev.extinction.entity.boss.BossDino;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;

/** Offer a totem here to wake its boss. */
public class PrimevalAltarBlock extends Block {
	public PrimevalAltarBlock(BlockBehaviour.Properties properties) {
		super(properties);
	}

	private static EntityType<? extends BossDino> bossFor(ItemStack stack) {
		if (stack.is(ModItems.BROOD_TOTEM)) return ModEntities.BROODMOTHER;
		if (stack.is(ModItems.TITAN_TOTEM)) return ModEntities.STONEHIDE;
		if (stack.is(ModItems.STORM_TOTEM)) return ModEntities.SKYTYRANT;
		if (stack.is(ModItems.EXTINCTION_TOTEM)) return ModEntities.OMEGA_REX;
		return null;
	}

	@Override
	protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
		EntityType<? extends BossDino> type = bossFor(stack);
		if (type == null) return InteractionResult.TRY_WITH_EMPTY_HAND;
		if (!(level instanceof ServerLevel server)) return InteractionResult.SUCCESS;
		String problem = null;
		if (level.getDifficulty() == Difficulty.PEACEFUL) problem = "message.extinction.peaceful";
		else if (!level.getEntitiesOfClass(BossDino.class, new AABB(pos).inflate(96)).isEmpty()) problem = "message.extinction.boss_alive";
		else {
			for (int y = 1; y <= 9 && problem == null; y++) if (!level.getBlockState(pos.above(y)).isAir()) problem = "message.extinction.no_room";
		}
		if (problem != null) {
			player.sendOverlayMessage(Component.translatable(problem));
			return InteractionResult.FAIL;
		}
		BossDino boss = type.create(server, EntitySpawnReason.TRIGGERED);
		if (boss == null) return InteractionResult.FAIL;
		boss.snapTo(pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, player.getYRot() + 180, 0);
		boss.bindTo(server, pos);
		boss.beginSummon();
		server.addFreshEntity(boss);
		stack.consume(1, player);
		server.playSound(null, pos, ModSounds.SUMMON, SoundSource.HOSTILE, 4.0F, 1.0F);
		server.sendParticles(ParticleTypes.EXPLOSION_EMITTER, pos.getX() + 0.5, pos.getY() + 1.5, pos.getZ() + 0.5, 1, 0, 0, 0, 0);
		return InteractionResult.SUCCESS;
	}

	@Override
	public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
		if (random.nextInt(3) == 0) level.addParticle(ParticleTypes.FLAME, pos.getX() + random.nextDouble(), pos.getY() + 1.05, pos.getZ() + random.nextDouble(), 0, 0.02, 0);
	}
}
