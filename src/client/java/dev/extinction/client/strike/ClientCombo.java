package dev.extinction.client.strike;

import dev.extinction.bloodmoon.ComboPayload;
import dev.extinction.bloodmoon.ComboTimeline;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import static dev.extinction.client.strike.ClientStrike.smooth;

/** The scimitar's combo on this client: where the wielder is at every instant, how they stand, and what the camera does. */
public final class ClientCombo {
	private static final int N = ComboTimeline.SLASHES.length;
	/** Slashes that land as an impact frame: the whole picture flips for two ticks. Never more than two a second. */
	private static final int[] IMPACTS = {2, 5, 8, 11};
	/** When the page drops over the world, and when it lifts again. */
	/** The point finds the mouth of the scabbard. */
	private static final float SLIDE = ComboTimeline.HUSH + 4;
	private static final int PAGE = 4, COLOUR = ComboTimeline.FINISH + 9;

	static final class Combo {
		final int id, casterId, targetId;
		final Vec3 origin, target, spot;
		final float width, height;
		/** The wielder cuts from stop to stop, through the target every time. */
		final Vec3[] stops = new Vec3[N + 1];
		/** Tilt of every cut around its direction. */
		final float[] roll = new float[N];
		final Vec3[] lines = new Vec3[15];
		int age;

		Combo(ComboPayload p, @Nullable Entity victim) {
			this.id = p.id();
			this.casterId = p.casterId();
			this.targetId = p.targetId();
			this.origin = p.origin();
			this.target = p.target();
			this.spot = p.spot();
			this.age = p.age();
			this.width = victim == null ? 0.8F : victim.getBbWidth();
			this.height = victim == null ? 1.9F : victim.getBbHeight();
			// Same on every client.
			RandomSource r = RandomSource.create(p.id() * 7919L + 13);
			double reach = this.width * 0.5 + 1.9, a = Math.atan2(this.origin.z - this.target.z, this.origin.x - this.target.x);
			for (int i = 0; i < N; i++) {
				this.stops[i] = this.target.add(Math.cos(a) * reach, i % 3 == 2 ? this.height * 0.4 + 0.9 : 0, Math.sin(a) * reach);
				a += Math.PI + (r.nextDouble() - 0.5) * 1.7;
				this.roll[i] = (i % 2 == 0 ? 1 : -1) * (0.35F + r.nextFloat() * 1.05F);
			}
			this.stops[N] = this.spot;
			for (int i = 0; i < this.lines.length; i++) this.lines[i] = new Vec3(r.nextGaussian(), r.nextGaussian() * 0.9, r.nextGaussian()).normalize();
		}

		Vec3 middle() {
			return this.target.add(0, this.height * 0.52, 0);
		}

		/** How far the cuts reach. */
		float reach() {
			return Math.max(this.width * 0.55F, this.height * 0.45F) + 1.4F;
		}

		/** The cut being made or prepared at this time. */
		int current(float t) {
			for (int i = 0; i < N; i++) if (t < ComboTimeline.SLASHES[i] + 1.3F) return i;
			return N;
		}

		Vec3 position(float t) {
			if (t < ComboTimeline.DASH) return this.origin;
			if (t < ComboTimeline.SLASHES[0] - 1) return this.origin.lerp(this.stops[0], smooth((t - ComboTimeline.DASH) / (ComboTimeline.SLASHES[0] - 1 - ComboTimeline.DASH)));
			int i = this.current(t);
			if (i == N) return this.spot;
			float k = smooth((t - ComboTimeline.SLASHES[i] + 1.2F) / 2.4F);
			return this.stops[i].lerp(this.stops[i + 1], k).add(0, i % 3 == 1 ? 0.5 * Math.sin(k * Math.PI) : 0, 0);
		}

		Vec3 heading(int i) {
			Vec3 d = i >= N ? this.spot.subtract(this.target) : this.stops[i + 1].subtract(this.stops[i]);
			d = d.multiply(1, 0, 1);
			return d.lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : d.normalize();
		}

