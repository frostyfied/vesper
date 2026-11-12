package dev.vesper;

import com.google.gson.Gson;
import dev.vesper.ai.chat.ConversationHistory;
import dev.vesper.ai.chat.VesperChatHandler;
import dev.vesper.ai.ollama.OllamaChatMessage;
import dev.vesper.ai.ollama.OllamaClient;
import dev.vesper.ai.ollama.OllamaHealthService;
import dev.vesper.ai.perception.PerceptionEngine;
import dev.vesper.ai.perception.SensorySnapshot;
import dev.vesper.ai.tools.ActionDispatcher;
import dev.vesper.ai.tools.ToolRegistry;
import dev.vesper.config.VesperConfig;
import dev.vesper.config.VesperConfigData;
import dev.vesper.entity.VesperEntity;
import dev.vesper.memory.MemoryManager;
import dev.vesper.network.*;
import dev.vesper.registry.ModCommands;
import dev.vesper.registry.ModEntities;
import dev.vesper.registry.ModItems;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

public class Vesper implements ModInitializer {
	public static final String MOD_ID = "vesper";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
	private static final Gson GSON = new Gson();

	@Override
	public void onInitialize() {
		LOGGER.info("Vesper AI Companion initializing...");
		VesperConfig.load();

		// Register S2C networking payloads
		PayloadTypeRegistry.playS2C().register(OpenConfigScreenPayload.TYPE, OpenConfigScreenPayload.STREAM_CODEC);
		PayloadTypeRegistry.playS2C().register(OpenChatScreenPayload.TYPE, OpenChatScreenPayload.STREAM_CODEC);
		PayloadTypeRegistry.playS2C().register(DialogueResponsePayload.TYPE, DialogueResponsePayload.STREAM_CODEC);
		PayloadTypeRegistry.playS2C().register(SyncChatHistoryPayload.TYPE, SyncChatHistoryPayload.STREAM_CODEC);

		// Register C2S networking payloads
		PayloadTypeRegistry.playC2S().register(UpdateConfigPayload.TYPE, UpdateConfigPayload.STREAM_CODEC);
		PayloadTypeRegistry.playC2S().register(SendDialoguePayload.TYPE, SendDialoguePayload.STREAM_CODEC);
		PayloadTypeRegistry.playC2S().register(CompanionActionPayload.TYPE, CompanionActionPayload.STREAM_CODEC);
		PayloadTypeRegistry.playC2S().register(RequestChatHistoryPayload.TYPE, RequestChatHistoryPayload.STREAM_CODEC);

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

		// Handle dialogue submissions from the dedicated conversation GUI
		ServerPlayNetworking.registerGlobalReceiver(SendDialoguePayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			context.server().execute(() -> {
				try {
					Entity entity = player.serverLevel().getEntity(payload.entityId());
					if (!(entity instanceof VesperEntity companion)) {
						return;
					}
					if (!companion.isOwnedBy(player) && companion.isTame()) {
						player.displayClientMessage(Component.literal("§c[Vesper] You are not the owner of this companion!"), false);
						return;
					}

					String rawText = payload.message();
					if (rawText == null || rawText.isBlank()) {
						return;
					}

					companion.setThinking(true);

					// Capture live perception and persistent multi-session memory
					SensorySnapshot snapshot = PerceptionEngine.capture(companion, player);
					VesperConfigData config = VesperConfig.get();

					String memoryContext = MemoryManager.buildMemoryPromptContext(player, companion);

					String effectiveSystemPrompt = config.systemPrompt + "\n\n" + PerceptionEngine.GROUNDING_RULES +
						"\n\n### Companion & World Memory:\n" + memoryContext +
						"\n\n### Current World Perception:\n" + snapshot.toPromptContext();

					List<OllamaChatMessage> messages = new ArrayList<>();
					messages.add(OllamaChatMessage.system(effectiveSystemPrompt));
					messages.addAll(MemoryManager.getRecentDialogueAsMessages(player, config.maxChatHistoryTurns * 2));
					messages.add(OllamaChatMessage.user(rawText));

					// Query Ollama asynchronously with function calling tools enabled
					OllamaClient client = new OllamaClient();
					client.chat(messages, ToolRegistry.getToolDefinitions()).thenAccept(response -> {
						context.server().execute(() -> companion.setThinking(false));
						ActionDispatcher.dispatch(player, companion, rawText, response, result -> {
							ServerPlayNetworking.send(player, new DialogueResponsePayload(
								companion.getId(),
								rawText,
								result.spokenText() != null ? result.spokenText() : "",
								result.toolFeedback() != null ? result.toolFeedback() : "",
								false
							));
						});
					}).exceptionally(ex -> {
						context.server().execute(() -> companion.setThinking(false));
						ServerPlayNetworking.send(player, new DialogueResponsePayload(
							companion.getId(),
							rawText,
							"Sorry, I encountered an error: " + ex.getMessage(),
							"Error",
							false
						));
						return null;
					});
				} catch (Exception ex) {
					LOGGER.error("Error processing SendDialoguePayload", ex);
					ServerPlayNetworking.send(player, new DialogueResponsePayload(
						payload.entityId(),
						payload.message(),
						"Error: " + ex.getMessage(),
						"Error",
						false
					));
				}
			});
		});

