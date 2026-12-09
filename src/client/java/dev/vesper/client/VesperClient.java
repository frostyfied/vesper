package dev.vesper.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.vesper.Vesper;
import dev.vesper.client.gui.VesperChatScreen;
import dev.vesper.client.gui.VesperSettingsScreen;
import dev.vesper.client.render.VesperModel;
import dev.vesper.client.render.VesperModelLayers;
import dev.vesper.client.render.VesperRenderer;
import dev.vesper.client.render.VesperSpriteModel;
import dev.vesper.client.render.VesperTransformerModel;
import dev.vesper.client.voice.VesperVoiceClient;
import dev.vesper.client.voice.VesperVoicePlayer;
import dev.vesper.client.voice.VesperVoiceRecorder;
import dev.vesper.config.VesperConfig;
import dev.vesper.config.VesperConfigData;
import dev.vesper.entity.VesperEntity;
import dev.vesper.network.DialogueResponsePayload;
import dev.vesper.network.OpenChatScreenPayload;
import dev.vesper.network.OpenConfigScreenPayload;
import dev.vesper.network.SendDialoguePayload;
import dev.vesper.network.SyncChatHistoryPayload;
import dev.vesper.registry.ModEntities;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.EntityHitResult;
import org.lwjgl.glfw.GLFW;

import java.util.Comparator;
import java.util.List;

public class VesperClient implements ClientModInitializer {

	public static KeyMapping OPEN_CHAT_KEY;
	public static KeyMapping VOICE_TALK_KEY;

	private static boolean wasVoiceKeyDown = false;
	private static int activeVoiceCompanionId = -1;

