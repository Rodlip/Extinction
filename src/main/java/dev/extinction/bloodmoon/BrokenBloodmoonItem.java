package dev.extinction.bloodmoon;

import com.mojang.serialization.Codec;
import dev.extinction.Extinction;
import dev.extinction.ModEntities;
import dev.extinction.ModItems;
import dev.extinction.ModSounds;
import java.util.List;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceCondition;

/** Bloodmoon as it is found: snapped, dry, and hungry. Four titans fill it; then its last owner wants it back. */
public class BrokenBloodmoonItem extends Item {
	/** Per End City chest. */
	public static final float CHANCE = 0.05F;
	/** One bit for every titan it has tasted. */
	public static final DataComponentType<Integer> BLOOD = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, Extinction.id("blood"),
		DataComponentType.<Integer>builder().persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT).build());
	/** No longer used: the whole server shares one duel a night, see LastDuel. Kept so that blades from 1.1.1 and older still load. */
	public static final DataComponentType<Long> DUELED = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, Extinction.id("dueled"),
		DataComponentType.<Long>builder().persistent(Codec.LONG).networkSynchronized(ByteBufCodecs.VAR_LONG).build());

	public BrokenBloodmoonItem(Properties properties) {
		super(properties);
	}

	public static List<EntityType<?>> meals() {
		return List.of(ModEntities.BROODMOTHER, ModEntities.STONEHIDE, ModEntities.SKYTYRANT, ModEntities.RED_GIANT);
	}

	public static int fed(ItemStack stack) {
		return Integer.bitCount(stack.getOrDefault(BLOOD, 0));
	}

	public static boolean isFull(ItemStack stack) {
		return stack.is(ModItems.BROKEN_BLOODMOON) && fed(stack) >= meals().size();
	}

	/** Returns false if it has had this one before, or does not care for it. */
	public static boolean feed(ItemStack stack, EntityType<?> type) {
		int i = meals().indexOf(type), blood = stack.getOrDefault(BLOOD, 0);
		if (i < 0 || (blood & 1 << i) != 0) return false;
		stack.set(BLOOD, blood | 1 << i);
		// What the item model goes by.
		stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of((float) fed(stack)), List.of(), List.of(), List.of()));
		return true;
	}

	public static void init() {
		LootTableEvents.MODIFY.register((key, table, source, registries) -> {
			if (key.equals(BuiltInLootTables.END_CITY_TREASURE)) table.withPool(LootPool.lootPool().add(LootItem.lootTableItem(ModItems.BROKEN_BLOODMOON)).when(LootItemRandomChanceCondition.randomChance(CHANCE)));
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((dead, source) -> {
			// The blade itself has to land the last blow: no meteors, no arrows, no pets.
			if (!source.is(DamageTypes.PLAYER_ATTACK) || !(source.getEntity() instanceof ServerPlayer player)) return;
			ItemStack weapon = player.getMainHandItem();
			if (weapon.is(ModItems.BLOODMOON)) ComboManager.quicken(player, weapon);
			else if (weapon.is(ModItems.BROKEN_BLOODMOON) && feed(weapon, dead.getType())) {
				int fed = fed(weapon), all = meals().size();
				player.sendOverlayMessage(Component.translatable(fed < all ? "message.extinction.blade_fed" : "message.extinction.blade_full", fed, all).withStyle(ChatFormatting.DARK_RED));
				player.level().playSound(null, player.getX(), player.getY() + 1, player.getZ(), ModSounds.SEVER, SoundSource.PLAYERS, 1.5F, 0.7F);
				player.level().sendParticles(new DustParticleOptions(0x8E0410, 1.5F), player.getX(), player.getY() + 1, player.getZ(), 60, 0.5, 0.6, 0.5, 0);
			}
		});
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
		if (!(player instanceof ServerPlayer challenger)) return InteractionResult.CONSUME;
		String problem = Duels.begin(challenger, challenger.getItemInHand(hand));
		if (problem == null) return InteractionResult.CONSUME;
		challenger.sendOverlayMessage(Component.translatable(problem).withStyle(ChatFormatting.RED));
		return InteractionResult.FAIL;
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> out, TooltipFlag flag) {
		out.accept(Component.translatable("tooltip.extinction.broken_bloodmoon.1").withStyle(ChatFormatting.DARK_RED, ChatFormatting.ITALIC));
		if (isFull(stack)) {
			out.accept(Component.translatable("tooltip.extinction.broken_bloodmoon.full").withStyle(ChatFormatting.RED));
			return;
		}
		out.accept(Component.translatable("tooltip.extinction.broken_bloodmoon.2").withStyle(ChatFormatting.GRAY));
		int blood = stack.getOrDefault(BLOOD, 0);
		for (int i = 0; i < meals().size(); i++) {
			boolean had = (blood & 1 << i) != 0;
			out.accept(Component.literal(had ? " \u2714 " : " \u2022 ").append(meals().get(i).getDescription()).withStyle(had ? ChatFormatting.RED : ChatFormatting.DARK_GRAY));
		}
	}
}
