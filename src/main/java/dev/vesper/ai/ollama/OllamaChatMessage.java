package dev.vesper.ai.ollama;

import com.google.gson.annotations.SerializedName;

import java.util.Collections;
import java.util.List;

/**
 * Represents a single chat message turn in Ollama API.
 * Supports content, internal reasoning/thinking, and tool calling arrays.
 */
public record OllamaChatMessage(
	String role,
	String content,
	String thinking,
	@SerializedName("tool_calls") List<OllamaToolCall> toolCalls
) {
	public OllamaChatMessage(String role, String content) {
		this(role, content, null, Collections.emptyList());
	}

	public OllamaChatMessage(String role, String content, String thinking) {
		this(role, content, thinking, Collections.emptyList());
	}

	public static OllamaChatMessage system(String content) {
		return new OllamaChatMessage("system", content);
	}

	public static OllamaChatMessage user(String content) {
		return new OllamaChatMessage("user", content);
	}

	public static OllamaChatMessage assistant(String content) {
		return new OllamaChatMessage("assistant", content);
	}

	public boolean hasToolCalls() {
		return toolCalls != null && !toolCalls.isEmpty();
	}
}
