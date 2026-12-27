package dev.extinction.bloodmoon;

import dev.extinction.Extinction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/** A combo: who, on whom, from where, and where it ends. A negative age cancels. */
public record ComboPayload(int id, int casterId, int targetId, Vec3 origin, Vec3 target, Vec3 spot, int age) implements CustomPacketPayload {
	public static final Type<ComboPayload> TYPE = new Type<>(Extinction.id("combo"));
	public static final StreamCodec<RegistryFriendlyByteBuf, ComboPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, ComboPayload::id, ByteBufCodecs.VAR_INT, ComboPayload::casterId, ByteBufCodecs.VAR_INT, ComboPayload::targetId, Vec3.STREAM_CODEC, ComboPayload::origin,
		Vec3.STREAM_CODEC, ComboPayload::target, Vec3.STREAM_CODEC, ComboPayload::spot, ByteBufCodecs.VAR_INT, ComboPayload::age, ComboPayload::new);

	@Override
	public Type<ComboPayload> type() {
		return TYPE;
	}
}
