package dev.vesper.ai.ollama;

import java.util.List;
import java.util.Map;

/**
 * Payload sent to Ollama /api/chat endpoint.
 */
public record OllamaChatRequest(
	String model,
	List<OllamaChatMessage> messages,
	boolean stream,
	Map<String, Object> options
) {
	public static OllamaChatRequest of(String model, List<OllamaChatMessage> messages, double temperature, int maxTokens) {
		Map<String, Object> options = Map.of(
			"temperature", temperature,
			"num_predict", maxTokens
		);
		return new OllamaChatRequest(model, messages, false, options);
	}
}

