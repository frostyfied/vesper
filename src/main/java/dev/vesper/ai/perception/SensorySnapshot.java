package dev.vesper.ai.perception;

import java.util.List;

/**
 * Compact, token-budgeted environmental context captured synchronously on the server thread.
 * Designed to provide the LLM with vital situational awareness under 250 tokens.
 */
public record SensorySnapshot(
	PlayerSnapshot player,
	CompanionSnapshot companion,
	EnvironmentSnapshot environment,
	List<EntitySnapshot> nearbyEntities,
	List<PointOfInterestSnapshot> pointsOfInterest
) {
	public record PlayerSnapshot(
		String name,
		int x,
		int y,
		int z,
		String facing,
		double distance,
		float health,
		float maxHealth,
		String mainHandItem,
		String offHandItem,
		List<String> armor
	) {}

	public record CompanionSnapshot(
		int x,
		int y,
		int z,
		String facing,
		float health,
		float maxHealth,
		String mode,
		String mainHandItem
	) {}

	public record EnvironmentSnapshot(
		String dimension,
		String biome,
		String timeOfDay,
		long dayNumber,
		String weather,
		int lightLevel
	) {}

	public record EntitySnapshot(
		String name,
		String category,
		double distance,
		boolean isHostile
	) {}

	public record PointOfInterestSnapshot(
		String name,
		String category,
		int x,
		int y,
		int z,
		double distance
	) {}

	/**
	 * Formats this snapshot into a dense, token-efficient string representation.
	 * Target token budget: 60 - 150 tokens.
	 */
	public String toPromptContext() {
		StringBuilder sb = new StringBuilder();

		// Environment
		sb.append("[Environment]: ")
			.append(capitalize(environment.dimension())).append(" | ")
			.append(formatBiome(environment.biome())).append(" | ")
			.append(environment.timeOfDay()).append(" (")
			.append(environment.weather()).append(", Day ").append(environment.dayNumber()).append(") | ")
			.append("Light: ").append(environment.lightLevel()).append("\n");

		// Player
		sb.append("[Player]: ").append(player.name());
		if (player.distance() >= 0) {
			sb.append(String.format(" at (%d, %d, %d, facing %s) | dist: %.1fm, HP: %.0f/%.0f",
				player.x(), player.y(), player.z(), player.facing(), player.distance(), player.health(), player.maxHealth()));
			if (!player.mainHandItem().equals("Empty")) {
				sb.append(", Hand: ").append(player.mainHandItem());
			}
			if (!player.offHandItem().equals("Empty")) {
				sb.append(", Offhand: ").append(player.offHandItem());
			}
			if (!player.armor().isEmpty()) {
				sb.append(", Armor: ").append(String.join(", ", player.armor()));
			}
		}
		sb.append("\n");

		// Companion
		sb.append(String.format("[Vesper]: at (%d, %d, %d, facing %s) | HP: %.0f/%.0f | Mode: %s",
			companion.x(), companion.y(), companion.z(), companion.facing(), companion.health(), companion.maxHealth(), companion.mode()));
		if (!companion.mainHandItem().equals("Empty")) {
			sb.append(" | Hand: ").append(companion.mainHandItem());
		}
		sb.append("\n");

		// Nearby Entities
		if (!nearbyEntities.isEmpty()) {
			sb.append("[Nearby Entities]: ");
			for (int i = 0; i < nearbyEntities.size(); i++) {
				EntitySnapshot e = nearbyEntities.get(i);
				if (i > 0) sb.append(", ");
				sb.append(String.format("%s (%s, %.1fm)", e.name(), e.category(), e.distance()));
			}
			sb.append("\n");
		} else {
			sb.append("[Nearby Entities]: None\n");
		}

		// Points of Interest
		if (!pointsOfInterest.isEmpty()) {
			sb.append("[Points of Interest]: ");
			for (int i = 0; i < pointsOfInterest.size(); i++) {
				PointOfInterestSnapshot poi = pointsOfInterest.get(i);
				if (i > 0) sb.append(", ");
				sb.append(String.format("%s (%.1fm)", poi.name(), poi.distance()));
			}
			sb.append("\n");
		} else {
			sb.append("[Points of Interest]: None\n");
		}

		return sb.toString().trim();
	}

	private static String capitalize(String text) {
		if (text == null || text.isEmpty()) return "";
		return Character.toUpperCase(text.charAt(0)) + text.substring(1).toLowerCase();
	}

	private static String formatBiome(String biome) {
		if (biome == null || biome.isEmpty()) return "Unknown";
		String[] parts = biome.split("_");
		StringBuilder sb = new StringBuilder();
		for (String part : parts) {
			if (!part.isEmpty()) {
				sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1)).append(" ");
			}
		}
		return sb.toString().trim();
	}
}