		float yaw(float t) {
			int i = this.current(t);
			float now = degrees(this.heading(i));
			if (i == 0) return now;
			float since = t - ComboTimeline.SLASHES[i - 1] - 1.3F;
			return Mth.rotLerp(smooth(since / (i == N ? 5 : 1.2F)), degrees(this.heading(i - 1)), now);
		}

		private static float degrees(Vec3 d) {
			return (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90;
		}
	}

	private static final List<Combo> ACTIVE = new ArrayList<>();
	private static boolean skipped;

	static List<Combo> active() {
		return ACTIVE;
	}

	/** For tests: how far along the running combo is, or -1. */
	public static int age() {
		return ACTIVE.isEmpty() ? -1 : ACTIVE.getFirst().age;
	}

	public static void receive(ComboPayload p) {
		ACTIVE.removeIf(c -> c.id == p.id());
		Minecraft mc = Minecraft.getInstance();
		if (p.age() < 0 || mc.level == null) return;
		ACTIVE.add(new Combo(p, mc.level.getEntity(p.targetId())));
		if (mc.player != null && (p.casterId() == mc.player.getId() || p.targetId() == mc.player.getId())) skipped = false;
	}

	static void clear() {
		ACTIVE.clear();
	}

	private static @Nullable Combo by(int casterId) {
		for (Combo c : ACTIVE) if (c.casterId == casterId && c.age < ComboTimeline.RELEASE) return c;
		return null;
	}

