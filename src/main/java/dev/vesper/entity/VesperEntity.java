package dev.vesper.entity;

import dev.vesper.config.VesperConfig;
import dev.vesper.config.VesperConfigData;
import dev.vesper.entity.ai.VesperFollowOwnerGoal;
import dev.vesper.network.OpenChatScreenPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.SitWhenOrderedToGoal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathType;
import org.jetbrains.annotations.Nullable;

/**
 * Vesper Companion Entity.
 * Server-authoritative companion mob extending TamableAnimal for ownership,
 * intelligent following, and persistent state.
 */
public class VesperEntity extends TamableAnimal {

	private static final EntityDataAccessor<Boolean> DATA_IS_THINKING =
		SynchedEntityData.defineId(VesperEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<String> DATA_MODEL_TYPE =
		SynchedEntityData.defineId(VesperEntity.class, EntityDataSerializers.STRING);

	public static final int MAX_MORPH_TICKS = 10;
	private int morphTicks = 0;
	private int prevMorphTicks = 0;
	private int stoppedDurationTicks = 0;

	private VesperFollowOwnerGoal followOwnerGoal;

	// Tier 1 Real-time State & Personality
	private String personality = "Supportive, curious, and loyal astromech companion";
	private String mood = "Happy";
	private int rapport = 50;
	private int interactionCount = 0;
	private String customNickname = "";

	public VesperEntity(EntityType<? extends TamableAnimal> entityType, Level level) {
		super(entityType, level);
		this.getNavigation().setCanFloat(true);
		if (this.getNavigation() instanceof GroundPathNavigation groundNav) {
			groundNav.setCanOpenDoors(true);
			groundNav.setCanPassDoors(true);
		}
		this.setPathfindingMalus(PathType.DOOR_OPEN, 0.0F);
		this.setPathfindingMalus(PathType.DOOR_WOOD_CLOSED, 0.0F);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_IS_THINKING, false);
		builder.define(DATA_MODEL_TYPE, "astromech");
	}

	public boolean isThinking() {
		return this.entityData.get(DATA_IS_THINKING);
	}

	public void setThinking(boolean thinking) {
		this.entityData.set(DATA_IS_THINKING, thinking);
	}

	public String getModelType() {
		return this.entityData.get(DATA_MODEL_TYPE);
	}

	public void setModelType(String modelType) {
		if (modelType == null || modelType.isBlank()) {
			modelType = "astromech";
		}
		this.entityData.set(DATA_MODEL_TYPE, modelType.toLowerCase());
		this.refreshDimensions();
	}

	@Override
	public EntityDimensions getDefaultDimensions(Pose pose) {
		String model = this.getModelType();
		if ("sprite".equalsIgnoreCase(model)) {
			return EntityDimensions.scalable(0.45F, 0.85F).withEyeHeight(0.7F);
		} else if ("transformer".equalsIgnoreCase(model)) {
			return EntityDimensions.scalable(0.5F, 1.1F).withEyeHeight(0.9F);
		}
		return EntityDimensions.scalable(0.5F, 1.15F).withEyeHeight(0.95F);
	}

	public float getMorphProgress(float partialTick) {
		float lerped = Mth.lerp(partialTick, (float) this.prevMorphTicks, (float) this.morphTicks);
		return Math.clamp(lerped / (float) MAX_MORPH_TICKS, 0.0F, 1.0F);
	}

	public int getStoppedDurationTicks() {
		return this.stoppedDurationTicks;
	}