	@Override
	public void onInitializeClient() {
		EntityModelLayerRegistry.registerModelLayer(VesperModelLayers.VESPER, VesperModel::createBodyLayer);
		EntityModelLayerRegistry.registerModelLayer(VesperModelLayers.TRANSFORMER, VesperTransformerModel::createBodyLayer);
		EntityModelLayerRegistry.registerModelLayer(VesperModelLayers.SPRITE, VesperSpriteModel::createBodyLayer);
		EntityRendererRegistry.register(ModEntities.VESPER, VesperRenderer::new);

		// Register dedicated conversation keybind (Default: V key)
		OPEN_CHAT_KEY = KeyBindingHelper.registerKeyBinding(new KeyMapping(
			"key.vesper.open_chat",
			InputConstants.Type.KEYSYM,
			GLFW.GLFW_KEY_V,
			"key.categories.vesper"
		));

		// Register push-to-talk microphone keybind (Default: G key)
		VOICE_TALK_KEY = KeyBindingHelper.registerKeyBinding(new KeyMapping(
			"key.vesper.voice_talk",
			InputConstants.Type.KEYSYM,
			GLFW.GLFW_KEY_G,
			"key.categories.vesper"
		));

		// Handle client tick for conversation keybind and push-to-talk voice recording
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			// 1. Text Chat GUI Keybind (V)
			while (OPEN_CHAT_KEY.consumeClick()) {
				if (client.player == null || client.level == null || client.screen != null) {
					continue;
				}

				VesperEntity companion = findTargetCompanion(client);
				if (companion != null) {
					client.setScreen(new VesperChatScreen(companion));
				} else {
					client.player.displayClientMessage(
						Component.literal("§e[Vesper] No companion found nearby. Tame or summon Vesper nearby to converse."),
						true
					);
				}
			}

			// 2. Push-to-Talk Voice Keybind (G)
			boolean isVoiceDown = VOICE_TALK_KEY.isDown();
			if (isVoiceDown && !wasVoiceKeyDown) {
				// Voice key pressed down
				if (client.player != null && client.level != null && client.screen == null) {
					VesperConfigData cfg = VesperConfig.get();
					if (!cfg.enableVoice) {
						client.player.displayClientMessage(Component.literal("§e[Vesper Voice] Voice pipeline is disabled in Settings."), true);
					} else {
						VesperEntity companion = findTargetCompanion(client);
						if (companion != null) {
							activeVoiceCompanionId = companion.getId();
							boolean started = VesperVoiceRecorder.getInstance().startRecording();
							if (started) {
								client.player.displayClientMessage(
									Component.literal("§b[Vesper Voice] Listening... (Release [G] to send)"),
									true
								);
							} else {
								client.player.displayClientMessage(
									Component.literal("§c[Vesper Voice] Could not access microphone! Check system audio settings."),
									true
								);
							}
						} else {
							client.player.displayClientMessage(
								Component.literal("§e[Vesper] No companion found nearby to speak to."),
								true
							);
						}
					}
				}
			} else if (isVoiceDown && wasVoiceKeyDown) {
				// Voice key still held down
				if (VesperVoiceRecorder.getInstance().isRecording() && client.player != null) {
					client.player.displayClientMessage(
						Component.literal("§b[Vesper Voice] Listening... (Release [G] to send)"),
						true
					);
				}
			} else if (!isVoiceDown && wasVoiceKeyDown) {
				// Voice key released
				if (VesperVoiceRecorder.getInstance().isRecording()) {
					byte[] wavBytes = VesperVoiceRecorder.getInstance().stopRecording();
					int targetCompanionId = activeVoiceCompanionId;
					activeVoiceCompanionId = -1;

					if (wavBytes != null && wavBytes.length > 44) {
						if (client.player != null) {
							client.player.displayClientMessage(Component.literal("§e[Vesper Voice] Transcribing speech..."), true);
						}

						VesperConfigData cfg = VesperConfig.get();
						VesperVoiceClient.getInstance().transcribeAudio(cfg.voiceServiceUrl, wavBytes).thenAccept(text -> {
							client.execute(() -> {
								if (text == null || text.isBlank()) {
									if (client.player != null) {
										client.player.displayClientMessage(Component.literal("§7[Vesper] No speech detected."), true);
									}
									return;
								}

								if (client.player != null) {
									client.player.displayClientMessage(
										Component.literal("§7You (voice): §f" + text),
										false
									);
								}

								ClientPlayNetworking.send(new SendDialoguePayload(targetCompanionId, text));
							});
						}).exceptionally(ex -> {
							client.execute(() -> {
								if (client.player != null) {
									client.player.displayClientMessage(
										Component.literal("§c[Vesper Voice] STT Error: " + ex.getMessage()),
										false
									);
								}
							});
							return null;
						});
					}
				}
			}
			wasVoiceKeyDown = isVoiceDown;
		});

		// Receiver: Server requests opening settings GUI
		ClientPlayNetworking.registerGlobalReceiver(OpenConfigScreenPayload.TYPE, (payload, context) -> {
			context.client().execute(() -> {
				VesperConfigData data = VesperConfig.fromJson(payload.configJson());
				context.client().setScreen(new VesperSettingsScreen(context.client().screen, data));
			});
		});

		// Receiver: Server requests opening conversation GUI for companion entity
		ClientPlayNetworking.registerGlobalReceiver(OpenChatScreenPayload.TYPE, (payload, context) -> {
			context.client().execute(() -> {
				if (context.client().level != null) {
					Entity entity = context.client().level.getEntity(payload.entityId());
					if (entity instanceof VesperEntity companion) {
						context.client().setScreen(new VesperChatScreen(companion));
					}
				}
			});
		});

		// Receiver: Dialogue and action response from Ollama/server
		ClientPlayNetworking.registerGlobalReceiver(DialogueResponsePayload.TYPE, (payload, context) -> {
			context.client().execute(() -> {
				if (context.client().screen instanceof VesperChatScreen chatScreen && chatScreen.getCompanionId() == payload.entityId()) {
					chatScreen.onDialogueReceived(payload.userPrompt(), payload.responseText(), payload.toolFeedback());
				}

				// Synthesize and play companion neural voice if voice pipeline is enabled
				VesperConfigData cfg = VesperConfig.get();
				if (cfg.enableVoice && payload.responseText() != null && !payload.responseText().isBlank()) {
					String cleanSpeech = VesperVoiceClient.cleanDialogueForSpeech(payload.responseText());
					if (!cleanSpeech.isBlank()) {
						VesperEntity companion = null;
						if (context.client().level != null) {
							Entity ent = context.client().level.getEntity(payload.entityId());
							if (ent instanceof VesperEntity vesper) {
								companion = vesper;
							}
						}
						final VesperEntity targetRef = companion;

						VesperVoiceClient.getInstance().synthesizeSpeech(
							cfg.voiceServiceUrl,
							cleanSpeech,
							cfg.ttsVoice,
							cfg.ttsSpeed
						).thenAccept(wavBytes -> {
							VesperVoicePlayer.getInstance().play(wavBytes, targetRef, cfg.enablePositionalAudio);
						}).exceptionally(ex -> {
							Vesper.LOGGER.warn("TTS synthesis error for companion dialogue: {}", ex.getMessage());
							return null;
						});
					}
				}
			});
		});

		// Receiver: Synchronize recent chat history into the conversation GUI
		ClientPlayNetworking.registerGlobalReceiver(SyncChatHistoryPayload.TYPE, (payload, context) -> {
			context.client().execute(() -> {
				if (context.client().screen instanceof VesperChatScreen chatScreen && chatScreen.getCompanionId() == payload.entityId()) {
					chatScreen.loadHistoryJson(payload.historyJson());
				}
			});
		});

		// Client command shortcuts
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
			dispatcher.register(ClientCommandManager.literal("vesper-config")
				.executes(ctx -> {
					Minecraft client = Minecraft.getInstance();
					client.tell(() -> client.setScreen(new VesperSettingsScreen(client.screen, VesperConfig.get())));
					return 1;
				})
			);

			dispatcher.register(ClientCommandManager.literal("vesper-chat")
				.executes(ctx -> {
					Minecraft client = Minecraft.getInstance();
					client.tell(() -> {
						VesperEntity companion = findTargetCompanion(client);
						if (companion != null) {
							client.setScreen(new VesperChatScreen(companion));
						} else if (client.player != null) {
							client.player.displayClientMessage(
								Component.literal("§e[Vesper] No companion found nearby to chat with."),
								true
							);
						}
					});
					return 1;
				})
			);
		});
	}

	/**
	 * Resolves the player's intended companion target:
	 * 1. Checks crosshair / raycast target.
	 * 2. Checks nearest owned Vesper entity within 32 blocks.
	 * 3. Falls back to nearest living Vesper within 16 blocks.
	 */
	public static VesperEntity findTargetCompanion(Minecraft client) {
		if (client.player == null || client.level == null) {
			return null;
		}

		// 1. Crosshair target
		if (client.hitResult instanceof EntityHitResult entityHit && entityHit.getEntity() instanceof VesperEntity vesper) {
			if (vesper.isAlive()) {
				return vesper;
			}
		}

		// 2. Nearest owned companion within 32 blocks
		List<VesperEntity> list = client.level.getEntitiesOfClass(
			VesperEntity.class,
			client.player.getBoundingBox().inflate(32.0),
			v -> v.isAlive() && (v.isOwnedBy(client.player) || !v.isTame())
		);

		if (list.isEmpty()) {
			return null;
		}

		list.sort(Comparator.comparingDouble(client.player::distanceTo));
		return list.get(0);
	}
}
