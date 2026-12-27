package dev.extinction.bloodmoon;

import com.mojang.serialization.Codec;
import dev.extinction.Extinction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** The night Kagero last came, for the whole server: one duel a night, whoever calls him and with whichever blade. Saved with the world. */
public final class LastDuel extends SavedData {
	private static final long NEVER = -1;
	public static final SavedDataType<LastDuel> TYPE = new SavedDataType<>(Extinction.id("last_duel"), () -> new LastDuel(NEVER),
		Codec.LONG.fieldOf("day").xmap(LastDuel::new, d -> d.day).codec(), DataFixTypes.SAVED_DATA_COMMAND_STORAGE);
	private long day;

	private LastDuel(long day) {
		this.day = day;
	}

	/** Day and the night after it share a number; it goes up at sunrise. */
	private static long today(MinecraftServer server) {
		return server.overworld().getOverworldClockTime() / 24000;
	}

	public static boolean wasTonight(MinecraftServer server) {
		return server.getDataStorage().computeIfAbsent(TYPE).day == today(server);
	}

	static void mark(MinecraftServer server) {
		LastDuel last = server.getDataStorage().computeIfAbsent(TYPE);
		last.day = today(server);
		last.setDirty();
	}
}
