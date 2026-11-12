package dev.vesper.network;

import dev.vesper.Vesper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server-to-client packet delivering Vesper's spoken response and tool action feedback
 * back to the player's conversation interface.
 */
public record DialogueResponsePayload(
	int entityId,
	String userPrompt,
	String responseText,
	String toolFeedback,
	boolean isThinking
) implements CustomPacketPayload {
	public static final Type<DialogueResponsePayload> TYPE =
		new Type<>(Vesper.id("dialogue_response"));
	public static final StreamCodec<RegistryFriendlyByteBuf, DialogueResponsePayload> STREAM_CODEC =
		StreamCodec.composite(
			ByteBufCodecs.VAR_INT,
			DialogueResponsePayload::entityId,
			ByteBufCodecs.STRING_UTF8,
			DialogueResponsePayload::userPrompt,
			ByteBufCodecs.STRING_UTF8,
			DialogueResponsePayload::responseText,
			ByteBufCodecs.STRING_UTF8,
			DialogueResponsePayload::toolFeedback,
			ByteBufCodecs.BOOL,
			DialogueResponsePayload::isThinking,
			DialogueResponsePayload::new
		);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

