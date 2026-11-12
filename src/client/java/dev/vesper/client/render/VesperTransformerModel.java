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
 * Rollermech Transformer Companion Model.
 * Transforms between two dynamic forms:
 * 1. Normal (Walker) Form: Upright bipedal combat droid with articulated limbs,
 *    flared carapace wings, glowing arc reactor, and scanning sensor head.
 * 2. Ball (Rolling) Form: Tucks limbs and head tightly into core chassis, clamps
 *    spherical armor shells together, and rolls forward seamlessly on the ground.
 *
 * Automatically curls into a ball when running, and unfolds back into its
 * normal form after resting for ~2 seconds (40 ticks).
 */
public class VesperTransformerModel extends HierarchicalModel<VesperEntity> {

	private final ModelPart root;
	private final ModelPart core;
	private final ModelPart head;
	private final ModelPart frontShell;
	private final ModelPart backShell;
	private final ModelPart leftShell;
	private final ModelPart rightShell;
	private final ModelPart leftArm;
	private final ModelPart rightArm;
	private final ModelPart leftLeg;
	private final ModelPart rightLeg;

	public VesperTransformerModel(ModelPart root) {
		this.root = root;
		this.core = root.getChild("core");
		this.head = this.core.getChild("head");
		this.frontShell = this.core.getChild("front_shell");
		this.backShell = this.core.getChild("back_shell");
		this.leftShell = this.core.getChild("left_shell");
		this.rightShell = this.core.getChild("right_shell");
		this.leftArm = this.core.getChild("left_arm");
		this.rightArm = this.core.getChild("right_arm");
		this.leftLeg = root.getChild("left_leg");
		this.rightLeg = root.getChild("right_leg");
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition meshdefinition = new MeshDefinition();
		PartDefinition rootPart = meshdefinition.getRoot();

		// Central Core Hub (pivots at x=0, y=12, z=0)
		PartDefinition corePart = rootPart.addOrReplaceChild(
			"core",
			CubeListBuilder.create()
				.texOffs(0, 0).addBox(-4.0F, -4.0F, -4.0F, 8.0F, 8.0F, 8.0F),
			PartPose.offset(0.0F, 12.0F, 0.0F)
		);

		// Retractable Sensor Head (child of core, mounted on top at y=-4)
		corePart.addOrReplaceChild(
			"head",
			CubeListBuilder.create()
				.texOffs(32, 0).addBox(-2.0F, -3.0F, -2.0F, 4.0F, 3.0F, 4.0F) // Sensor module
				.texOffs(48, 0).addBox(1.5F, -5.0F, -0.5F, 1.0F, 2.0F, 1.0F), // Communication antenna
			PartPose.offset(0.0F, -4.0F, 0.0F)
		);

		// Front Carapace Shell Plate (child of core)
		corePart.addOrReplaceChild(
			"front_shell",
			CubeListBuilder.create()
				.texOffs(0, 16).addBox(-4.0F, -4.0F, -1.0F, 8.0F, 8.0F, 2.0F),
			PartPose.offset(0.0F, 0.0F, -3.5F)
		);

		// Back Carapace Shell Plate (child of core)
		corePart.addOrReplaceChild(
			"back_shell",
			CubeListBuilder.create()
				.texOffs(20, 16).addBox(-4.0F, -4.0F, -1.0F, 8.0F, 8.0F, 2.0F),
			PartPose.offset(0.0F, 0.0F, 3.5F)
		);

		// Left Shell Hemisphere (child of core)
		corePart.addOrReplaceChild(
			"left_shell",
			CubeListBuilder.create()
				.texOffs(40, 16).addBox(-1.0F, -4.0F, -4.0F, 2.0F, 8.0F, 8.0F),
			PartPose.offset(3.5F, 0.0F, 0.0F)
		);

		// Right Shell Hemisphere (child of core)
		corePart.addOrReplaceChild(
			"right_shell",
			CubeListBuilder.create()
				.texOffs(40, 32).addBox(-1.0F, -4.0F, -4.0F, 2.0F, 8.0F, 8.0F),
			PartPose.offset(-3.5F, 0.0F, 0.0F)
		);

		// Left Arm / Forearm Cannon (child of core)
		corePart.addOrReplaceChild(
			"left_arm",
			CubeListBuilder.create()
				.texOffs(0, 32).addBox(0.0F, -1.0F, -1.0F, 2.0F, 2.0F, 2.0F) // Shoulder hub
				.texOffs(8, 32).addBox(0.5F, 1.0F, -1.5F, 2.0F, 5.0F, 2.0F), // Cannon
			PartPose.offset(4.0F, 0.0F, 0.0F)
		);

		// Right Arm / Forearm Cannon (child of core)
		corePart.addOrReplaceChild(
			"right_arm",
			CubeListBuilder.create()
				.texOffs(0, 44).addBox(-2.0F, -1.0F, -1.0F, 2.0F, 2.0F, 2.0F) // Shoulder hub
				.texOffs(8, 44).addBox(-2.5F, 1.0F, -1.5F, 2.0F, 5.0F, 2.0F), // Cannon
			PartPose.offset(-4.0F, 0.0F, 0.0F)
		);

		// Left Leg (child of root, hip pivot at y=16)
		rootPart.addOrReplaceChild(
			"left_leg",
			CubeListBuilder.create()
				.texOffs(18, 32).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 5.0F, 2.0F) // Strut
				.texOffs(26, 32).addBox(-1.5F, 5.0F, -2.0F, 3.0F, 3.0F, 4.0F), // Foot
			PartPose.offset(2.5F, 16.0F, 0.0F)
		);

