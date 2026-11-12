package dev.vesper.client.render;

import dev.vesper.Vesper;
import net.minecraft.client.model.geom.ModelLayerLocation;

public class VesperModelLayers {
	public static final ModelLayerLocation VESPER = new ModelLayerLocation(
		Vesper.id("vesper"),
		"main"
	);
	public static final ModelLayerLocation ASTROMECH = new ModelLayerLocation(
		Vesper.id("vesper_astromech"),
		"main"
	);
	public static final ModelLayerLocation TRANSFORMER = new ModelLayerLocation(
		Vesper.id("vesper_transformer"),
		"main"
	);
	public static final ModelLayerLocation SPRITE = new ModelLayerLocation(
		Vesper.id("vesper_sprite"),
		"main"
	);
}

