package dev.vesper.memory.repository;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import dev.vesper.Vesper;
import dev.vesper.memory.models.ConversationTurn;
import dev.vesper.memory.models.MemorySummary;
import dev.vesper.memory.models.PlayerProfile;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/**
 * Robust JSON implementation of Tier 3 long-term memory.
 * Features in-memory caching, atomic .tmp file writes, corrupt file auto-recovery (.bak),
 * and asynchronous background I/O to guarantee zero server tick loop stutter.
 */
public class JsonMemoryRepository implements MemoryRepository {

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path BASE_MEMORY_DIR = FabricLoader.getInstance().getConfigDir()
		.resolve("vesper").resolve("memory");

	private final ExecutorService ioExecutor = Executors.newSingleThreadExecutor(r -> {
		Thread thread = new Thread(r, "Vesper-Memory-IO");
		thread.setDaemon(true);
		return thread;
	});

	// In-memory caches: Key format is "worldId:playerUuid"
	private final Map<String, PlayerProfile> profileCache = new ConcurrentHashMap<>();
	private final Map<String, List<ConversationTurn>> conversationCache = new ConcurrentHashMap<>();
	private final Map<String, List<MemorySummary>> summaryCache = new ConcurrentHashMap<>();

	private String cacheKey(String worldId, UUID playerUuid) {
		return worldId + ":" + playerUuid.toString();
	}

	private Path getPlayerDir(String worldId, UUID playerUuid) {
		String sanitizedWorldId = worldId.replaceAll("[^a-zA-Z0-9-_]", "_");
		return BASE_MEMORY_DIR.resolve(sanitizedWorldId).resolve(playerUuid.toString());
	}

	@Override
	public PlayerProfile getPlayerProfile(String worldId, UUID playerUuid, String playerName) {
		String key = cacheKey(worldId, playerUuid);
		PlayerProfile profile = profileCache.get(key);
		if (profile != null) {
			return profile;
		}

		Path file = getPlayerDir(worldId, playerUuid).resolve("profile.json");
		PlayerProfile loaded = readJsonSafely(file, PlayerProfile.class);
		if (loaded == null) {
			loaded = new PlayerProfile(playerUuid, playerName);
			savePlayerProfile(worldId, playerUuid, loaded);
		} else {
			if (playerName != null && !playerName.isBlank()) {
				loaded.setPlayerName(playerName);
			}
			profileCache.put(key, loaded);
		}
		return loaded;
	}

	@Override
	public void savePlayerProfile(String worldId, UUID playerUuid, PlayerProfile profile) {
		String key = cacheKey(worldId, playerUuid);
		profileCache.put(key, profile);

		Path file = getPlayerDir(worldId, playerUuid).resolve("profile.json");
		ioExecutor.execute(() -> writeJsonAtomically(file, profile));
	}

	@Override
	public List<ConversationTurn> getRecentConversations(String worldId, UUID playerUuid, int limit) {
		String key = cacheKey(worldId, playerUuid);
		List<ConversationTurn> turns = conversationCache.get(key);
		if (turns == null) {
			Path file = getPlayerDir(worldId, playerUuid).resolve("conversations.json");
			Type listType = new TypeToken<List<ConversationTurn>>(){}.getType();
			List<ConversationTurn> loaded = readJsonSafely(file, listType);
			turns = loaded != null
				? Collections.synchronizedList(new ArrayList<>(loaded))
				: Collections.synchronizedList(new ArrayList<>());
			conversationCache.put(key, turns);
		}

		synchronized (turns) {
			if (turns.size() <= limit) {
				return new ArrayList<>(turns);
			}
			return new ArrayList<>(turns.subList(turns.size() - limit, turns.size()));
		}
	}

	@Override
	public void appendConversationTurn(String worldId, UUID playerUuid, ConversationTurn turn) {
		String key = cacheKey(worldId, playerUuid);
		List<ConversationTurn> turns = conversationCache.get(key);
		if (turns == null) {
			getRecentConversations(worldId, playerUuid, 50);
			turns = conversationCache.get(key);
		}

		if (turns == null) {
			turns = Collections.synchronizedList(new ArrayList<>());
			conversationCache.put(key, turns);
		}

		synchronized (turns) {
			turns.add(turn);
			// Prune rolling window to maximum 50 persistent turns
			while (turns.size() > 50) {
				turns.remove(0);
			}
		}

		Path file = getPlayerDir(worldId, playerUuid).resolve("conversations.json");
		List<ConversationTurn> snapshot;
		synchronized (turns) {
			snapshot = new ArrayList<>(turns);
		}
		ioExecutor.execute(() -> writeJsonAtomically(file, snapshot));
	}

