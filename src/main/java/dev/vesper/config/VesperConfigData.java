package dev.vesper.config;

/**
 * Data model for Vesper configuration.
 */
public class VesperConfigData {
	public String ollamaUrl = "http://localhost:11434";
	public String model = "llama3.1:8b";
	public double temperature = 0.7;
	public int requestTimeoutSeconds = 30;
	public int maxTokens = 512;
	public String systemPrompt = "You are Vesper, a loyal and intelligent companion in Minecraft. You speak concisely, supportively, and naturally. You are aware of your surroundings, follow your owner, and assist them during their adventures.";

	public VesperConfigData() {
	}
}

