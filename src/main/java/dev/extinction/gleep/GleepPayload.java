package dev.extinction.gleep;

import dev.extinction.Extinction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/** Tells a client that somebody pressed the button. A negative age cancels. */
public record GleepPayload(Show show, int id, int casterId, Vec3 origin, Vec3 target, int age) implements CustomPacketPayload {
	public static final Type<GleepPayload> TYPE = new Type<>(Extinction.id("gleep"));
	public static final StreamCodec<RegistryFriendlyByteBuf, GleepPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT.map(Show::of, Show::ordinal), GleepPayload::show, ByteBufCodecs.VAR_INT, GleepPayload::id, ByteBufCodecs.VAR_INT, GleepPayload::casterId, Vec3.STREAM_CODEC, GleepPayload::origin,
		Vec3.STREAM_CODEC, GleepPayload::target, ByteBufCodecs.VAR_INT, GleepPayload::age, GleepPayload::new);

	@Override
	public Type<GleepPayload> type() {
		return TYPE;
	}
}