	@Override
	public void tick() {
		super.tick();

		this.prevMorphTicks = this.morphTicks;

		// Transformer Rollermech morph state machine
		if ("transformer".equalsIgnoreCase(this.getModelType())) {
			boolean isMoving = (this.walkAnimation != null && this.walkAnimation.speed() > 0.04F)
				|| this.getDeltaMovement().horizontalDistanceSqr() > 0.001;

			if (isMoving) {
				this.stoppedDurationTicks = 0;
				if (this.morphTicks < MAX_MORPH_TICKS) {
					this.morphTicks++;
					if (this.morphTicks == 1 && !this.level().isClientSide) {
						this.level().playSound(null, this.blockPosition(), SoundEvents.PISTON_CONTRACT, SoundSource.NEUTRAL, 0.4F, 1.8F);
					}
				}
			} else {
				this.stoppedDurationTicks++;
				// Once stopped for ~2 seconds (40 ticks), expand back to normal walker form
				if (this.stoppedDurationTicks >= 40) {
					if (this.morphTicks > 0) {
						if (this.morphTicks == MAX_MORPH_TICKS && !this.level().isClientSide) {
							this.level().playSound(null, this.blockPosition(), SoundEvents.PISTON_EXTEND, SoundSource.NEUTRAL, 0.4F, 1.5F);
						}
						this.morphTicks--;
					}
				}
			}
		} else {
			this.morphTicks = 0;
			this.prevMorphTicks = 0;
			this.stoppedDurationTicks = 0;
		}

		// Celestial Sprite ambient starlight trail
		if ("sprite".equalsIgnoreCase(this.getModelType())) {
			if (this.level().isClientSide) {
				boolean isMoving = this.getDeltaMovement().horizontalDistanceSqr() > 0.001;
				if (this.random.nextInt(isMoving ? 2 : 5) == 0) {
					this.level().addParticle(
						ParticleTypes.END_ROD,
						this.getX() + (this.random.nextDouble() - 0.5) * 0.4,
						this.getY() + 0.6 + (this.random.nextDouble() - 0.5) * 0.4,
						this.getZ() + (this.random.nextDouble() - 0.5) * 0.4,
						0.0, 0.01, 0.0
					);
				}
			}
		}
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
		this.goalSelector.addGoal(1, new OpenDoorGoal(this, false));
		this.goalSelector.addGoal(2, new SitWhenOrderedToGoal(this));
		this.goalSelector.addGoal(3, this.followOwnerGoal);
		this.goalSelector.addGoal(4, new LookAtPlayerGoal(this, Player.class, 8.0f));
		this.goalSelector.addGoal(5, new RandomLookAroundGoal(this));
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

		if (config.companionModel != null && !config.companionModel.isBlank()) {
			this.setModelType(config.companionModel);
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
					this.level().playSound(null, this.blockPosition(), SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.NEUTRAL, 0.8F, 0.65F);
					player.displayClientMessage(Component.literal("§e[Vesper] Standing by in low-power mode."), true);
				} else {
					this.level().playSound(null, this.blockPosition(), SoundEvents.NOTE_BLOCK_BIT.value(), SoundSource.NEUTRAL, 0.8F, 1.6F);
					this.level().playSound(null, this.blockPosition(), SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.NEUTRAL, 0.7F, 1.9F);
					player.displayClientMessage(Component.literal("§a[Vesper] Following you."), true);
				}
				return InteractionResult.SUCCESS;
			} else {
				this.level().playSound(null, this.blockPosition(), SoundEvents.NOTE_BLOCK_BIT.value(), SoundSource.NEUTRAL, 0.6F, 0.5F);
				player.displayClientMessage(Component.literal("§c[Vesper] I only take orders from my owner!"), true);
				return InteractionResult.CONSUME;
			}
		}

		return InteractionResult.sidedSuccess(this.level().isClientSide);
	}

	@Nullable
	@Override
	protected SoundEvent getAmbientSound() {
		if ("sprite".equalsIgnoreCase(this.getModelType())) {
			return SoundEvents.AMETHYST_BLOCK_CHIME;
		}
		return SoundEvents.NOTE_BLOCK_CHIME.value();
	}

	@Override
	public float getVoicePitch() {
		if ("sprite".equalsIgnoreCase(this.getModelType())) {
			return 1.6F + (this.random.nextFloat() * 0.4F);
		}
		return 1.4F + (this.random.nextFloat() * 0.5F); // Cute varying astromech chirp pitch
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		if ("sprite".equalsIgnoreCase(this.getModelType())) {
			return SoundEvents.AMETHYST_CLUSTER_HIT;
		}
		return SoundEvents.IRON_GOLEM_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		if ("sprite".equalsIgnoreCase(this.getModelType())) {
			return SoundEvents.AMETHYST_CLUSTER_BREAK;
		}
		return SoundEvents.IRON_GOLEM_DEATH;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState block) {
		if ("sprite".equalsIgnoreCase(this.getModelType())) {
			return; // Sprite hovers silently above ground
		}
		this.playSound(SoundEvents.COPPER_STEP, 0.25F, 1.3F);
	}

	@Override
	public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
		if ("sprite".equalsIgnoreCase(this.getModelType())) {
			return false; // Floating celestial sprite is immune to fall damage
		}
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
		tag.putString("ModelType", this.getModelType());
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
		if (tag.contains("ModelType")) {
			this.setModelType(tag.getString("ModelType"));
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