		// Handle quick companion actions (e.g. toggle sit/follow) from GUI
		ServerPlayNetworking.registerGlobalReceiver(CompanionActionPayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			context.server().execute(() -> {
				Entity entity = player.serverLevel().getEntity(payload.entityId());
				if (!(entity instanceof VesperEntity companion)) {
					return;
				}
				if (!companion.isOwnedBy(player) && companion.isTame()) {
					return;
				}

				String action = payload.action();
				if ("cycle_model".equalsIgnoreCase(action)) {
					String current = companion.getModelType();
					String next;
					String displayName;
					SoundEvent sound;

					if ("astromech".equalsIgnoreCase(current)) {
						next = "transformer";
						displayName = "Rollermech Transformer";
						sound = SoundEvents.PISTON_EXTEND;
					} else if ("transformer".equalsIgnoreCase(current)) {
						next = "sprite";
						displayName = "Celestial Sprite";
						sound = SoundEvents.AMETHYST_BLOCK_CHIME;
					} else {
						next = "astromech";
						displayName = "Astromech Droid";
						sound = SoundEvents.NOTE_BLOCK_CHIME.value();
					}

					companion.setModelType(next);
					VesperConfigData cfg = VesperConfig.get();
					cfg.companionModel = next;
					VesperConfig.set(cfg);

					companion.level().playSound(null, companion.blockPosition(), sound, SoundSource.NEUTRAL, 0.7F, 1.4F);
					player.displayClientMessage(
						Component.literal("§a[Vesper] Chassis switched to: §f" + displayName),
						true
					);
					return;
				}

				if ("toggle_sit".equalsIgnoreCase(action)) {
					boolean newSitState = !companion.isOrderedToSit();
					companion.setOrderedToSit(newSitState);
					companion.setJumping(false);
					companion.getNavigation().stop();

					if (newSitState) {
						companion.level().playSound(null, companion.blockPosition(), SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.NEUTRAL, 0.8F, 0.8F);
						player.displayClientMessage(Component.literal("§e[Vesper] Sitting and waiting here."), true);
					} else {
						companion.level().playSound(null, companion.blockPosition(), SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.NEUTRAL, 0.8F, 1.2F);
						player.displayClientMessage(Component.literal("§a[Vesper] Following you."), true);
					}
				}
			});
		});

		// Handle request for recent chat history when opening GUI
		ServerPlayNetworking.registerGlobalReceiver(RequestChatHistoryPayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			context.server().execute(() -> {
				List<OllamaChatMessage> pastMessages = MemoryManager.getRecentDialogueAsMessages(player, 30);
				String historyJson = GSON.toJson(pastMessages);
				ServerPlayNetworking.send(player, new SyncChatHistoryPayload(payload.entityId(), historyJson));
			});
		});

		// Graceful memory flush on server stop
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			LOGGER.info("Flushing Vesper memory repository before server shutdown...");
			MemoryManager.shutdown();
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
