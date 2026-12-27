package dev.extinction.client.strike;

import dev.extinction.ModSounds;
import dev.extinction.client.strike.ClientGleep.Press;
import dev.extinction.gleep.GleepPayload;
import it.unimi.dsi.fastutil.ints.IntList;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import static dev.extinction.client.strike.ClientStrike.smooth;
import static dev.extinction.client.strike.Racers.MARBLE;
import static dev.extinction.client.strike.Racers.PEPPER;

/** Presses of the Race Button as this client sees them: timing, sound, camera, commentary, and fireworks for everyone. */
public final class ClientRace {
	private static final int LAUNCH = dev.extinction.gleep.RaceTimeline.LAUNCH, TRACK = dev.extinction.gleep.RaceTimeline.TRACK, FIRST = dev.extinction.gleep.RaceTimeline.PEPPER, SECOND = dev.extinction.gleep.RaceTimeline.MARBLE,
		GATE = dev.extinction.gleep.RaceTimeline.GATE, START = dev.extinction.gleep.RaceTimeline.START, WEAVE = dev.extinction.gleep.RaceTimeline.WEAVE, STRETCH = dev.extinction.gleep.RaceTimeline.STRETCH, METEOR = dev.extinction.gleep.RaceTimeline.METEOR,
		TIDE = dev.extinction.gleep.RaceTimeline.TIDE, BOTH = dev.extinction.gleep.RaceTimeline.BOTH, SLOW = dev.extinction.gleep.RaceTimeline.SLOW, LINE = dev.extinction.gleep.RaceTimeline.LINE, WINNER = dev.extinction.gleep.RaceTimeline.WINNER,
		FIREWORKS = dev.extinction.gleep.RaceTimeline.FIREWORKS, RELEASE = dev.extinction.gleep.RaceTimeline.RELEASE, END = dev.extinction.gleep.RaceTimeline.END;
	private static final int[] COLORS = {0xF05AB8, 0x62DCB2, 0xFF9E34, 0xFF8A7A, 0xFFFFFF, 0x8A4AE0};
	private static final List<Press> ACTIVE = new ArrayList<>();
	private static boolean skipped;

	static List<Press> active() {
		return ACTIVE;
	}

	/** For tests: how far along the running show is, or -1. */
	public static int age() {
		return ACTIVE.isEmpty() ? -1 : ACTIVE.getFirst().age;
	}

