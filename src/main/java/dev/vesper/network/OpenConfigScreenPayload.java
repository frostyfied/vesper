package dev.vesper.network;

import dev.vesper.Vesper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record OpenConfigScreenPayload(String configJson) implements CustomPacketPayload {
	public static final Type<OpenConfigScreenPayload> TYPE =
		new Type<>(Vesper.id("open_config_screen"));
	public static final StreamCodec<RegistryFriendlyByteBuf, OpenConfigScreenPayload> STREAM_CODEC =
		StreamCodec.composite(
			ByteBufCodecs.STRING_UTF8,
			OpenConfigScreenPayload::configJson,
			OpenConfigScreenPayload::new
		);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
