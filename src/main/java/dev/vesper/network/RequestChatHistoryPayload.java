package dev.vesper.network;

import dev.vesper.Vesper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client-to-server packet requesting recent conversation history
 * when opening the dedicated conversation GUI.
 */
public record RequestChatHistoryPayload(int entityId) implements CustomPacketPayload {
	public static final Type<RequestChatHistoryPayload> TYPE =
		new Type<>(Vesper.id("request_chat_history"));
	public static final StreamCodec<RegistryFriendlyByteBuf, RequestChatHistoryPayload> STREAM_CODEC =
		StreamCodec.composite(
			ByteBufCodecs.VAR_INT,
			RequestChatHistoryPayload::entityId,
			RequestChatHistoryPayload::new
		);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

