package io.jguardrails.pipeline;

import io.jguardrails.core.InputRail;
import io.jguardrails.core.OutputRail;
import io.jguardrails.stage.GuardrailStage;

import java.util.Objects;

/**
 * Internal execution step that unifies legacy rails and {@link GuardrailStage}s in one
 * priority-ordered sequence.
 */
final class PipelineStep {

    private final InputRail inputRail;
    private final OutputRail outputRail;
    private final GuardrailStage stage;

    private PipelineStep(InputRail inputRail, OutputRail outputRail, GuardrailStage stage) {
        this.inputRail = inputRail;
        this.outputRail = outputRail;
        this.stage = stage;
    }

    static PipelineStep inputRail(InputRail rail) {
        return new PipelineStep(
                Objects.requireNonNull(rail, "rail must not be null"), null, null);
    }

    static PipelineStep outputRail(OutputRail rail) {
        return new PipelineStep(
                null, Objects.requireNonNull(rail, "rail must not be null"), null);
    }

    static PipelineStep stage(GuardrailStage stage) {
        return new PipelineStep(
                null, null, Objects.requireNonNull(stage, "stage must not be null"));
    }

    boolean isInputRail() {
        return inputRail != null;
    }

    boolean isOutputRail() {
        return outputRail != null;
    }

    boolean isStage() {
        return stage != null;
    }

    InputRail inputRail() {
        return inputRail;
    }

    OutputRail outputRail() {
        return outputRail;
    }

    GuardrailStage stage() {
        return stage;
    }

    String name() {
        if (inputRail != null) {
            return inputRail.name();
        }
        if (outputRail != null) {
            return outputRail.name();
        }
        return stage.name();
    }

    int priority() {
        if (inputRail != null) {
            return inputRail.priority();
        }
        if (outputRail != null) {
            return outputRail.priority();
        }
        return stage.priority();
    }

    boolean isEnabled() {
        if (inputRail != null) {
            return inputRail.isEnabled();
        }
        if (outputRail != null) {
            return outputRail.isEnabled();
        }
        return stage.isEnabled();
    }

    String signalCategory() {
        if (inputRail != null) {
            return inputRail.signalCategory();
        }
        if (outputRail != null) {
            return outputRail.signalCategory();
        }
        return "guardrail";
    }
}
