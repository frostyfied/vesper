package dev.vesper.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.vesper.client.gui.VesperChatScreen;
import dev.vesper.client.gui.VesperSettingsScreen;
import dev.vesper.client.render.VesperModel;
import dev.vesper.client.render.VesperModelLayers;
import dev.vesper.client.render.VesperRenderer;
import dev.vesper.client.render.VesperSpriteModel;
import dev.vesper.client.render.VesperTransformerModel;
import dev.vesper.config.VesperConfig;
import dev.vesper.config.VesperConfigData;
import dev.vesper.entity.VesperEntity;
import dev.vesper.network.DialogueResponsePayload;
import dev.vesper.network.OpenChatScreenPayload;
import dev.vesper.network.OpenConfigScreenPayload;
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

		// Handle client tick for conversation keybind activation
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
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
				} else {
					if (payload.responseText() != null && !payload.responseText().isBlank()) {
						if (context.client().player != null) {
							context.client().player.displayClientMessage(
								Component.literal("§a[Vesper]: §f" + payload.responseText()),
								false
							);
						}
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
