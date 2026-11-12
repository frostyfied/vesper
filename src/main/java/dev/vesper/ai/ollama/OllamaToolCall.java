package dev.vesper.ai.ollama;

import com.google.gson.Gson;
import com.google.gson.annotations.SerializedName;

import java.util.Collections;
import java.util.Map;

/**
 * Representation of an Ollama tool call in chat responses.
 */
public record OllamaToolCall(
	@SerializedName("function") FunctionCall function
) {
	public record FunctionCall(
		String name,
		Object arguments
	) {
		@SuppressWarnings("unchecked")
		public Map<String, Object> getArgumentsMap() {
			if (arguments == null) {
				return Collections.emptyMap();
			}
			if (arguments instanceof Map<?, ?> map) {
				return (Map<String, Object>) map;
			}
			if (arguments instanceof String str && !str.isBlank()) {
				try {
					return new Gson().fromJson(str, Map.class);
				} catch (Exception ignored) {
				}
			}
			return Collections.emptyMap();
		}
	}
}

