package dev.vesper.ai.chat;

import dev.vesper.ai.ollama.OllamaChatMessage;
import dev.vesper.ai.ollama.OllamaClient;
import dev.vesper.ai.perception.PerceptionEngine;
import dev.vesper.ai.perception.SensorySnapshot;
import dev.vesper.config.VesperConfig;
import dev.vesper.config.VesperConfigData;
import dev.vesper.entity.VesperEntity;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Handles ambient chat messages typed in game.
 * Automatically engages the LLM when normal chat listening is enabled.
 */
public class VesperChatHandler {

	private static final String GROUNDING_RULES = """
		CRITICAL BEHAVIORAL INSTRUCTIONS:
		1. STRICT GROUNDING: You MUST base all statements about the world, entities, items, and structures STRICTLY on the ### Current World Perception data below.
		2. NO HALLUCINATIONS: If an entity, mob, block, structure, or cave is NOT explicitly listed in your perception data, it DOES NOT EXIST to you. NEVER invent or hallucinate monsters, caves, structures, distances, or items.
		3. ADMIT UNKNOWN: If asked about something not in your perception data (e.g. caves, distant structures), plainly state that you cannot see or detect it from where you are standing.
		4. COORDINATES & ORIENTATION: Use the exact X, Y, Z coordinates and facing direction provided in your perception when asked for location, direction, or coordinates.
		5. NO PHYSICAL ACTIONS YET: You cannot attack, mine, or build yet. If ordered to attack or perform physical actions, explain in character that you cannot fight or interact physically yet, but offer verbal tactical advice instead.
		6. CONVERSATION CONTEXT: Stay consistent with previous dialogue turns. Speak warmly, concisely, and supportively in 1 to 3 sentences.
		""";

	public static void register() {
		ServerMessageEvents.CHAT_MESSAGE.register((message, sender, params) -> {
			VesperConfigData config = VesperConfig.get();
			if (!config.enableChatListening || config.chatCommandFallbackOnly) {
				return;
			}

			String rawText = message.signedContent();
			if (rawText == null || rawText.isBlank()) {
				return;
			}

			// Find companion associated with this player
			VesperEntity companion = findCompanion(sender);

			// Check hearing range if companion exists
			if (companion != null && config.hearingRange > 0) {
				double dist = companion.distanceTo(sender);
				if (dist > config.hearingRange) {
					return; // Player is too far away for companion to hear
				}
			}

			// Notify player that Vesper is processing
			sender.displayClientMessage(Component.literal("§b[Vesper is thinking...]"), false);

			// Capture live perception synchronously on the server thread
			SensorySnapshot snapshot = companion != null
				? PerceptionEngine.capture(companion, sender)
				: PerceptionEngine.captureFromPlayer(sender);

			String effectiveSystemPrompt = config.systemPrompt + "\n\n" + GROUNDING_RULES +
				"\n\n### Current World Perception:\n" + snapshot.toPromptContext();

			List<OllamaChatMessage> messages = new ArrayList<>();
			messages.add(OllamaChatMessage.system(effectiveSystemPrompt));
			messages.addAll(ConversationHistory.getRecentHistory());
			messages.add(OllamaChatMessage.user(rawText));

			String playerName = sender.getName().getString();

			// Asynchronous query to Ollama
			OllamaClient client = new OllamaClient();
			client.chat(messages).thenAccept(response -> {
				String reply = response.getContent();
				ConversationHistory.recordTurn(playerName, rawText, reply);

				// Broadcast to public chat so all players nearby hear her
				sender.server.execute(() -> {
					sender.server.getPlayerList().broadcastSystemMessage(
						Component.literal("§a[Vesper]: §f" + reply),
						false
					);
				});
			}).exceptionally(ex -> {
				sender.displayClientMessage(
					Component.literal("§c[Vesper Error]: " + ex.getMessage()),
					false
				);
				return null;
			});
		});
	}

	private static VesperEntity findCompanion(ServerPlayer player) {
		ServerLevel level = player.serverLevel();
		List<VesperEntity> list = level.getEntitiesOfClass(
			VesperEntity.class,
			player.getBoundingBox().inflate(64.0),
			v -> v.isAlive() && (v.isOwnedBy(player) || !v.isTame())
		);
		if (list.isEmpty()) {
			return null;
		}
		list.sort(Comparator.comparingDouble(player::distanceTo));
		return list.get(0);
	}
}

