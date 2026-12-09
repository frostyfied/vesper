package dev.vesper.ai.perception;

import dev.vesper.config.VesperConfig;
import dev.vesper.config.VesperConfigData;
import dev.vesper.entity.VesperEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.*;

/**
 * Synchronous sensory perception engine.
 * Safely extracts environmental, entity, player, and POI context on the ServerLevel thread.
 */
public class PerceptionEngine {

	public static final String GROUNDING_RULES = """
		CRITICAL BEHAVIORAL INSTRUCTIONS:
		1. STRICT GROUNDING: You MUST base all statements about the world, entities, items, and structures STRICTLY on the ### Current World Perception data below.
		2. NO HALLUCINATIONS: If an entity, mob, block, structure, or cave is NOT explicitly listed in your perception data, it DOES NOT EXIST to you. NEVER invent or hallucinate monsters, caves, structures, distances, or items.
		3. ADMIT UNKNOWN: If asked about something not in your perception data (e.g. caves, distant structures), plainly state that you cannot see or detect it from where you are standing.
		4. COORDINATES & ORIENTATION: Use the exact X, Y, Z coordinates and facing direction provided in your perception when asked for location, direction, or coordinates.
		5. COMPANION ACTIONS & TOOLS: Use the provided tools to perform physical actions. Call 'follow_player' when asked to follow, stand, or come along. Call 'stay_here' when asked to stay, sit down, or wait. Call 'speak_message' or provide response text to speak aloud.
		6. CONVERSATION CONTEXT: Stay consistent with previous dialogue turns. Speak warmly, concisely, and supportively in 1 to 3 sentences.
		7. ALWAYS SPEAK WITH TOOLS: When calling any tool (such as follow_player or stay_here), you MUST ALWAYS write 1 to 2 natural spoken sentences in your response content expressing what you are doing in character. NEVER leave your response message body blank or empty.
		""";

	public static final int POI_VERTICAL_DOWN = 2;
	public static final int POI_VERTICAL_UP = 3;

	/**
	 * Captures a complete sensory snapshot centered on Vesper and the associated player.
	 * MUST be called on the logical server thread.
	 */
	public static SensorySnapshot capture(VesperEntity companion, @Nullable Player player) {
		Level level = companion.level();
		BlockPos centerPos = companion.blockPosition();

		// 1. Player Info
		SensorySnapshot.PlayerSnapshot playerSnap;
		if (player != null && player.isAlive()) {
			List<String> armorNames = new ArrayList<>();
			for (ItemStack armor : player.getArmorSlots()) {
				if (!armor.isEmpty()) {
					armorNames.add(formatItemStack(armor));
				}
			}
			playerSnap = new SensorySnapshot.PlayerSnapshot(
				player.getName().getString(),
				player.getBlockX(),
				player.getBlockY(),
				player.getBlockZ(),
				capitalize(player.getDirection().getName()),
				roundDistance(companion.distanceTo(player)),
				player.getHealth(),
				player.getMaxHealth(),
				formatItemStack(player.getMainHandItem()),
				formatItemStack(player.getOffhandItem()),
				armorNames
			);
		} else {
			playerSnap = new SensorySnapshot.PlayerSnapshot(
				"None", 0, 0, 0, "Unknown", -1.0, 0.0f, 0.0f, "Empty", "Empty", List.of()
			);
		}

		// 2. Companion Info
		String mode = companion.isOrderedToSit() ? "SITTING" : (companion.isTame() ? "FOLLOWING" : "UNCLAIMED");
		SensorySnapshot.CompanionSnapshot companionSnap = new SensorySnapshot.CompanionSnapshot(
			companion.getBlockX(),
			companion.getBlockY(),
			companion.getBlockZ(),
			capitalize(companion.getDirection().getName()),
			companion.getHealth(),
			companion.getMaxHealth(),
			mode,
			formatItemStack(companion.getMainHandItem())
		);

		// 3. Environment Info
		SensorySnapshot.EnvironmentSnapshot envSnap = extractEnvironment(level, centerPos);

		// 4. Nearby Living Entities
		VesperConfigData config = VesperConfig.get();
		AABB entityBox = companion.getBoundingBox().inflate(config.entityScanRadius);
		List<LivingEntity> rawEntities = level.getEntitiesOfClass(
			LivingEntity.class,
			entityBox,
			e -> e != companion && e != player && e.isAlive()
		);
		rawEntities.sort(Comparator.comparingDouble(companion::distanceTo));
		List<SensorySnapshot.EntitySnapshot> entitySnapshots = buildEntitySnapshots(rawEntities, companion, config.maxEntitiesReported);

		// 5. Points of Interest
		List<SensorySnapshot.PointOfInterestSnapshot> poiSnapshots = scanPointsOfInterest(level, centerPos, companion.position(), config.poiScanRadius, config.maxPoisReported);

		return new SensorySnapshot(playerSnap, companionSnap, envSnap, entitySnapshots, poiSnapshots);
	}

