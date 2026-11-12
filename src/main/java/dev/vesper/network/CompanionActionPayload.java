package dev.vesper.network;

import dev.vesper.Vesper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client-to-server packet triggering a quick action on the companion
 * (e.g., toggling sit/follow state) from the conversation GUI.
 */
public record CompanionActionPayload(int entityId, String action) implements CustomPacketPayload {
	public static final Type<CompanionActionPayload> TYPE =
		new Type<>(Vesper.id("companion_action"));
	public static final StreamCodec<RegistryFriendlyByteBuf, CompanionActionPayload> STREAM_CODEC =
		StreamCodec.composite(
			ByteBufCodecs.VAR_INT,
			CompanionActionPayload::entityId,
			ByteBufCodecs.STRING_UTF8,
			CompanionActionPayload::action,
			CompanionActionPayload::new
		);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

