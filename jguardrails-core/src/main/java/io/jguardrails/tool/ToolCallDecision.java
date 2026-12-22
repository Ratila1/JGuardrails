package io.jguardrails.tool;

import io.jguardrails.decision.Decision;
import io.jguardrails.decision.DecisionAction;
import io.jguardrails.signal.Signal;

import java.util.List;
import java.util.Objects;

/**
 * Result of guarding one tool call.
 *
 * @param decision          final decision from the decision/policy engine
 * @param signals           tool policy and argument-text signals
 * @param toolName          tool name
 * @param originalArguments original arguments
 * @param arguments         arguments after any sanitizer modification (never returned for BLOCK)
 * @param inputResult       optional pipeline evaluation of argument text, if a pipeline was attached
 * @param outputResult      optional pipeline evaluation of tool result, if supplied
 */
public record ToolCallDecision(
        Decision decision,
        List<Signal> signals,
        String toolName,
        String originalArguments,
        String arguments,
        io.jguardrails.pipeline.PipelineExecutionResult inputResult,
        io.jguardrails.pipeline.PipelineExecutionResult outputResult
) {

    public ToolCallDecision {
        Objects.requireNonNull(decision, "decision must not be null");
        signals = signals == null ? List.of() : List.copyOf(signals);
        Objects.requireNonNull(toolName, "toolName must not be null");
        Objects.requireNonNull(originalArguments, "originalArguments must not be null");
    }

    /** @return decision action */
    public DecisionAction action() {
        return decision.action();
    }

    /** @return {@code true} for BLOCK */
    public boolean isBlocked() {
        return decision.action() == DecisionAction.BLOCK;
    }

    /** @return {@code true} for REVIEW */
    public boolean isReviewRequired() {
        return decision.action() == DecisionAction.REVIEW;
    }

    /** @return {@code true} when the tool must not run automatically (BLOCK or REVIEW) */
    public boolean isStopped() {
        return isBlocked() || isReviewRequired();
    }

    /** @return {@code true} when the tool may run (ALLOW or MODIFY with sanitized arguments) */
    public boolean isAllowed() {
        return !isStopped();
    }

    /** @return human-readable decision explanation */
    public String explanation() {
        return decision.explanation();
    }
}
