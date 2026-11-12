package dev.vesper.network;

import dev.vesper.Vesper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record OpenConfigScreenPayload() implements CustomPacketPayload {
	public static final Type<OpenConfigScreenPayload> TYPE =
		new Type<>(Vesper.id("open_config_screen"));
	public static final StreamCodec<RegistryFriendlyByteBuf, OpenConfigScreenPayload> STREAM_CODEC =
		StreamCodec.unit(new OpenConfigScreenPayload());

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
