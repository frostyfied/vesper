package dev.vesper.ai.tools;

import dev.vesper.entity.VesperEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.Collections;
import java.util.Map;

/**
 * Execution context provided to a tool during invocation on the server tick thread.
 */
public record TaskExecutionContext(
	ServerPlayer player,
	VesperEntity companion,
	ServerLevel level,
	Map<String, Object> arguments
) {
	public Object getArgument(String key) {
		return arguments != null ? arguments.get(key) : null;
	}

	public String getStringArgument(String key, String defaultValue) {
		Object val = getArgument(key);
		return val != null ? val.toString() : defaultValue;
	}

	public static TaskExecutionContext of(ServerPlayer player, VesperEntity companion, Map<String, Object> arguments) {
		return new TaskExecutionContext(
			player,
			companion,
			player != null ? player.serverLevel() : (companion != null ? (ServerLevel) companion.level() : null),
			arguments != null ? arguments : Collections.emptyMap()
		);
	}
}

