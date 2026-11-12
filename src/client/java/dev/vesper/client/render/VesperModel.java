package dev.vesper.client.render;

import dev.vesper.entity.VesperEntity;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;

/**
 * Astromech Droid Model for Vesper.
 * Modeled after iconic companion droids like R2-D2 with rotating dome head,
 * cylindrical chassis, outer leg struts, retractable center tripod foot,
 * and authentic rolling/standby/thinking keyframe animations.
 */
public class VesperModel extends HierarchicalModel<VesperEntity> {

	private final ModelPart root;
	private final ModelPart body;
	private final ModelPart head;
	private final ModelPart leftLeg;
	private final ModelPart rightLeg;
	private final ModelPart centerFoot;

	public VesperModel(ModelPart root) {
		this.root = root;
		this.body = root.getChild("body");
		this.head = this.body.getChild("head");
		this.centerFoot = this.body.getChild("center_foot");
		this.leftLeg = root.getChild("left_leg");
		this.rightLeg = root.getChild("right_leg");
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition meshdefinition = new MeshDefinition();
		PartDefinition rootPart = meshdefinition.getRoot();

		// Torso / Body (pivots at shoulder center: x=0, y=14, z=0)
		PartDefinition bodyPart = rootPart.addOrReplaceChild(
			"body",
			CubeListBuilder.create()
				.texOffs(0, 16).addBox(-4.0F, -4.0F, -4.0F, 8.0F, 9.0F, 8.0F) // Cylindrical torso
				.texOffs(34, 16).addBox(-2.0F, -2.5F, -4.5F, 4.0F, 5.0F, 1.0F), // Front computer vent plate
			PartPose.offset(0.0F, 14.0F, 0.0F)
		);

		// Dome Head (child of body, mounted on top of torso at y=-4)
		bodyPart.addOrReplaceChild(
			"head",
			CubeListBuilder.create()
				.texOffs(0, 0).addBox(-3.5F, -4.0F, -3.5F, 7.0F, 4.0F, 7.0F) // Main dome
				.texOffs(28, 0).addBox(-2.5F, -5.0F, -2.5F, 5.0F, 1.0F, 5.0F) // Top dome cap
				.texOffs(48, 0).addBox(-1.0F, -3.5F, -4.2F, 2.0F, 2.0F, 1.0F) // Main photoreceptor lens
				.texOffs(56, 0).addBox(1.2F, -3.2F, -3.9F, 1.0F, 1.0F, 1.0F), // Holographic indicator lamp
			PartPose.offset(0.0F, -4.0F, 0.0F)
		);

		// Center Foot / Third Leg (child of body, deploys in tripod rolling drive mode)
		bodyPart.addOrReplaceChild(
			"center_foot",
			CubeListBuilder.create()
				.texOffs(44, 34).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 3.5F, 2.0F) // Center hydraulic strut
				.texOffs(44, 44).addBox(-1.5F, 3.5F, -2.5F, 3.0F, 1.5F, 5.0F), // Center foot tread
			PartPose.offset(0.0F, 5.0F, 0.0F)
		);

		// Left Leg (outer strut attached at left shoulder: x=4, y=13, z=0)
		rootPart.addOrReplaceChild(
			"left_leg",
			CubeListBuilder.create()
				.texOffs(0, 34).addBox(0.0F, -1.5F, -2.0F, 2.0F, 3.0F, 4.0F) // Shoulder hub disc
				.texOffs(14, 34).addBox(0.5F, 1.5F, -1.0F, 1.0F, 7.5F, 2.0F) // Leg strut
				.texOffs(22, 34).addBox(-0.5F, 9.0F, -3.5F, 3.0F, 2.0F, 7.0F), // Foot tread ski
			PartPose.offset(4.0F, 13.0F, 0.0F)
		);

		// Right Leg (outer strut attached at right shoulder: x=-4, y=13, z=0)
		rootPart.addOrReplaceChild(
			"right_leg",
			CubeListBuilder.create()
				.texOffs(0, 44).addBox(-2.0F, -1.5F, -2.0F, 2.0F, 3.0F, 4.0F) // Shoulder hub disc
				.texOffs(14, 44).addBox(-1.5F, 1.5F, -1.0F, 1.0F, 7.5F, 2.0F) // Leg strut
				.texOffs(22, 44).addBox(-2.5F, 9.0F, -3.5F, 3.0F, 2.0F, 7.0F), // Foot tread ski
			PartPose.offset(-4.0F, 13.0F, 0.0F)
		);

		return LayerDefinition.create(meshdefinition, 64, 64);
	}

	@Override
	public ModelPart root() {
		return this.root;
	}

	@Override
	public void setupAnim(VesperEntity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
		this.root.getAllParts().forEach(ModelPart::resetPose);

		// Dome head tracks gaze direction
		this.head.yRot = netHeadYaw * Mth.DEG_TO_RAD;
		this.head.xRot = headPitch * Mth.DEG_TO_RAD;

		// Thinking Animation: inquisitive dome swivel and slight chassis wobble
		if (entity.isThinking()) {
			this.head.yRot += Mth.sin(ageInTicks * 0.35F) * 0.45F;
			this.body.zRot += Mth.cos(ageInTicks * 0.35F) * 0.04F;
		}

		if (entity.isOrderedToSit()) {
			// Sitting / Standby Mode: center foot retracted, body tilted back slightly into low-power posture
			this.centerFoot.visible = false;
			this.body.xRot = -0.12F;
			this.leftLeg.xRot = 0.12F;
			this.rightLeg.xRot = 0.12F;
			this.head.xRot += 0.14F; // Dome lowered slightly in standby
		} else if (limbSwingAmount > 0.05F) {
			// Locomotion / Driving Mode: deployed 3-legged tripod stance (classic R2-D2 drive)
			this.centerFoot.visible = true;
			float driveFactor = Math.min(1.0F, limbSwingAmount * 1.5F);

			// Chassis leans forward into driving angle
			this.body.xRot = 0.22F * driveFactor;
			// Outer legs pivot back at shoulders to keep feet flat
			this.leftLeg.xRot = -0.22F * driveFactor;
			this.rightLeg.xRot = -0.22F * driveFactor;

			// Center leg angles forward to form tripod base
			this.centerFoot.xRot = 0.18F * driveFactor;

			// Rhythmic mechanical rolling rumble
			float rollWobble = Mth.cos(limbSwing * 1.2F) * 0.04F * driveFactor;
			this.body.zRot += rollWobble;
			this.leftLeg.zRot = -rollWobble;
			this.rightLeg.zRot = -rollWobble;
		} else {
			// Idle Upright Bipod Stance
			this.centerFoot.visible = false;
			this.body.xRot = 0.0F;
			this.leftLeg.xRot = 0.0F;
			this.rightLeg.xRot = 0.0F;

			// Subtle motor idle hum
			float idleHum = Mth.sin(ageInTicks * 0.08F) * 0.015F;
			this.body.y += idleHum;
			this.head.yRot += Mth.sin(ageInTicks * 0.05F) * 0.05F;
		}
	}
}
