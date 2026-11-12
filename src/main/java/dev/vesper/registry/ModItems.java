package dev.vesper.registry;

import dev.vesper.Vesper;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;

public class ModItems {
	public static final Item VESPER_SPAWN_EGG = Registry.register(
		BuiltInRegistries.ITEM,
		Vesper.id("vesper_spawn_egg"),
		new SpawnEggItem(ModEntities.VESPER, 0x1E1E2E, 0x89B4FA, new Item.Properties())
	);

	public static void register() {
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.SPAWN_EGGS).register(content -> {
			content.accept(VESPER_SPAWN_EGG);
		});
	}
}

