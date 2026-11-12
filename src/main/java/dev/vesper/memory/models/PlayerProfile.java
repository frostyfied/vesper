package dev.vesper.memory.models;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Persistent profile representing a player's relationship, preferences,
 * and known facts remembered by Vesper across sessions.
 */
public class PlayerProfile {
	private UUID playerUuid;
	private String playerName;
	private String preferredNickname;
	private int rapportScore = 50; // 0 (hostile/cold) to 100 (deeply trusted companion)
	private int totalConversations = 0;
	private Map<String, String> preferences = new HashMap<>();
	private List<String> knownFacts = new ArrayList<>();
	private long firstMetTimestamp;
	private long lastInteractedTimestamp;

	public PlayerProfile() {
		this.firstMetTimestamp = System.currentTimeMillis();
		this.lastInteractedTimestamp = System.currentTimeMillis();
	}

	public PlayerProfile(UUID playerUuid, String playerName) {
		this();
		this.playerUuid = playerUuid;
		this.playerName = playerName;
		this.preferredNickname = playerName;
	}

	public UUID getPlayerUuid() {
		return playerUuid;
	}

	public void setPlayerUuid(UUID playerUuid) {
		this.playerUuid = playerUuid;
	}

	public String getPlayerName() {
		return playerName;
	}

	public void setPlayerName(String playerName) {
		this.playerName = playerName;
	}

	public String getPreferredNickname() {
		return preferredNickname != null && !preferredNickname.isBlank() ? preferredNickname : playerName;
	}

	public void setPreferredNickname(String preferredNickname) {
		this.preferredNickname = preferredNickname;
	}

	public int getRapportScore() {
		return Math.clamp(rapportScore, 0, 100);
	}

	public void setRapportScore(int rapportScore) {
		this.rapportScore = Math.clamp(rapportScore, 0, 100);
	}

	public void adjustRapport(int delta) {
		this.rapportScore = Math.clamp(this.rapportScore + delta, 0, 100);
	}

	public int getTotalConversations() {
		return totalConversations;
	}

	public void incrementTotalConversations() {
		this.totalConversations++;
		this.lastInteractedTimestamp = System.currentTimeMillis();
	}

	public Map<String, String> getPreferences() {
		if (preferences == null) preferences = new HashMap<>();
		return preferences;
	}

	public void setPreference(String key, String value) {
		getPreferences().put(key, value);
	}

	public List<String> getKnownFacts() {
		if (knownFacts == null) knownFacts = new ArrayList<>();
		return knownFacts;
	}

	public void addKnownFact(String fact) {
		if (!getKnownFacts().contains(fact)) {
			getKnownFacts().add(fact);
		}
	}

	public long getFirstMetTimestamp() {
		return firstMetTimestamp;
	}

	public long getLastInteractedTimestamp() {
		return lastInteractedTimestamp;
	}

	public void updateLastInteracted() {
		this.lastInteractedTimestamp = System.currentTimeMillis();
	}

	public String getRapportTier() {
		int r = getRapportScore();
		if (r >= 85) return "Devoted Companion";
		if (r >= 70) return "Trusted Friend";
		if (r >= 45) return "Friendly Ally";
		if (r >= 25) return "Cautious Acquaintance";
		return "Distant / Wary";
	}
}

