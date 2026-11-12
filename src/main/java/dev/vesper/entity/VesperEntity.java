package dev.vesper.entity;

import dev.vesper.entity.ai.VesperFollowOwnerGoal;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.SitWhenOrderedToGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * Vesper Companion Entity.
 * Server-authoritative companion mob extending TamableAnimal for ownership,
 * intelligent following, and persistent state.
 */
public class VesperEntity extends TamableAnimal {

	public VesperEntity(EntityType<? extends TamableAnimal> entityType, Level level) {
		super(entityType, level);
		this.getNavigation().setCanFloat(true);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Mob.createMobAttributes()
			.add(Attributes.MAX_HEALTH, 20.0)
			.add(Attributes.MOVEMENT_SPEED, 0.23) // Calibrated to player walk speed (~4.3 blocks/s)
			.add(Attributes.FOLLOW_RANGE, 48.0)
			.add(Attributes.STEP_HEIGHT, 1.0);
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(1, new SitWhenOrderedToGoal(this));
		this.goalSelector.addGoal(2, new VesperFollowOwnerGoal(this, 3.5f, 2.0f, 24.0f));
		this.goalSelector.addGoal(3, new LookAtPlayerGoal(this, Player.class, 8.0f));
		this.goalSelector.addGoal(4, new RandomLookAroundGoal(this));
	}

	@Override
	public InteractionResult mobInteract(Player player, InteractionHand hand) {
		if (hand != InteractionHand.MAIN_HAND) {
			return InteractionResult.PASS;
		}

		if (!this.level().isClientSide) {
			// If not yet claimed, right-clicking claims/tames Vesper
			if (!this.isTame()) {
				this.tame(player);
				this.setOrderedToSit(false);
				this.level().broadcastEntityEvent(this, (byte) 7); // Heart particles
				this.level().playSound(null, this.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.NEUTRAL, 0.7F, 1.2F);
				player.displayClientMessage(Component.literal("§aVesper is now following you! Right-click to toggle sit or follow."), true);
				return InteractionResult.SUCCESS;
			}

			// Ownership check: only owner can command Vesper
			if (this.isOwnedBy(player)) {
				boolean newSitState = !this.isOrderedToSit();
				this.setOrderedToSit(newSitState);
				this.jumping = false;
				this.navigation.stop();

				if (newSitState) {
					this.level().playSound(null, this.blockPosition(), SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.NEUTRAL, 0.8F, 0.8F);
					player.displayClientMessage(Component.literal("§e[Vesper] Sitting and waiting here."), true);
				} else {
					this.level().playSound(null, this.blockPosition(), SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.NEUTRAL, 0.8F, 1.2F);
					player.displayClientMessage(Component.literal("§a[Vesper] Following you."), true);
				}
				return InteractionResult.SUCCESS;
			} else {
				player.displayClientMessage(Component.literal("§c[Vesper] I only take orders from my owner!"), true);
				return InteractionResult.CONSUME;
			}
		}

		return InteractionResult.sidedSuccess(this.level().isClientSide);
	}

	@Override
	public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
		// Reduce companion fall damage so sprinting off short ledges (up to 4 blocks) causes no damage
		float effectiveDistance = Math.max(0.0F, fallDistance - 4.0F);
		return super.causeFallDamage(effectiveDistance, multiplier * 0.5F, source);
	}

	@Override
	public boolean hurt(DamageSource source, float amount) {
		if (this.isInvulnerableTo(source)) {
			return false;
		}
		// Friendly fire protection: ignore direct damage from the owner
		if (source.getEntity() instanceof LivingEntity attacker && this.isOwnedBy(attacker)) {
			return false;
		}
		return super.hurt(source, amount);
	}

	@Override
	public void addAdditionalSaveData(CompoundTag tag) {
		super.addAdditionalSaveData(tag);
		tag.putBoolean("IsOrderedToSit", this.isOrderedToSit());
	}

	@Override
	public void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		if (tag.contains("IsOrderedToSit")) {
			this.setOrderedToSit(tag.getBoolean("IsOrderedToSit"));
		}
	}

	@Override
	public boolean isFood(ItemStack itemStack) {
		return false;
	}

	@Nullable
	@Override
	public AgeableMob getBreedOffspring(ServerLevel level, AgeableMob otherParent) {
		return null;
	}
}
