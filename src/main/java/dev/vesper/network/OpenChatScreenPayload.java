package dev.vesper.network;

import dev.vesper.Vesper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server-to-client packet instructing the client to open the dedicated Vesper conversation GUI
 * for the specified companion entity ID.
 */
public record OpenChatScreenPayload(int entityId) implements CustomPacketPayload {
	public static final Type<OpenChatScreenPayload> TYPE =
		new Type<>(Vesper.id("open_chat_screen"));
	public static final StreamCodec<RegistryFriendlyByteBuf, OpenChatScreenPayload> STREAM_CODEC =
		StreamCodec.composite(
			ByteBufCodecs.VAR_INT,
			OpenChatScreenPayload::entityId,
			OpenChatScreenPayload::new
		);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

