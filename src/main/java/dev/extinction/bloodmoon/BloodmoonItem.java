package dev.extinction.bloodmoon;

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

/** A scimitar that has never been clean. */
public class BloodmoonItem extends Item {
	public BloodmoonItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
		if (!(player instanceof ServerPlayer caster)) return InteractionResult.CONSUME;
		ItemStack stack = caster.getItemInHand(hand);
		if (caster.getCooldowns().isOnCooldown(stack)) return InteractionResult.FAIL;
		String problem = ComboManager.begin(caster);
		if (problem != null) {
			caster.sendOverlayMessage(Component.translatable(problem).withStyle(ChatFormatting.RED));
			return InteractionResult.FAIL;
		}
		caster.getCooldowns().addCooldown(stack, caster.isCreative() ? ComboTimeline.CREATIVE_COOLDOWN : ComboTimeline.COOLDOWN);
		return InteractionResult.CONSUME;
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> out, TooltipFlag flag) {
		out.accept(Component.translatable("tooltip.extinction.bloodmoon.1").withStyle(ChatFormatting.DARK_RED, ChatFormatting.ITALIC));
		out.accept(Component.translatable("tooltip.extinction.bloodmoon.2").withStyle(ChatFormatting.GRAY));
		out.accept(Component.translatable("tooltip.extinction.bloodmoon.3").withStyle(ChatFormatting.GRAY));
	}
}
