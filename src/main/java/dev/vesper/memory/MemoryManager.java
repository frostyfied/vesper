package dev.vesper.memory;

import dev.vesper.ai.ollama.OllamaChatMessage;
import dev.vesper.entity.VesperEntity;
import dev.vesper.memory.models.ConversationTurn;
import dev.vesper.memory.models.PlayerProfile;
import dev.vesper.memory.models.WorldLandmark;
import dev.vesper.memory.models.WorldMilestone;
import dev.vesper.memory.repository.JsonMemoryRepository;
import dev.vesper.memory.repository.MemoryRepository;
import dev.vesper.memory.world.VesperWorldData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Central coordinator for the 3-Tier Persistent Memory System:
 * - Tier 1: Real-time Companion Entity State & Emotion (NBT)
 * - Tier 2: World Knowledge, Home Base, Landmarks, & Milestones (SavedData)
 * - Tier 3: Modular External JSON Storage (profile.json, conversations.json, summaries.json)
 */
public class MemoryManager {

	private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
	private static final MemoryRepository repository = new JsonMemoryRepository();

	public static MemoryRepository getRepository() {
		return repository;
	}

	public static String getWorldKey(ServerLevel level) {
		VesperWorldData worldData = VesperWorldData.get(level);
		String worldName = level.getServer().getWorldData().getLevelName();
		String safeWorldName = worldName.replaceAll("[^a-zA-Z0-9-_]", "_");
		String idPrefix = worldData.getWorldId().length() >= 8 ? worldData.getWorldId().substring(0, 8) : worldData.getWorldId();
		return safeWorldName + "_" + idPrefix;
	}

	public static PlayerProfile getProfile(ServerPlayer player) {
		String worldKey = getWorldKey(player.serverLevel());
		return repository.getPlayerProfile(worldKey, player.getUUID(), player.getName().getString());
	}

	/**
	 * Records a conversation turn into persistent long-term storage, updates player profile rapport,
	 * increments companion interaction count, and adjusts real-time companion mood.
	 */
	public static void recordTurn(
		ServerPlayer player,
		@Nullable VesperEntity companion,
		String userPrompt,
		String assistantResponse,
		@Nullable String toolAction
	) {
		String worldKey = getWorldKey(player.serverLevel());
		String timestamp = LocalDateTime.now().format(TIME_FORMAT);

		// 1. Record to persistent conversation history (conversations.json)
		ConversationTurn turn = new ConversationTurn(
			timestamp,
			player.getName().getString(),
			userPrompt,
			assistantResponse,
			toolAction != null ? toolAction : ""
		);
		repository.appendConversationTurn(worldKey, player.getUUID(), turn);

		// 2. Update player profile (profile.json)
		PlayerProfile profile = repository.getPlayerProfile(worldKey, player.getUUID(), player.getName().getString());
		profile.incrementTotalConversations();
		// Gradual positive rapport growth with continuous dialogue (1 point per 2 turns up to 100)
		if (profile.getTotalConversations() % 2 == 0 && profile.getRapportScore() < 100) {
			profile.adjustRapport(1);
		}
		repository.savePlayerProfile(worldKey, player.getUUID(), profile);

		// 3. Update companion entity real-time state (Tier 1 NBT)
		if (companion != null) {
			companion.incrementInteractionCount();
			companion.setRapport(profile.getRapportScore());

			if (companion.getHealth() < 8.0f) {
				companion.setMood("Injured and cautious");
			} else if (profile.getRapportScore() >= 80) {
				companion.setMood("Cheerful and deeply bonded");
			} else if (profile.getRapportScore() >= 50) {
				companion.setMood("Friendly and alert");
			} else {
				companion.setMood("Attentive and reserved");
			}
		}
	}

	/**
	 * Retrieves recent dialogue turns formatted for Ollama message sequence.
	 */
	public static List<OllamaChatMessage> getRecentDialogueAsMessages(ServerPlayer player, int limit) {
		String worldKey = getWorldKey(player.serverLevel());
		List<ConversationTurn> turns = repository.getRecentConversations(worldKey, player.getUUID(), limit);
		List<OllamaChatMessage> messages = new ArrayList<>();
		for (ConversationTurn turn : turns) {
			messages.add(OllamaChatMessage.user(turn.userMessage()));
			messages.add(OllamaChatMessage.assistant(turn.assistantResponse()));
		}
		return messages;
	}

	/**
	 * Builds a concise, token-budgeted memory context string (< 120 tokens)
	 * injected into Ollama's prompt for deep contextual grounding.
	 */
	public static String buildMemoryPromptContext(ServerPlayer player, @Nullable VesperEntity companion) {
		StringBuilder sb = new StringBuilder();

		// Tier 1: Companion Entity State
		if (companion != null) {
			sb.append(String.format("Companion State: Mood: %s | Rapport: %d/100 (%s) | Total Interactions: %d | Traits: %s\n",
				companion.getMood(),
				companion.getRapport(),
				companion.getRapportTier(),
				companion.getInteractionCount(),
				companion.getPersonality()
			));
		}

		// Tier 3: Player Profile
		PlayerProfile profile = getProfile(player);
		sb.append(String.format("Player Profile: %s | Status: %s (Rapport %d/100) | Known Facts: %s\n",
			profile.getPreferredNickname(),
			profile.getRapportTier(),
			profile.getRapportScore(),
			profile.getKnownFacts().isEmpty() ? "None recorded yet" : String.join(", ", profile.getKnownFacts())
		));

		// Tier 2: World Knowledge & Milestones
		VesperWorldData worldData = VesperWorldData.get(player.serverLevel());
		sb.append(String.format("World Home: %s\n", worldData.getHomeFormatted()));

		if (!worldData.getLandmarks().isEmpty()) {
			sb.append("Landmarks: ");
			List<String> list = new ArrayList<>();
			for (WorldLandmark lm : worldData.getLandmarks().values()) {
				list.add(lm.name() + " (" + lm.x() + "," + lm.y() + "," + lm.z() + ")");
			}
			sb.append(String.join(", ", list)).append("\n");
		}

		if (!worldData.getMilestones().isEmpty()) {
			sb.append("Recent Milestones: ");
			List<WorldMilestone> list = worldData.getMilestones();
			int start = Math.max(0, list.size() - 3);
			List<String> msStrings = new ArrayList<>();
			for (int i = start; i < list.size(); i++) {
				msStrings.add(list.get(i).title());
			}
			sb.append(String.join("; ", msStrings)).append("\n");
		}

		return sb.toString().trim();
	}

	public static void shutdown() {
		repository.shutdown();
	}
}