	static @Nullable Combo film() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || skipped) return null;
		// Both ends of the blade get to see it: whoever holds it, and whoever it is for.
		for (Combo c : ACTIVE) {
			if (c.casterId == mc.player.getId() && c.age < ComboTimeline.RELEASE) return c;
			// Whoever lives through it can move again at once, and needs their eyes back for that.
			if (c.targetId == mc.player.getId() && c.age < (mc.player.isAlive() ? ComboTimeline.PLAYER_FALLS + 3 : ComboTimeline.RELEASE)) return c;
		}
		return null;
	}

	public static boolean filming() {
		return film() != null;
	}

	/** Nothing but ink: only ever true for the wielder and a player being cut. */
	public static boolean isInk(float t) {
		return filming() && t >= PAGE && t < COLOUR;
	}

	static void tick(Minecraft mc) {
		ACTIVE.removeIf(c -> ++c.age >= ComboTimeline.END);
		Combo film = film();
		if (film != null && film.age > 10 && mc.options.keyShift.isDown()) skipped = true;
		Vec3 eye = mc.gameRenderer.mainCamera().position();
		for (Combo c : ACTIVE) effects(mc.level, eye, c);
	}

	private static void effects(ClientLevel level, Vec3 eye, Combo c) {
		RandomSource r = level.getRandom();
		float close = Mth.clamp(1.3F - (float) eye.distanceTo(c.target) / 30, 0, 1);
		if (c.age >= ComboTimeline.DASH && c.age < ComboTimeline.HUSH) {
			// A red smear wherever the blade has been.
			for (int i = 0; i < 14; i++) {
				Vec3 at = c.position(c.age - r.nextFloat()).add(r.nextGaussian() * 0.16, 0.3 + r.nextDouble() * 1.4, r.nextGaussian() * 0.16);
				ClientStrikes.put(level, i % 3 == 0 ? ParticleTypes.SMOKE : new DustParticleOptions(i % 2 == 0 ? 0x9C0A18 : 0x1C0408, 1.3F), at, Vec3.ZERO);
			}
		}
		for (int i = 0; i < N; i++) if (c.age == ComboTimeline.SLASHES[i]) {
			ClientStrikes.rattle((impact(i) ? 0.75F : 0.32F) * close);
			Vec3 m = c.middle(), d = c.heading(i);
			for (int k = 0; k < 10; k++) ClientStrikes.put(level, ParticleTypes.CRIT, m, new Vec3(d.x * 0.7 + r.nextGaussian() * 0.35, r.nextGaussian() * 0.3 + 0.1, d.z * 0.7 + r.nextGaussian() * 0.35));
		}
		if (c.age == ComboTimeline.FINISH) ClientStrikes.rattle(1.9F * close);
	}

	private static boolean impact(int slash) {
		for (int i : IMPACTS) if (i == slash) return true;
		return false;
	}

	// ---- the wielder, for everyone --------------------------------------------------------------
	/** A kill with an ordinary cut. */
	public static void quicken(int ticks) {
		var player = Minecraft.getInstance().player;
		if (player != null) dev.extinction.bloodmoon.ComboManager.shorten(player.getCooldowns(), new net.minecraft.world.item.ItemStack(dev.extinction.ModItems.BLOODMOON), ticks);
	}

	/** Puts the wielder where the combo has them; the real player only moves once. */
	public static void place(int entityId, AvatarRenderState state, float partial) {
		Combo film = film();
		if (film != null && isInk(film.age + partial)) {
			// No names on the page.
			state.nameTag = null;
			state.scoreText = null;
		}
		Combo c = by(entityId);
		if (c == null) return;
		float t = c.age + partial;
		Vec3 p = c.position(t);
		state.x = p.x;
		state.y = p.y;
		state.z = p.z;
		state.bodyRot = c.yaw(t);
		state.yRot = 0;
		state.xRot = 0;
		state.walkAnimationSpeed = 0;
		state.isCrouching = false;
		state.hasRedOverlay = false;
	}

	static void pose(HumanoidModel<?> m, AvatarRenderState state) {
		Combo c = by(state.id);
		if (c == null) return;
		float t = c.age + Mth.frac(state.ageInTicks);
		boolean right = state.mainArm == HumanoidArm.RIGHT;
		ModelPart arm = right ? m.rightArm : m.leftArm, off = right ? m.leftArm : m.rightArm, front = right ? m.leftLeg : m.rightLeg, back = right ? m.rightLeg : m.leftLeg;
		float s = right ? 1 : -1;
		m.head.xRot = m.head.yRot = m.head.zRot = 0;
		if (t < ComboTimeline.DASH) {
			// Low, hand on the hilt.
			float k = smooth(t / 4);
			m.root().y += 4.5F * k;
			m.root().xRot += 0.38F * k;
			set(arm, k, ClientBlade.HILT_X, s * ClientBlade.HILT_Y, 0);
			set(off, k, 0.10F, s * 0.2F, s * -0.13F);
			set(front, k, -1.15F, 0, 0);
			set(back, k, 0.75F, 0, 0);
			m.head.xRot = -0.3F * k;
			return;
		}
		int i = c.current(t);
		if (i < N) {
			float swing = smooth((t - ComboTimeline.SLASHES[i] + 1.4F) / 2.3F), dash = (float) Math.sin(Math.PI * Mth.clamp((t - ComboTimeline.SLASHES[i] + 1.8F) / 3.6F, 0, 1));
			boolean air = i % 3 == 2 || i > 0 && (i - 1) % 3 == 2 && swing < 0.4F;
			m.root().xRot += 0.18F + 0.42F * dash;
			switch (i % 4) {
				case 0 -> {
					// Across.
					arm.xRot = -1.45F;
					arm.yRot = s * Mth.lerp(swing, 1.35F, -1.25F);
					arm.zRot = 0;
					m.body.yRot = s * Mth.lerp(swing, 0.45F, -0.5F);
				}
				case 1 -> {
					// Up from the ground.
					arm.xRot = Mth.lerp(swing, 0.85F, -2.95F);
					arm.yRot = s * Mth.lerp(swing, -0.5F, 0.25F);
					arm.zRot = s * 0.15F;
				}
				case 2 -> {
					// Down from the sky, blade in both hands.
					arm.xRot = Mth.lerp(swing, -3.05F, -0.25F);
					arm.yRot = s * -0.25F;
					arm.zRot = 0;
					off.xRot = Mth.lerp(swing, -3.0F, -0.35F);
					off.yRot = s * 0.4F;
					off.zRot = 0;
				}
				default -> {
					// Once around.
					m.root().yRot += s * swing * Mth.TWO_PI;
					arm.xRot = -1.5F;
					arm.yRot = s * 0.5F;
					arm.zRot = s * 0.2F;
				}
			}
			if (i % 4 != 2) {
				off.xRot = Mth.lerp(swing, -0.6F, 0.95F);
				off.yRot = 0;
				off.zRot = s * -0.55F;
			}
			front.xRot = air ? -0.95F : -0.55F - 0.65F * dash;
			back.xRot = air ? 0.35F : 0.5F + 0.6F * dash;
			front.zRot = back.zRot = 0;
			return;
		}
		// Back turned, blade going home, very slowly.
		float settle = smooth((t - ComboTimeline.SLASHES[N - 1] - 1.3F) / 6), click = smooth((t - ComboTimeline.CLICK) / 2), rise = smooth((t - ComboTimeline.FINISH) / 9);
		float reach = smooth((t - SLIDE + 6) / 6), in = smooth((t - SLIDE) / (ComboTimeline.CLICK - SLIDE));
		m.root().y += 2.5F * settle * (1 - rise);
		m.root().xRot += 0.14F * settle * (1 - rise);
		arm.xRot = Mth.lerp(in, Mth.lerp(reach, -1.4F, ClientBlade.OUT_X), ClientBlade.HILT_X);
		arm.yRot = s * Mth.lerp(in, Mth.lerp(reach, Mth.lerp(settle, -1.2F, 0.2F), ClientBlade.OUT_Y), ClientBlade.HILT_Y);
		arm.zRot = 0;
		ClientBlade.steady(off, s);
		front.xRot = -0.62F * settle * (1 - rise);
		back.xRot = 0.55F * settle * (1 - rise);
		m.head.xRot = 0.28F * settle + 0.16F * click - 0.44F * rise;
	}

	/** While the combo runs it decides what happens to the blade. */
	static boolean busy(int entityId) {
		return by(entityId) != null;
	}

	/** Where the blade is, or null outside a combo. It leaves the scabbard with the first cut and is home on the click. */
	static ClientBlade.@Nullable Blade blade(int entityId, float partial, float s) {
		Combo c = by(entityId);
		if (c == null) return null;
		float t = c.age + partial, first = ComboTimeline.SLASHES[0] - 1.6F;
		if (t < first) return new ClientBlade.Blade(false, ClientBlade.REACH * smooth((t - 3) / (first - 3)), 0, 0);
		int i = c.current(t);
		if (i < N) {
			// Flat cuts go edge first along the arm; the others keep the blade square to it.
			float in = smooth((t - ComboTimeline.SLASHES[i] + 2.2F) / 1.2F);
			boolean flat = i % 4 == 0 || i % 4 == 3, was = i == 0 || (i - 1) % 4 == 0 || (i - 1) % 4 == 3;
			float k = Mth.lerp(in, was ? 1 : 0, flat ? 1 : 0);
			return new ClientBlade.Blade(true, 0, -90 * k, 90 * k * s);
		}
		if (t < SLIDE) return new ClientBlade.Blade(true, 0, Mth.lerp(smooth((t - SLIDE + 6) / 6), 0, 78), 0);
		// Slowly, slowly, and then the last inch at once.
		float slow = smooth((t - SLIDE) / (ComboTimeline.CLICK - 1 - SLIDE)), snap = smooth((t - ComboTimeline.CLICK + 0.6F) / 1.1F);
		return new ClientBlade.Blade(false, Mth.lerp(slow, ClientBlade.REACH + 0.06F, 0.09F) * (1 - snap), 0, 0);
	}

	private static void set(ModelPart p, float k, float x, float y, float z) {
		p.xRot = Mth.lerp(k, p.xRot, x);
		p.yRot = Mth.lerp(k, p.yRot, y);
		p.zRot = Mth.lerp(k, p.zRot, z);
	}

	// ---- the camera, for the wielder --------------------------------------------------------------
	static CinematicCamera.@Nullable View view(Vec3 eye, float yaw, float pitch, float partial) {
		Combo c = film();
		Minecraft mc = Minecraft.getInstance();
		if (c == null || mc.level == null) return null;
		float t = c.age + partial;
		Vec3 m = c.middle(), pos, look;
		if (t < ComboTimeline.HUSH - 3) {
			// A new angle every other cut, square to the blade's path, always pushing in.
			int shot = Math.min(c.current(t), N - 1) / 2;
			float[] lift = {0.16F, 0.62F, -0.06F, 0.34F, 0.95F, 0.08F}, away = {1.3F, 1.0F, 0.86F, 1.15F, 1.0F, 0.82F};
			Vec3 d = c.heading(shot * 2);
			double a = Math.atan2(d.z, d.x) + (shot % 2 == 0 ? 1 : -1) * (Math.PI / 2 + 0.28), start = shot == 0 ? 0 : ComboTimeline.SLASHES[shot * 2 - 1];
			double r = (Math.max(c.height * 1.2, c.width * 1.5) + 6) * away[shot] * (1 - 0.014 * (t - start));
			pos = m.add(Math.cos(a) * Math.cos(lift[shot]) * r, Math.sin(lift[shot]) * r, Math.sin(a) * Math.cos(lift[shot]) * r);
			// Mostly on the target, leaning towards whoever is cutting it.
			look = m.lerp(c.position(t).add(0, 1, 0), 0.34);
			if (t < PAGE) {
				float k = smooth(t / PAGE);
				pos = eye.lerp(pos, k * 0.35);
				look = eye.add(Vec3.directionFromRotation(pitch, yaw).scale(8)).lerp(look, k);
			}
		} else {
			// Side on, both of them against the moon.
			Vec3 d = c.heading(N), side = new Vec3(-d.z, 0, d.x), between = c.target.lerp(c.spot, 0.5);
			double tall = Math.max(c.height, 1.8), r = (c.spot.subtract(c.target).horizontalDistance() * 0.55 + tall * 0.75 + 2.6) * (1.12 - 0.006 * Math.min(t - ComboTimeline.HUSH, 30));
			pos = between.add(side.scale(r)).add(0, 0.55, 0);
			look = between.add(0, tall * 0.55, 0);
			if (t >= COLOUR) {
				HitResult hit = mc.level.clip(new ClipContext(m, pos, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
				if (hit.getType() != HitResult.Type.MISS) pos = m.lerp(hit.getLocation(), 0.88);
				float home = smooth((t - ComboTimeline.RELEASE + 6) / 6);
				pos = pos.lerp(eye, home);
				look = look.lerp(eye.add(Vec3.directionFromRotation(pitch, yaw).scale(6)), home);
			}
		}
		Vec3 d = look.subtract(pos);
		return new CinematicCamera.View(pos, (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90, (float) (-Mth.atan2(d.y, d.horizontalDistance()) * Mth.RAD_TO_DEG));
	}

	static void draw(GuiGraphicsExtractor g, float partial) {
		Combo c = film();
		if (c == null) return;
		Minecraft mc = Minecraft.getInstance();
		float t = c.age + partial;
		int w = g.guiWidth(), h = g.guiHeight();
		if (!mc.options.hideLightningFlash().get()) for (int i : IMPACTS) if (t >= ComboTimeline.SLASHES[i] && t < ComboTimeline.SLASHES[i] + 2) g.fill(RenderPipelines.GUI_INVERT, 0, 0, w, h, 0xFFFFFFFF);
		int bar = (int) (h * 0.12F * smooth(t / PAGE) * (1 - smooth((t - ComboTimeline.RELEASE + 6) / 5)));
		g.fill(0, 0, w, bar, 0xFF000000);
		g.fill(0, h - bar, w, h, 0xFF000000);
	}

	private ClientCombo() {}
}
