package io.jguardrails.judge;

import io.jguardrails.stage.StagePhase;

import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Bounded, minimized request passed to an {@link EscalationJudge}.
 *
 * <p>Construction is the responsibility of the orchestrator, which applies truncation and
 * optional PII redaction before an external provider sees any content. The {@code text} and
 * {@code contextExcerpt} fields must be treated as untrusted data by implementations.</p>
 *
 * @param phase          pipeline phase being judged
 * @param text           bounded checked text
 * @param currentRisk    current local risk score in {@code [0, 1]}
 * @param labels         label hints derived from local signals
 * @param contextExcerpt bounded, minimized context excerpt (may be empty)
 */
public record JudgeRequest(
        StagePhase phase,
        String text,
        double currentRisk,
        Set<String> labels,
        String contextExcerpt
) {

    public JudgeRequest {
        Objects.requireNonNull(phase, "phase must not be null");
        Objects.requireNonNull(text, "text must not be null");
        if (!Double.isFinite(currentRisk) || currentRisk < 0.0 || currentRisk > 1.0) {
            throw new IllegalArgumentException("currentRisk must be within [0, 1]");
        }
        labels = labels == null ? Set.of() : Set.copyOf(labels);
        contextExcerpt = contextExcerpt == null ? "" : contextExcerpt;
    }

    /** Convenience factory with an empty context excerpt. */
    public static JudgeRequest of(StagePhase phase, String text, double currentRisk,
                                  Set<String> labels) {
        return new JudgeRequest(phase, text, currentRisk, labels, "");
    }

    /** @return immutable list of label hints in iteration order */
    public List<String> labelList() {
        return List.copyOf(labels);
    }
}
