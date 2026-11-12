package dev.vesper.memory.models;

/**
 * Episodic memory summary extracted from conversations and shared experiences.
 */
public record MemorySummary(
	String id,
	String timestamp,
	String category,
	String summary,
	int importance
) {}

