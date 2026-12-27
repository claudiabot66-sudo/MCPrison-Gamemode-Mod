package com.mcprison.client.entity;

import com.mcprison.registry.ModEntities;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.resources.ResourceLocation;

/** Registers the models and renderers of the prison's mobs. */
public final class PrisonEntityRenderers {
	static final ModelLayerLocation PRISONER_LAYER = layer("prisoner");
	static final ModelLayerLocation GUARD_LAYER = layer("guard");

	private PrisonEntityRenderers() {
	}

	/** Call once from the client initialiser. */
	public static void init() {
		EntityModelLayerRegistry.registerModelLayer(PRISONER_LAYER, PrisonerModel::createLayer);
		EntityModelLayerRegistry.registerModelLayer(GUARD_LAYER, GuardModel::createLayer);
		EntityRendererRegistry.register(ModEntities.PRISONER, PrisonerRenderer::new);
		EntityRendererRegistry.register(ModEntities.GUARD, GuardRenderer::new);
	}

	private static ModelLayerLocation layer(String name) {
		return new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath("mcprison", name), "main");
	}
}
