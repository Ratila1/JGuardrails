package io.jguardrails.stage;

import io.jguardrails.normalize.DetectionViews;

import java.util.Objects;

/**
 * Input passed to a {@link GuardrailStage}.
 *
 * @param phase         pipeline phase
 * @param text          current text being evaluated (may already be modified by an earlier rail)
 * @param originalInput for input stages this is the original input; for output stages it is the
 *                      original user request (matching {@code OutputRail#process})
 * @param views         detection views generated for the original text of this phase
 */
public record StageInput(
        StagePhase phase,
        String text,
        String originalInput,
        DetectionViews views
) {

    public StageInput {
        Objects.requireNonNull(phase, "phase must not be null");
        Objects.requireNonNull(text, "text must not be null");
        Objects.requireNonNull(originalInput, "originalInput must not be null");
        Objects.requireNonNull(views, "views must not be null");
    }
}
