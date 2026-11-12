package dev.vesper.client;

import dev.vesper.client.gui.VesperSettingsScreen;
import dev.vesper.client.render.VesperModel;
import dev.vesper.client.render.VesperModelLayers;
import dev.vesper.client.render.VesperRenderer;
import dev.vesper.config.VesperConfig;
import dev.vesper.config.VesperConfigData;
import dev.vesper.network.OpenConfigScreenPayload;
import dev.vesper.registry.ModEntities;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.Minecraft;

public class VesperClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		EntityModelLayerRegistry.registerModelLayer(VesperModelLayers.VESPER, VesperModel::createBodyLayer);
		EntityRendererRegistry.register(ModEntities.VESPER, VesperRenderer::new);

		// Handle server packet requesting to open the unified Vesper settings GUI
		ClientPlayNetworking.registerGlobalReceiver(OpenConfigScreenPayload.TYPE, (payload, context) -> {
			context.client().execute(() -> {
				VesperConfigData data = VesperConfig.fromJson(payload.configJson());
				context.client().setScreen(new VesperSettingsScreen(context.client().screen, data));
			});
		});

		// Client command shortcut: /vesper-config
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
			dispatcher.register(ClientCommandManager.literal("vesper-config")
				.executes(ctx -> {
					Minecraft client = Minecraft.getInstance();
					client.tell(() -> client.setScreen(new VesperSettingsScreen(client.screen, VesperConfig.get())));
					return 1;
				})
			);
		});
	}
}

