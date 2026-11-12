package dev.vesper.registry;

import dev.vesper.Vesper;
import dev.vesper.entity.VesperEntity;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

public class ModEntities {
	public static final EntityType<VesperEntity> VESPER = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		Vesper.id("vesper"),
		EntityType.Builder.of(VesperEntity::new, MobCategory.CREATURE)
			.sized(0.5f, 1.15f)
			.eyeHeight(0.95f)
			.build("vesper")
	);

	public static void register() {
		FabricDefaultAttributeRegistry.register(VESPER, VesperEntity.createAttributes());
	}
}
