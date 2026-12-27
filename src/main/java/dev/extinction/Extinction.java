package dev.extinction;

import dev.extinction.gear.GearEffects;
import dev.extinction.strike.StrikeManager;
import net.fabricmc.api.ModInitializer;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class Extinction implements ModInitializer {
	public static final String ID = "extinction";
	public static final Logger LOGGER = LoggerFactory.getLogger(ID);

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(ID, path);
	}

	@Override
	public void onInitialize() {
		dev.extinction.entity.boss.BossDino.raiseHealthCap();
		ModSounds.init();
		ModBlocks.init();
		ModEntities.init();
		dev.extinction.entity.Dino.initLoyalty();
		ModItems.init();
		ModWorldgen.init();
		GearEffects.init();
		StrikeManager.init();
		dev.extinction.gleep.GleepManager.init();
		dev.extinction.bloodmoon.ComboManager.init();
		dev.extinction.bloodmoon.BrokenBloodmoonItem.init();
		dev.extinction.bloodmoon.Duels.init();
	}
}
