package com.mcprison.registry;

import com.mcprison.MCPrison;
import com.mcprison.entity.GuardEntity;
import com.mcprison.entity.PrisonerEntity;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

public final class ModEntities {
	public static final EntityType<PrisonerEntity> PRISONER = Registry.register(BuiltInRegistries.ENTITY_TYPE,
			MCPrison.id("prisoner"), EntityType.Builder.of(PrisonerEntity::new, MobCategory.MISC)
					.sized(0.6F, 1.95F).eyeHeight(1.62F).clientTrackingRange(10).build("mcprison:prisoner"));
	public static final EntityType<GuardEntity> GUARD = Registry.register(BuiltInRegistries.ENTITY_TYPE,
			MCPrison.id("guard"), EntityType.Builder.of(GuardEntity::new, MobCategory.MISC)
					.sized(0.6F, 1.95F).eyeHeight(1.62F).clientTrackingRange(10).build("mcprison:guard"));

	private ModEntities() {
	}

	public static void init() {
		FabricDefaultAttributeRegistry.register(PRISONER, PrisonerEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(GUARD, GuardEntity.createAttributes());
	}
}
