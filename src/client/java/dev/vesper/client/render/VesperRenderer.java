package dev.vesper.client.render;

import dev.vesper.Vesper;
import dev.vesper.entity.VesperEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

public class VesperRenderer extends MobRenderer<VesperEntity, VesperModel> {
	private static final ResourceLocation TEXTURE = Vesper.id("textures/entity/vesper.png");

	public VesperRenderer(EntityRendererProvider.Context context) {
		super(context, new VesperModel(context.bakeLayer(VesperModelLayers.VESPER)), 0.5f);
	}

	@Override
	public ResourceLocation getTextureLocation(VesperEntity entity) {
		return TEXTURE;
	}
}

