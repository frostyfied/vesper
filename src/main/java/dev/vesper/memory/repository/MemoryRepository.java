package dev.vesper.memory.repository;

import dev.vesper.memory.models.ConversationTurn;
import dev.vesper.memory.models.MemorySummary;
import dev.vesper.memory.models.PlayerProfile;

import java.util.List;
import java.util.UUID;

/**
 * Storage abstraction for Tier 3 long-term memory.
 * Decouples JSON file storage from potential future SQLite or vector database implementations.
 */
public interface MemoryRepository {
	PlayerProfile getPlayerProfile(String worldId, UUID playerUuid, String playerName);
	void savePlayerProfile(String worldId, UUID playerUuid, PlayerProfile profile);

	List<ConversationTurn> getRecentConversations(String worldId, UUID playerUuid, int limit);
	void appendConversationTurn(String worldId, UUID playerUuid, ConversationTurn turn);
	void clearConversations(String worldId, UUID playerUuid);

	List<MemorySummary> getMemorySummaries(String worldId, UUID playerUuid);
	void addMemorySummary(String worldId, UUID playerUuid, MemorySummary summary);

	void flush();
	void shutdown();
}

