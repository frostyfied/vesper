package dev.vesper.registry;

import com.mojang.brigadier.arguments.StringArgumentType;
import dev.vesper.ai.ollama.OllamaChatMessage;
import dev.vesper.ai.ollama.OllamaClient;
import dev.vesper.config.VesperConfig;
import dev.vesper.config.VesperConfigData;
import dev.vesper.network.OpenConfigScreenPayload;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

/**
 * Diagnostic and management commands for Vesper.
 * Enables live in-game testing of Ollama connectivity, model responses, and GUI configuration.
 */
public class ModCommands {

	public static void register() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
			dispatcher.register(Commands.literal("vesper")
				// /vesper - opens the model selector GUI if executed by a player, or lists commands if console
				.executes(ctx -> {
					if (ctx.getSource().getEntity() instanceof ServerPlayer player) {
						ServerPlayNetworking.send(player, new OpenConfigScreenPayload());
					} else {
						ctx.getSource().sendSuccess(() -> Component.literal("§b[Vesper] Commands: /vesper [config|models|status|test <prompt>]"), false);
					}
					return 1;
				})
				// /vesper config - opens the in-game model selector screen
				.then(Commands.literal("config").executes(ctx -> {
					if (ctx.getSource().getEntity() instanceof ServerPlayer player) {
						ServerPlayNetworking.send(player, new OpenConfigScreenPayload());
					} else {
						ctx.getSource().sendFailure(Component.literal("Config screen can only be opened by a player."));
					}
					return 1;
				}))
				// /vesper models - alias for config
				.then(Commands.literal("models").executes(ctx -> {
					if (ctx.getSource().getEntity() instanceof ServerPlayer player) {
						ServerPlayNetworking.send(player, new OpenConfigScreenPayload());
					} else {
						ctx.getSource().sendFailure(Component.literal("Model selector can only be opened by a player."));
					}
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
				// /vesper test <prompt> - sends a test message to Ollama and prints response in chat
				.then(Commands.literal("test")
					.then(Commands.argument("prompt", StringArgumentType.greedyString())
						.executes(ctx -> {
							var source = ctx.getSource();
							String prompt = StringArgumentType.getString(ctx, "prompt");
							VesperConfigData config = VesperConfig.get();

							source.sendSuccess(() -> Component.literal("§7[You -> Vesper]: §f" + prompt), false);
							source.sendSuccess(() -> Component.literal("§b[Vesper is thinking...]"), false);

							OllamaClient client = new OllamaClient();
							client.chat(List.of(
								OllamaChatMessage.system(config.systemPrompt),
								OllamaChatMessage.user(prompt)
							)).thenAccept(response -> {
								String reply = response.getContent();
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
}
