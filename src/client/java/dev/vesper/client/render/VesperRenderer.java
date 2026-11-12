package dev.vesper.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.vesper.Vesper;
import dev.vesper.entity.VesperEntity;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

public class VesperRenderer extends MobRenderer<VesperEntity, HierarchicalModel<VesperEntity>> {
	private static final ResourceLocation ASTROMECH_TEXTURE = Vesper.id("textures/entity/vesper.png");
	private static final ResourceLocation TRANSFORMER_TEXTURE = Vesper.id("textures/entity/vesper_transformer.png");
	private static final ResourceLocation SPRITE_TEXTURE = Vesper.id("textures/entity/vesper_sprite.png");

	private final VesperModel astromechModel;
	private final VesperTransformerModel transformerModel;
	private final VesperSpriteModel spriteModel;

	public VesperRenderer(EntityRendererProvider.Context context) {
		super(context, new VesperModel(context.bakeLayer(VesperModelLayers.VESPER)), 0.4f);
		this.astromechModel = (VesperModel) this.model;
		this.transformerModel = new VesperTransformerModel(context.bakeLayer(VesperModelLayers.TRANSFORMER));
		this.spriteModel = new VesperSpriteModel(context.bakeLayer(VesperModelLayers.SPRITE));
	}

	@Override
	public void render(VesperEntity entity, float entityYaw, float partialTicks, PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
		String modelType = entity.getModelType();
		if ("transformer".equalsIgnoreCase(modelType)) {
			this.model = this.transformerModel;
			this.shadowRadius = 0.45f;
		} else if ("sprite".equalsIgnoreCase(modelType)) {
			this.model = this.spriteModel;
			this.shadowRadius = 0.25f;
		} else {
			this.model = this.astromechModel;
			this.shadowRadius = 0.4f;
		}
		super.render(entity, entityYaw, partialTicks, poseStack, buffer, packedLight);
	}

	@Override
	public ResourceLocation getTextureLocation(VesperEntity entity) {
		String modelType = entity.getModelType();
		if ("transformer".equalsIgnoreCase(modelType)) {
			return TRANSFORMER_TEXTURE;
		} else if ("sprite".equalsIgnoreCase(modelType)) {
			return SPRITE_TEXTURE;
		}
		return ASTROMECH_TEXTURE;
	}
}

