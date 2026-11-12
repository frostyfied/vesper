package dev.vesper.ai.ollama;

import dev.vesper.Vesper;
import dev.vesper.config.VesperConfig;
import dev.vesper.config.VesperConfigData;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Monitors Ollama connectivity and model readiness asynchronously.
 * Provides user feedback in server logs and chat without degrading server performance.
 */
public class OllamaHealthService {
	private static final AtomicBoolean hasAlertedPlayer = new AtomicBoolean(false);
	private static volatile boolean isOllamaAvailable = false;
	private static volatile boolean isModelAvailable = false;

	public static void register() {
		// Asynchronous check when the Minecraft server initializes
		ServerLifecycleEvents.SERVER_STARTED.register(OllamaHealthService::runHealthCheck);

		// Notify joining player if there is an issue with Ollama (only once per session)
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			if (!hasAlertedPlayer.get()) {
				checkAndNotifyPlayer(handler.getPlayer());
			}
		});
	}

	public static void runHealthCheck(MinecraftServer server) {
		VesperConfigData config = VesperConfig.get();
		OllamaClient client = new OllamaClient();

		Vesper.LOGGER.info("Checking connection to Ollama at {}...", config.ollamaUrl);

		client.checkConnection().thenAccept(connected -> {
			isOllamaAvailable = connected;
			if (!connected) {
				Vesper.LOGGER.warn("Could not connect to Ollama at {}. Ensure Ollama is running ('ollama serve').", config.ollamaUrl);
				isModelAvailable = false;
				return;
			}

			Vesper.LOGGER.info("Connected to Ollama successfully. Checking for model '{}'...", config.model);
			client.listModels().thenAccept(modelList -> {
				isModelAvailable = modelList.hasModel(config.model);
				if (isModelAvailable) {
					Vesper.LOGGER.info("Ollama model '{}' is installed and ready for Vesper.", config.model);
				} else {
					Vesper.LOGGER.warn("Ollama is online, but configured model '{}' was not found. Available models: {}",
						config.model,
						modelList.models().stream().map(OllamaModelList.OllamaModelItem::name).toList()
					);
				}
			});
		}).exceptionally(ex -> {
			Vesper.LOGGER.error("Error during Ollama health check: {}", ex.getMessage());
			isOllamaAvailable = false;
			isModelAvailable = false;
			return null;
		});
	}

	private static void checkAndNotifyPlayer(ServerPlayer player) {
		VesperConfigData config = VesperConfig.get();
		if (!isOllamaAvailable) {
			hasAlertedPlayer.set(true);
			player.displayClientMessage(
				Component.literal("§6[Vesper] Ollama was not detected at " + config.ollamaUrl + ". Run 'ollama serve' in your terminal to enable AI conversations."),
				false
			);
		} else if (!isModelAvailable) {
			hasAlertedPlayer.set(true);
			player.displayClientMessage(
				Component.literal("§e[Vesper] Ollama is online, but model '" + config.model + "' is missing. Run 'ollama pull " + config.model + "' to enable full companion features."),
				false
			);
		}
	}

	public static boolean isReady() {
		return isOllamaAvailable && isModelAvailable;
	}
}

