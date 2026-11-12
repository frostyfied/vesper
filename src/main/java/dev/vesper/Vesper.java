package dev.vesper;

import dev.vesper.ai.ollama.OllamaHealthService;
import dev.vesper.config.VesperConfig;
import dev.vesper.network.OpenConfigScreenPayload;
import dev.vesper.registry.ModCommands;
import dev.vesper.registry.ModEntities;
import dev.vesper.registry.ModItems;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class Vesper implements ModInitializer {
	public static final String MOD_ID = "vesper";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		LOGGER.info("Vesper AI Companion initializing...");
		VesperConfig.load();
		PayloadTypeRegistry.playS2C().register(OpenConfigScreenPayload.TYPE, OpenConfigScreenPayload.STREAM_CODEC);
		ModEntities.register();
		ModItems.register();
		ModCommands.register();
		OllamaHealthService.register();
	}

	public static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
	}
}

