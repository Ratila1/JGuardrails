package io.jguardrails.benchmarks;

/**
 * One labelled PII span preserved from the source corpus.
 *
 * @param start  start offset in the case text (inclusive)
 * @param end    end offset in the case text (exclusive)
 * @param text   annotated span text exactly as it appears in the case text
 * @param label  source dataset label
 * @param entity mapped JGuardrails entity, or {@code null} for an unsupported label
 */
public record BenchmarkSpan(
        int start,
        int end,
        String text,
        String label,
        String entity
) {

    public BenchmarkSpan {
        if (start < 0) {
            throw new IllegalArgumentException("span start must be >= 0");
        }
        if (end <= start) {
            throw new IllegalArgumentException("span end must be greater than start");
        }
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("span text must not be blank");
        }
        if (label == null || label.isBlank()) {
            throw new IllegalArgumentException("span label must not be blank");
        }
        if (entity != null && entity.isBlank()) {
            throw new IllegalArgumentException("span entity must be null or non-blank");
        }
    }
}
