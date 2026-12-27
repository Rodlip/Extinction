package dev.extinction.gleep;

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

/** A button, usually one that should not be pressed. Which show it starts is all that sets one apart from another. */
public class RedButtonItem extends Item {
	private final Show show;

	public RedButtonItem(Show show, Properties properties) {
		super(properties);
		this.show = show;
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (!(player instanceof ServerPlayer caster)) return InteractionResult.CONSUME;
		String problem = GleepManager.begin(caster, this.show);
		if (problem != null) {
			caster.sendOverlayMessage(Component.translatable(problem).withStyle(ChatFormatting.RED));
			return InteractionResult.FAIL;
		}
		caster.getCooldowns().addCooldown(caster.getItemInHand(hand), this.show.end);
		return InteractionResult.CONSUME;
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> out, TooltipFlag flag) {
		out.accept(Component.translatable("tooltip.extinction." + this.show.key() + ".1").withStyle(this.show == Show.GLEEP ? ChatFormatting.GREEN : ChatFormatting.AQUA, ChatFormatting.ITALIC));
		out.accept(Component.translatable("tooltip.extinction." + this.show.key() + ".2").withStyle(ChatFormatting.GRAY));
	}
}
