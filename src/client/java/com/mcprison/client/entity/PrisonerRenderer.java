package com.mcprison.client.entity;

import com.mcprison.entity.PrisonerEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.EntityRendererProvider;

public class PrisonerRenderer extends PrisonMobRenderer<PrisonerEntity, PrisonerModel> {
	/** Drops the hips to floor height, leaving the legs just above the floor. */
	private static final float SIT_OFFSET = -0.54F;

	public PrisonerRenderer(EntityRendererProvider.Context context) {
		super(context, new PrisonerModel(context.bakeLayer(PrisonEntityRenderers.PRISONER_LAYER)),
				"prisoner", PrisonerEntity.VARIANTS);
	}

	@Override
	protected void setupRotations(PrisonerEntity prisoner, PoseStack poseStack, float bob, float yBodyRot,
								  float partialTick, float scale) {
		if (PrisonerModel.isSitting(prisoner)) {
			poseStack.translate(0.0F, SIT_OFFSET, 0.0F);
		}
		super.setupRotations(prisoner, poseStack, bob, yBodyRot, partialTick, scale);
	}
}
