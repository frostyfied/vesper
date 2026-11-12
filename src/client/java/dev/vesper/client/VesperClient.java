package dev.vesper.client;

import dev.vesper.client.gui.VesperConfigScreen;
import dev.vesper.client.render.VesperModel;
import dev.vesper.client.render.VesperModelLayers;
import dev.vesper.client.render.VesperRenderer;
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

		// Handle server packet requesting to open the Vesper configuration GUI
		ClientPlayNetworking.registerGlobalReceiver(OpenConfigScreenPayload.TYPE, (payload, context) -> {
			context.client().execute(() -> {
				context.client().setScreen(new VesperConfigScreen(context.client().screen));
			});
		});

		// Client command shortcut: /vesper-config
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
			dispatcher.register(ClientCommandManager.literal("vesper-config")
				.executes(ctx -> {
					Minecraft client = Minecraft.getInstance();
					client.tell(() -> client.setScreen(new VesperConfigScreen(client.screen)));
					return 1;
				})
			);
		});
	}
}

