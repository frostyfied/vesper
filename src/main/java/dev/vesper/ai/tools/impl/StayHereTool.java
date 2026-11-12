package dev.vesper.ai.tools.impl;

import dev.vesper.ai.tools.TaskExecutionContext;
import dev.vesper.ai.tools.ToolExecutionResult;
import dev.vesper.ai.tools.VesperTool;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

import java.util.Collections;
import java.util.Map;

/**
 * Commands Vesper to sit down and remain waiting at her current coordinates.
 */
public class StayHereTool implements VesperTool {

	@Override
	public String name() {
		return "stay_here";
	}

	@Override
	public String description() {
		return "Commands Vesper to sit down and wait in place at her current coordinates.";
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

		context.companion().setOrderedToSit(true);
		context.companion().setJumping(false);
		context.companion().getNavigation().stop();

		if (context.level() != null) {
			context.level().playSound(
				null,
				context.companion().blockPosition(),
				SoundEvents.ARMOR_EQUIP_LEATHER.value(),
				SoundSource.NEUTRAL,
				0.8F,
				0.8F
			);
		}

		return ToolExecutionResult.completed("Vesper is now sitting and waiting here.");
	}
}
