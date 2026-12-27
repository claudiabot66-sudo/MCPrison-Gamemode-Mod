package com.mcprison.client.entity;

import com.mcprison.entity.PrisonMob;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.ResourceLocation;

abstract class PrisonMobRenderer<T extends PrisonMob, M extends PrisonHumanoidModel<T>>
		extends HumanoidMobRenderer<T, M> {
	private static final float PLAYER_SCALE = 0.9375F;

	private final ResourceLocation[] textures;
	/** The same skins with their eyes shut. */
	private final ResourceLocation[] asleep;

	protected PrisonMobRenderer(EntityRendererProvider.Context context, M model, String name, int variants) {
		super(context, model, 0.5F);
		this.textures = new ResourceLocation[variants];
		this.asleep = new ResourceLocation[variants];
		for (int i = 0; i < variants; i++) {
			textures[i] = ResourceLocation.fromNamespaceAndPath("mcprison",
					"textures/entity/" + name + "/" + name + "_" + i + ".png");
			asleep[i] = ResourceLocation.fromNamespaceAndPath("mcprison",
					"textures/entity/" + name + "/" + name + "_" + i + "_asleep.png");
		}
	}

	@Override
	public ResourceLocation getTextureLocation(T entity) {
		return (entity.isSleeping() || entity.isKnockedOut() ? asleep : textures)[entity.getVariant()];
	}

	@Override
	protected void scale(T entity, PoseStack poseStack, float partialTick) {
		poseStack.scale(PLAYER_SCALE, PLAYER_SCALE, PLAYER_SCALE);
	}

	@Override
	protected void setupRotations(T entity, PoseStack poseStack, float bob, float yBodyRot,
								  float partialTick, float scale) {
		super.setupRotations(entity, poseStack, bob, yBodyRot, partialTick, scale);
		if (entity.isKnockedOut()) {
			// Flat on the back, lifted clear of the floor so that the two never share a plane.
			poseStack.translate(0.0F, 0.17F, -0.9F);
			poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
		}
	}
}
