package io.jguardrails.pipeline;

import io.jguardrails.core.RailContext;
import io.jguardrails.normalize.DetectionViews;
import io.jguardrails.normalize.TextNormalizer;
import io.jguardrails.stage.StageInput;
import io.jguardrails.stage.StagePhase;

/**
 * Phase-specific differences for input and output pipeline execution.
 */
final class PhaseSpec {

    private final StagePhase phase;
    private final String logPhase;
    private final String metricPhase;
    private final String originalText;
    private final String originalInput;
    private final boolean inputPhase;

    private PhaseSpec(StagePhase phase, String logPhase, String metricPhase,
                      String originalText, String originalInput, boolean inputPhase) {
        this.phase = phase;
        this.logPhase = logPhase;
        this.metricPhase = metricPhase;
        this.originalText = originalText;
        this.originalInput = originalInput;
        this.inputPhase = inputPhase;
    }

    static PhaseSpec input(String input) {
        return new PhaseSpec(StagePhase.INPUT, "INPUT", "input", input, input, true);
    }

    static PhaseSpec output(String output, String originalInput) {
        return new PhaseSpec(StagePhase.OUTPUT, "OUTPUT", "output",
                output, originalInput, false);
    }

    StagePhase phase() {
        return phase;
    }

    String logPhase() {
        return logPhase;
    }

    String metricPhase() {
        return metricPhase;
    }

    String originalText() {
        return originalText;
    }

    String originalInput() {
        return originalInput;
    }

    boolean isInput() {
        return inputPhase;
    }

    void prepareContext(RailContext context, DetectionViews views) {
        if (inputPhase) {
            context.setAttribute(TextNormalizer.CONTEXT_KEY, views.canonical().text());
            context.setAttribute(DetectionViews.INPUT_CONTEXT_KEY, views);
        } else {
            context.setAttribute(DetectionViews.OUTPUT_CONTEXT_KEY, views);
        }
    }

    StageInput stageInput(String currentText, DetectionViews views) {
        return new StageInput(phase, currentText, originalInput, views);
    }
}
