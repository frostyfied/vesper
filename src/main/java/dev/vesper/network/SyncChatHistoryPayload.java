package dev.vesper.network;

import dev.vesper.Vesper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server-to-client packet synchronizing recent conversation history
 * to the client's conversation screen.
 */
public record SyncChatHistoryPayload(int entityId, String historyJson) implements CustomPacketPayload {
	public static final Type<SyncChatHistoryPayload> TYPE =
		new Type<>(Vesper.id("sync_chat_history"));
	public static final StreamCodec<RegistryFriendlyByteBuf, SyncChatHistoryPayload> STREAM_CODEC =
		StreamCodec.composite(
			ByteBufCodecs.VAR_INT,
			SyncChatHistoryPayload::entityId,
			ByteBufCodecs.STRING_UTF8,
			SyncChatHistoryPayload::historyJson,
			SyncChatHistoryPayload::new
		);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

