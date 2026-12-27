package dev.extinction.bloodmoon;

import dev.extinction.ModEntities;
import dev.extinction.ModItems;
import dev.extinction.entity.Fx;
import dev.extinction.entity.boss.LastOwner;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** One player, one swordsman, one blade. Anyone else is only in the way. */
public final class Duels {
	private static final Map<UUID, LastOwner> ACTIVE = new HashMap<>();

	public static void init() {
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> ACTIVE.clear());
		// Whoever is in a duel can only be hurt by the other one. Falling and drowning still count.
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
			LastOwner foe = foe(entity);
			Entity by = source.getEntity();
			return foe == null || by == null || by == foe || by == entity || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY);
		});
	}

	/** Who this player is fighting, if anyone. */
	public static @Nullable LastOwner foe(Entity entity) {
		LastOwner foe = ACTIVE.get(entity.getUUID());
		return foe == null || foe.isRemoved() || foe.isDeadOrDying() ? null : foe;
	}

	public static void enter(ServerPlayer challenger, LastOwner foe) {
		ACTIVE.put(challenger.getUUID(), foe);
	}

	public static void leave(UUID challenger, LastOwner foe) {
		ACTIVE.remove(challenger, foe);
	}

	/** Calls the last owner, or returns a message key saying why he does not come. */
	public static @Nullable String begin(ServerPlayer player, ItemStack blade) {
		if (!BrokenBloodmoonItem.isFull(blade)) return "message.extinction.blade_hungry";
		ServerLevel level = player.level();
		if (level.dimension() != Level.OVERWORLD || !level.isDarkOutside()) return "message.extinction.duel_day";
		if (LastDuel.wasTonight(level.getServer())) return "message.extinction.duel_tomorrow";
		return call(player, blade);
	}

	/** The same, whatever the hour. */
	public static @Nullable String call(ServerPlayer player, ItemStack blade) {
		ServerLevel level = player.level();
		if (player.isCreative() || player.isSpectator()) return "message.extinction.duel_creative";
		if (level.getDifficulty() == Difficulty.PEACEFUL) return "message.extinction.peaceful";
		if (foe(player) != null) return "message.extinction.combo_busy";
		if (!level.getEntitiesOfClass(LastOwner.class, player.getBoundingBox().inflate(LastOwner.RING * 2 + 6), Entity::isAlive).isEmpty()) return "message.extinction.duel_other";
		Vec3 center = player.position().add(Vec3.directionFromRotation(0, player.getYRot()).scale(5));
		if (!open(level, center)) return "message.extinction.duel_room";
		LastOwner foe = ModEntities.LAST_OWNER.create(level, EntitySpawnReason.TRIGGERED);
		if (foe == null) return "message.extinction.combo_busy";
		Vec3 at = Fx.ground(level, center.add(center.subtract(player.position()).multiply(1, 0, 1)));
		foe.snapTo(at.x, at.y, at.z, player.getYRot() + 180, 0);
		foe.yBodyRot = foe.yHeadRot = player.getYRot() + 180;
		player.stopRiding();
		foe.challenge(player, Fx.ground(level, center));
		foe.beginSummon();
		level.addFreshEntity(foe);
		LastDuel.mark(level.getServer());
		return null;
	}

	/** Under the sky, and level enough to walk on nearly everywhere in the ring. */
	private static boolean open(ServerLevel level, Vec3 center) {
		if (!level.canSeeSky(net.minecraft.core.BlockPos.containing(center).above())) return false;
		int good = 0;
		for (int i = 0; i < 16; i++) {
			double a = Math.PI * i / 4, r = i < 8 ? 5 : LastOwner.RING - 1;
			Vec3 p = center.add(Math.cos(a) * r, 0, Math.sin(a) * r), floor = Fx.ground(level, p);
			var pos = net.minecraft.core.BlockPos.containing(floor);
			boolean stands = !level.getBlockState(pos.below()).getCollisionShape(level, pos.below()).isEmpty() && level.getFluidState(pos).isEmpty();
			if (stands && Math.abs(floor.y - center.y) <= 3.5 && level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty()) good++;
		}
		return good >= 12;
	}

	/** The broken blade the winner carries becomes whole, enchantments and name included. False if they do not have one. */
	public static boolean award(ServerPlayer winner) {
		var bag = winner.getInventory();
		for (int i = 0; i < bag.getContainerSize(); i++) if (BrokenBloodmoonItem.isFull(bag.getItem(i))) {
			bag.setItem(i, whole(bag.getItem(i)));
			return true;
		}
		if (BrokenBloodmoonItem.isFull(winner.containerMenu.getCarried())) {
			winner.containerMenu.setCarried(whole(winner.containerMenu.getCarried()));
			return true;
		}
		for (ItemEntity e : winner.level().getEntitiesOfClass(ItemEntity.class, winner.getBoundingBox().inflate(LastOwner.RING * 2), e -> BrokenBloodmoonItem.isFull(e.getItem()))) {
			e.setItem(whole(e.getItem()));
			return true;
		}
		return false;
	}

	private static ItemStack whole(ItemStack broken) {
		ItemStack blade = broken.transmuteCopy(ModItems.BLOODMOON);
		blade.remove(BrokenBloodmoonItem.BLOOD);
		blade.remove(BrokenBloodmoonItem.DUELED);
		blade.remove(DataComponents.CUSTOM_MODEL_DATA);
		return blade;
	}

	private Duels() {}
}
