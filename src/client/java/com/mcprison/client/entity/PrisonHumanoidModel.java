package com.mcprison.client.entity;

import com.mcprison.entity.PrisonMob;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;

/** Player-shaped model whose clothing layers never share a plane, so they cannot flicker. */
public abstract class PrisonHumanoidModel<T extends PrisonMob> extends PlayerModel<T> {
	protected PrisonHumanoidModel(ModelPart root) {
		super(root, false);
	}

	protected static MeshDefinition createBaseMesh() {
		MeshDefinition mesh = PlayerModel.createMesh(CubeDeformation.NONE, false);
		PartDefinition root = mesh.getRoot();
		// Vanilla legs overlap by 0.2 pixels, and its clothing layers are all inflated equally.
		root.addOrReplaceChild("right_leg", leg(0, 16, 0.0F), PartPose.offset(-2.0F, 12.0F, 0.0F));
		root.addOrReplaceChild("left_leg", leg(16, 48, 0.0F), PartPose.offset(2.0F, 12.0F, 0.0F));
		root.addOrReplaceChild("right_pants", leg(0, 32, 0.24F), PartPose.offset(-2.0F, 12.0F, 0.0F));
		root.addOrReplaceChild("left_pants", leg(0, 48, 0.20F), PartPose.offset(2.0F, 12.0F, 0.0F));
		root.addOrReplaceChild("jacket", CubeListBuilder.create().texOffs(16, 32)
				.addBox(-4.0F, 0.0F, -2.0F, 8.0F, 12.0F, 4.0F, new CubeDeformation(0.29F)), PartPose.ZERO);
		return mesh;
	}

	private static CubeListBuilder leg(int u, int v, float inflate) {
		return CubeListBuilder.create().texOffs(u, v)
				.addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F, new CubeDeformation(inflate));
	}

	/** Adjusts the pose after the vanilla walk, look and swing animation. */
	protected abstract void pose(T entity, float limbSwing, float limbSwingAmount, float ageInTicks);

	@Override
	public void setupAnim(T entity, float limbSwing, float limbSwingAmount, float ageInTicks,
						  float netHeadYaw, float headPitch) {
		super.setupAnim(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
		if (entity.isKnockedOut()) {
			head.xRot = 0.0F;
			head.yRot = 0.5F;
			for (ModelPart limb : new ModelPart[] {rightArm, leftArm, rightLeg, leftLeg}) {
				limb.xRot = 0.0F;
				limb.yRot = 0.0F;
			}
			rightArm.zRot = 0.6F;
			leftArm.zRot = -0.35F;
			rightLeg.zRot = 0.12F;
			leftLeg.zRot = -0.08F;
		} else {
			pose(entity, limbSwing, limbSwingAmount, ageInTicks);
		}
		hat.copyFrom(head);
		jacket.copyFrom(body);
		rightSleeve.copyFrom(rightArm);
		leftSleeve.copyFrom(leftArm);
		rightPants.copyFrom(rightLeg);
		leftPants.copyFrom(leftLeg);
	}

	protected static float wave(float ageInTicks, float speed, float amount) {
		return Mth.sin(ageInTicks * speed) * amount;
	}
}
