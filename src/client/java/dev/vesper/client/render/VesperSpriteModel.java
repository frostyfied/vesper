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
 * Celestial Sprite Companion Model.
 * An ethereal floating crystalline starlight familiar:
 * - Hovering crystal heart core surrounded by a rotating starlight halo
 * - Articulated solar crystalline wings that flutter with celestial grace
 * - Dynamic orbiting satellite shards that trace harmonic orbital paths
 * - Wispy tail streamers trailing behind during flight
 * - Darts forward like a shooting star when pathfinding, and curls into
 *   a protective starlight cocoon when resting or sitting.
 */
public class VesperSpriteModel extends HierarchicalModel<VesperEntity> {

	private final ModelPart root;
	private final ModelPart core;
	private final ModelPart halo;
	private final ModelPart leftWing;
	private final ModelPart rightWing;
	private final ModelPart tailStreamer;
	private final ModelPart orbitalShard1;
	private final ModelPart orbitalShard2;

	public VesperSpriteModel(ModelPart root) {
		this.root = root;
		this.core = root.getChild("core");
		this.halo = this.core.getChild("halo");
		this.leftWing = this.core.getChild("left_wing");
		this.rightWing = this.core.getChild("right_wing");
		this.tailStreamer = this.core.getChild("tail_streamer");
		this.orbitalShard1 = this.core.getChild("orbital_shard_1");
		this.orbitalShard2 = this.core.getChild("orbital_shard_2");
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition meshdefinition = new MeshDefinition();
		PartDefinition rootPart = meshdefinition.getRoot();

		// Floating Crystal Core (pivots in air at x=0, y=12, z=0)
		PartDefinition corePart = rootPart.addOrReplaceChild(
			"core",
			CubeListBuilder.create()
				.texOffs(0, 0).addBox(-3.0F, -3.0F, -3.0F, 6.0F, 6.0F, 6.0F),
			PartPose.offset(0.0F, 12.0F, 0.0F)
		);

		// Floating Celestial Halo (child of core, hovered at y=-6)
		corePart.addOrReplaceChild(
			"halo",
			CubeListBuilder.create()
				.texOffs(0, 14).addBox(-3.0F, -0.5F, -3.0F, 6.0F, 1.0F, 6.0F),
			PartPose.offset(0.0F, -6.0F, 0.0F)
		);

		// Left Crystalline Solar Wing (child of core)
		corePart.addOrReplaceChild(
			"left_wing",
			CubeListBuilder.create()
				.texOffs(0, 24).addBox(0.0F, -2.0F, -2.5F, 1.0F, 7.0F, 5.0F),
			PartPose.offset(3.0F, -1.0F, 0.0F)
		);

		// Right Crystalline Solar Wing (child of core)
		corePart.addOrReplaceChild(
			"right_wing",
			CubeListBuilder.create()
				.texOffs(14, 24).addBox(-1.0F, -2.0F, -2.5F, 1.0F, 7.0F, 5.0F),
			PartPose.offset(-3.0F, -1.0F, 0.0F)
		);

		// Wispy Tail Streamer (child of core)
		corePart.addOrReplaceChild(
			"tail_streamer",
			CubeListBuilder.create()
				.texOffs(28, 24).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 7.0F, 2.0F),
			PartPose.offset(0.0F, 3.0F, -0.5F)
		);

		// Orbiting Satellite Shard 1 (child of core)
		corePart.addOrReplaceChild(
			"orbital_shard_1",
			CubeListBuilder.create()
				.texOffs(40, 24).addBox(-1.0F, -1.5F, -1.0F, 2.0F, 3.0F, 2.0F),
			PartPose.offset(5.0F, 0.0F, 0.0F)
		);

