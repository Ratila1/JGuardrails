package io.jguardrails.metrics;

import java.util.Map;

/**
 * An immutable snapshot of guardrail pipeline metrics.
 *
 * <p>The view-related fields were added in M3 and decision/risk fields in M4. The original
 * seven-argument and M3 thirteen-argument constructors remain available for callers that only
 * need the older counter sets.</p>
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
        Map<String, Long> viewLimits,
        long totalReviews,
        Map<String, Long> reviewsByRail,
        Map<String, Long> decisions,
        Map<String, Long> riskScoreBuckets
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
                0L, Map.of(), Map.of(), Map.of(), Map.of(), Map.of(),
                0L, Map.of(), Map.of(), Map.of());
    }

    /**
     * Backward-compatible constructor for the M3 counter set.
     */
    public MetricsSnapshot(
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
            Map<String, Long> viewLimits) {
        this(totalBlocked, totalModified, totalPassed, totalErrors,
                blockedByRail, modifiedByRail, errorsByRail,
                viewGenerationNanos, viewsGenerated, viewEvaluations, viewMatches,
                viewEvaluationNanos, viewLimits,
                0L, Map.of(), Map.of(), Map.of());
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
        reviewsByRail = Map.copyOf(reviewsByRail);
        decisions = Map.copyOf(decisions);
        riskScoreBuckets = Map.copyOf(riskScoreBuckets);
    }
}
