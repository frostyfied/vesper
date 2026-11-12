package dev.vesper.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.vesper.Vesper;
import net.fabricmc.loader.api.FabricLoader;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Server-authoritative configuration manager for Vesper.
 * Handles persistent storage of Ollama endpoints, model selection, and behavioral prompts.
 */
public class VesperConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path CONFIG_DIR = FabricLoader.getInstance().getConfigDir().resolve("vesper");
	private static final Path CONFIG_FILE = CONFIG_DIR.resolve("vesper.json");

	private static VesperConfigData currentConfig = new VesperConfigData();

	public static synchronized void load() {
		if (!Files.exists(CONFIG_FILE)) {
			Vesper.LOGGER.info("No Vesper configuration found. Creating default configuration at: {}", CONFIG_FILE);
			save();
			return;
		}

		try (BufferedReader reader = Files.newBufferedReader(CONFIG_FILE)) {
			VesperConfigData loaded = GSON.fromJson(reader, VesperConfigData.class);
			if (loaded != null) {
				currentConfig = loaded;
				Vesper.LOGGER.info("Vesper configuration loaded successfully (Model: {}, URL: {})", currentConfig.model, currentConfig.ollamaUrl);
			} else {
				Vesper.LOGGER.warn("Vesper configuration file was empty. Using defaults.");
				save();
			}
		} catch (Exception e) {
			Vesper.LOGGER.error("Failed to load Vesper configuration from {}. Falling back to default settings.", CONFIG_FILE, e);
		}
	}

	public static synchronized void save() {
		try {
			if (!Files.exists(CONFIG_DIR)) {
				Files.createDirectories(CONFIG_DIR);
			}

			try (BufferedWriter writer = Files.newBufferedWriter(CONFIG_FILE)) {
				GSON.toJson(currentConfig, writer);
			}
		} catch (IOException e) {
			Vesper.LOGGER.error("Failed to save Vesper configuration to {}", CONFIG_FILE, e);
		}
	}

	public static synchronized VesperConfigData get() {
		return currentConfig;
	}

	public static synchronized void set(VesperConfigData config) {
		if (config != null) {
			currentConfig = config;
			save();
		}
	}

	public static String toJson(VesperConfigData data) {
		return GSON.toJson(data);
	}

	public static VesperConfigData fromJson(String json) {
		try {
			VesperConfigData data = GSON.fromJson(json, VesperConfigData.class);
			return data != null ? data : new VesperConfigData();
		} catch (Exception e) {
			Vesper.LOGGER.error("Failed to parse Vesper config JSON", e);
			return new VesperConfigData();
		}
	}
}

