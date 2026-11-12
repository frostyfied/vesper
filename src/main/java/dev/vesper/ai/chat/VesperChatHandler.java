package dev.vesper.ai.chat;

import dev.vesper.Vesper;
import dev.vesper.ai.ollama.OllamaChatMessage;
import dev.vesper.ai.ollama.OllamaClient;
import dev.vesper.ai.perception.PerceptionEngine;
import dev.vesper.ai.perception.SensorySnapshot;
import dev.vesper.ai.tools.ActionDispatcher;
import dev.vesper.ai.tools.ToolRegistry;
import dev.vesper.config.VesperConfig;
import dev.vesper.config.VesperConfigData;
import dev.vesper.entity.VesperEntity;
import dev.vesper.memory.MemoryManager;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Handles ambient chat messages typed in game.
 * Automatically engages the LLM with tool calling and perception when normal chat listening is enabled.
 */
public class VesperChatHandler {

	public static void register() {
		ServerMessageEvents.CHAT_MESSAGE.register((message, sender, params) -> {
			try {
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
				if (companion != null) {
					companion.setThinking(true);
				}

				// Capture live perception and persistent memory context
				SensorySnapshot snapshot = companion != null
					? PerceptionEngine.capture(companion, sender)
					: PerceptionEngine.captureFromPlayer(sender);

				String memoryContext = MemoryManager.buildMemoryPromptContext(sender, companion);

				String effectiveSystemPrompt = config.systemPrompt + "\n\n" + PerceptionEngine.GROUNDING_RULES +
					"\n\n### Companion & World Memory:\n" + memoryContext +
					"\n\n### Current World Perception:\n" + snapshot.toPromptContext();

				List<OllamaChatMessage> messages = new ArrayList<>();
				messages.add(OllamaChatMessage.system(effectiveSystemPrompt));
				messages.addAll(MemoryManager.getRecentDialogueAsMessages(sender, config.maxChatHistoryTurns * 2));
				messages.add(OllamaChatMessage.user(rawText));

				// Asynchronous query to Ollama with tools enabled
				OllamaClient client = new OllamaClient();
				client.chat(messages, ToolRegistry.getToolDefinitions()).thenAccept(response -> {
					if (companion != null && sender.getServer() != null) {
						sender.getServer().execute(() -> companion.setThinking(false));
					}
					ActionDispatcher.dispatch(sender, companion, rawText, response);
				}).exceptionally(ex -> {
					if (companion != null && sender.getServer() != null) {
						sender.getServer().execute(() -> companion.setThinking(false));
					}
					sender.displayClientMessage(
						Component.literal("§c[Vesper Error]: " + ex.getMessage()),
						false
					);
					return null;
				});
			} catch (Exception ex) {
				Vesper.LOGGER.error("Error processing ambient chat in VesperChatHandler", ex);
				sender.displayClientMessage(Component.literal("§c[Vesper Error]: " + ex.getMessage()), false);
			}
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

