package dev.vesper.memory.world;

import dev.vesper.memory.models.WorldLandmark;
import dev.vesper.memory.models.WorldMilestone;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Tier 2: World / Dimension SavedData storage.
 * Stores shared world milestones, home coordinates, and registered landmarks in world data/vesper_world_facts.dat.
 */
public class VesperWorldData extends SavedData {

	public static final String DATA_NAME = "vesper_world_facts";
	private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

	private String worldId;
	private String homeDimension = "minecraft:overworld";
	private int homeX = 0;
	private int homeY = 64;
	private int homeZ = 0;
	private boolean homeSet = false;

	private final Map<String, WorldLandmark> landmarks = new LinkedHashMap<>();
	private final List<WorldMilestone> milestones = new ArrayList<>();

	public VesperWorldData() {
		this.worldId = UUID.randomUUID().toString();
	}

	public static SavedData.Factory<VesperWorldData> factory() {
		return new SavedData.Factory<>(
			VesperWorldData::new,
			VesperWorldData::load,
			null
		);
	}

	public static VesperWorldData get(ServerLevel level) {
		ServerLevel overworld = level.getServer().overworld();
		return overworld.getDataStorage().computeIfAbsent(factory(), DATA_NAME);
	}

	public static VesperWorldData load(CompoundTag tag, HolderLookup.Provider provider) {
		VesperWorldData data = new VesperWorldData();

		if (tag.contains("WorldId")) {
			data.worldId = tag.getString("WorldId");
		}

		data.homeSet = tag.getBoolean("HomeSet");
		if (data.homeSet) {
			data.homeDimension = tag.getString("HomeDimension");
			data.homeX = tag.getInt("HomeX");
			data.homeY = tag.getInt("HomeY");
			data.homeZ = tag.getInt("HomeZ");
		}

		if (tag.contains("Landmarks", Tag.TAG_LIST)) {
			ListTag list = tag.getList("Landmarks", Tag.TAG_COMPOUND);
			for (int i = 0; i < list.size(); i++) {
				CompoundTag entry = list.getCompound(i);
				String name = entry.getString("Name");
				String dim = entry.getString("Dimension");
				int x = entry.getInt("X");
				int y = entry.getInt("Y");
				int z = entry.getInt("Z");
				String desc = entry.getString("Description");
				data.landmarks.put(name.toLowerCase(Locale.ROOT), new WorldLandmark(name, dim, x, y, z, desc));
			}
		}

		if (tag.contains("Milestones", Tag.TAG_LIST)) {
			ListTag list = tag.getList("Milestones", Tag.TAG_COMPOUND);
			for (int i = 0; i < list.size(); i++) {
				CompoundTag entry = list.getCompound(i);
				String time = entry.getString("Timestamp");
				String title = entry.getString("Title");
				String desc = entry.getString("Description");
				data.milestones.add(new WorldMilestone(time, title, desc));
			}
		}

		return data;
	}

	@Override
	public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
		tag.putString("WorldId", this.worldId);
		tag.putBoolean("HomeSet", this.homeSet);
		if (this.homeSet) {
			tag.putString("HomeDimension", this.homeDimension);
			tag.putInt("HomeX", this.homeX);
			tag.putInt("HomeY", this.homeY);
			tag.putInt("HomeZ", this.homeZ);
		}

		ListTag landmarkList = new ListTag();
		for (WorldLandmark landmark : this.landmarks.values()) {
			CompoundTag entry = new CompoundTag();
			entry.putString("Name", landmark.name());
			entry.putString("Dimension", landmark.dimension());
			entry.putInt("X", landmark.x());
			entry.putInt("Y", landmark.y());
			entry.putInt("Z", landmark.z());
			entry.putString("Description", landmark.description());
			landmarkList.add(entry);
		}
		tag.put("Landmarks", landmarkList);

		ListTag milestoneList = new ListTag();
		for (WorldMilestone milestone : this.milestones) {
			CompoundTag entry = new CompoundTag();
			entry.putString("Timestamp", milestone.timestamp());
			entry.putString("Title", milestone.title());
			entry.putString("Description", milestone.description());
			milestoneList.add(entry);
		}
		tag.put("Milestones", milestoneList);

		return tag;
	}

	public String getWorldId() {
		return worldId;
	}

	public boolean isHomeSet() {
		return homeSet;
	}

	public void setHome(String dimension, int x, int y, int z) {
		this.homeDimension = dimension;
		this.homeX = x;
		this.homeY = y;
		this.homeZ = z;
		this.homeSet = true;
		this.setDirty();
	}

	public String getHomeFormatted() {
		if (!homeSet) {
			return "Not yet registered (ask Vesper to remember home coordinates)";
		}
		return String.format("X: %d, Y: %d, Z: %d (%s)", homeX, homeY, homeZ, homeDimension);
	}

	public Map<String, WorldLandmark> getLandmarks() {
		return Collections.unmodifiableMap(landmarks);
	}

	public void addLandmark(String name, String dimension, int x, int y, int z, String description) {
		landmarks.put(name.toLowerCase(Locale.ROOT), new WorldLandmark(name, dimension, x, y, z, description));
		this.setDirty();
	}

	public List<WorldMilestone> getMilestones() {
		return Collections.unmodifiableList(milestones);
	}

	public void recordMilestone(String title, String description) {
		String timestamp = LocalDateTime.now().format(TIME_FORMAT);
		milestones.add(new WorldMilestone(timestamp, title, description));
		// Limit to last 25 milestones
		while (milestones.size() > 25) {
			milestones.remove(0);
		}
		this.setDirty();
	}
}

