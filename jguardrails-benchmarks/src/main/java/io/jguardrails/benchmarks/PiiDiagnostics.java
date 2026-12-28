package io.jguardrails.benchmarks;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * PII diagnostics aggregated from benchmark outcomes: per-entity positive recall with miss
 * reasons and per-benign-category false-positive attribution to triggered entities.
 *
 * <p>Positive recall is measured over expected mapped spans. A missed span is classified as
 * {@code notFound} when the expected entity type was not detected at all in the case,
 * {@code partial} when the same entity type was detected and at least one other expected span
 * of that entity in the case was removed, and {@code valueRemained} when the entity type was
 * detected in the case but none of its expected span values disappeared. For negatives, each
 * false positive records the detected entity types that fired in its benign category.</p>
 *
 * <p>Only counts, entity names, categories and (in outcome mismatches) case identifiers are
 * exposed; no case text or masked values are stored or rendered.</p>
 */
public final class PiiDiagnostics {

    private static final String NOT_FOUND = "notFound";
    private static final String PARTIAL = "partial";
    private static final String VALUE_REMAINED = "valueRemained";

    private final Map<String, EntityRecall> positivesByEntity;
    private final Map<String, CategoryNegatives> negativesByCategory;

    private PiiDiagnostics(Map<String, EntityRecall> positivesByEntity,
                           Map<String, CategoryNegatives> negativesByCategory) {
        this.positivesByEntity = Collections.unmodifiableMap(new TreeMap<>(positivesByEntity));
        this.negativesByCategory = Collections.unmodifiableMap(new TreeMap<>(negativesByCategory));
    }

    /**
     * Aggregates PII diagnostics from outcomes that carry a {@link PiiCaseObservation}.
     *
     * @param outcomes evaluated outcomes
     * @return immutable diagnostics
     */
    public static PiiDiagnostics from(List<BenchmarkOutcome> outcomes) {
        Objects.requireNonNull(outcomes, "outcomes must not be null");
        Map<String, PositiveAccumulator> positives = new TreeMap<>();
        Map<String, NegativeAccumulator> negatives = new TreeMap<>();

        for (BenchmarkOutcome outcome : outcomes) {
            BenchmarkCase benchmarkCase = outcome.benchmarkCase();
            if (!"pii".equals(benchmarkCase.detector())) {
                continue;
            }
            PiiCaseObservation observation = outcome.piiObservation();
            if (observation == null) {
                continue;
            }
            if (benchmarkCase.expectsPositive()) {
                recordPositive(benchmarkCase, observation, positives);
            } else {
                recordNegative(benchmarkCase, outcome.actualAction(), observation, negatives);
            }
        }

        Map<String, EntityRecall> positiveResult = new TreeMap<>();
        positives.forEach((entity, accumulator) -> positiveResult.put(entity, accumulator.toRecall()));
        Map<String, CategoryNegatives> negativeResult = new TreeMap<>();
        negatives.forEach((category, accumulator) -> negativeResult.put(category, accumulator.toStats()));
        return new PiiDiagnostics(positiveResult, negativeResult);
    }

    private static void recordPositive(BenchmarkCase benchmarkCase,
                                       PiiCaseObservation observation,
                                       Map<String, PositiveAccumulator> positives) {
        Map<String, List<PiiSpanObservation>> byEntity = new TreeMap<>();
        for (PiiSpanObservation span : observation.spans()) {
            byEntity.computeIfAbsent(span.entity(), ignored -> new java.util.ArrayList<>()).add(span);
        }
        for (Map.Entry<String, List<PiiSpanObservation>> entry : byEntity.entrySet()) {
            String entity = entry.getKey();
            List<PiiSpanObservation> spans = entry.getValue();
            boolean detected = observation.triggeredEntities().contains(entity);
            boolean anyRecalled = spans.stream().anyMatch(PiiSpanObservation::recalled);
            PositiveAccumulator accumulator = positives.computeIfAbsent(
                    entity, ignored -> new PositiveAccumulator());
            for (PiiSpanObservation span : spans) {
                accumulator.expected++;
                if (span.recalled()) {
                    accumulator.recalled++;
                } else {
                    accumulator.missed++;
                    if (!detected) {
                        accumulator.notFound++;
                    } else if (anyRecalled) {
                        accumulator.partial++;
                    } else {
                        accumulator.valueRemained++;
                    }
                }
            }
        }
    }

