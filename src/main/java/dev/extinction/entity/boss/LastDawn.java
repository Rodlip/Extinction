package dev.extinction.entity.boss;

import dev.extinction.ModEntities;
import dev.extinction.ModSounds;
import dev.extinction.entity.Anim;
import dev.extinction.entity.Fx;
import dev.extinction.entity.Omen;
import dev.extinction.strike.StrikeManager;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;

/**
 * The giant's own Chicxulub. The players get a task sized to their number and 22 seconds.
 * Done in time, the rock shatters and he is stunned. Too late, it lands on all of them. It never touches a block.
 */
final class LastDawn {
	static final ResourceKey<DamageType> DOOM = ResourceKey.create(Registries.DAMAGE_TYPE, dev.extinction.Extinction.id("last_dawn"));
	private static final int ANCHORS = 3, MOST = 13;
	/** A rune left alone empties four times as fast as it fills. */
	private static final float CHARGE = 1F / Dawn.CHARGE_TICKS, DRAIN = 4 * CHARGE;

	private final RedGiant giant;
	private final ServerLevel level;
	private final boolean runes;
	private final Vec3 center;
	private final Set<ServerPlayer> party = new java.util.LinkedHashSet<>();
	private final List<Omen> omens = new ArrayList<>();
	private final List<Vec3> places = new ArrayList<>();
	private final List<ServerPlayer> doomed = new ArrayList<>();
	private final ServerBossEvent clock;
	private int age, round, limit;
	private double turn;
	private boolean doom;

