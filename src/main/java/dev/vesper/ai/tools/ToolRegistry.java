package dev.vesper.ai.tools;

import dev.vesper.ai.tools.impl.FollowPlayerTool;
import dev.vesper.ai.tools.impl.SpeakMessageTool;
import dev.vesper.ai.tools.impl.StayHereTool;

import java.util.*;

/**
 * Registry of all available companion action tools.
 */
public class ToolRegistry {

	private static final Map<String, VesperTool> TOOLS = new LinkedHashMap<>();

	static {
		register(new FollowPlayerTool());
		register(new StayHereTool());
		register(new SpeakMessageTool());
	}

	public static void register(VesperTool tool) {
		TOOLS.put(tool.name().toLowerCase(), tool);
	}

	public static VesperTool get(String name) {
		return name != null ? TOOLS.get(name.toLowerCase()) : null;
	}

	public static Collection<VesperTool> getAllTools() {
		return Collections.unmodifiableCollection(TOOLS.values());
	}

	public static List<Map<String, Object>> getToolDefinitions() {
		List<Map<String, Object>> defs = new ArrayList<>();
		for (VesperTool tool : TOOLS.values()) {
			defs.add(tool.toOllamaToolDefinition());
		}
		return defs;
	}
}

