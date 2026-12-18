package io.jguardrails.metrics;

import java.util.Map;

/**
 * An immutable snapshot of guardrail pipeline metrics.
 *
 * <p>The view-related fields were added in M3. The seven-argument constructor remains available
 * for callers that only need the original counters.</p>
 *
 * @see DefaultMetrics#getSnapshot()
 */
public record MetricsSnapshot(
        long totalBlocked,
        long totalModified,
        long totalPassed,
        long totalErrors,
        Map<String, Long> blockedByRail,
        Map<String, Long> modifiedByRail,
        Map<String, Long> errorsByRail,
        long viewGenerationNanos,
        Map<String, Long> viewsGenerated,
        Map<String, Long> viewEvaluations,
        Map<String, Long> viewMatches,
        Map<String, Long> viewEvaluationNanos,
        Map<String, Long> viewLimits
) {

    /**
     * Backward-compatible constructor for the pre-M3 counter set.
     */
    public MetricsSnapshot(
            long totalBlocked,
            long totalModified,
            long totalPassed,
            long totalErrors,
            Map<String, Long> blockedByRail,
            Map<String, Long> modifiedByRail,
            Map<String, Long> errorsByRail) {
        this(totalBlocked, totalModified, totalPassed, totalErrors,
                blockedByRail, modifiedByRail, errorsByRail,
                0L, Map.of(), Map.of(), Map.of(), Map.of(), Map.of());
    }

    /**
     * Compact constructor ensuring map immutability.
     */
    public MetricsSnapshot {
        blockedByRail = Map.copyOf(blockedByRail);
        modifiedByRail = Map.copyOf(modifiedByRail);
        errorsByRail = Map.copyOf(errorsByRail);
        viewsGenerated = Map.copyOf(viewsGenerated);
        viewEvaluations = Map.copyOf(viewEvaluations);
        viewMatches = Map.copyOf(viewMatches);
        viewEvaluationNanos = Map.copyOf(viewEvaluationNanos);
        viewLimits = Map.copyOf(viewLimits);
    }
}