	LastDawn(RedGiant giant, ServerLevel level, boolean runes) {
		this.giant = giant;
		this.level = level;
		this.runes = runes;
		this.turn = giant.getRandom().nextDouble() * Math.PI * 2;
		this.center = giant.position();
		this.clock = new ServerBossEvent(Mth.createInsecureUUID(giant.getRandom()), Component.translatable("boss.extinction.last_dawn"), BossEvent.BossBarColor.WHITE, BossEvent.BossBarOverlay.PROGRESS);
		this.party.addAll(giant.fighters(level));
		this.leash(true);
		int players = this.party.size();
		if (runes) this.nextRound();
		else {
			this.place(ANCHORS);
			// Four hits, and three more for every player.
			for (Omen o : this.omens) o.setToughness(4 + 3 * players);
		}
		this.grant(this.fairTime(players));
		giant.stage(Dawn.TRIAL);
		giant.play(Anim.RITE);
		this.sound(ModSounds.GIANT_ROAR, 6, 0.75F);
		this.sound(ModSounds.METEOR_CHARGE, 8, 0.8F);
		Component task = Component.translatable(runes ? players == 1 ? "message.extinction.dawn_rune" : "message.extinction.dawn_runes" : "message.extinction.dawn_anchors", runes ? players : ANCHORS).withStyle(ChatFormatting.GOLD);
		for (ServerPlayer p : this.party) this.title(p, Component.translatable("boss.extinction.last_dawn").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD), task, 50);
	}

	/** Runs instead of his normal behaviour. False once it is over. */
	boolean tick() {
		this.giant.getNavigation().stop();
		this.giant.setDeltaMovement(0, Math.min(0, this.giant.getDeltaMovement().y), 0);
		this.age++;
		return this.doom ? this.doom() : this.trial();
	}

	private boolean trial() {
		for (ServerPlayer p : this.giant.fighters(this.level)) this.party.add(p);
		this.party.removeIf(p -> !fighting(p));
		if (this.party.isEmpty()) {
			this.end();
			this.giant.stage(Dawn.NONE);
			return false;
		}
		this.leash(false);
		this.omens.removeIf(net.minecraft.world.entity.Entity::isRemoved);
		this.omens.forEach(Omen::keep);
		boolean won = this.runes ? this.tickRunes() : this.omens.isEmpty();
		if (won) {
			this.save();
			return false;
		}
		// Something to jump over meanwhile.
		if (this.age % 90 == 60) {
			this.giant.pulse(this.center);
			this.sound(ModSounds.SLAM, 3, 0.7F);
		}
		int left = this.limit - this.age, seconds = (left + 19) / 20;
		this.clock.setProgress(Mth.clamp(left / (float) this.limit, 0, 1));
		for (ServerPlayer p : this.party) this.clock.addPlayer(p);
		if (this.age % 5 == 0) {
			Component line = this.runes ? Component.translatable("message.extinction.dawn_runes_left", this.omens.stream().filter(o -> o.fill() >= 1).count(), this.omens.size(), this.round, Dawn.ROUNDS, seconds)
				: Component.translatable("message.extinction.dawn_anchors_left", this.omens.size(), this.omens.stream().mapToInt(Omen::left).sum(), seconds);
			for (ServerPlayer p : this.party) p.sendOverlayMessage(line.copy().withStyle(seconds <= 5 ? ChatFormatting.RED : ChatFormatting.GOLD));
		}
		if (left <= 100 && left % 20 == 0) this.sound(SoundEvents.BELL_BLOCK, 6, 0.5F);
		if (left <= 0) this.fail();
		return true;
	}

	// ---- the task ------------------------------------------------------------------------------
	private void nextRound() {
		this.omens.forEach(Omen::discard);
		this.omens.clear();
		this.round++;
		int count = Math.min(MOST, Math.max(1, this.party.size()));
		// Always the same run to the next one, left or right, so the clock can be tight and still fair.
		if (this.round > 1) this.turn += this.giant.getRandom().nextBoolean() ? step(count) : -step(count);
		this.place(count);
	}

	/** Less than half the gap between runes, so everyone has one that is plainly theirs. */
	private static double step(int count) {
		return Math.min(Math.toRadians(72), Math.toRadians(126) / count);
	}

	void grant(int ticks) {
		this.limit = ticks;
		this.giant.limit(ticks);
	}

	/**
	 * A clean run plus a second and a half, or two for a group that has to sort out who goes where.
	 * Speed and reactions are fitted to a real player in full Iridium: 13 seconds for the anchors and 33 for the runes, alone.
	 */
	private int fairTime(int players) {
		double speed = 9.5, time = players > 1 ? 2 : 1.5;
		// Whoever has the longest way to the first one.
		List<Omen> free = new ArrayList<>(this.omens);
		double first = 0;
		// With more players than anchors, the nearest ones go.
		List<ServerPlayer> runners = new ArrayList<>(this.party);
		if (runners.size() > this.omens.size()) runners.sort(java.util.Comparator.comparingDouble(p -> this.omens.stream().mapToDouble(p::distanceToSqr).min().orElse(0)));
		for (ServerPlayer p : runners) {
			Omen o = free.stream().min(java.util.Comparator.comparingDouble(p::distanceToSqr)).orElse(null);
			if (o == null) break;
			free.remove(o);
			first = Math.max(first, p.distanceTo(o));
		}
		if (this.runes) {
			double leg = 2 * Dawn.RING * Math.sin(step(players) / 2);
			time += Dawn.ROUNDS * (Dawn.CHARGE_TICKS / 20.0 + 0.6) + (Math.max(0, first - 1.9) + (Dawn.ROUNDS - 1) * Math.max(0, leg - 1.9)) / speed;
		} else {
			// Hits land twice a second at most, however many are swinging.
			int turns = Math.ceilDiv(ANCHORS, players);
			double leg = Dawn.RING * Math.sqrt(3) - 4.5;
			time += 0.3 + turns * (3 + 3 * players) * 0.5 + (Math.max(0, first - 3) + (turns - 1) * leg) / speed;
		}
		return (int) Math.round(time * 20);
	}

	/** Even spacing around him, on ground that can be reached. */
	private void place(int count) {
		for (int i = 0; i < count; i++) {
			Omen omen = new Omen(ModEntities.OMEN, this.level);
			if (this.runes) omen.setRune();
			omen.snapTo(this.spot(this.turn + Math.PI * 2 * i / count, Dawn.RING));
			this.level.addFreshEntity(omen);
			this.omens.add(omen);
		}
	}

	private Vec3 spot(double angle, double radius) {
		for (double r = radius; r > 3.5; r -= 1.5) {
			Vec3 p = Fx.ground(this.level, this.center.add(Math.cos(angle) * r, 0, Math.sin(angle) * r));
			BlockPos at = BlockPos.containing(p);
			boolean floor = !this.level.getBlockState(at.below()).getCollisionShape(this.level, at.below()).isEmpty();
			if (floor && Math.abs(p.y - this.center.y) <= 5 && this.level.getBlockState(at).getCollisionShape(this.level, at).isEmpty() && this.level.getBlockState(at.above()).getCollisionShape(this.level, at.above()).isEmpty()) return p;
		}
		return this.center.add(Math.cos(angle) * 3, 0, Math.sin(angle) * 3);
	}

	/**
	 * Each rune charges under its own player and has to be held, full, until all of them are.
	 * Step off or get knocked off and it drains.
	 */
	private boolean tickRunes() {
		Set<ServerPlayer> busy = new HashSet<>();
		for (Omen o : this.omens) {
			// One player, one rune.
			ServerPlayer holder = this.party.stream().filter(p -> !busy.contains(p) && on(p, o)).findFirst().orElse(null);
			if (holder != null) busy.add(holder);
			float before = o.fill(), now = Mth.clamp(before + (holder != null ? CHARGE : -DRAIN), 0, 1);
			// Adding up a hundred small steps falls a hair short.
			if (now > 0.9999F) now = 1;
			o.charge(now, holder != null);
			if (before < 1 && now >= 1) this.level.playSound(null, o.getX(), o.getY(), o.getZ(), SoundEvents.BEACON_POWER_SELECT, SoundSource.HOSTILE, 3, 1.4F);
			if (before >= 1 && now < 1) this.level.playSound(null, o.getX(), o.getY(), o.getZ(), SoundEvents.BEACON_DEACTIVATE, SoundSource.HOSTILE, 3, 1.2F);
		}
		// Never ask for more people than are still standing.
		while (this.omens.size() > this.party.size()) {
			Omen spare = this.omens.stream().min(java.util.Comparator.comparing(Omen::isHeld).thenComparing(Omen::fill)).orElseThrow();
			spare.discard();
			this.omens.remove(spare);
		}
		if (this.omens.stream().anyMatch(o -> o.fill() < 1)) return false;
		this.sound(SoundEvents.BEACON_ACTIVATE, 4, 0.9F + this.round * 0.2F);
		if (this.round >= Dawn.ROUNDS) return true;
		this.nextRound();
		return false;
	}

	private static boolean on(ServerPlayer p, Omen o) {
		return Mth.square(p.getX() - o.getX()) + Mth.square(p.getZ() - o.getZ()) < 1.9 * 1.9 && Math.abs(p.getY() - o.getY()) < 3;
	}

	private void leash(boolean start) {
		for (ServerPlayer p : this.party) {
			Vec3 d = p.position().subtract(this.center).multiply(1, 0, 1);
			boolean high = p.getY() > this.center.y + 14 || p.getY() < this.center.y - 10;
			if (d.length() <= Dawn.ARENA && !high) continue;
			p.stopRiding();
			Vec3 to = this.spot(Math.atan2(d.z, d.x), start ? 12 : Dawn.ARENA - 4);
			p.teleportTo(to.x, to.y, to.z);
			p.setDeltaMovement(Vec3.ZERO);
			p.resetFallDistance();
			this.level.playSound(null, to.x, to.y, to.z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 1, 0.6F);
		}
	}

	// ---- how it ends -----------------------------------------------------------------------------
	private void save() {
		this.end();
		this.giant.stage(Dawn.SAVED);
		this.giant.survived();
		this.sound(ModSounds.METEOR_IMPACT, 8, 1.7F);
		this.sound(ModSounds.GIANT_HURT, 5, 0.7F);
		for (ServerPlayer p : this.party) p.sendOverlayMessage(Component.empty());
		for (ServerPlayer p : this.party) this.title(p, Component.empty(), Component.translatable("message.extinction.dawn_saved").withStyle(ChatFormatting.GOLD), 50);
	}

	private void fail() {
		this.doom = true;
		this.age = 0;
		this.end();
		this.giant.stage(Dawn.DOOM);
		this.giant.play(Anim.DOOM);
		this.sound(ModSounds.GIANT_ROAR, 8, 0.6F);
		this.doomed.addAll(this.party);
		for (ServerPlayer p : this.doomed) p.sendOverlayMessage(Component.empty());
		double turn = Math.toRadians(this.giant.getYRot() + 90);
		for (int i = 0; i < this.doomed.size(); i++) {
			ServerPlayer p = this.doomed.get(i);
			double a = turn + Math.PI * 2 * i / this.doomed.size();
			Vec3 at = this.spot(a, Dawn.GATHER);
			this.places.add(at);
			p.stopRiding();
			p.stopUsingItem();
			this.gather(p, at);
			StrikeManager.root(p, true);
			// They hang around him, helpless.
			p.addEffect(new MobEffectInstance(MobEffects.LEVITATION, Dawn.IMPACT, 0, false, false, false), this.giant);
		}
	}

	private void gather(ServerPlayer p, Vec3 at) {
		Vec3 d = this.center.subtract(at);
		p.teleportTo(this.level, at.x, at.y, at.z, Set.of(), (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90, -10, true);
		p.setDeltaMovement(Vec3.ZERO);
	}

	private boolean doom() {
		if (this.age < Dawn.KILL) {
			for (int i = 0; i < this.doomed.size(); i++) {
				ServerPlayer p = this.doomed.get(i);
				Vec3 at = this.places.get(i);
				if (fighting(p) && (Mth.square(p.getX() - at.x) + Mth.square(p.getZ() - at.z) > 1 || Math.abs(p.getY() - at.y) > 9)) this.gather(p, at);
			}
			if (this.age == Dawn.LET_GO) this.sound(ModSounds.METEOR_FALL, 12, 1.1F);
		}
		if (this.age == Dawn.IMPACT) {
			this.sound(ModSounds.METEOR_IMPACT, 16, 0.9F);
			this.sound(ModSounds.GIANT_ROAR, 8, 0.8F);
			this.level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, true, false, this.center.x, this.center.y + 1, this.center.z, 12, 7, 1, 7, 0);
		}
		// The dead lose sight of everything a second later, so they get to see the end of it first.
		if (this.age == Dawn.KILL) {
			DamageSource source = new DamageSource(this.level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(DOOM), this.giant);
			for (ServerPlayer p : this.doomed) {
				StrikeManager.root(p, false);
				if (fighting(p) && p.level() == this.level) p.hurtServer(this.level, source, 1_000_000F);
			}
			if (this.doomed.stream().noneMatch(LastDawn::fighting) && this.giant.fighters(this.level).isEmpty()) this.giant.triumph();
		}
		if (this.age < Dawn.DOOM_TICKS) return true;
		this.giant.stage(Dawn.NONE);
		return false;
	}

	/** Puts away everything that only exists for the trial, and lets go of anyone still held. */
	void end() {
		this.omens.forEach(Omen::discard);
		this.omens.clear();
		this.clock.removeAllPlayers();
		for (ServerPlayer p : this.doomed) StrikeManager.root(p, false);
	}

	private static boolean fighting(ServerPlayer p) {
		return p.isAlive() && !p.isRemoved() && !p.isCreative() && !p.isSpectator();
	}

	private void title(ServerPlayer p, Component title, Component subtitle, int stay) {
		p.connection.send(new ClientboundSetTitlesAnimationPacket(8, stay, 15));
		p.connection.send(new ClientboundSetSubtitleTextPacket(subtitle));
		p.connection.send(new ClientboundSetTitleTextPacket(title));
	}

	private void sound(net.minecraft.sounds.SoundEvent sound, float volume, float pitch) {
		this.level.playSound(null, this.center.x, this.center.y + 2, this.center.z, sound, SoundSource.HOSTILE, volume, pitch);
	}
}
