package com.mcprison.client.entity;

import com.mcprison.entity.PrisonerEntity;
import com.mcprison.entity.PrisonerActivity;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;

/** Inmate, with a pose for each scheduled activity. */
public class PrisonerModel extends PrisonHumanoidModel<PrisonerEntity> {
	public PrisonerModel(ModelPart root) {
		super(root);
	}

	public static LayerDefinition createLayer() {
		return LayerDefinition.create(createBaseMesh(), 64, 64);
	}

	@Override
	public void setupAnim(PrisonerEntity prisoner, float limbSwing, float limbSwingAmount, float ageInTicks,
						  float netHeadYaw, float headPitch) {
		riding = riding || isSitting(prisoner);
		super.setupAnim(prisoner, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
	}

	static boolean isSitting(PrisonerEntity prisoner) {
		return (prisoner.getActivity() == PrisonerActivity.REST || prisoner.getActivity() == PrisonerActivity.EAT_SEATED)
				&& !prisoner.isKnockedOut();
	}

	@Override
	protected void pose(PrisonerEntity prisoner, float limbSwing, float limbSwingAmount, float ageInTicks) {
		float age = ageInTicks + prisoner.getIndex() * 13.0F;
		switch (prisoner.getActivity()) {
			case IDLE, SLEEP -> {
			}
			case ROLL_CALL -> {
				rightArm.xRot = 0.0F;
				leftArm.xRot = 0.0F;
				rightArm.zRot = 0.03F;
				leftArm.zRot = -0.03F;
			}
			case EAT, EAT_SEATED -> {
				float bite = Math.max(0.0F, wave(age, 0.15F, 1.0F));
				rightArm.xRot = -0.7F - 0.9F * bite;
				rightArm.yRot = -0.35F * bite;
				leftArm.xRot = -0.7F;
				leftArm.yRot = 0.3F;
				head.xRot += 0.2F * (1.0F - bite);
			}
			case WORK -> {
				if (attackTime <= 0.0F) {
					rightArm.xRot = -0.9F;
				}
				leftArm.xRot = -0.8F;
				head.xRot += 0.25F;
			}
			case EXERCISE -> {
				float lift = 0.5F + wave(age, 0.22F, 0.5F);
				rightArm.xRot = 0.0F;
				leftArm.xRot = 0.0F;
				rightArm.zRot = 0.2F + 2.5F * lift;
				leftArm.zRot = -0.2F - 2.5F * lift;
				rightLeg.zRot = 0.3F * lift;
				leftLeg.zRot = -0.3F * lift;
			}
			case REST -> {
				rightArm.xRot = -0.75F;
				leftArm.xRot = -0.75F;
				head.xRot = 0.35F + wave(age, 0.05F, 0.08F);
				head.yRot *= 0.3F;
			}
		}
	}
}