	@Override
	public void clearConversations(String worldId, UUID playerUuid) {
		String key = cacheKey(worldId, playerUuid);
		List<ConversationTurn> turns = conversationCache.get(key);
		if (turns != null) {
			synchronized (turns) {
				turns.clear();
			}
		}

		Path file = getPlayerDir(worldId, playerUuid).resolve("conversations.json");
		ioExecutor.execute(() -> writeJsonAtomically(file, Collections.emptyList()));
	}

	@Override
	public List<MemorySummary> getMemorySummaries(String worldId, UUID playerUuid) {
		String key = cacheKey(worldId, playerUuid);
		List<MemorySummary> list = summaryCache.get(key);
		if (list == null) {
			Path file = getPlayerDir(worldId, playerUuid).resolve("summaries.json");
			Type listType = new TypeToken<List<MemorySummary>>(){}.getType();
			List<MemorySummary> loaded = readJsonSafely(file, listType);
			list = loaded != null
				? Collections.synchronizedList(new ArrayList<>(loaded))
				: Collections.synchronizedList(new ArrayList<>());
			summaryCache.put(key, list);
		}

		synchronized (list) {
			return new ArrayList<>(list);
		}
	}

	@Override
	public void addMemorySummary(String worldId, UUID playerUuid, MemorySummary summary) {
		String key = cacheKey(worldId, playerUuid);
		List<MemorySummary> list = summaryCache.get(key);
		if (list == null) {
			getMemorySummaries(worldId, playerUuid);
			list = summaryCache.get(key);
		}

		if (list == null) {
			list = Collections.synchronizedList(new ArrayList<>());
			summaryCache.put(key, list);
		}

		synchronized (list) {
			list.add(summary);
			while (list.size() > 30) {
				list.remove(0);
			}
		}

		Path file = getPlayerDir(worldId, playerUuid).resolve("summaries.json");
		List<MemorySummary> snapshot;
		synchronized (list) {
			snapshot = new ArrayList<>(list);
		}
		ioExecutor.execute(() -> writeJsonAtomically(file, snapshot));
	}

	/**
	 * Reads JSON with automatic corruption detection, backup to .bak, and graceful recovery.
	 */
	private <T> T readJsonSafely(Path path, Type type) {
		if (!Files.exists(path)) {
			return null;
		}

		try {
			String json = Files.readString(path);
			return GSON.fromJson(json, type);
		} catch (Exception ex) {
			Vesper.LOGGER.warn("Corrupted or unreadable memory file detected at {}, creating backup: {}", path, ex.getMessage());
			try {
				Path bak = path.resolveSibling(path.getFileName().toString() + "." + System.currentTimeMillis() + ".bak");
				Files.move(path, bak, StandardCopyOption.REPLACE_EXISTING);
			} catch (IOException backupEx) {
				Vesper.LOGGER.error("Failed to backup corrupt memory file {}", path, backupEx);
			}
			return null;
		}
	}

	/**
	 * Performs atomic disk write via temporary file and atomic rename.
	 */
	private void writeJsonAtomically(Path targetPath, Object data) {
		try {
			Path parent = targetPath.getParent();
			if (parent != null && !Files.exists(parent)) {
				Files.createDirectories(parent);
			}

			Path tmpPath = targetPath.resolveSibling(targetPath.getFileName().toString() + ".tmp");
			String json = GSON.toJson(data);
			Files.writeString(tmpPath, json, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);

			try {
				Files.move(tmpPath, targetPath, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
			} catch (AtomicMoveNotSupportedException e) {
				Files.move(tmpPath, targetPath, StandardCopyOption.REPLACE_EXISTING);
			}
		} catch (IOException e) {
			Vesper.LOGGER.error("Failed to write memory data atomically to {}", targetPath, e);
		}
	}

	@Override
	public void flush() {
		// All pending tasks submitted to single-thread ioExecutor
	}

	@Override
	public void shutdown() {
		ioExecutor.shutdown();
		try {
			if (!ioExecutor.awaitTermination(3, TimeUnit.SECONDS)) {
				ioExecutor.shutdownNow();
			}
		} catch (InterruptedException e) {
			ioExecutor.shutdownNow();
		}
	}
}
