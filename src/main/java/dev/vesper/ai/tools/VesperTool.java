package dev.vesper.ai.tools;

import java.util.Map;

/**
 * Base contract for all server-authoritative companion action tools.
 */
public interface VesperTool {

	/**
	 * Unique tool identifier matching the LLM function name (e.g. follow_player, stay_here, speak_message).
	 */
	String name();

	/**
	 * Human-readable description instructing the LLM when and how to call this tool.
	 */
	String description();

	/**
	 * JSON Schema describing accepted arguments.
	 */
	Map<String, Object> parametersSchema();

	/**
	 * Executes the tool action synchronously on the Minecraft server thread.
	 */
	ToolExecutionResult execute(TaskExecutionContext context);

	/**
	 * Converts this tool into the OpenAI/Ollama function calling schema.
	 */
	default Map<String, Object> toOllamaToolDefinition() {
		return Map.of(
			"type", "function",
			"function", Map.of(
				"name", name(),
				"description", description(),
				"parameters", parametersSchema()
			)
		);
	}
}

