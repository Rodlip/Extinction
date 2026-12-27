package dev.extinction.strike;

import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

/** Calls down the asteroid. The server owns targeting, timing and damage. */
public class ChicxulubItem extends Item {
	public ChicxulubItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (!(player instanceof ServerPlayer caster)) return InteractionResult.CONSUME;
		String problem = StrikeManager.begin(caster);
		if (problem != null) {
			caster.sendOverlayMessage(Component.translatable(problem).withStyle(ChatFormatting.RED));
			return InteractionResult.FAIL;
		}
		caster.getCooldowns().addCooldown(caster.getItemInHand(hand), StrikeTimeline.COOLDOWN);
		return InteractionResult.CONSUME;
	}

	@Override
	public boolean isFoil(ItemStack stack) {
		return true;
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> out, TooltipFlag flag) {
		out.accept(Component.translatable("tooltip.extinction.chicxulub.1").withStyle(ChatFormatting.DARK_RED, ChatFormatting.ITALIC));
		out.accept(Component.translatable("tooltip.extinction.chicxulub.2").withStyle(ChatFormatting.GOLD));
		out.accept(Component.translatable("tooltip.extinction.chicxulub.3").withStyle(ChatFormatting.GRAY));
	}
}
