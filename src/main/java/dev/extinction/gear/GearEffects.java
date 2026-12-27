package dev.extinction.gear;

import dev.extinction.ModItems;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import org.jspecify.annotations.Nullable;

/** Full-set armor bonuses. */
public final class GearEffects {
	private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
	private static final String[] NAMES = {"helmet", "chestplate", "leggings", "boots"};

	public static @Nullable Tier fullSet(LivingEntity entity) {
		for (Tier tier : Tier.values()) {
			boolean all = true;
			for (int i = 0; i < 4 && all; i++) all = entity.getItemBySlot(SLOTS[i]).is(ModItems.ALL.get(tier.id + "_" + NAMES[i]));
			if (all) return tier;
		}
		return null;
	}

	public static void init() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % 20 != 0) return;
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				Tier set = fullSet(player);
				if (set == null) continue;
				// Iridium is the end of the road, so it keeps every earlier set's bonus.
				boolean all = set == Tier.IRIDIUM;
				if ((all || set == Tier.AMBER) && player.getHealth() < player.getMaxHealth() * 0.5F) regenerate(player, all ? 1 : 0);
				if (all || set == Tier.CRETACITE) {
					give(player, MobEffects.SPEED, 1, 45);
					give(player, MobEffects.JUMP_BOOST, 1, 45);
				}
				if (all || set == Tier.PYROLITE) give(player, MobEffects.FIRE_RESISTANCE, 0, 45);
				if (all) {
					give(player, MobEffects.STRENGTH, 1, 45);
					give(player, MobEffects.RESISTANCE, 0, 45);
				}
			}
		});
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> !(entity instanceof ServerPlayer && source.is(DamageTypeTags.IS_FALL) && fullSet(entity) == Tier.IRIDIUM));
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, dealt, taken, blocked) -> {
			if (entity instanceof ServerPlayer && source.getDirectEntity() instanceof LivingEntity attacker && attacker != entity) {
				Tier set = fullSet(entity);
				if (set == Tier.PYROLITE || set == Tier.IRIDIUM) attacker.igniteForSeconds(5);
			}
		});
	}

	/** Regeneration heals when its countdown passes a multiple of 50 (25 at level II). Restarting it every second would skip them all, so only ever extend it by whole steps. */
	private static void regenerate(ServerPlayer player, int amplifier) {
		MobEffectInstance now = player.getEffect(MobEffects.REGENERATION);
		if (now == null) give(player, MobEffects.REGENERATION, amplifier, 100);
		else if (now.endsWithin(20)) give(player, MobEffects.REGENERATION, amplifier, now.getDuration() + 100);
	}

	private static void give(ServerPlayer player, Holder<MobEffect> effect, int amplifier, int ticks) {
		player.addEffect(new MobEffectInstance(effect, ticks, amplifier, true, false, true));
	}
}
