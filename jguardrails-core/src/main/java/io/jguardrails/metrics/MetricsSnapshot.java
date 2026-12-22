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
        Map<String, Long> riskScoreBuckets,
        long totalFailOpen,
        Map<String, Long> failOpenByRail,
        long policyEvaluations,
        Map<String, Long> policyMatches,
        long judgeOpportunities,
        long judgeEscalations,
        long judgeCacheHits,
        long judgeFallbacks,
        long judgeTimeouts,
        long judgeCircuitOpen,
        long judgePromptTokens,
        long judgeCompletionTokens,
        double judgeEstimatedCostUsd,
        Map<String, Long> judgeEscalationsByTrigger,
        Map<String, Long> judgeFallbackReasons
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
                0L, Map.of(), Map.of(), Map.of(),
                0L, Map.of(), 0L, Map.of(),
                0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0.0, Map.of(), Map.of());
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
                0L, Map.of(), Map.of(), Map.of(),
                0L, Map.of(), 0L, Map.of(),
                0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0.0, Map.of(), Map.of());
    }

    /**
     * Backward-compatible constructor for callers that predate hybrid-judge metrics.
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
            Map<String, Long> viewLimits,
            long totalReviews,
            Map<String, Long> reviewsByRail,
            Map<String, Long> decisions,
            Map<String, Long> riskScoreBuckets) {
        this(totalBlocked, totalModified, totalPassed, totalErrors,
                blockedByRail, modifiedByRail, errorsByRail,
                viewGenerationNanos, viewsGenerated, viewEvaluations, viewMatches,
                viewEvaluationNanos, viewLimits, totalReviews, reviewsByRail,
                decisions, riskScoreBuckets,
                0L, Map.of(), 0L, Map.of(),
                0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0.0, Map.of(), Map.of());
    }

    /**
     * Backward-compatible constructor for callers that predate M8 operational counters.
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
            Map<String, Long> viewLimits,
            long totalReviews,
            Map<String, Long> reviewsByRail,
            Map<String, Long> decisions,
            Map<String, Long> riskScoreBuckets,
            long judgeOpportunities,
            long judgeEscalations,
            long judgeCacheHits,
            long judgeFallbacks,
            long judgeTimeouts,
            long judgeCircuitOpen,
            long judgePromptTokens,
            long judgeCompletionTokens,
            double judgeEstimatedCostUsd,
            Map<String, Long> judgeEscalationsByTrigger,
            Map<String, Long> judgeFallbackReasons) {
        this(totalBlocked, totalModified, totalPassed, totalErrors,
                blockedByRail, modifiedByRail, errorsByRail,
                viewGenerationNanos, viewsGenerated, viewEvaluations, viewMatches,
                viewEvaluationNanos, viewLimits, totalReviews, reviewsByRail,
                decisions, riskScoreBuckets,
                0L, Map.of(), 0L, Map.of(),
                judgeOpportunities, judgeEscalations, judgeCacheHits, judgeFallbacks,
                judgeTimeouts, judgeCircuitOpen, judgePromptTokens, judgeCompletionTokens,
                judgeEstimatedCostUsd, judgeEscalationsByTrigger, judgeFallbackReasons);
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
        failOpenByRail = Map.copyOf(failOpenByRail);
        policyMatches = Map.copyOf(policyMatches);
        judgeEscalationsByTrigger = Map.copyOf(judgeEscalationsByTrigger);
        judgeFallbackReasons = Map.copyOf(judgeFallbackReasons);
    }

    /**
     * Returns the share of processed phases that were escalated to the judge.
     *
     * @return escalation rate in {@code [0, 1]}, or {@code 0} when no phase was recorded
     */
    public double judgeEscalationRate() {
        return judgeOpportunities == 0L
                ? 0.0 : (double) judgeEscalations / (double) judgeOpportunities;
    }

    /** @return total judge tokens reported by providers */
    public long judgeTotalTokens() {
        return judgePromptTokens + judgeCompletionTokens;
    }
}
