package dev.vesper.entity.ai;

import dev.vesper.entity.VesperEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;

import java.util.EnumSet;

/**
 * Intelligent follow goal for Vesper.
 * Supports dynamic sprinting to keep up with sprinting players,
 * increased teleport range, and path-failure fallback detection.
 */
public class VesperFollowOwnerGoal extends Goal {
	private final VesperEntity vesper;
	private LivingEntity owner;
	private final LevelReader level;
	private final PathNavigation navigation;
	private float startDistance;
	private float stopDistance;
	private float teleportDistance;
	private int timeToRecalcPath;
	private int failedPathTicks;

	public VesperFollowOwnerGoal(VesperEntity vesper, float startDistance, float stopDistance, float teleportDistance) {
		this.vesper = vesper;
		this.level = vesper.level();
		this.navigation = vesper.getNavigation();
		this.startDistance = startDistance;
		this.stopDistance = stopDistance;
		this.teleportDistance = teleportDistance;
		this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
	}

	public void setDistances(float startDistance, float stopDistance, float teleportDistance) {
		this.startDistance = startDistance;
		this.stopDistance = stopDistance;
		this.teleportDistance = teleportDistance;
	}

	@Override
	public boolean canUse() {
		LivingEntity owner = this.vesper.getOwner();
		if (owner == null) {
			return false;
		}
		if (owner.isSpectator()) {
			return false;
		}
		if (this.vesper.isOrderedToSit()) {
			return false;
		}
		if (this.vesper.distanceToSqr(owner) < (double) (this.startDistance * this.startDistance)) {
			return false;
		}
		this.owner = owner;
		return true;
	}

	@Override
	public boolean canContinueToUse() {
		if (this.owner == null || this.owner.isSpectator() || this.vesper.isOrderedToSit()) {
			return false;
		}
		return this.vesper.distanceToSqr(this.owner) > (double) (this.stopDistance * this.stopDistance);
	}

	@Override
	public void start() {
		this.timeToRecalcPath = 0;
		this.failedPathTicks = 0;
	}

	@Override
	public void stop() {
		this.owner = null;
		this.navigation.stop();
		this.vesper.setSprinting(false);
	}

	@Override
	public void tick() {
		if (this.owner == null) {
			return;
		}

		this.vesper.getLookControl().setLookAt(this.owner, 10.0F, (float) this.vesper.getMaxHeadXRot());

		double distSq = this.vesper.distanceToSqr(this.owner);
		double sprintMult = dev.vesper.config.VesperConfig.get().sprintMultiplier;

		double speedModifier;
		boolean shouldSprint;

		if (this.owner.isSprinting() && distSq > 9.0) { // Sprinting with owner (distance > 3 blocks)
			shouldSprint = true;
			speedModifier = sprintMult;
		} else if (distSq > 64.0) { // Lagging behind (> 8 blocks): sprint to catch up
			shouldSprint = true;
			speedModifier = sprintMult;
		} else { // Normal walk alongside player
			shouldSprint = false;
			speedModifier = 1.0;
		}

		this.vesper.setSprinting(shouldSprint);

		// Recalculate path periodically
		if (--this.timeToRecalcPath <= 0) {
			this.timeToRecalcPath = shouldSprint ? 5 : 10;

			boolean pathFound = this.navigation.moveTo(this.owner, speedModifier);
			if (!pathFound && distSq > 36.0) {
				this.failedPathTicks += this.timeToRecalcPath;
			} else {
				this.failedPathTicks = 0;
			}
		}

		// Teleport fallback only when truly needed:
		// 1. Distance exceeds teleportDistance (default 24 blocks), OR
		// 2. Navigation has failed for > 50 ticks (2.5 seconds) while distance is substantial (> 10 blocks)
		if (distSq >= (double) (this.teleportDistance * this.teleportDistance) || (this.failedPathTicks > 50 && distSq > 100.0)) {
			this.teleportToOwner();
		}
	}

	private void teleportToOwner() {
		BlockPos ownerPos = this.owner.blockPosition();
		for (int attempt = 0; attempt < 12; ++attempt) {
			int dx = this.vesper.getRandom().nextInt(7) - 3;
			int dy = this.vesper.getRandom().nextInt(3) - 1;
			int dz = this.vesper.getRandom().nextInt(7) - 3;

			// Avoid teleporting directly on top of the player
			if (Math.abs(dx) < 2 && Math.abs(dz) < 2) {
				continue;
			}

			BlockPos targetPos = ownerPos.offset(dx, dy, dz);
			if (this.isSafeTeleportTarget(targetPos)) {
				this.vesper.moveTo(
					(double) targetPos.getX() + 0.5,
					targetPos.getY(),
					(double) targetPos.getZ() + 0.5,
					this.vesper.getYRot(),
					this.vesper.getXRot()
				);
				this.navigation.stop();
				this.failedPathTicks = 0;
				this.vesper.setSprinting(false);
				return;
			}
		}
	}

	private boolean isSafeTeleportTarget(BlockPos pos) {
		BlockPos groundPos = pos.below();
		BlockState groundState = this.level.getBlockState(groundPos);

		// Must stand on a solid surface with support
		if (!groundState.isFaceSturdy(this.level, groundPos, Direction.UP)) {
			return false;
		}

		// Body and head space must be clear of collision
		BlockState feetState = this.level.getBlockState(pos);
		BlockState headState = this.level.getBlockState(pos.above());

		return feetState.getCollisionShape(this.level, pos).isEmpty() &&
			headState.getCollisionShape(this.level, pos.above()).isEmpty() &&
			feetState.getFluidState().isEmpty();
	}
}
