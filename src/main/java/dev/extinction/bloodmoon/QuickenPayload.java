package dev.extinction.bloodmoon;

import dev.extinction.Extinction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** A kill with an ordinary cut: the combo is back this many ticks sooner. */
public record QuickenPayload(int ticks) implements CustomPacketPayload {
	public static final Type<QuickenPayload> TYPE = new Type<>(Extinction.id("quicken"));
	public static final StreamCodec<RegistryFriendlyByteBuf, QuickenPayload> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, QuickenPayload::ticks, QuickenPayload::new);

	@Override
	public Type<QuickenPayload> type() {
		return TYPE;
	}
}
