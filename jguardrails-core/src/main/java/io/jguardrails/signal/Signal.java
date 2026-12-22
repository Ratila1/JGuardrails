package io.jguardrails.signal;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * A single fact reported by a detector or a compatibility stage.
 *
 * <p>A signal describes <em>what was observed</em>; it does not decide the final action.
 * The decision layer combines signals, policy and risk scoring. Signals are immutable and
 * safe to share between threads.</p>
 *
 * <p>A signal may be observed in several {@link io.jguardrails.normalize.DetectionView views}
 * of the same text (for example canonical and base64-decoded). Use {@link #dedupKey()} via
 * {@link SignalCollector} so the same finding does not multiply risk merely because several
 * views exposed it.</p>
 *
 * @param source   producing rail/stage name
 * @param category detector category, e.g. {@code prompt_injection}, {@code toxicity}, {@code pii}
 * @param score    confidence score in {@code [0.0, 1.0]}; not calibrated as a probability
 * @param severity relative severity hint
 * @param labels   immutable labels (e.g. {@code pattern:<id>}, {@code hard-deny})
 * @param span     optional match span in the view coordinates, or {@code null}
 * @param view     optional id of the view that produced the signal, or {@code null}
 * @param metadata immutable additional data; must not contain raw user text by default
 */
public record Signal(
        String source,
        String category,
        double score,
        Severity severity,
        Set<String> labels,
        SignalSpan span,
        String view,
        Map<String, Object> metadata
) {

    /** Label marking a finding that must not be overridden by an ordinary allow policy. */
    public static final String HARD_DENY_LABEL = "hard-deny";
    /** Label marking a finding that must trigger REVIEW regardless of threshold profile. */
    public static final String REQUIRE_REVIEW_LABEL = "require-review";
    /** Label for a legacy {@code InputRail}/{@code OutputRail} BLOCK result. */
    public static final String LEGACY_BLOCK_LABEL = "legacy-block";
    /** Label for a sanitizer stage that proposes modified text. */
    public static final String SANITIZER_LABEL = "sanitizer";
    /** Label for a legacy {@code InputRail}/{@code OutputRail} MODIFY result. */
    public static final String LEGACY_MODIFY_LABEL = "legacy-modify";
    /** Metadata key carrying a human-readable reason for a legacy result. */
    public static final String REASON_METADATA_KEY = "reason";

    public Signal {
        if (source == null || source.isBlank()) {
            throw new IllegalArgumentException("source must not be blank");
        }
        if (category == null || category.isBlank()) {
            throw new IllegalArgumentException("category must not be blank");
        }
        if (!Double.isFinite(score) || score < 0.0 || score > 1.0) {
            throw new IllegalArgumentException("score must be finite and within [0.0, 1.0]");
        }
        Objects.requireNonNull(severity, "severity must not be null");
        labels = labels == null ? Set.of() : Collections.unmodifiableSet(new LinkedHashSet<>(labels));
        metadata = metadata == null
                ? Map.of()
                : Collections.unmodifiableMap(new LinkedHashMap<>(metadata));
        if (view != null && view.isBlank()) {
            throw new IllegalArgumentException("view must not be blank when present");
        }
    }

    /**
     * Stable identity used for de-duplication across views.
     *
     * <p>The key deliberately excludes {@link #view()} and {@link #span()} because the same
     * detector finding observed in another representation is still the same finding. Labels
     * are sorted so iteration order cannot change the key.</p>
     *
     * @return de-duplication key
     */
    public String dedupKey() {
        List<String> sortedLabels = new ArrayList<>(labels);
        Collections.sort(sortedLabels);
        return source + '\u001f' + category + '\u001f' + String.join("\u001e", sortedLabels);
    }

    /** @return {@code true} if this signal carries the given label */
    public boolean hasLabel(String label) {
        return labels.contains(label);
    }

    /** @return {@code true} when policy must treat this finding as an unconditional deny */
    public boolean isHardDeny() {
        return labels.contains(HARD_DENY_LABEL);
    }

    /** @return a new builder seeded with the signal's source and category */
    public static Builder builder(String source, String category) {
        return new Builder(source, category);
    }

    /** Fluent builder for {@link Signal}. */
    public static final class Builder {
        private final String source;
        private final String category;
        private double score = 1.0;
        private Severity severity = Severity.MEDIUM;
        private final Set<String> labels = new LinkedHashSet<>();
        private SignalSpan span;
        private String view;
        private final Map<String, Object> metadata = new LinkedHashMap<>();

        private Builder(String source, String category) {
            this.source = source;
            this.category = category;
        }

        public Builder score(double score) {
            this.score = score;
            return this;
        }

        public Builder severity(Severity severity) {
            this.severity = Objects.requireNonNull(severity, "severity must not be null");
            return this;
        }

        public Builder label(String label) {
            Objects.requireNonNull(label, "label must not be null");
            this.labels.add(label);
            return this;
        }

        public Builder labels(Set<String> labels) {
            Objects.requireNonNull(labels, "labels must not be null");
            this.labels.addAll(labels);
            return this;
        }

        public Builder span(SignalSpan span) {
            this.span = span;
            return this;
        }

        public Builder view(String view) {
            this.view = view;
            return this;
        }

        public Builder metadata(Map<String, Object> metadata) {
            Objects.requireNonNull(metadata, "metadata must not be null");
            this.metadata.putAll(metadata);
            return this;
        }

        public Builder metadata(String key, Object value) {
            Objects.requireNonNull(key, "key must not be null");
            this.metadata.put(key, value);
            return this;
        }

        public Signal build() {
            return new Signal(source, category, score, severity, labels, span, view, metadata);
        }
    }
}
