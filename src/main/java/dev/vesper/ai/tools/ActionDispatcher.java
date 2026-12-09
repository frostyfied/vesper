package dev.vesper.ai.tools;

import dev.vesper.Vesper;
import dev.vesper.ai.chat.ConversationHistory;
import dev.vesper.ai.ollama.OllamaChatResponse;
import dev.vesper.ai.ollama.OllamaToolCall;
import dev.vesper.entity.VesperEntity;
import dev.vesper.memory.MemoryManager;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Server-authoritative action dispatcher.
 * Safely executes LLM tool calls and speech actions on the Minecraft server tick thread.
 */
public class ActionDispatcher {

	public record DispatchResult(String spokenText, String toolFeedback, boolean executedAction) {}

	/**
	 * Dispatches an Ollama response (tool calls and/or dialogue content) on the main server thread.
	 */
	public static void dispatch(ServerPlayer player, VesperEntity companion, String userPrompt, OllamaChatResponse response) {
		dispatch(player, companion, userPrompt, response, null);
	}

	/**
	 * Dispatches an Ollama response and invokes a callback upon completion on the server thread.
	 */
	public static void dispatch(
		ServerPlayer player,
		VesperEntity companion,
		String userPrompt,
		OllamaChatResponse response,
		@Nullable Consumer<DispatchResult> onComplete
	) {
		if (player == null || player.server == null) {
			return;
		}

		MinecraftServer server = player.server;
		server.execute(() -> {
			if (companion != null) {
				companion.setThinking(false);
			}

			String spokenText = null;
			StringBuilder feedbackBuilder = new StringBuilder();
			boolean executedAction = false;
			String lastExecutedTool = null;

			// 1. Process Tool Calls if returned by the LLM
			if (response.message() != null && response.message().hasToolCalls()) {
				List<OllamaToolCall> calls = response.message().toolCalls();
				for (OllamaToolCall call : calls) {
					if (call.function() == null) continue;

					String toolName = call.function().name();
					Map<String, Object> args = call.function().getArgumentsMap();

					VesperTool tool = ToolRegistry.get(toolName);
					if (tool != null) {
						TaskExecutionContext context = TaskExecutionContext.of(player, companion, args);
						ToolExecutionResult result = tool.execute(context);
						executedAction = true;
						lastExecutedTool = toolName.toLowerCase();

						if (!feedbackBuilder.isEmpty()) {
							feedbackBuilder.append("; ");
						}
						feedbackBuilder.append(result.feedbackMessage());

						Vesper.LOGGER.info("Executed companion tool '{}': {}", toolName, result.feedbackMessage());

						if (toolName.equalsIgnoreCase("speak_message")) {
							spokenText = result.feedbackMessage();
						}
					} else {
						Vesper.LOGGER.warn("Unrecognized companion tool call: {}", toolName);
					}
				}
			}

			// 2. Process Raw Content if present
			String rawContent = response.getContent();
			if (rawContent != null && !rawContent.isBlank()) {
				spokenText = rawContent;
				server.getPlayerList().broadcastSystemMessage(
					Component.literal("§a[Vesper]: §f" + rawContent),
					false
				);
			}

			// 3. Fallback dynamic verbal confirmation if an action occurred without explicit speech
			if (spokenText == null && executedAction) {
				spokenText = generateFallbackDialogue(companion, lastExecutedTool);
				server.getPlayerList().broadcastSystemMessage(
					Component.literal("§a[Vesper]: §f" + spokenText),
					false
				);
			}

			// 4. Record turn into Tier 3 persistent memory, player profile, and chat log
			if (spokenText != null) {
				MemoryManager.recordTurn(player, companion, userPrompt, spokenText, feedbackBuilder.toString());
				ConversationHistory.recordTurn(player.getName().getString(), userPrompt, spokenText);
			}

			// 5. Notify completion callback if registered
			if (onComplete != null) {
				onComplete.accept(new DispatchResult(spokenText, feedbackBuilder.toString(), executedAction));
			}
		});
	}

	private static final java.util.Random RNG = new java.util.Random();

	private static String generateFallbackDialogue(VesperEntity companion, @Nullable String lastTool) {
		String chassis = companion != null ? companion.getModelType() : "astromech";
		boolean sitting = companion != null && companion.isOrderedToSit();

		if (sitting || "stay_here".equals(lastTool)) {
			return switch (chassis) {
				case "transformer" -> pickRandom(
					"Anchoring defensive perimeter. Holding position here.",
					"Sentry stance active. Standing by for orders.",
					"Securing coordinates. Standing fast."
				);
				case "sprite" -> pickRandom(
					"Curling into starlight standby right here.",
					"Floating in place. I will watch over this spot.",
					"Resting my orbit. Call me when you are ready."
				);
				default -> pickRandom(
					"*low whistle* Powering down thrusters. I will wait right here.",
					"*gentle chirp* Holding position. Call me when you need me.",
					"Standing by right here for you.",
					"I will keep watch right here."
				);
			};
		}

		if ("follow_player".equals(lastTool)) {
			return switch (chassis) {
				case "transformer" -> pickRandom(
					"Rollermech systems engaged. Advancing on your coordinates.",
					"Forming escort perimeter. Right with you.",
					"Thrusters primed. Marching alongside you."
				);
				case "sprite" -> pickRandom(
					"Drifting with you through the starlight.",
					"Floating close. Lead the way!",
					"Orbiting by your shoulder."
				);
				default -> pickRandom(
					"*cheerful chirp* On my way, right beside you!",
					"*enthusiastic whistle* Keeping pace with you!",
					"Right with you! Let's keep exploring.",
					"Following your lead, commander.",
					"Matched your heading. Let's move!"
				);
			};
		}

		return switch (chassis) {
			case "transformer" -> "Action completed. Standing by.";
			case "sprite" -> "It is done. What shall we do next?";
			default -> "*beep* Task complete, commander.";
		};
	}

	private static String pickRandom(String... options) {
		return options[RNG.nextInt(options.length)];
	}
}
