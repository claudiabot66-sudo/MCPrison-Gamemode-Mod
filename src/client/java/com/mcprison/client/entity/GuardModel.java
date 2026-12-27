package com.mcprison.client.entity;

import com.mcprison.entity.GuardEntity;
import com.mcprison.entity.logic.GuardBrain.Mode;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/** Uniformed guard. The cap is swapped for a riot helmet and vest during a lockdown. */
public class GuardModel extends PrisonHumanoidModel<GuardEntity> {
	private final ModelPart riotHelmet;
	private final ModelPart riotVest;

	public GuardModel(ModelPart root) {
		super(root);
		this.riotHelmet = root.getChild("head").getChild("riot_helmet");
		this.riotVest = root.getChild("body").getChild("riot_vest");
	}

	public static LayerDefinition createLayer() {
		MeshDefinition mesh = createBaseMesh();
		PartDefinition root = mesh.getRoot();
		PartDefinition head = root.getChild("head");
		PartDefinition body = root.getChild("body");

		root.getChild("hat").addOrReplaceChild("visor", CubeListBuilder.create().texOffs(24, 0)
				.addBox(-3.0F, -6.0F, -6.5F, 6.0F, 1.0F, 2.0F, new CubeDeformation(1.0F, 0.0F, 0.2F)), PartPose.ZERO);
		PartDefinition helmet = head.addOrReplaceChild("riot_helmet", CubeListBuilder.create().texOffs(64, 22)
				.addBox(-4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F, new CubeDeformation(1.0F)), PartPose.ZERO);
		helmet.addOrReplaceChild("riot_visor", box(96, 22, -4.0F, -6.0F, -5.9F, 8, 5, 1, 0.0F), PartPose.ZERO);

		body.addOrReplaceChild("riot_vest", box(64, 49, -4.0F, 0.0F, -2.0F, 8, 9, 4, 0.75F), PartPose.ZERO);
		body.addOrReplaceChild("belt", box(64, 38, -4.0F, 9.5F, -2.0F, 8, 2, 4, 0.5F), PartPose.ZERO);
		body.addOrReplaceChild("radio", box(88, 38, 1.2F, 1.5F, -3.2F, 2, 3, 1, 0.0F), PartPose.ZERO);
		body.addOrReplaceChild("antenna", box(94, 38, 2.0F, -0.4F, -3.0F, 1, 2, 1, 0.0F), PartPose.ZERO);
		body.addOrReplaceChild("holster", box(98, 38, -3.6F, 9.2F, 1.9F, 2, 4, 2, 0.0F), PartPose.ZERO);
		body.addOrReplaceChild("keys", box(106, 38, 2.2F, 10.6F, -3.1F, 1, 3, 2, 0.0F), PartPose.ZERO);

		root.getChild("right_arm").addOrReplaceChild("right_epaulette",
				box(64, 44, -3.0F, -2.0F, -2.0F, 4, 1, 4, 0.4F), PartPose.ZERO);
		root.getChild("left_arm").addOrReplaceChild("left_epaulette",
				box(80, 44, -1.0F, -2.0F, -2.0F, 4, 1, 4, 0.4F), PartPose.ZERO);
		return LayerDefinition.create(mesh, 128, 64);
	}

	private static CubeListBuilder box(int u, int v, float x, float y, float z, int w, int h, int d, float inflate) {
		return CubeListBuilder.create().texOffs(u, v).addBox(x, y, z, w, h, d, new CubeDeformation(inflate));
	}

	@Override
	public void setupAnim(GuardEntity guard, float limbSwing, float limbSwingAmount, float ageInTicks,
						  float netHeadYaw, float headPitch) {
		super.setupAnim(guard, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
		boolean riot = guard.hasRiotGear();
		riotHelmet.visible = riot;
		riotVest.visible = riot;
		hat.visible = !riot;
	}

	@Override
	protected void pose(GuardEntity guard, float limbSwing, float limbSwingAmount, float ageInTicks) {
		Mode mode = guard.getMode();
		boolean swinging = attackTime > 0.0F;
		if (mode == Mode.CHASE) {
			if (!swinging) {
				rightArm.xRot = -2.3F + wave(ageInTicks, 0.4F, 0.12F);
				rightArm.zRot = 0.15F;
			}
			leftArm.xRot *= 1.3F;
			body.xRot = 0.0F;
		} else if (mode == Mode.SEARCH || mode == Mode.INVESTIGATE) {
			if (!swinging) {
				rightArm.xRot = -0.8F;
			}
			head.yRot += wave(ageInTicks, 0.12F, 0.45F);
		} else if (mode == Mode.LOCKDOWN) {
			if (!swinging) {
				rightArm.xRot = -1.0F + wave(ageInTicks, 0.1F, 0.05F);
				rightArm.yRot = -0.5F;
			}
			leftArm.xRot = -0.9F;
			leftArm.yRot = 0.6F;
		} else if (limbSwingAmount < 0.05F && !swinging) {
			// Standing easy, thumbs in the belt.
			leftArm.xRot = -0.25F;
			leftArm.zRot = -0.25F;
		}
	}
}
