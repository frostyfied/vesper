package dev.vesper.ai.chat;

import com.google.gson.Gson;
import dev.vesper.Vesper;
import dev.vesper.ai.ollama.OllamaChatMessage;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Thread-safe conversation history buffer and persistent chat logger.
 * Maintains a rolling context window for continuous dialogue and records all turns to config/vesper/chat.log.
 */
public class ConversationHistory {

	private static final int MAX_HISTORY_MESSAGES = 10; // 5 full user+assistant exchanges
	private static final Path LOG_DIR = FabricLoader.getInstance().getConfigDir().resolve("vesper");
	private static final Path LOG_FILE = LOG_DIR.resolve("chat.log");
	private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

	private static final List<OllamaChatMessage> history = Collections.synchronizedList(new ArrayList<>());

	/**
	 * Returns an unmodifiable snapshot of recent conversation messages for prompt assembly.
	 */
	public static synchronized List<OllamaChatMessage> getRecentHistory() {
		return new ArrayList<>(history);
	}

	/**
	 * Returns recent conversation messages serialized to JSON format for network synchronization.
	 */
	public static synchronized String getRecentHistoryJson() {
		return new Gson().toJson(history);
	}

	/**
	 * Records a conversation turn into memory and appends to the on-disk chat log.
	 */
	public static synchronized void recordTurn(String playerName, String userMessage, String assistantResponse) {
		history.add(OllamaChatMessage.user(userMessage));
		history.add(OllamaChatMessage.assistant(assistantResponse));

		// Prune older messages if exceeding sliding window
		int maxMessages = Math.max(2, dev.vesper.config.VesperConfig.get().maxChatHistoryTurns * 2);
		while (history.size() > maxMessages) {
			history.remove(0);
		}

		// Append to chat.log
		logToFile(playerName, userMessage, assistantResponse);
	}

	/**
	 * Clears the active conversation buffer.
	 */
	public static synchronized void clear() {
		history.clear();
	}

	/**
	 * Gets the count of messages currently in the short-term memory buffer.
	 */
	public static synchronized int getHistorySize() {
		return history.size();
	}

	public static Path getLogFilePath() {
		return LOG_FILE;
	}

	private static void logToFile(String playerName, String userMessage, String assistantResponse) {
		try {
			if (!Files.exists(LOG_DIR)) {
				Files.createDirectories(LOG_DIR);
			}

			String timestamp = LocalDateTime.now().format(TIME_FORMAT);
			String entry = String.format("[%s] [Player: %s] %s%n[%s] [Vesper] %s%n%n",
				timestamp, playerName, userMessage, timestamp, assistantResponse);

			Files.writeString(LOG_FILE, entry, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
		} catch (IOException e) {
			Vesper.LOGGER.error("Failed to append to Vesper chat log at {}", LOG_FILE, e);
		}
	}
}