	/**
	 * Captures a sensory snapshot centered on a player when no companion entity is nearby.
	 * Useful for diagnostics and ambient testing.
	 */
	public static SensorySnapshot captureFromPlayer(Player player) {
		Level level = player.level();
		BlockPos centerPos = player.blockPosition();

		List<String> armorNames = new ArrayList<>();
		for (ItemStack armor : player.getArmorSlots()) {
			if (!armor.isEmpty()) {
				armorNames.add(formatItemStack(armor));
			}
		}
		SensorySnapshot.PlayerSnapshot playerSnap = new SensorySnapshot.PlayerSnapshot(
			player.getName().getString(),
			player.getBlockX(),
			player.getBlockY(),
			player.getBlockZ(),
			capitalize(player.getDirection().getName()),
			0.0,
			player.getHealth(),
			player.getMaxHealth(),
			formatItemStack(player.getMainHandItem()),
			formatItemStack(player.getOffhandItem()),
			armorNames
		);

		SensorySnapshot.CompanionSnapshot companionSnap = new SensorySnapshot.CompanionSnapshot(
			player.getBlockX(),
			player.getBlockY(),
			player.getBlockZ(),
			capitalize(player.getDirection().getName()),
			20.0f,
			20.0f,
			"STANDBY",
			"Empty"
		);

		SensorySnapshot.EnvironmentSnapshot envSnap = extractEnvironment(level, centerPos);

		VesperConfigData config = VesperConfig.get();
		AABB entityBox = player.getBoundingBox().inflate(config.entityScanRadius);
		List<LivingEntity> rawEntities = level.getEntitiesOfClass(
			LivingEntity.class,
			entityBox,
			e -> e != player && e.isAlive()
		);
		rawEntities.sort(Comparator.comparingDouble(player::distanceTo));
		List<SensorySnapshot.EntitySnapshot> entitySnapshots = buildEntitySnapshots(rawEntities, player, config.maxEntitiesReported);

		List<SensorySnapshot.PointOfInterestSnapshot> poiSnapshots = scanPointsOfInterest(level, centerPos, player.position(), config.poiScanRadius, config.maxPoisReported);

		return new SensorySnapshot(playerSnap, companionSnap, envSnap, entitySnapshots, poiSnapshots);
	}

	private static SensorySnapshot.EnvironmentSnapshot extractEnvironment(Level level, BlockPos centerPos) {
		String dimension = level.dimension().location().getPath();
		String biome = level.getBiome(centerPos).unwrapKey()
			.map(k -> k.location().getPath())
			.orElse("unknown");
		long dayTime = level.getDayTime();
		long dayNumber = (dayTime / 24000L) + 1;
		String timeOfDay = calculateTimeOfDay(dayTime);
		String weather = level.isThundering() ? "Thunder" : (level.isRaining() ? "Rain" : "Clear");
		int lightLevel = level.getMaxLocalRawBrightness(centerPos);

		return new SensorySnapshot.EnvironmentSnapshot(
			dimension, biome, timeOfDay, dayNumber, weather, lightLevel
		);
	}