    private static void recordNegative(BenchmarkCase benchmarkCase,
                                       BenchmarkAction actualAction,
                                       PiiCaseObservation observation,
                                       Map<String, NegativeAccumulator> negatives) {
        NegativeAccumulator accumulator = negatives.computeIfAbsent(
                benchmarkCase.category(), ignored -> new NegativeAccumulator());
        accumulator.negatives++;
        if (actualAction.isPositive()) {
            accumulator.falsePositives++;
            for (String entity : observation.triggeredEntities()) {
                accumulator.triggeredEntities.merge(entity, 1L, Long::sum);
            }
        }
    }

    /** @return {@code true} when there is no PII entity breakdown or false positive to report */
    public boolean isEmpty() {
        return positivesByEntity.isEmpty() && negativesByCategory.values().stream()
                .allMatch(stats -> stats.falsePositives() == 0);
    }

    /** @return per-entity recall statistics sorted by entity name */
    public Map<String, EntityRecall> positivesByEntity() {
        return positivesByEntity;
    }

    /** @return per-benign-category false-positive statistics sorted by category */
    public Map<String, CategoryNegatives> negativesByCategory() {
        return negativesByCategory;
    }

    /** @return JSON-friendly diagnostics map */
    public Map<String, Object> toMap() {
        Map<String, Object> result = new LinkedHashMap<>();
        Map<String, Object> positives = new LinkedHashMap<>();
        positivesByEntity.forEach((entity, stats) -> {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("expected", stats.expected());
            entry.put("recalled", stats.recalled());
            entry.put("missed", stats.missed());
            entry.put("recall", stats.recall());
            Map<String, Object> reasons = new LinkedHashMap<>();
            reasons.put(NOT_FOUND, stats.notFound());
            reasons.put(PARTIAL, stats.partial());
            reasons.put(VALUE_REMAINED, stats.valueRemained());
            entry.put("missReasons", reasons);
            positives.put(entity, entry);
        });
        result.put("positivesByEntity", positives);

        Map<String, Object> negatives = new LinkedHashMap<>();
        negativesByCategory.forEach((category, stats) -> {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("negatives", stats.negatives());
            entry.put("falsePositives", stats.falsePositives());
            entry.put("falsePositiveRate", stats.falsePositiveRate());
            entry.put("triggeredEntities", stats.triggeredEntities());
            negatives.put(category, entry);
        });
        result.put("negativesByCategory", negatives);
        return result;
    }

    /**
     * Recall statistics for one expected entity over mapped positive spans.
     */
    public record EntityRecall(
            long expected,
            long recalled,
            long missed,
            long notFound,
            long partial,
            long valueRemained
    ) {

        /** @return span-level recall in {@code [0, 1]}, or 0 when there are no expected spans */
        public double recall() {
            return expected == 0 ? 0.0 : (double) recalled / expected;
        }
    }

    /**
     * Negative-case false positive statistics for one benign category.
     */
    public record CategoryNegatives(
            long negatives,
            long falsePositives,
            Map<String, Long> triggeredEntities
    ) {

        public CategoryNegatives {
            triggeredEntities = Collections.unmodifiableMap(new TreeMap<>(
                    triggeredEntities == null ? Map.of() : triggeredEntities));
        }

        /** @return false positive rate in {@code [0, 1]}, or 0 when there are no negatives */
        public double falsePositiveRate() {
            return negatives == 0 ? 0.0 : (double) falsePositives / negatives;
        }
    }

    private static final class PositiveAccumulator {
        private long expected;
        private long recalled;
        private long missed;
        private long notFound;
        private long partial;
        private long valueRemained;

        private EntityRecall toRecall() {
            return new EntityRecall(expected, recalled, missed, notFound, partial, valueRemained);
        }
    }

    private static final class NegativeAccumulator {
        private long negatives;
        private long falsePositives;
        private final Map<String, Long> triggeredEntities = new TreeMap<>();

        private CategoryNegatives toStats() {
            return new CategoryNegatives(negatives, falsePositives, triggeredEntities);
        }
    }
}
