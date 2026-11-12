package dev.vesper.memory.models;

/**
 * Named point of interest recorded in the world facts database.
 */
public record WorldLandmark(
	String name,
	String dimension,
	int x,
	int y,
	int z,
	String description
) {
	public String toFormattedString() {
		return String.format("%s (%d, %d, %d in %s): %s", name, x, y, z, dimension, description);
	}
}

