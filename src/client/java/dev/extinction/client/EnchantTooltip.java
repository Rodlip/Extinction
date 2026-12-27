package dev.extinction.client;

import dev.extinction.Extinction;
import java.text.ParseException;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import org.jspecify.annotations.Nullable;

/** Vanilla leaves Sharpness out of the attack damage it shows, so an enchanted sword looks no stronger than a plain one. Ours count it. */
public final class EnchantTooltip {
	public static void register() {
		ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
			if (!BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace().equals(Extinction.ID) || !stack.isEnchanted()) return;
			float bonus = bonus(stack);
			if (bonus <= 0) return;
			for (int i = 0; i < lines.size(); i++) {
				Component better = raise(lines.get(i), bonus);
				if (better != null) lines.set(i, better);
			}
		});
	}

	/** Only what counts against everything: Smite and the like depend on the target. */
	private static float bonus(ItemStack stack) {
		float bonus = 0;
		for (var entry : stack.getEnchantments().entrySet()) {
			for (var effect : entry.getKey().value().getEffects(EnchantmentEffectComponents.DAMAGE)) {
				if (effect.requirements().isEmpty()) bonus = effect.effect().process(entry.getIntValue(), RandomSource.create(0), bonus);
			}
		}
		return bonus;
	}

	/** The same line with the bonus added to its number, or null if it is not the attack damage. */
	private static @Nullable Component raise(Component line, float bonus) {
		List<Component> parts = new ArrayList<>(line.getSiblings());
		parts.addFirst(line);
		for (Component part : parts) {
			if (!(part.getContents() instanceof TranslatableContents t) || !t.getKey().startsWith("attribute.modifier.equals") || t.getArgs().length != 2) continue;
			if (!(t.getArgs()[1] instanceof Component name) || !(name.getContents() instanceof TranslatableContents n) || !n.getKey().equals("attribute.name.attack_damage")) continue;
			try {
				double shown = ItemAttributeModifiers.ATTRIBUTE_MODIFIER_FORMAT.parse(String.valueOf(t.getArgs()[0])).doubleValue();
				Component better = Component.translatable(t.getKey(), ItemAttributeModifiers.ATTRIBUTE_MODIFIER_FORMAT.format(shown + bonus), name).withStyle(part.getStyle());
				return part == line ? better : Component.literal(" ").append(better).withStyle(line.getStyle());
			} catch (ParseException e) {
				return null;
			}
		}
		return null;
	}

	private EnchantTooltip() {}
}
