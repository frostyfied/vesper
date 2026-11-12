package dev.vesper.network;

import dev.vesper.Vesper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record UpdateConfigPayload(String configJson) implements CustomPacketPayload {
	public static final Type<UpdateConfigPayload> TYPE =
		new Type<>(Vesper.id("update_config"));
	public static final StreamCodec<RegistryFriendlyByteBuf, UpdateConfigPayload> STREAM_CODEC =
		StreamCodec.composite(
			ByteBufCodecs.STRING_UTF8,
			UpdateConfigPayload::configJson,
			UpdateConfigPayload::new
		);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

