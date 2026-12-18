package io.jguardrails.stage;

import io.jguardrails.core.RailContext;

/**
 * An independent detection/sanitizer stage in the guardrail pipeline.
 *
 * <p>A stage receives {@link StageInput} and returns {@link StageResult}: signals and/or a
 * proposed text modification. It must not return a final {@code BLOCK} decision; the decision
 * layer (M4) combines signals, policy and risk.</p>
 *
 * <p>Existing {@code InputRail}/{@code OutputRail} implementations are exposed through
 * {@link RailStageAdapter}, preserving their PASS/BLOCK/MODIFY semantics.</p>
 */
public interface GuardrailStage {

    /**
     * Returns the unique stage name used in metrics and explanations.
     *
     * @return stage name
     */
    String name();

    /**
     * Returns execution priority; lower values run earlier.
     *
     * @return priority
     */
    default int priority() {
        return 100;
    }

    /**
     * Returns whether the stage is enabled.
     *
     * @return {@code true} to execute
     */
    default boolean isEnabled() {
        return true;
    }

    /**
     * Evaluates the stage.
     *
     * @param input   stage input including views for the phase
     * @param context execution context
     * @return signals and/or a proposed modification
     */
    StageResult evaluate(StageInput input, RailContext context);
}
