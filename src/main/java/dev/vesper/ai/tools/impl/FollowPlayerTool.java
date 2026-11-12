package dev.vesper.ai.tools.impl;

import dev.vesper.ai.tools.TaskExecutionContext;
import dev.vesper.ai.tools.ToolExecutionResult;
import dev.vesper.ai.tools.VesperTool;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

import java.util.Collections;
import java.util.Map;

/**
 * Commands Vesper to stand up from sitting and actively follow the player.
 */
public class FollowPlayerTool implements VesperTool {

	@Override
	public String name() {
		return "follow_player";
	}

	@Override
	public String description() {
		return "Commands Vesper to stand up from sitting, stop waiting, and actively follow the player.";
	}

	@Override
	public Map<String, Object> parametersSchema() {
		return Map.of(
			"type", "object",
			"properties", Collections.emptyMap(),
			"required", Collections.emptyList()
		);
	}

	@Override
	public ToolExecutionResult execute(TaskExecutionContext context) {
		if (context.companion() == null) {
			return ToolExecutionResult.failed("No active companion entity exists in the world.");
		}

		context.companion().setOrderedToSit(false);
		context.companion().setJumping(false);

		if (context.player() != null) {
			context.companion().getNavigation().moveTo(context.player(), 1.0);
			context.level().playSound(
				null,
				context.companion().blockPosition(),
				SoundEvents.ARMOR_EQUIP_LEATHER.value(),
				SoundSource.NEUTRAL,
				0.8F,
				1.2F
			);
		}

		return ToolExecutionResult.completed("Vesper is now standing and actively following.");
	}
}