	private static List<SensorySnapshot.EntitySnapshot> buildEntitySnapshots(List<LivingEntity> rawEntities, Entity origin, int maxReported) {
		List<SensorySnapshot.EntitySnapshot> snapshots = new ArrayList<>();
		int count = 0;
		for (LivingEntity entity : rawEntities) {
			if (count >= maxReported) break;

			boolean isHostile = entity instanceof Enemy;
			String category = isHostile ? "hostile" : (entity instanceof Animal ? "passive" : "neutral");
			String name = entity.getDisplayName().getString();
			double distance = roundDistance(origin.distanceTo(entity));

			snapshots.add(new SensorySnapshot.EntitySnapshot(name, category, distance, isHostile));
			count++;
		}
		return snapshots;
	}

	private static List<SensorySnapshot.PointOfInterestSnapshot> scanPointsOfInterest(Level level, BlockPos center, Vec3 origin, int radius, int maxReported) {
		Map<String, SensorySnapshot.PointOfInterestSnapshot> nearestByName = new HashMap<>();

		BlockPos min = center.offset(-radius, -POI_VERTICAL_DOWN, -radius);
		BlockPos max = center.offset(radius, POI_VERTICAL_UP, radius);

		for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
			BlockState state = level.getBlockState(pos);
			if (state.isAir()) continue;

			String category = categorizeBlock(state);
			if (category == null) continue;

			String name = state.getBlock().getName().getString();
			double dist = roundDistance(Math.sqrt(pos.distToCenterSqr(origin.x, origin.y, origin.z)));

			SensorySnapshot.PointOfInterestSnapshot existing = nearestByName.get(name);
			if (existing == null || dist < existing.distance()) {
				nearestByName.put(name, new SensorySnapshot.PointOfInterestSnapshot(
					name, category, pos.getX(), pos.getY(), pos.getZ(), dist
				));
			}
		}

		List<SensorySnapshot.PointOfInterestSnapshot> result = new ArrayList<>(nearestByName.values());
		result.sort(Comparator.comparingDouble(SensorySnapshot.PointOfInterestSnapshot::distance));

		if (result.size() > maxReported) {
			return result.subList(0, maxReported);
		}
		return result;
	}

	@Nullable
	private static String categorizeBlock(BlockState state) {
		if (state.is(BlockTags.BEDS)) return "bed";
		if (state.is(Blocks.CRAFTING_TABLE)) return "workstation";
		if (state.is(Blocks.FURNACE) || state.is(Blocks.BLAST_FURNACE) || state.is(Blocks.SMOKER)) return "furnace";
		if (state.is(Blocks.CHEST) || state.is(Blocks.TRAPPED_CHEST) || state.is(Blocks.BARREL)) return "storage";
		if (state.is(Blocks.ENDER_CHEST) || state.is(BlockTags.SHULKER_BOXES)) return "special_storage";
		if (state.is(BlockTags.ANVIL) || state.is(Blocks.SMITHING_TABLE) || state.is(Blocks.GRINDSTONE)) return "smithing";
		if (state.is(Blocks.ENCHANTING_TABLE) || state.is(Blocks.BREWING_STAND)) return "magic";
		if (state.is(Blocks.CAMPFIRE) || state.is(Blocks.SOUL_CAMPFIRE)) return "camp";
		if (state.is(Blocks.RESPAWN_ANCHOR)) return "anchor";
		return null;
	}

	private static String calculateTimeOfDay(long dayTime) {
		long timeInDay = Math.floorMod(dayTime, 24000L);
		if (timeInDay < 1000) return "Dawn";
		if (timeInDay < 6000) return "Morning";
		if (timeInDay < 11500) return "Afternoon";
		if (timeInDay < 13000) return "Dusk";
		if (timeInDay < 18000) return "Night";
		if (timeInDay < 23000) return "Midnight";
		return "Dawn";
	}

	private static String formatItemStack(ItemStack stack) {
		if (stack == null || stack.isEmpty()) return "Empty";
		String name = stack.getHoverName().getString();
		int count = stack.getCount();
		return count > 1 ? name + " x" + count : name;
	}

	private static double roundDistance(double d) {
		return Math.round(d * 10.0) / 10.0;
	}

	private static String capitalize(String text) {
		if (text == null || text.isEmpty()) return "";
		return Character.toUpperCase(text.charAt(0)) + text.substring(1).toLowerCase();
	}
}

