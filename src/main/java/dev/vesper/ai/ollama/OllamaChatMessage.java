package dev.vesper.ai.ollama;

/**
 * Represents a single chat message turn in Ollama API.
 * Supports both final content and internal reasoning/thinking fields.
 */
public record OllamaChatMessage(String role, String content, String thinking) {
	public OllamaChatMessage(String role, String content) {
		this(role, content, null);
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
}

