package dev.extinction.client.strike;

import dev.extinction.Extinction;
import dev.extinction.strike.StrikeTimeline;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import static dev.extinction.client.strike.ClientStrike.smooth;

/** Letterbox for the caster, red sky-dread and impact flash for everyone close enough. */
public final class StrikeHud {
	private static final Identifier[] HIDDEN = {VanillaHudElements.CROSSHAIR, VanillaHudElements.HOTBAR, VanillaHudElements.ARMOR_BAR, VanillaHudElements.HEALTH_BAR, VanillaHudElements.FOOD_BAR, VanillaHudElements.AIR_BAR,
		VanillaHudElements.MOUNT_HEALTH, VanillaHudElements.INFO_BAR, VanillaHudElements.EXPERIENCE_LEVEL, VanillaHudElements.INFO_BAR_FOREGROUND, VanillaHudElements.HELD_ITEM_TOOLTIP, VanillaHudElements.MOB_EFFECTS,
		VanillaHudElements.BOSS_BAR, VanillaHudElements.SCOREBOARD, VanillaHudElements.CHAT};

	/** The caster's shots play without interface clutter. */
	public static void register() {
		HudElementRegistry.addLast(Extinction.id("strike"), StrikeHud::draw);
		for (Identifier id : HIDDEN) HudElementRegistry.replaceElement(id, old -> (g, delta) -> {
			if (ClientStrikes.cinematic() == null && !ClientDawn.filming() && !ClientGleep.filming() && !ClientClash.filming() && !ClientRace.filming() && !ClientCombo.filming()) old.extractRenderState(g, delta);
		});
	}

	public static void draw(GuiGraphicsExtractor g, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return;
		float partial = delta.getGameTimeDeltaPartialTick(false);
		int w = g.guiWidth(), h = g.guiHeight();
		Vec3 eye = mc.gameRenderer.mainCamera().position();
		float flash = Math.max(ClientDawn.flash(eye, partial), Math.max(ClientGleep.flash(eye, partial), Math.max(ClientClash.flash(eye, partial), ClientRace.flash(partial)))), dread = 0.85F * ClientDawn.dread(eye, partial);
		for (ClientStrike s : ClientStrikes.active()) {
			float t = s.age + partial, reach = Mth.clamp(1.25F - (float) mc.gameRenderer.mainCamera().position().distanceTo(s.target) / 260, 0, 1);
			dread = Math.max(dread, reach * smooth((t - StrikeTimeline.BEAM) / 40) * (1 - smooth((t - StrikeTimeline.IMPACT - 30) / 60)));
			if (t >= StrikeTimeline.IMPACT) flash = Math.max(flash, reach * (1 - smooth((t - StrikeTimeline.IMPACT) / 34)));
			if (t >= StrikeTimeline.BEAM && t < StrikeTimeline.BEAM + 8) flash = Math.max(flash, 0.35F * (1 - (t - StrikeTimeline.BEAM) / 8) * Mth.clamp(1 - (float) mc.gameRenderer.mainCamera().position().distanceTo(s.origin) / 90, 0, 1));
		}
		if (mc.options.hideLightningFlash().get()) flash *= 0.2F;
		if (dread > 0) {
			g.fillGradient(0, 0, w, h / 2, ARGB.colorFromFloat(0.42F * dread, 0.30F, 0.02F, 0), ARGB.colorFromFloat(0.10F * dread, 0.3F, 0.05F, 0));
			g.fillGradient(0, h / 2, w, h, ARGB.colorFromFloat(0.10F * dread, 0.3F, 0.05F, 0), ARGB.colorFromFloat(0.36F * dread, 0.12F, 0, 0));
		}
		if (flash > 0.004F) g.fill(0, 0, w, h, ARGB.colorFromFloat(Math.min(1, flash), 1, 0.96F, 0.86F));
		ClientGleep.draw(g, partial);
		ClientClash.draw(g, partial);
		ClientRace.draw(g, partial);
		ClientCombo.draw(g, partial);
		int film = (int) (h * 0.115F * ClientDawn.bars(partial));
		if (film > 0) {
			g.fill(0, 0, w, film, 0xFF000000);
			g.fill(0, h - film, w, h, 0xFF000000);
		}
		ClientStrike own = ClientStrikes.cinematic();
		if (own != null) {
			float t = own.age + partial;
			int bar = (int) (h * 0.115F * smooth(t / 10) * (1 - smooth((t - StrikeTimeline.RELEASE + 14) / 12)));
			g.fill(0, 0, w, bar, 0xFF000000);
			g.fill(0, h - bar, w, h, 0xFF000000);
		}
	}
}
