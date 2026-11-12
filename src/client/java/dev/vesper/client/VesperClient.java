package dev.vesper.client;

import dev.vesper.client.render.VesperModel;
import dev.vesper.client.render.VesperModelLayers;
import dev.vesper.client.render.VesperRenderer;
import dev.vesper.registry.ModEntities;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;

public class VesperClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		EntityModelLayerRegistry.registerModelLayer(VesperModelLayers.VESPER, VesperModel::createBodyLayer);
		EntityRendererRegistry.register(ModEntities.VESPER, VesperRenderer::new);
	}
}

