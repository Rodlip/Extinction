package dev.extinction.client;

import dev.extinction.ModEntities;
import dev.extinction.client.model.RigLoader;
import dev.extinction.client.render.DinoRenderer;
import dev.extinction.client.render.OmegaRenderer;
import dev.extinction.client.render.RockRenderer;
import dev.extinction.client.strike.ClientStrikes;
import dev.extinction.client.strike.StrikeHud;
import dev.extinction.client.strike.StrikeVisuals;
import dev.extinction.strike.StrikePayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;

public class ExtinctionClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		RigLoader.registerAll();
		EntityRendererRegistry.register(ModEntities.VELOCIRAPTOR, c -> new DinoRenderer<>(c, "velociraptor", 0.5F, 1, false));
		EntityRendererRegistry.register(ModEntities.DILOPHOSAURUS, c -> new DinoRenderer<>(c, "dilophosaurus", 0.6F, 1, false));
		EntityRendererRegistry.register(ModEntities.TYRANNOSAURUS, c -> new DinoRenderer<>(c, "tyrannosaurus", 1.5F, 1, false));
		EntityRendererRegistry.register(ModEntities.TRICERATOPS, c -> new DinoRenderer<>(c, "triceratops", 1.2F, 1, false));
		EntityRendererRegistry.register(ModEntities.STEGOSAURUS, c -> new DinoRenderer<>(c, "stegosaurus", 1.1F, 1, false));
		EntityRendererRegistry.register(ModEntities.BRACHIOSAURUS, c -> new DinoRenderer<>(c, "brachiosaurus", 2.0F, 1, false));
		EntityRendererRegistry.register(ModEntities.PTERANODON, c -> new DinoRenderer<>(c, "pteranodon", 0.6F, 1, false));
		EntityRendererRegistry.register(ModEntities.DODO, c -> new DinoRenderer<>(c, "dodo", 0.35F, 1, false));
		EntityRendererRegistry.register(ModEntities.BROODMOTHER, c -> new DinoRenderer<>(c, "broodmother", 1.3F, 1.05F, true));
		EntityRendererRegistry.register(ModEntities.STONEHIDE, c -> new DinoRenderer<>(c, "stonehide", 2.2F, 1.25F, true));
		EntityRendererRegistry.register(ModEntities.SKYTYRANT, c -> new DinoRenderer<>(c, "skytyrant", 2.0F, 1.1F, true));
		EntityRendererRegistry.register(ModEntities.OMEGA_REX, c -> new OmegaRenderer(c));
		EntityRendererRegistry.register(ModEntities.RED_GIANT, c -> new DinoRenderer<>(c, "red_giant", 1.8F, OmegaRenderer.SIZE, true));
		EntityRendererRegistry.register(ModEntities.LAST_OWNER, dev.extinction.client.strike.LastOwnerRenderer::new);
		EntityRendererRegistry.register(ModEntities.BOULDER, c -> new RockRenderer<>(c, "boulder"));
		// Drawn by DawnVisuals and its own particles.
		EntityRendererRegistry.register(ModEntities.OMEN, net.minecraft.client.renderer.entity.NoopRenderer::new);
		EntityRendererRegistry.register(ModEntities.ROAR_BLAST, net.minecraft.client.renderer.entity.NoopRenderer::new);
		EntityRendererRegistry.register(ModEntities.VENOM, c -> new RockRenderer<>(c, "venom"));

		ClientPlayNetworking.registerGlobalReceiver(StrikePayload.TYPE, (payload, context) -> ClientStrikes.receive(payload));
		ClientPlayNetworking.registerGlobalReceiver(dev.extinction.gleep.GleepPayload.TYPE, (payload, context) -> {
			switch (payload.show()) {
				case GLEEP -> dev.extinction.client.strike.ClientGleep.receive(payload);
				case CLASH -> dev.extinction.client.strike.ClientClash.receive(payload);
				case RACE -> dev.extinction.client.strike.ClientRace.receive(payload);
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(dev.extinction.bloodmoon.ComboPayload.TYPE, (payload, context) -> dev.extinction.client.strike.ClientCombo.receive(payload));
		ClientPlayNetworking.registerGlobalReceiver(dev.extinction.bloodmoon.QuickenPayload.TYPE, (payload, context) -> dev.extinction.client.strike.ClientCombo.quicken(payload.ticks()));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(ClientStrikes::clear));
		ClientTickEvents.END_CLIENT_TICK.register(ClientStrikes::tick);
		LevelRenderEvents.COLLECT_SUBMITS.register(StrikeVisuals::render);
		LevelRenderEvents.END_EXTRACTION.register(StrikeVisuals::darkenSky);
		StrikeHud.register();
		dev.extinction.client.EnchantTooltip.register();
		net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
			if (renderer instanceof net.minecraft.client.renderer.entity.player.AvatarRenderer<?> avatar) helper.register(new dev.extinction.client.strike.ClientBlade.Layer(avatar));
		});
	}
}
