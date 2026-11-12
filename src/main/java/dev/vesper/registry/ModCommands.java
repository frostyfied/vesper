package dev.vesper.registry;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import dev.vesper.ai.chat.ConversationHistory;
import dev.vesper.ai.ollama.OllamaChatMessage;
import dev.vesper.ai.ollama.OllamaClient;
import dev.vesper.ai.perception.PerceptionEngine;
import dev.vesper.ai.perception.SensorySnapshot;
import dev.vesper.config.VesperConfig;
import dev.vesper.config.VesperConfigData;
import dev.vesper.entity.VesperEntity;
import dev.vesper.memory.MemoryManager;
import dev.vesper.memory.models.PlayerProfile;
import dev.vesper.memory.models.WorldLandmark;
import dev.vesper.memory.models.WorldMilestone;
import dev.vesper.memory.world.VesperWorldData;
import dev.vesper.network.OpenChatScreenPayload;
import dev.vesper.network.OpenConfigScreenPayload;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Diagnostic and management commands for Vesper.
 * Enables live in-game testing of Ollama connectivity, model responses, GUI configuration,
 * sensory perception snapshots, and conversation history management.
 */
public class ModCommands {

	public static void register() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
			dispatcher.register(Commands.literal("vesper")
				// /vesper - opens the model selector GUI if executed by a player, or lists commands if console
				.executes(ctx -> {
					if (ctx.getSource().getEntity() instanceof ServerPlayer player) {
						ServerPlayNetworking.send(player, new OpenConfigScreenPayload(VesperConfig.toJson(VesperConfig.get())));
					} else {
						ctx.getSource().sendSuccess(() -> Component.literal("§b[Vesper] Commands: /vesper [chat|config|models|memory|status|snapshot|sense|clear|log|test <prompt>]"), false);
					}
					return 1;
				})
				// /vesper chat - opens the dedicated conversation GUI with the player's companion
				.then(Commands.literal("chat").executes(ctx -> {
					if (ctx.getSource().getEntity() instanceof ServerPlayer player) {
						VesperEntity companion = findNearbyCompanion(player, 32.0);
						if (companion != null) {
							ServerPlayNetworking.send(player, new OpenChatScreenPayload(companion.getId()));
						} else {
							ctx.getSource().sendFailure(Component.literal("§c[Vesper] No companion found nearby to chat with."));
						}
					} else {
						ctx.getSource().sendFailure(Component.literal("Chat command can only be used by a player in a world."));
					}
					return 1;
				}))
				// /vesper config - opens the in-game model selector screen
				.then(Commands.literal("config").executes(ctx -> {
					if (ctx.getSource().getEntity() instanceof ServerPlayer player) {
						ServerPlayNetworking.send(player, new OpenConfigScreenPayload(VesperConfig.toJson(VesperConfig.get())));
					} else {
						ctx.getSource().sendFailure(Component.literal("Config screen can only be opened by a player."));
					}
					return 1;
				}))
				// /vesper models - alias for config
				.then(Commands.literal("models").executes(ctx -> {
					if (ctx.getSource().getEntity() instanceof ServerPlayer player) {
						ServerPlayNetworking.send(player, new OpenConfigScreenPayload(VesperConfig.toJson(VesperConfig.get())));
					} else {
						ctx.getSource().sendFailure(Component.literal("Model selector can only be opened by a player."));
					}
					return 1;
				}))
				// /vesper snapshot / /vesper sense - inspects live sensory snapshot of immediate surroundings
				.then(Commands.literal("snapshot").executes(ModCommands::runSnapshotCommand))
				.then(Commands.literal("sense").executes(ModCommands::runSnapshotCommand))
				// /vesper memory - multi-tier memory management and inspection
				.then(Commands.literal("memory")
					.executes(ctx -> {
						if (ctx.getSource().getEntity() instanceof ServerPlayer player) {
							String worldKey = MemoryManager.getWorldKey(player.serverLevel());
							PlayerProfile profile = MemoryManager.getProfile(player);
							VesperWorldData worldData = VesperWorldData.get(player.serverLevel());
							ctx.getSource().sendSuccess(() -> Component.literal(
								"§b[Vesper Memory Status]\n" +
								"§7World Key: §f" + worldKey + "\n" +
								"§7Player: §f" + profile.getPlayerName() + " (" + profile.getRapportTier() + ", Rapport " + profile.getRapportScore() + "/100)\n" +
								"§7Total Conversations: §f" + profile.getTotalConversations() + "\n" +
								"§7Home Base: §f" + worldData.getHomeFormatted() + "\n" +
								"§7Registered Landmarks: §f" + worldData.getLandmarks().size() + "\n" +
								"§7World Milestones: §f" + worldData.getMilestones().size() + "\n" +
								"§8Type '/vesper memory profile' or '/vesper memory facts' for details."
							), false);
						} else {
							ctx.getSource().sendFailure(Component.literal("Memory command can only be executed by an in-game player."));
						}
						return 1;
					})
					.then(Commands.literal("profile").executes(ctx -> {
						if (ctx.getSource().getEntity() instanceof ServerPlayer player) {
							PlayerProfile p = MemoryManager.getProfile(player);
							ctx.getSource().sendSuccess(() -> Component.literal(
								"§b[Vesper Player Profile]\n" +
								"§7Name: §f" + p.getPlayerName() + " (Nickname: " + p.getPreferredNickname() + ")\n" +
								"§7Affinity: §f" + p.getRapportTier() + " (§e" + p.getRapportScore() + "/100§f)\n" +
								"§7Known Facts: §f" + (p.getKnownFacts().isEmpty() ? "None recorded" : String.join(", ", p.getKnownFacts())) + "\n" +
								"§7Preferences: §f" + (p.getPreferences().isEmpty() ? "None recorded" : p.getPreferences().toString())
							), false);
						}
						return 1;
					}))
					.then(Commands.literal("facts").executes(ctx -> {
						if (ctx.getSource().getEntity() instanceof ServerPlayer player) {
							VesperWorldData data = VesperWorldData.get(player.serverLevel());
							StringBuilder sb = new StringBuilder("§b[Vesper World Knowledge]\n");
							sb.append("§7Home: §f").append(data.getHomeFormatted()).append("\n");
							sb.append("§7Landmarks:\n");
							if (data.getLandmarks().isEmpty()) {
								sb.append(" §8- None registered\n");
							} else {
								for (WorldLandmark lm : data.getLandmarks().values()) {
									sb.append(" §f- ").append(lm.toFormattedString()).append("\n");
								}
							}
							sb.append("§7Milestones:\n");
							if (data.getMilestones().isEmpty()) {
								sb.append(" §8- None recorded\n");
							} else {
								for (WorldMilestone ms : data.getMilestones()) {
									sb.append(" §f- ").append(ms.toFormattedString()).append("\n");
								}
							}
							ctx.getSource().sendSuccess(() -> Component.literal(sb.toString().trim()), false);
						}
						return 1;
					}))
					.then(Commands.literal("sethome").executes(ctx -> {
						if (ctx.getSource().getEntity() instanceof ServerPlayer player) {
							VesperWorldData data = VesperWorldData.get(player.serverLevel());
							String dim = player.serverLevel().dimension().location().toString();
							int x = player.getBlockX();
							int y = player.getBlockY();
							int z = player.getBlockZ();
							data.setHome(dim, x, y, z);
							data.recordMilestone("Home Base Registered", "Player " + player.getName().getString() + " established home base at " + x + ", " + y + ", " + z);
							ctx.getSource().sendSuccess(() -> Component.literal(
								"§a[Vesper] Registered home base at X: " + x + ", Y: " + y + ", Z: " + z + " (" + dim + ")."
							), false);
						}
						return 1;
					}))
					.then(Commands.literal("clear").executes(ctx -> {
						if (ctx.getSource().getEntity() instanceof ServerPlayer player) {
							String worldKey = MemoryManager.getWorldKey(player.serverLevel());
							MemoryManager.getRepository().clearConversations(worldKey, player.getUUID());
							ConversationHistory.clear();
							ctx.getSource().sendSuccess(() -> Component.literal("§a[Vesper] Cleared conversation history for player " + player.getName().getString() + "."), false);
						}
						return 1;
					}))
				)
				// /vesper clear - clears short-term and persistent conversation memory
				.then(Commands.literal("clear").executes(ctx -> {
					ConversationHistory.clear();
					if (ctx.getSource().getEntity() instanceof ServerPlayer player) {
						String worldKey = MemoryManager.getWorldKey(player.serverLevel());
						MemoryManager.getRepository().clearConversations(worldKey, player.getUUID());
					}
					ctx.getSource().sendSuccess(() -> Component.literal("§a[Vesper] Conversation memory cleared. Starting a fresh dialogue."), false);
					return 1;
				}))
				// /vesper log - displays chat log location and current buffer size
				.then(Commands.literal("log").executes(ctx -> {
					ctx.getSource().sendSuccess(() -> Component.literal(
						"§b[Vesper] Chat Log File:\n" +
						"§f" + ConversationHistory.getLogFilePath().toAbsolutePath() + "\n" +
						"§7Recent buffer: §f" + ConversationHistory.getHistorySize() + " messages in short-term memory."
					), false);
					return 1;
				}))
				// /vesper status - checks live connection, configured model, and local model list
				.then(Commands.literal("status").executes(ctx -> {
					var source = ctx.getSource();
					VesperConfigData config = VesperConfig.get();
					source.sendSuccess(() -> Component.literal("§b[Vesper] Checking Ollama at " + config.ollamaUrl + "..."), false);

					OllamaClient client = new OllamaClient();
					client.checkConnection().thenAccept(connected -> {
						if (connected) {
							client.listModels().thenAccept(modelList -> {
								boolean hasModel = modelList.hasModel(config.model);
								String modelStatus = hasModel ? "§aReady" : "§cMissing (run 'ollama pull " + config.model + "')";
								List<String> installed = modelList.models().stream().map(m -> m.name()).toList();
								source.sendSuccess(() -> Component.literal(
									"§a[Vesper] Ollama is Online.\n" +
									"§7- Configured Model: §f" + config.model + " (" + modelStatus + "§7)\n" +
									"§7- Installed Models: §f" + (installed.isEmpty() ? "None" : String.join(", ", installed))
								), false);
							});
						} else {
							source.sendFailure(Component.literal("§c[Vesper] Ollama is Offline. Ensure 'ollama serve' is running."));
						}
					}).exceptionally(ex -> {
						source.sendFailure(Component.literal("§c[Vesper Error]: " + ex.getMessage()));
						return null;
					});
					return 1;
				}))
				// /vesper test <prompt> - sends a test message to Ollama with live world perception context & dialogue history
				.then(Commands.literal("test")
					.then(Commands.argument("prompt", StringArgumentType.greedyString())
						.executes(ctx -> {
							var source = ctx.getSource();
							String prompt = StringArgumentType.getString(ctx, "prompt");
							VesperConfigData config = VesperConfig.get();

							String playerName = source.getEntity() instanceof ServerPlayer p ? p.getName().getString() : "Player";
							source.sendSuccess(() -> Component.literal("§7[You -> Vesper]: §f" + prompt), false);
							source.sendSuccess(() -> Component.literal("§b[Vesper is thinking...]"), false);

							VesperEntity companion = source.getEntity() instanceof ServerPlayer p ? findNearbyCompanion(p, 32.0) : null;

							// Include perception and multi-session memory context if executed by an in-world player
							String effectiveSystemPrompt = config.systemPrompt + "\n\n" + PerceptionEngine.GROUNDING_RULES;
							List<OllamaChatMessage> recentDialogue = new ArrayList<>();
							if (source.getEntity() instanceof ServerPlayer player) {
								SensorySnapshot snapshot = captureSnapshotFor(player);
								String memoryContext = MemoryManager.buildMemoryPromptContext(player, companion);
								effectiveSystemPrompt += "\n\n### Companion & World Memory:\n" + memoryContext +
									"\n\n### Current World Perception:\n" + snapshot.toPromptContext();
								recentDialogue.addAll(MemoryManager.getRecentDialogueAsMessages(player, config.maxChatHistoryTurns * 2));
							} else {
								recentDialogue.addAll(ConversationHistory.getRecentHistory());
							}

							// Assemble message sequence: System -> Sliding History -> New User Prompt
							List<OllamaChatMessage> messages = new ArrayList<>();
							messages.add(OllamaChatMessage.system(effectiveSystemPrompt));
							messages.addAll(recentDialogue);
							messages.add(OllamaChatMessage.user(prompt));

							OllamaClient client = new OllamaClient();
							client.chat(messages, dev.vesper.ai.tools.ToolRegistry.getToolDefinitions()).thenAccept(response -> {
								if (source.getEntity() instanceof ServerPlayer p) {
									dev.vesper.ai.tools.ActionDispatcher.dispatch(p, companion, prompt, response);
								} else {
									String reply = response.getContent();
									source.sendSuccess(() -> Component.literal("§a[Vesper]: §f" + reply), false);
								}
							}).exceptionally(ex -> {
								source.sendFailure(Component.literal("§c[Vesper Error]: " + ex.getMessage() + " (Is Ollama running?)"));
								return null;
							});
							return 1;
						})
					)
				)
			);
		});
	}

	private static int runSnapshotCommand(CommandContext<CommandSourceStack> ctx) {
		if (ctx.getSource().getEntity() instanceof ServerPlayer player) {
			SensorySnapshot snapshot = captureSnapshotFor(player);
			String contextText = snapshot.toPromptContext();
			int tokenEst = (int) (contextText.split("\\s+").length * 1.3);

			ctx.getSource().sendSuccess(() -> Component.literal(
				"§b[Vesper Sensory Snapshot] §7(~" + tokenEst + " tokens)\n" +
				"§8--------------------------------------------------\n§f" +
				contextText + "\n" +
				"§8--------------------------------------------------"
			), false);
		} else {
			ctx.getSource().sendFailure(Component.literal("Snapshot can only be executed by a player in a world."));
		}
		return 1;
	}

	private static SensorySnapshot captureSnapshotFor(ServerPlayer player) {
		VesperEntity companion = findNearbyCompanion(player, 32.0);
		if (companion != null) {
			return PerceptionEngine.capture(companion, player);
		} else {
			return PerceptionEngine.captureFromPlayer(player);
		}
	}

	private static VesperEntity findNearbyCompanion(ServerPlayer player, double radius) {
		List<VesperEntity> list = player.level().getEntitiesOfClass(
			VesperEntity.class,
			player.getBoundingBox().inflate(radius),
			v -> v.isAlive() && (v.isOwnedBy(player) || !v.isTame())
		);
		if (list.isEmpty()) {
			return null;
		}
		list.sort(Comparator.comparingDouble(player::distanceTo));
		return list.get(0);
	}
}
