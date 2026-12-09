package dev.vesper.config;

/**
 * Data model for Vesper configuration.
 * Stores all configurable parameters for AI deliberation, ambient chat listening,
 * companion locomotion/physics, and world perception.
 */
public class VesperConfigData {
	// AI & Ollama Engine
	public String ollamaUrl = "http://localhost:11434";
	public String model = "llama3.1:8b";
	public double temperature = 0.7;
	public int requestTimeoutSeconds = 30;
	public int maxTokens = 512;
	public String systemPrompt = "You are Vesper, a loyal and intelligent astromech droid companion in Minecraft. You speak concisely, supportively, and naturally, occasionally adding subtle sound expressions (*beep*, *chirp*, *whistle*). You are aware of your surroundings, follow your owner, and assist them during their adventures.";

	// Chat & Ambient Triggers
	public boolean enableChatListening = true;
	public boolean chatCommandFallbackOnly = false;
	public double hearingRange = 32.0;
	public int maxChatHistoryTurns = 10;

	// Locomotion & Entity Physics
	public double baseMovementSpeed = 0.23;
	public double sprintMultiplier = 1.3;
	public double stepHeight = 1.0;
	public float followStartDistance = 3.5f;
	public float followStopDistance = 2.0f;
	public float teleportDistance = 24.0f;
	public double maxHealth = 20.0;
	public float fallDamageBuffer = 4.0f;

	// Appearance & Model Selection
	public String companionModel = "astromech"; // "astromech", "transformer", or "sprite"

	// Local Voice Pipeline (STT & TTS)
	public boolean enableVoice = true;
	public String voiceServiceUrl = "http://localhost:5050";
	public String ttsVoice = "am_michael";
	public double ttsSpeed = 1.0;
	public boolean enablePositionalAudio = true;

	// World Perception
	public double entityScanRadius = 16.0;
	public int maxEntitiesReported = 6;
	public int poiScanRadius = 6;
	public int maxPoisReported = 5;

	public VesperConfigData() {
	}
}
