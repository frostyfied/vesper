package dev.vesper;

import dev.vesper.ai.chat.VesperChatHandler;
import dev.vesper.ai.ollama.OllamaHealthService;
import dev.vesper.config.VesperConfig;
import dev.vesper.config.VesperConfigData;
import dev.vesper.entity.VesperEntity;
import dev.vesper.network.OpenConfigScreenPayload;
import dev.vesper.network.UpdateConfigPayload;
import dev.vesper.registry.ModCommands;
import dev.vesper.registry.ModEntities;
import dev.vesper.registry.ModItems;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class Vesper implements ModInitializer {
	public static final String MOD_ID = "vesper";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		LOGGER.info("Vesper AI Companion initializing...");
		VesperConfig.load();

		// Register networking payloads
		PayloadTypeRegistry.playS2C().register(OpenConfigScreenPayload.TYPE, OpenConfigScreenPayload.STREAM_CODEC);
		PayloadTypeRegistry.playC2S().register(UpdateConfigPayload.TYPE, UpdateConfigPayload.STREAM_CODEC);

		// Handle client configuration updates with live world entity synchronization
		ServerPlayNetworking.registerGlobalReceiver(UpdateConfigPayload.TYPE, (payload, context) -> {
			context.server().execute(() -> {
				VesperConfigData updated = VesperConfig.fromJson(payload.configJson());
				VesperConfig.set(updated);

				// Real-time synchronization: update attributes and goals on all loaded companions
				for (ServerLevel level : context.server().getAllLevels()) {
					for (Entity entity : level.getAllEntities()) {
						if (entity instanceof VesperEntity vesper) {
							vesper.applyConfigSettings(updated);
						}
					}
				}

				context.player().displayClientMessage(
					Component.literal("§a[Vesper] Configuration saved and applied to live companions."),
					false
				);
			});
		});

		ModEntities.register();
		ModItems.register();
		ModCommands.register();
		OllamaHealthService.register();
		VesperChatHandler.register();
	}

	public static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
	}
}

