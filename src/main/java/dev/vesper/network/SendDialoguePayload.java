package dev.vesper.network;

import dev.vesper.Vesper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client-to-server packet delivering a player's dialogue or command input
 * directly to their companion entity.
 */
public record SendDialoguePayload(int entityId, String message) implements CustomPacketPayload {
	public static final Type<SendDialoguePayload> TYPE =
		new Type<>(Vesper.id("send_dialogue"));
	public static final StreamCodec<RegistryFriendlyByteBuf, SendDialoguePayload> STREAM_CODEC =
		StreamCodec.composite(
			ByteBufCodecs.VAR_INT,
			SendDialoguePayload::entityId,
			ByteBufCodecs.STRING_UTF8,
			SendDialoguePayload::message,
			SendDialoguePayload::new
		);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

