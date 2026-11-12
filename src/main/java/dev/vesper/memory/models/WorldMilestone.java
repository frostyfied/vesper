package dev.vesper.memory.models;

/**
 * Historical world milestone or major event shared with the companion.
 */
public record WorldMilestone(
	String timestamp,
	String title,
	String description
) {
	public String toFormattedString() {
		return String.format("[%s] %s: %s", timestamp, title, description);
	}
}