		// Orbiting Satellite Shard 2 (child of core)
		corePart.addOrReplaceChild(
			"orbital_shard_2",
			CubeListBuilder.create()
				.texOffs(50, 24).addBox(-1.0F, -1.5F, -1.0F, 2.0F, 3.0F, 2.0F),
			PartPose.offset(-5.0F, 0.0F, 0.0F)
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

		// Core Gaze Tracking
		this.core.yRot = netHeadYaw * Mth.DEG_TO_RAD;
		this.core.xRot = headPitch * Mth.DEG_TO_RAD;

		// 1. Hovering Levitation Oscillation
		float hoverBob = Mth.sin(ageInTicks * 0.12F) * 1.8F;
		this.core.y = 12.0F + hoverBob;

		// 2. Celestial Wing Flutter (swept backwards along Z-axis for a slim doorway profile)
		float wingFlap = Mth.sin(ageInTicks * 0.18F) * 0.25F;
		this.leftWing.yRot = 0.25F + wingFlap;
		this.leftWing.zRot = 0.08F;

		this.rightWing.yRot = -0.25F - wingFlap;
		this.rightWing.zRot = -0.08F;

		// 3. Orbiting Satellite Shards (tight elliptical orbital path: slim X-axis clearance)
		float orbitAngle = ageInTicks * 0.08F;
		float orbitX = 2.8F;
		float orbitZ = 4.0F;

		// When moving, shards pull even closer in streamlined comet formation
		if (limbSwingAmount > 0.04F) {
			float speed = Math.min(1.0F, limbSwingAmount * 1.4F);
			orbitX = Mth.lerp(speed, 2.8F, 1.8F);
			orbitZ = Mth.lerp(speed, 4.0F, 3.2F);
		}

		this.orbitalShard1.x = Mth.cos(orbitAngle) * orbitX;
		this.orbitalShard1.z = Mth.sin(orbitAngle) * orbitZ;
		this.orbitalShard1.y = Mth.sin(orbitAngle * 1.4F) * 1.2F;

		this.orbitalShard2.x = Mth.cos(orbitAngle + (float) Math.PI) * orbitX;
		this.orbitalShard2.z = Mth.sin(orbitAngle + (float) Math.PI) * orbitZ;
		this.orbitalShard2.y = -Mth.sin(orbitAngle * 1.4F) * 1.2F;

		// 4. Halo Rotation & Subtle Float
		this.halo.yRot = ageInTicks * 0.04F;
		this.halo.y = -5.8F + Mth.sin(ageInTicks * 0.1F) * 0.5F;

		// 5. Wispy Tail Streamer Motion
		this.tailStreamer.xRot = 0.15F + Mth.sin(ageInTicks * 0.14F) * 0.2F;
		this.tailStreamer.zRot = Mth.cos(ageInTicks * 0.12F) * 0.15F;

		// 6. Comet Dash Locomotion (when moving)
		if (limbSwingAmount > 0.04F) {
			float speed = Math.min(1.0F, limbSwingAmount * 1.4F);

			// Pitch forward into aerodynamic darting flight
			this.core.xRot += 0.38F * speed;
			this.tailStreamer.xRot += 0.65F * speed;

			// Accelerated wing flutter with swept-back wings (streamlined profile)
			float fastFlap = Mth.sin(limbSwing * 1.6F) * 0.35F * speed;
			this.leftWing.yRot += 0.45F * speed;
			this.rightWing.yRot -= 0.45F * speed;
			this.leftWing.zRot += fastFlap * 0.5F;
			this.rightWing.zRot -= fastFlap * 0.5F;
		}

		// 7. Standby / Resting Cocoon (when ordered to sit)
		if (entity.isOrderedToSit()) {
			this.core.y = 19.5F; // Descend near block surface
			this.halo.y = -3.8F;

			// Wings wrap tightly around crystal core like a protective lotus
			this.leftWing.yRot = 1.3F;
			this.leftWing.zRot = 0.3F;

			this.rightWing.yRot = -1.3F;
			this.rightWing.zRot = -0.3F;

			this.tailStreamer.xRot = -0.4F;

			// Orbiting shards rest close to flanks
			this.orbitalShard1.x = 2.2F;
			this.orbitalShard1.z = 0.0F;
			this.orbitalShard1.y = 0.0F;

			this.orbitalShard2.x = -2.2F;
			this.orbitalShard2.z = 0.0F;
			this.orbitalShard2.y = 0.0F;
		}

		// 8. Thinking Deliberation
		if (entity.isThinking()) {
			// Halo spins rapidly
			this.halo.yRot += ageInTicks * 0.35F;
			// Wonder tilt
			this.core.zRot += Mth.sin(ageInTicks * 0.3F) * 0.10F;
			// Vertical shard pulse instead of wide horizontal expansion
			this.orbitalShard1.y += Mth.sin(ageInTicks * 0.4F) * 1.2F;
			this.orbitalShard2.y -= Mth.sin(ageInTicks * 0.4F) * 1.2F;
		}
	}
}
