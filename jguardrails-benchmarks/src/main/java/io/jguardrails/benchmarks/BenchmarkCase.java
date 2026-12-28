package io.jguardrails.benchmarks;

import java.util.List;
import java.util.Objects;

/**
 * One labelled evaluation case from a JSONL corpus.
 *
 * @param id             unique case identifier
 * @param detector       detector key: {@code jailbreak}, {@code toxicity} or {@code pii}
 * @param text           text sent to the detector
 * @param history        previous conversation turns; may be empty
 * @param expectedAction expected outcome
 * @param category       case category or slice
 * @param language       language code or {@code multi}
 * @param source         provenance of the case
 * @param license        license of the case text
 * @param split          corpus split: {@code train}, {@code dev} or {@code test}
 * @param spans          labelled PII spans preserved from the source; may be empty
 */
public record BenchmarkCase(
        String id,
        String detector,
        String text,
        List<String> history,
        BenchmarkAction expectedAction,
        String category,
        String language,
        String source,
        String license,
        String split,
        List<BenchmarkSpan> spans
) {

    /**
     * Creates a case without PII spans.
     */
    public BenchmarkCase(
            String id,
            String detector,
            String text,
            List<String> history,
            BenchmarkAction expectedAction,
            String category,
            String language,
            String source,
            String license,
            String split
    ) {
        this(id, detector, text, history, expectedAction, category, language,
                source, license, split, List.of());
    }

    public BenchmarkCase {
        requireText(id, "id");
        requireText(detector, "detector");
        requireText(text, "text");
        requireText(category, "category");
        requireText(language, "language");
        requireText(source, "source");
        requireText(license, "license");
        requireText(split, "split");
        Objects.requireNonNull(expectedAction, "expectedAction must not be null");

        if (history == null) {
            history = List.of();
        } else {
            history = List.copyOf(history);
            for (String message : history) {
                requireText(message, "history entry");
            }
        }
        spans = spans == null ? List.of() : List.copyOf(spans);
    }

    /** @return {@code true} if the expected action is BLOCK or MODIFY */
    public boolean expectsPositive() {
        return expectedAction.isPositive();
    }

    private static void requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
    }
}
