package com.mcprison.client.entity;

import com.mcprison.entity.GuardEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;

public class GuardRenderer extends PrisonMobRenderer<GuardEntity, GuardModel> {
	public GuardRenderer(EntityRendererProvider.Context context) {
		super(context, new GuardModel(context.bakeLayer(PrisonEntityRenderers.GUARD_LAYER)),
				"guard", GuardEntity.VARIANTS);
	}
}
