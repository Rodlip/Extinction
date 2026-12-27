package dev.extinction.strike;

import dev.extinction.Extinction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/** Tells a client about a cast. Resent with the same id to retarget; a negative age cancels. */
public record StrikePayload(int id, int casterId, Vec3 origin, Vec3 target, int age) implements CustomPacketPayload {
	public static final Type<StrikePayload> TYPE = new Type<>(Extinction.id("strike"));
	public static final StreamCodec<RegistryFriendlyByteBuf, StrikePayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, StrikePayload::id, ByteBufCodecs.VAR_INT, StrikePayload::casterId, Vec3.STREAM_CODEC, StrikePayload::origin,
		Vec3.STREAM_CODEC, StrikePayload::target, ByteBufCodecs.VAR_INT, StrikePayload::age, StrikePayload::new);

	@Override
	public Type<StrikePayload> type() {
		return TYPE;
	}
}
