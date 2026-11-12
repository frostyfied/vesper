package dev.vesper.ai.ollama;

import com.google.gson.annotations.SerializedName;

/**
 * Deserialized response from Ollama /api/chat endpoint.
 */
public record OllamaChatResponse(
	String model,
	@SerializedName("created_at") String createdAt,
	OllamaChatMessage message,
	boolean done,
	@SerializedName("done_reason") String doneReason,
	@SerializedName("total_duration") long totalDuration,
	@SerializedName("load_duration") long loadDuration,
	@SerializedName("prompt_eval_count") int promptEvalCount,
	@SerializedName("eval_count") int evalCount
) {
	public String getContent() {
		if (message == null) {
			return "";
		}
		String text = message.content();
		if (text != null && !text.isBlank()) {
			return text.trim();
		}
		// If content is empty because the model spent its token budget on reasoning
		if ("length".equalsIgnoreCase(doneReason)) {
			return "[Model token budget exhausted during reasoning. Increase maxTokens in config/vesper/vesper.json]";
		}
		return "";
	}
}

