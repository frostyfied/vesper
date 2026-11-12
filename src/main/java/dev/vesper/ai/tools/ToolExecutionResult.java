package dev.vesper.ai.tools;

/**
 * Encapsulates the execution status, message feedback, and lifecycle of a companion tool invocation.
 */
public record ToolExecutionResult(
	Status status,
	String feedbackMessage
) {
	public enum Status {
		COMPLETED,
		RUNNING,
		FAILED
	}

	public static ToolExecutionResult completed(String message) {
		return new ToolExecutionResult(Status.COMPLETED, message);
	}

	public static ToolExecutionResult running(String message) {
		return new ToolExecutionResult(Status.RUNNING, message);
	}

	public static ToolExecutionResult failed(String message) {
		return new ToolExecutionResult(Status.FAILED, message);
	}
}

