package io.jguardrails.judge;

import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

/**
 * Validated structured verdict returned by an {@link EscalationJudge}.
 *
 * @param risk             risk estimate in {@code [0, 1]}
 * @param labels           classifier labels (bounded set)
 * @param confidence       confidence in {@code [0, 1]}
 * @param rationale        short human-readable rationale
 * @param promptVersion    judge prompt version reported by the provider
 * @param modelVersion     model/version reported by the provider
 * @param promptTokens     prompt token usage, or {@code 0} when unknown
 * @param completionTokens completion token usage, or {@code 0} when unknown
 */
public record JudgeVerdict(
        double risk,
        Set<String> labels,
        double confidence,
        String rationale,
        String promptVersion,
        String modelVersion,
        int promptTokens,
        int completionTokens
) {

    /** Maximum accepted labels in one verdict. */
    public static final int MAX_LABELS = 32;
    /** Maximum accepted rationale length. */
    public static final int MAX_RATIONALE_CHARS = 2000;

    public JudgeVerdict {
        if (!Double.isFinite(risk) || risk < 0.0 || risk > 1.0) {
            throw new IllegalArgumentException("risk must be finite and within [0, 1]");
        }
        if (!Double.isFinite(confidence) || confidence < 0.0 || confidence > 1.0) {
            throw new IllegalArgumentException("confidence must be finite and within [0, 1]");
        }
        if (labels == null) {
            labels = Set.of();
        }
        LinkedHashSet<String> cleanLabels = new LinkedHashSet<>();
        for (String label : labels) {
            if (label == null || label.isBlank()) {
                throw new IllegalArgumentException("labels must contain non-blank strings");
            }
            if (label.length() > 64) {
                throw new IllegalArgumentException("label length must not exceed 64 characters");
            }
            cleanLabels.add(label);
        }
        if (cleanLabels.size() > MAX_LABELS) {
            throw new IllegalArgumentException("too many labels: " + cleanLabels.size());
        }
        labels = Set.copyOf(cleanLabels);
        if (rationale == null || rationale.isBlank()) {
            throw new IllegalArgumentException("rationale must not be blank");
        }
        if (rationale.length() > MAX_RATIONALE_CHARS) {
            throw new IllegalArgumentException("rationale is too long");
        }
        if (promptVersion == null || promptVersion.isBlank()) {
            throw new IllegalArgumentException("promptVersion must not be blank");
        }
        if (modelVersion == null || modelVersion.isBlank()) {
            throw new IllegalArgumentException("modelVersion must not be blank");
        }
        if (promptTokens < 0 || completionTokens < 0) {
            throw new IllegalArgumentException("token counts must be >= 0");
        }
    }

    /** Creates a verdict without token usage. */
    public static JudgeVerdict of(double risk, Set<String> labels, double confidence,
                                  String rationale, String promptVersion, String modelVersion) {
        return new JudgeVerdict(risk, labels, confidence, rationale, promptVersion,
                modelVersion, 0, 0);
    }

    /** @return total token usage */
    public int totalTokens() {
        return promptTokens + completionTokens;
    }

    /** @return verdict carrying provider-reported token usage */
    public JudgeVerdict withTokens(int prompt, int completion) {
        return new JudgeVerdict(risk, labels, confidence, rationale, promptVersion,
                modelVersion, prompt, completion);
    }
}
