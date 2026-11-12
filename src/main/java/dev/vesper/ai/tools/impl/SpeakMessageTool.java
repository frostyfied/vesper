package dev.vesper.ai.tools.impl;

import dev.vesper.ai.tools.TaskExecutionContext;
import dev.vesper.ai.tools.ToolExecutionResult;
import dev.vesper.ai.tools.VesperTool;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Map;

/**
 * Commands Vesper to speak a conversational statement, observation, or answer aloud in chat.
 */
public class SpeakMessageTool implements VesperTool {

	@Override
	public String name() {
		return "speak_message";
	}

	@Override
	public String description() {
		return "Speaks a message, answer, or tactical observation aloud to the player in game chat.";
	}

	@Override
	public Map<String, Object> parametersSchema() {
		return Map.of(
			"type", "object",
			"properties", Map.of(
				"message", Map.of(
					"type", "string",
					"description", "The dialogue message to speak aloud to the player."
				)
			),
			"required", List.of("message")
		);
	}

	@Override
	public ToolExecutionResult execute(TaskExecutionContext context) {
		String message = context.getStringArgument("message", "");
		if (message.isBlank()) {
			return ToolExecutionResult.failed("No message specified to speak.");
		}

		if (context.level() != null && context.level().getServer() != null) {
			context.level().getServer().getPlayerList().broadcastSystemMessage(
				Component.literal("§a[Vesper]: §f" + message),
				false
			);
		} else if (context.player() != null) {
			context.player().displayClientMessage(
				Component.literal("§a[Vesper]: §f" + message),
				false
			);
		}

		return ToolExecutionResult.completed(message);
	}
}

