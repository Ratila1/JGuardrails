package io.jguardrails.stage;

import io.jguardrails.signal.Signal;

import java.util.List;

/**
 * Output of a {@link GuardrailStage}.
 *
 * <p>A stage reports {@link Signal signals} and may propose sanitized text; it never decides
 * the final {@code BLOCK} action. The decision layer interprets signals, while the execution
 * layer applies any proposed {@link #modifiedText()}.</p>
 *
 * @param signals        immutable signals produced by the stage
 * @param modifiedText   proposed replacement text, or {@code null} when the stage does not
 *                       modify text
 * @param reason         human-readable reason for a modification or deny signal, or {@code null}
 */
public record StageResult(
        List<Signal> signals,
        String modifiedText,
        String reason
) {

    public StageResult {
        signals = signals == null ? List.of() : List.copyOf(signals);
    }

    /** @return a result with no signals and no modification */
    public static StageResult empty() {
        return new StageResult(List.of(), null, null);
    }

    /**
     * Creates a signals-only result.
     *
     * @param signals produced signals
     * @return result
     */
    public static StageResult of(List<Signal> signals) {
        return new StageResult(signals, null, null);
    }

    /**
     * Creates a sanitizer result that also proposes replacement text.
     *
     * @param signals      produced signals
     * @param modifiedText replacement text
     * @param reason       modification reason
     * @return result
     */
    public static StageResult modify(List<Signal> signals, String modifiedText, String reason) {
        return new StageResult(signals, modifiedText, reason);
    }

    /** @return {@code true} when the stage proposes replacement text */
    public boolean isModifying() {
        return modifiedText != null;
    }
}
