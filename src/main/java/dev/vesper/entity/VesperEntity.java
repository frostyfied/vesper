package dev.vesper.entity;

import dev.vesper.config.VesperConfig;
import dev.vesper.config.VesperConfigData;
import dev.vesper.entity.ai.VesperFollowOwnerGoal;
import dev.vesper.network.OpenChatScreenPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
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

	private VesperFollowOwnerGoal followOwnerGoal;

	// Tier 1 Real-time State & Personality
	private String personality = "Supportive, curious, and loyal companion";
	private String mood = "Happy";
	private int rapport = 50;
	private int interactionCount = 0;
	private String customNickname = "";

	public VesperEntity(EntityType<? extends TamableAnimal> entityType, Level level) {
		super(entityType, level);
		this.getNavigation().setCanFloat(true);
	}

	public static AttributeSupplier.Builder createAttributes() {
		VesperConfigData config = VesperConfig.get();
		return Mob.createMobAttributes()
			.add(Attributes.MAX_HEALTH, config.maxHealth)
			.add(Attributes.MOVEMENT_SPEED, config.baseMovementSpeed)
			.add(Attributes.FOLLOW_RANGE, 48.0)
			.add(Attributes.STEP_HEIGHT, config.stepHeight);
	}

	@Override
	protected void registerGoals() {
		VesperConfigData config = VesperConfig.get();
		this.followOwnerGoal = new VesperFollowOwnerGoal(
			this,
			config.followStartDistance,
			config.followStopDistance,
			config.teleportDistance
		);

		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(1, new SitWhenOrderedToGoal(this));
		this.goalSelector.addGoal(2, this.followOwnerGoal);
		this.goalSelector.addGoal(3, new LookAtPlayerGoal(this, Player.class, 8.0f));
		this.goalSelector.addGoal(4, new RandomLookAroundGoal(this));
	}

	/**
	 * Applies updated configuration settings directly to this living entity.
	 */
	public void applyConfigSettings(VesperConfigData config) {
		var speedAttr = this.getAttribute(Attributes.MOVEMENT_SPEED);
		if (speedAttr != null) speedAttr.setBaseValue(config.baseMovementSpeed);

		var stepAttr = this.getAttribute(Attributes.STEP_HEIGHT);
		if (stepAttr != null) stepAttr.setBaseValue(config.stepHeight);

		var healthAttr = this.getAttribute(Attributes.MAX_HEALTH);
		if (healthAttr != null) {
			healthAttr.setBaseValue(config.maxHealth);
			if (this.getHealth() > (float) config.maxHealth) {
				this.setHealth((float) config.maxHealth);
			}
		}

		if (this.followOwnerGoal != null) {
			this.followOwnerGoal.setDistances(
				config.followStartDistance,
				config.followStopDistance,
				config.teleportDistance
			);
		}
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
				player.displayClientMessage(Component.literal("§aVesper is now following you! Right-click to toggle sit, Shift+Right-click or press 'V' to converse."), false);
				return InteractionResult.SUCCESS;
			}

			// Ownership check: only owner can command Vesper
			if (this.isOwnedBy(player)) {
				// Shift + Right-click opens the dedicated conversation GUI
				if (player.isShiftKeyDown()) {
					if (player instanceof ServerPlayer serverPlayer) {
						ServerPlayNetworking.send(serverPlayer, new OpenChatScreenPayload(this.getId()));
					}
					return InteractionResult.SUCCESS;
				}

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
		float buffer = (float) VesperConfig.get().fallDamageBuffer;
		float effectiveDistance = Math.max(0.0F, fallDistance - buffer);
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
		tag.putString("Personality", this.personality);
		tag.putString("Mood", this.mood);
		tag.putInt("Rapport", this.rapport);
		tag.putInt("InteractionCount", this.interactionCount);
		tag.putString("CustomNickname", this.customNickname);
	}

	@Override
	public void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		if (tag.contains("IsOrderedToSit")) {
			this.setOrderedToSit(tag.getBoolean("IsOrderedToSit"));
		}
		if (tag.contains("Personality")) this.personality = tag.getString("Personality");
		if (tag.contains("Mood")) this.mood = tag.getString("Mood");
		if (tag.contains("Rapport")) this.rapport = tag.getInt("Rapport");
		if (tag.contains("InteractionCount")) this.interactionCount = tag.getInt("InteractionCount");
		if (tag.contains("CustomNickname")) this.customNickname = tag.getString("CustomNickname");
	}

	public String getMood() {
		return mood;
	}

	public void setMood(String mood) {
		this.mood = mood;
	}

	public int getRapport() {
		return Math.clamp(rapport, 0, 100);
	}

	public void setRapport(int rapport) {
		this.rapport = Math.clamp(rapport, 0, 100);
	}

	public String getRapportTier() {
		int r = getRapport();
		if (r >= 85) return "Devoted";
		if (r >= 70) return "Trusted";
		if (r >= 45) return "Friendly";
		if (r >= 25) return "Cautious";
		return "Wary";
	}

	public int getInteractionCount() {
		return interactionCount;
	}

	public void incrementInteractionCount() {
		this.interactionCount++;
	}

	public String getPersonality() {
		return personality;
	}

	public void setPersonality(String personality) {
		this.personality = personality;
	}

	public String getCustomNickname() {
		return customNickname;
	}

	public void setCustomNickname(String customNickname) {
		this.customNickname = customNickname;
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