		// Right Leg (child of root, hip pivot at y=16)
		rootPart.addOrReplaceChild(
			"right_leg",
			CubeListBuilder.create()
				.texOffs(18, 44).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 5.0F, 2.0F) // Strut
				.texOffs(26, 44).addBox(-1.5F, 5.0F, -2.0F, 3.0F, 3.0F, 4.0F), // Foot
			PartPose.offset(-2.5F, 16.0F, 0.0F)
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

		// Morph Progress: 0.0F = Normal Walker Form, 1.0F = Spherical Ball Form
		float partialTick = ageInTicks - (float) entity.tickCount;
		float morph = entity.getMorphProgress(partialTick);

		// Normal Walker Form Base Poses
		float normalCoreY = 12.0F;
		float normalLegY = 16.0F;

		// Head gaze tracking in walker form
		this.head.yRot = netHeadYaw * Mth.DEG_TO_RAD * (1.0F - morph);
		this.head.xRot = headPitch * Mth.DEG_TO_RAD * (1.0F - morph);

		// Leg walking stride in walker form
		float legStride = Mth.cos(limbSwing * 0.6662F) * 1.2F * limbSwingAmount;
		float normalLeftLegX = legStride * (1.0F - morph);
		float normalRightLegX = -legStride * (1.0F - morph);

		// Thinking Animation in Walker Form: sensor scan & arm pulse
		if (entity.isThinking() && morph < 0.3F) {
			float thinkingFactor = (1.0F - morph);
			this.head.yRot += Mth.sin(ageInTicks * 0.4F) * 0.35F * thinkingFactor;
			this.leftArm.xRot += Mth.sin(ageInTicks * 0.3F) * 0.2F * thinkingFactor;
			this.rightArm.xRot -= Mth.sin(ageInTicks * 0.3F) * 0.2F * thinkingFactor;
		}

		// Sitting / Standby Mode in Walker Form
		if (entity.isOrderedToSit() && morph < 0.2F) {
			this.core.y = normalCoreY + 3.0F;
			this.leftLeg.xRot = -0.7F;
			this.rightLeg.xRot = -0.7F;
			this.leftArm.xRot = -0.2F;
			this.rightArm.xRot = -0.2F;
			this.frontShell.xRot = -0.15F;
			this.backShell.xRot = 0.15F;
			return;
		}

		// Interpolated Transformation between Normal Walker and Spherical Ball
		// 1. Core Position: in ball form, core lowers to ground level (y=20 so bottom touches y=24)
		this.core.y = Mth.lerp(morph, normalCoreY, 20.0F);

		// 2. Head Retraction: slides down into core cavity
		this.head.y = Mth.lerp(morph, -4.0F, 0.0F);
		this.head.visible = (morph < 0.85F);

		// 3. Carapace Armor Shells:
		// Normal form: flared open backward along Z-axis like aerodynamic dorsal wings
		// Ball form: clamped shut flush against core
		this.frontShell.xRot = Mth.lerp(morph, -0.32F, 0.0F);
		this.frontShell.z = Mth.lerp(morph, -4.2F, -3.0F);

		this.backShell.xRot = Mth.lerp(morph, 0.32F, 0.0F);
		this.backShell.z = Mth.lerp(morph, 4.2F, 3.0F);

		// Shells sweep back slightly on Y-axis instead of flaring wide out sideways on Z-axis
		this.leftShell.yRot = Mth.lerp(morph, 0.22F, 0.0F);
		this.leftShell.zRot = Mth.lerp(morph, 0.10F, 0.0F);
		this.leftShell.x = Mth.lerp(morph, 3.4F, 3.0F);

		this.rightShell.yRot = Mth.lerp(morph, -0.22F, 0.0F);
		this.rightShell.zRot = Mth.lerp(morph, -0.10F, 0.0F);
		this.rightShell.x = Mth.lerp(morph, -3.4F, -3.0F);

		// 4. Arms: keep close to sides (slim profile under 0.55 blocks)
		this.leftArm.zRot = Mth.lerp(morph, 0.12F, 0.0F);
		this.leftArm.xRot = Mth.lerp(morph, -0.20F, 0.0F);
		this.leftArm.visible = (morph < 0.9F);

		this.rightArm.zRot = Mth.lerp(morph, -0.12F, 0.0F);
		this.rightArm.xRot = Mth.lerp(morph, -0.20F, 0.0F);
		this.rightArm.visible = (morph < 0.9F);

		// 5. Legs: fold tightly into spherical undercarriage
		this.leftLeg.y = Mth.lerp(morph, normalLegY, 20.0F);
		this.leftLeg.xRot = Mth.lerp(morph, normalLeftLegX, 1.4F);
		this.leftLeg.visible = (morph < 0.9F);

		this.rightLeg.y = Mth.lerp(morph, normalLegY, 20.0F);
		this.rightLeg.xRot = Mth.lerp(morph, normalRightLegX, 1.4F);
		this.rightLeg.visible = (morph < 0.9F);

		// 6. Rolling Ball Locomotion (when in ball form and moving)
		if (morph > 0.6F) {
			float ballFactor = (morph - 0.6F) / 0.4F;

			// Forward rolling spin along X-axis
			float rollAngle = limbSwing * 1.5F;
			this.core.xRot = rollAngle * ballFactor;

			// High-speed gyroscopic rumble
			float rumble = Mth.sin(ageInTicks * 0.8F) * 0.03F * ballFactor;
			this.core.zRot = rumble;
		} else {
			// Subtle idle motor hum in walker stance
			float idleHum = Mth.sin(ageInTicks * 0.08F) * 0.02F * (1.0F - morph);
			this.core.y += idleHum;
		}
	}
}
