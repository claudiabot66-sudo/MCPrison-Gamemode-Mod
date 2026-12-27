package com.mcprison.registry;

import com.mcprison.MCPrison;
import com.mcprison.entity.GuardEntity;
import com.mcprison.entity.PrisonerEntity;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;

public final class ModEntities {
	public static final EntityType<PrisonerEntity> PRISONER = Registry.register(BuiltInRegistries.ENTITY_TYPE,
			MCPrison.id("prisoner"), EntityType.Builder.of(PrisonerEntity::new, MobCategory.MISC)
					.sized(0.6F, 1.95F).eyeHeight(1.62F).clientTrackingRange(10).build("mcprison:prisoner"));
	public static final EntityType<GuardEntity> GUARD = Registry.register(BuiltInRegistries.ENTITY_TYPE,
			MCPrison.id("guard"), EntityType.Builder.of(GuardEntity::new, MobCategory.MISC)
					.sized(0.6F, 1.95F).eyeHeight(1.62F).clientTrackingRange(10).build("mcprison:guard"));

	public static final Item PRISONER_SPAWN_EGG = Registry.register(BuiltInRegistries.ITEM, MCPrison.id("prisoner_spawn_egg"),
			new SpawnEggItem(PRISONER, 0xE8792B, 0x2B2B2B, new Item.Properties()));
	public static final Item GUARD_SPAWN_EGG = Registry.register(BuiltInRegistries.ITEM, MCPrison.id("guard_spawn_egg"),
			new SpawnEggItem(GUARD, 0x24344F, 0xD9B23C, new Item.Properties()));

	private ModEntities() {
	}

	public static void init() {
		FabricDefaultAttributeRegistry.register(PRISONER, PrisonerEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(GUARD, GuardEntity.createAttributes());
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.SPAWN_EGGS).register(entries -> {
			entries.accept(PRISONER_SPAWN_EGG);
			entries.accept(GUARD_SPAWN_EGG);
		});
	}
}
