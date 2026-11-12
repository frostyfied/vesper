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

	private static final String GROUNDING_RULES = """
		CRITICAL BEHAVIORAL INSTRUCTIONS:
		1. STRICT GROUNDING: You MUST base all statements about the world, entities, items, and structures STRICTLY on the ### Current World Perception data below.
		2. NO HALLUCINATIONS: If an entity, mob, block, structure, or cave is NOT explicitly listed in your perception data, it DOES NOT EXIST to you. NEVER invent or hallucinate monsters, caves, structures, distances, or items.
		3. ADMIT UNKNOWN: If asked about something not in your perception data (e.g. caves, distant structures), plainly state that you cannot see or detect it from where you are standing.
		4. COORDINATES & ORIENTATION: Use the exact X, Y, Z coordinates and facing direction provided in your perception when asked for location, direction, or coordinates.
		5. NO PHYSICAL ACTIONS YET: You cannot attack, mine, or build yet. If ordered to attack or perform physical actions, explain in character that you cannot fight or interact physically yet, but offer verbal tactical advice instead.
		6. CONVERSATION CONTEXT: Stay consistent with previous dialogue turns. Speak warmly, concisely, and supportively in 1 to 3 sentences.
		""";

	public static void register() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
			dispatcher.register(Commands.literal("vesper")
				// /vesper - opens the model selector GUI if executed by a player, or lists commands if console
				.executes(ctx -> {
					if (ctx.getSource().getEntity() instanceof ServerPlayer player) {
						ServerPlayNetworking.send(player, new OpenConfigScreenPayload(VesperConfig.toJson(VesperConfig.get())));
					} else {
						ctx.getSource().sendSuccess(() -> Component.literal("§b[Vesper] Commands: /vesper [config|models|status|snapshot|sense|clear|log|test <prompt>]"), false);
					}
					return 1;
				})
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
				// /vesper clear - clears short-term conversation history buffer
				.then(Commands.literal("clear").executes(ctx -> {
					ConversationHistory.clear();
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

							// Include perception context if executed by an in-world player
							String effectiveSystemPrompt = config.systemPrompt + "\n\n" + GROUNDING_RULES;
							if (source.getEntity() instanceof ServerPlayer player) {
								SensorySnapshot snapshot = captureSnapshotFor(player);
								effectiveSystemPrompt += "\n\n### Current World Perception:\n" + snapshot.toPromptContext();
							}

							// Assemble message sequence: System -> Sliding History -> New User Prompt
							List<OllamaChatMessage> messages = new ArrayList<>();
							messages.add(OllamaChatMessage.system(effectiveSystemPrompt));
							messages.addAll(ConversationHistory.getRecentHistory());
							messages.add(OllamaChatMessage.user(prompt));

							OllamaClient client = new OllamaClient();
							client.chat(messages).thenAccept(response -> {
								String reply = response.getContent();
								ConversationHistory.recordTurn(playerName, prompt, reply);
								source.sendSuccess(() -> Component.literal("§a[Vesper]: §f" + reply), false);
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
