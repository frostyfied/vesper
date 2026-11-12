package dev.vesper.memory.models;

/**
 * Immutable record representing an individual dialogue turn between a player and Vesper.
 */
public record ConversationTurn(
	String timestamp,
	String playerName,
	String userMessage,
	String assistantResponse,
	String toolAction
) {
	public ConversationTurn(String timestamp, String playerName, String userMessage, String assistantResponse) {
		this(timestamp, playerName, userMessage, assistantResponse, "");
	}
}