	public static void receive(GleepPayload p) {
		ACTIVE.removeIf(o -> o.id == p.id());
		if (p.age() < 0) return;
		ACTIVE.add(new Press(p));
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null && p.casterId() == mc.player.getId()) skipped = false;
	}

	static void clear() {
		ACTIVE.clear();
	}

	static @Nullable Press film() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || skipped) return null;
		for (Press p : ACTIVE) if (p.casterId == mc.player.getId() && p.age < RELEASE) return p;
		return null;
	}

	public static boolean filming() {
		return film() != null;
	}

	static boolean away(Press p, float t) {
		return p == film() && t >= TRACK && t < FIREWORKS;
	}

	static void tick(Minecraft mc) {
		ACTIVE.removeIf(p -> ++p.age >= END);
		Press film = film();
		if (film != null) {
			if (mc.options.keyShift.isDown() && film.age > 10) skipped = true;
			else sounds(mc, film.age);
		}
		for (Press p : ACTIVE) if (p.age >= FIREWORKS && p.age < END - 30 && (p.age - FIREWORKS) % 7 == 0) firework(mc.level, p);
	}

	private static void firework(ClientLevel level, Press p) {
		RandomSource r = level.getRandom();
		int a = COLORS[r.nextInt(COLORS.length)], b = COLORS[r.nextInt(COLORS.length)];
		var shape = FireworkExplosion.Shape.values()[r.nextInt(FireworkExplosion.Shape.values().length)];
		Vec3 at = p.target.add(r.nextGaussian() * 11, 16 + r.nextDouble() * 16, r.nextGaussian() * 11);
		level.createFireworks(at.x, at.y, at.z, 0, 0.1, 0, List.of(new FireworkExplosion(shape, IntList.of(a), IntList.of(b), true, r.nextBoolean())), true);
		level.playLocalSound(at.x, at.y, at.z, SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.AMBIENT, 4, 0.9F + r.nextFloat() * 0.3F, false);
	}

	private static void sounds(Minecraft mc, int t) {
		if (t == LAUNCH) play(mc, ModSounds.METEOR_BEAM, 0.5F, 1.7F);
		if (t == TRACK + 2) play(mc, ModSounds.CROWD, 0.5F, 1);
		if (t == FIRST + 4) play(mc, ModSounds.RAPTOR_CALL, 0.5F, 1.2F);
		if (t == SECOND + 4) play(mc, ModSounds.WAVE, 0.35F, 1.6F);
		if (t == START) {
			play(mc, ModSounds.GATE, 1, 1);
			play(mc, ModSounds.CROWD, 0.9F, 1.05F);
			ClientStrikes.rattle(0.5F);
		}
		if (t > START && t < SLOW && (t - START) % 35 == 4) play(mc, ModSounds.STRIDES, 0.55F, t > METEOR ? 1.15F : 1);
		if (t == STRETCH) play(mc, ModSounds.CROWD, 0.8F, 1.1F);
		if (t == METEOR - 12 || t == TIDE - 10) play(mc, ModSounds.ZONE, 1.1F, t < TIDE - 20 ? 1 : 1.12F);
		if (t == METEOR + 10) {
			play(mc, ModSounds.METEOR_FALL, 0.8F, 1.25F);
			play(mc, ModSounds.COSMIC_IMPACT, 0.45F, 1.8F);
			ClientStrikes.rattle(2);
		}
		if (t == TIDE + 12) {
			play(mc, ModSounds.WAVE, 1.3F, 0.85F);
			play(mc, ModSounds.SKY_SCREAM, 0.45F, 0.5F);
			ClientStrikes.rattle(2);
		}
		if (t == BOTH) {
			play(mc, ModSounds.WAVE, 1, 1.2F);
			play(mc, ModSounds.AURA, 1, 1.1F);
			ClientStrikes.rattle(1.5F);
		}
		if (t > METEOR + 10 && t < TIDE - 10 || t > TIDE + 12 && t < SLOW) ClientStrikes.rattle(t >= BOTH ? 0.42F : 0.25F);
		if (t == SLOW) play(mc, ModSounds.GALAXIES, 0.7F, 1.3F);
		if (t == LINE) play(mc, SoundEvents.UI_BUTTON_CLICK.value(), 1, 0.7F);
		if (t == WINNER) {
			play(mc, ModSounds.CROWD, 1.4F, 1.1F);
			play(mc, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.9F, 1);
		}
		if (t > WINNER && t < FIREWORKS && t % 11 == 0) play(mc, SoundEvents.FIREWORK_ROCKET_BLAST_FAR, 0.7F, 0.9F + mc.level.getRandom().nextFloat() * 0.3F);
	}

	private static void play(Minecraft mc, SoundEvent sound, float volume, float pitch) {
		mc.getSoundManager().play(SimpleSoundInstance.forLocalAmbience(sound, volume, pitch));
	}

	static float black(float partial) {
		Press p = film();
		if (p == null) return 0;
		float t = p.age + partial;
		return t >= TRACK && t < FIREWORKS ? 1 : 0;
	}

	public static float lens(float own, float partial) {
		Press p = film();
		if (p == null) return own;
		float t = p.age + partial;
		if (t < TRACK || t >= FIREWORKS) return own;
		// Tight on the eyes, wide open for the zones.
		if (t >= METEOR - 12 && t < METEOR + 10 || t >= TIDE - 10 && t < TIDE + 12) return 50;
		return t >= METEOR && t < SLOW ? 74 : 62;
	}

	// ---- camera ------------------------------------------------------------------------------
	private static Vec3 v(double x, double y, double z) {
		return new Vec3(x, y, z);
	}

	static Vec3[] shot(float t) {
		Vec3 pepper = Racers.place(PEPPER, t), marble = Racers.place(MARBLE, t);
		if (t < FIRST) {
			float q = smooth((t - TRACK) / (FIRST - TRACK));
			return new Vec3[] {v(-26 + 12 * q, 11 - 6 * q, 22 - 7 * q), v(14 - 6 * q, 1.5, -4)};
		}
		if (t < SECOND) {
			float q = (t - FIRST) / (SECOND - FIRST), k = smooth(q * 1.5F);
			return new Vec3[] {pepper.add(1.9 - 0.2 * k, 0.5 + 1.35 * k, -0.75 + 0.35 * q), pepper.add(0, 1.05 + 0.65 * k, 0)};
		}
		if (t < GATE) {
			float q = (t - SECOND) / (GATE - SECOND), k = smooth(q * 1.5F);
			return new Vec3[] {marble.add(1.9 - 0.2 * k, 2.4 - 0.45 * k, 0.8 - 0.4 * q), marble.add(0, 1.3 + 0.4 * k, 0)};
		}
		if (t < START) return new Vec3[] {v(7.5 - 0.06 * (t - GATE), 1.1, 4.6), v(-0.6, 1.0, -0.5)};
		if (t < START + 26) {
			float q = (t - START) / 26;
			return new Vec3[] {v(9 + 16 * q * q, 0.7 + 1.2 * q, 5.2 - 1.2 * q), pepper.add(-1.5, 1, 1)};
		}
		if (t < WEAVE) {
			float q = (t - START - 26) / (WEAVE - START - 26);
			return new Vec3[] {v(pepper.x + 2 - 5 * q, 3.2, 10.5), v(pepper.x - 3.5 - 3 * q, 0.8, 0)};
		}
		// Right behind her, all the way through.
		if (t < STRETCH - 8) return new Vec3[] {marble.add(-3.7, 1.75, 0.7), marble.add(4, 1.0, -0.5)};
		if (t < METEOR - 12) return new Vec3[] {pepper.add(4.4, 1.0, 2.6), pepper.lerp(marble, 0.45).add(0, 1.15, 0)};
		if (t < METEOR + 10) return new Vec3[] {pepper.add(1.35 - 0.022 * (t - METEOR + 12), 1.72, -0.22), pepper.add(0.35, 1.68, 0)};
		if (t < TIDE - 10) {
			float q = (t - METEOR - 10) / (TIDE - METEOR - 20);
			double a = 0.75 + 1.35 * smooth(q);
			return new Vec3[] {pepper.add(4.6 * Math.cos(a), 0.8 + 1.1 * q, 4.6 * Math.sin(a)), pepper.add(-0.4, 1.25, 0)};
		}
		if (t < TIDE + 12) return new Vec3[] {marble.add(1.35 - 0.022 * (t - TIDE + 10), 1.72, 0.22), marble.add(0.35, 1.68, 0)};
		if (t < BOTH - 6) {
			float q = (t - TIDE - 12) / (BOTH - TIDE - 18);
			double a = -0.6 - 1.25 * smooth(q);
			return new Vec3[] {marble.add(5.2 * Math.cos(a), 0.9 + 1.5 * q, 5.2 * Math.sin(a)), marble.add(-0.5, 1.5, 0.6)};
		}
		Vec3 m = pepper.lerp(marble, 0.5);
		if (t < BOTH + 26) return new Vec3[] {m.add(5.4 - 0.03 * (t - BOTH), 1.0, 0), m.add(0, 1.3, 0)};
		if (t < SLOW) return new Vec3[] {m.add(-4.6, 2.5, 0), m.add(6, 0.9, 0)};
		// Here they come.
		if (t < SLOW + 15) return new Vec3[] {v(Racers.FINISH + 1.5, 0.9, 0), m.add(0, 1.35, 0)};
		// The judge's seat: high enough to see them both.
		if (t < WINNER) return new Vec3[] {v(Racers.FINISH - 0.3, 5.3, 2.5 - 0.01 * Math.min(28, t - SLOW)), v(Racers.FINISH - 0.3, 0.7, -0.05)};
		float q = t - WINNER;
		Vec3 stand = Racers.podium(MARBLE).lerp(Racers.podium(PEPPER), 0.35);
		return new Vec3[] {stand.add(3.0 + 0.016 * q, 1.0 + 0.008 * q, 0.9 - 0.02 * q), stand.add(0, 1.35, 0)};
	}

	static CinematicCamera.@Nullable View view(Vec3 eye, float yaw, float pitch, float partial) {
		Press p = film();
		if (p == null) return null;
		float t = p.age + partial;
		if (t >= FIREWORKS) return null;
		Vec3 body = p.origin.add(0, 1.3, 0), f = p.side().scale(-1), right = new Vec3(-f.z, 0, f.x), pos, look;
		if (t < TRACK) {
			float k = smooth(t / 10), up = 60 * smooth((t - LAUNCH) / (TRACK - LAUNCH));
			pos = eye.lerp(body.add(f.scale(1.9)).add(right.scale(1.3)).add(0, 0.7 + up, 0), k);
			look = eye.add(Vec3.directionFromRotation(pitch, yaw).scale(6)).lerp(body.add(0, 0.1, 0), k);
		} else {
			Vec3[] shot = shot(t);
			pos = p.space().add(shot[0]);
			look = p.space().add(shot[1]);
		}
		Vec3 d = look.subtract(pos);
		return new CinematicCamera.View(pos, (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90, (float) (-Mth.atan2(d.y, d.horizontalDistance()) * Mth.RAD_TO_DEG));
	}

	// ---- on screen ----------------------------------------------------------------------------
	static float flash(float partial) {
		Press p = film();
		if (p == null) return 0;
		float t = p.age + partial, flash = 0;
		for (int at : new int[] {METEOR + 10, TIDE + 12, BOTH}) if (t >= at) flash = Math.max(flash, 0.85F * (1 - smooth((t - at) / 8)));
		if (t >= LINE) flash = Math.max(flash, 1 - smooth((t - LINE) / 6));
		return flash;
	}

	static void draw(GuiGraphicsExtractor g, float partial) {
		Press p = film();
		if (p == null) return;
		Font font = Minecraft.getInstance().font;
		int w = g.guiWidth(), h = g.guiHeight(), bar = (int) (h * 0.115F * smooth(p.age / 10F));
		float t = p.age + partial, dark = 0;
		for (int at : new int[] {TRACK, FIRST, SECOND, GATE, WINNER, FIREWORKS}) dark = Math.max(dark, ClientGleep.cut(t, at, at == TRACK || at == FIREWORKS ? 8 : 3));
		boolean photo = t >= LINE && t < WINNER;
		if (photo) {
			// The camera at the line only knows grey.
			g.fill(0, 0, w, h, 0x60B8B0A0);
			for (int y = 0; y < h; y += 3) g.fill(0, y, w, y + 1, 0x18000000);
			int x = w / 2 + (int) (0.3F / 5.3F * h * 0.83F);
			g.fill(x, 0, x + 1, h, 0xFFE01818);
		}
		if (dark > 0) g.fill(0, 0, w, h, ARGB.colorFromFloat(dark, 0, 0, 0));
		g.fill(0, 0, w, bar, 0xFF000000);
		g.fill(0, h - bar, w, h, 0xFF000000);
		if (t < TRACK) return;
		ClientGleep.caption(g, font, "race.extinction.title", "race.extinction.title.sub", t - TRACK - 6, 30, 14, h - bar - 34, 0xFFE08A);
		ClientGleep.caption(g, font, "race.extinction.pepper", "race.extinction.pepper.sub", t - FIRST - 4, 28, 14, h - bar - 34, 0xFF8AD0);
		ClientGleep.caption(g, font, "race.extinction.marble", "race.extinction.marble.sub", t - SECOND - 4, 28, 14, h - bar - 34, 0x8CF5D0);
		say(g, font, "gate", t, GATE + 2, START, w, h, bar);
		say(g, font, "start", t, START + 2, WEAVE - 4, w, h, bar);
		say(g, font, "weave", t, WEAVE, STRETCH - 6, w, h, bar);
		say(g, font, "stretch", t, STRETCH - 4, METEOR - 12, w, h, bar);
		say(g, font, "meteor", t, METEOR + 26, TIDE - 10, w, h, bar);
		say(g, font, "tide", t, TIDE + 28, BOTH - 4, w, h, bar);
		say(g, font, "both", t, BOTH + 4, SLOW - 4, w, h, bar);
		title(g, font, "meteor", t - METEOR - 11, 30, w, h, 0xFFA648, 0x8A1660);
		title(g, font, "tide", t - TIDE - 13, 30, w, h, 0xAEF8DC, 0x155A66);
		if (photo) slam(g, font, Component.translatable("race.extinction.photo").getString(), w / 2, h - bar - 18, 2.5F, t - LINE - 6, 0xFFFFFF, 0x202020);
		title(g, font, "winner", t - WINNER - 8, 62, w, h, 0xAEF8DC, 0x155A66);
		if (t >= START + 6 && t < LINE) board(g, font, t, w, bar);
	}

	/** The commentator, down in the black. */
	private static void say(GuiGraphicsExtractor g, Font font, String key, float t, int from, int to, int w, int h, int bar) {
		float k = ClientGleep.window(t, from, to - from);
		if (k > 0.05F) g.centeredText(font, Component.translatable("race.extinction.say." + key), w / 2, h - bar + (bar - 8) / 2, ARGB.colorFromFloat(k, 1, 0.95F, 0.75F));
	}

	private static void title(GuiGraphicsExtractor g, Font font, String key, float q, int length, int w, int h, int color, int edge) {
		if (q < 0 || q > length) return;
		float out = smooth((q - length + 6) / 6);
		if (out > 0.9F) return;
		slam(g, font, Component.translatable("race.extinction." + key).getString(), (int) (w / 2 + out * w), (int) (h * 0.70F), 2.7F, q, color, edge);
		String sub = Component.translatable("race.extinction." + key + ".sub").getString();
		if (q > 6) g.centeredText(font, sub.substring(0, Math.min(sub.length(), (int) ((q - 6) * 2.5F))), (int) (w / 2 + out * w), (int) (h * 0.70F) + 16, 0xFFFFFFFF);
	}

	/** Big letters that land hard, with a thick edge. */
	private static void slam(GuiGraphicsExtractor g, Font font, String text, int x, int y, float size, float q, int color, int edge) {
		if (q < 0) return;
		float s = size * (1 + 0.7F * (1 - smooth(q / 4)));
		int half = font.width(text) / 2;
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(s, s);
		for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) if (dx != 0 || dy != 0) g.text(font, text, dx - half, dy - 4, 0xFF000000 | edge, false);
		g.text(font, text, -half, -4, 0xFF000000 | color, false);
		g.pose().popMatrix();
	}

	private static void board(GuiGraphicsExtractor g, Font font, float t, int w, int bar) {
		boolean first = Racers.place(PEPPER, t).x >= Racers.place(MARBLE, t).x;
		int left = Math.max(0, (int) ((Racers.FINISH - Math.max(Racers.place(PEPPER, t).x, Racers.place(MARBLE, t).x)) * 1000 / Racers.FINISH));
		String metres = left + " m";
		g.text(font, metres, w - 14 - font.width(metres), bar + 10, 0xFFFFE08A);
		for (int i = 0; i < 2; i++) {
			boolean pepper = first == (i == 0);
			// Marble is not even on the board yet.
			int place = t < WEAVE + 30 && !pepper ? Math.max(3, 8 - (int) Math.max(0, (t - WEAVE) / 5)) : i + 1;
			g.text(font, place + "  " + Component.translatable("race.extinction." + (pepper ? "pepper" : "marble")).getString(), 14, bar + 10 + i * 12, pepper ? 0xFFFF8AD0 : 0xFF8CF5D0);
		}
	}

	static void pose(HumanoidModel<?> m, AvatarRenderState state) {
		for (Press p : ACTIVE) if (p.casterId == state.id && p.age <= RELEASE) {
			ClientGleep.press(m, state, p.age, RELEASE);
			return;
		}
	}

	private ClientRace() {}
}
