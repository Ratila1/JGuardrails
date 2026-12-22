package io.jguardrails.metrics;

import io.jguardrails.decision.DecisionAction;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.DoubleAdder;
import java.util.concurrent.atomic.LongAdder;

/**
 * Simple thread-safe in-memory metrics implementation.
 *
 * <p>Suitable for development and low-volume production use.
 * For production use with Prometheus or Micrometer, implement {@link GuardrailMetrics}
 * and register it via {@link io.jguardrails.pipeline.PipelineBuilder#metrics(GuardrailMetrics)}.</p>
 *
 * <p>View metrics are keyed by view id for generation and by {@code rail|view} for evaluation,
 * matches and evaluation time, which makes it possible to see the cost and false-positive
 * contribution of each normalization view.</p>
 */
public class DefaultMetrics implements GuardrailMetrics {

    private final LongAdder totalBlocked = new LongAdder();
    private final LongAdder totalModified = new LongAdder();
    private final LongAdder totalPassed = new LongAdder();
    private final LongAdder totalErrors = new LongAdder();
    private final LongAdder viewGenerationNanos = new LongAdder();
    private final LongAdder totalReviews = new LongAdder();
    private final LongAdder totalMonitorEvents = new LongAdder();
    private final ConcurrentHashMap<String, LongAdder> monitorEventsByRail = new ConcurrentHashMap<>();

    private final ConcurrentHashMap<String, LongAdder> blockedByRail = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, LongAdder> modifiedByRail = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, LongAdder> errorsByRail = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, LongAdder> viewsGenerated = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, LongAdder> viewEvaluations = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, LongAdder> viewMatches = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, LongAdder> viewEvaluationNanos = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, LongAdder> viewLimits = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, LongAdder> reviewsByRail = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, LongAdder> decisions = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, LongAdder> riskScoreBuckets = new ConcurrentHashMap<>();
    private final LongAdder totalFailOpen = new LongAdder();
    private final ConcurrentHashMap<String, LongAdder> failOpenByRail = new ConcurrentHashMap<>();
    private final LongAdder policyEvaluations = new LongAdder();
    private final ConcurrentHashMap<String, LongAdder> policyMatches = new ConcurrentHashMap<>();
    private final LongAdder judgeOpportunities = new LongAdder();
    private final LongAdder judgeEscalations = new LongAdder();
    private final LongAdder judgeCacheHits = new LongAdder();
    private final LongAdder judgeFallbacks = new LongAdder();
    private final LongAdder judgeTimeouts = new LongAdder();
    private final LongAdder judgeCircuitOpen = new LongAdder();
    private final LongAdder judgePromptTokens = new LongAdder();
    private final LongAdder judgeCompletionTokens = new LongAdder();
    private final DoubleAdder judgeEstimatedCostUsd = new DoubleAdder();
    private final ConcurrentHashMap<String, LongAdder> judgeEscalationsByTrigger =
            new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, LongAdder> judgeFallbackReasons =
            new ConcurrentHashMap<>();

    @Override
    public void recordBlock(String railName) {
        totalBlocked.increment();
        blockedByRail.computeIfAbsent(railName, k -> new LongAdder()).increment();
    }

    @Override
    public void recordModification(String railName) {
        totalModified.increment();
        modifiedByRail.computeIfAbsent(railName, k -> new LongAdder()).increment();
    }

    @Override
    public void recordPass(String railName) {
        totalPassed.increment();
    }

    @Override
    public void recordError(String railName) {
        totalErrors.increment();
        errorsByRail.computeIfAbsent(railName, k -> new LongAdder()).increment();
    }

    @Override
    public void recordMonitor(String phase, String railName, String proposedAction) {
        totalMonitorEvents.increment();
        String key = (phase == null ? "unknown" : phase) + "|"
                + (railName == null ? "unknown" : railName) + "|"
                + (proposedAction == null ? "unknown" : proposedAction);
        monitorEventsByRail.computeIfAbsent(key, k -> new LongAdder()).increment();
    }

    /** @return total number of monitor-mode observations */
    public long getTotalMonitorEvents() {
        return totalMonitorEvents.sum();
    }

    /** @return monitor observations keyed by {@code phase|rail|proposedAction} */
    public Map<String, Long> getMonitorEventsByRail() {
        return toMap(monitorEventsByRail);
    }

    @Override
    public void recordDetectionViewGenerated(String viewId) {
        viewsGenerated.computeIfAbsent(viewId, k -> new LongAdder()).increment();
    }

    @Override
    public void recordDetectionViewEvaluated(String railName, String viewId, long durationNanos) {
        String key = railName + "|" + viewId;
        viewEvaluations.computeIfAbsent(key, k -> new LongAdder()).increment();
        if (durationNanos > 0) {
            viewEvaluationNanos.computeIfAbsent(key, k -> new LongAdder()).add(durationNanos);
        }
    }

    @Override
    public void recordDetectionViewMatched(String railName, String viewId) {
        viewMatches.computeIfAbsent(railName + "|" + viewId, k -> new LongAdder()).increment();
    }

    @Override
    public void recordDetectionViewLimit(String limitName) {
        viewLimits.computeIfAbsent(limitName, k -> new LongAdder()).increment();
    }

    @Override
    public void recordDetectionViewGeneration(long durationNanos) {
        if (durationNanos > 0) {
            viewGenerationNanos.add(durationNanos);
        }
    }

    @Override
    public void recordDecision(DecisionAction action, String profile, String scoreBucket) {
        decisions.computeIfAbsent(action + "|" + profile + "|" + scoreBucket,
                k -> new LongAdder()).increment();
    }

    @Override
    public void recordFailOpen(String railName) {
        totalFailOpen.increment();
        failOpenByRail.computeIfAbsent(railName == null ? "unknown" : railName,
                k -> new LongAdder()).increment();
    }

    @Override
    public void recordPolicyEvaluation(int policyVersion, int matchedRules) {
        policyEvaluations.increment();
    }

    @Override
    public void recordPolicyMatch(String ruleId, String action) {
        policyMatches.computeIfAbsent((ruleId == null ? "unknown" : ruleId)
                + "|" + (action == null ? "unknown" : action), k -> new LongAdder()).increment();
    }

    @Override
    public void recordRiskScore(double score, String profile, DecisionAction action) {
        String bucket = io.jguardrails.risk.RiskBuckets.bucket(score);
        riskScoreBuckets.computeIfAbsent(bucket, k -> new LongAdder()).increment();
    }

    @Override
    public void recordReview(String railName) {
        totalReviews.increment();
        reviewsByRail.computeIfAbsent(railName, k -> new LongAdder()).increment();
    }

    @Override
    public void recordJudgeOpportunity() {
        judgeOpportunities.increment();
    }

    @Override
    public void recordJudgeEscalation(String trigger) {
        judgeEscalations.increment();
        judgeEscalationsByTrigger.computeIfAbsent(
                trigger == null ? "unknown" : trigger, k -> new LongAdder()).increment();
    }

    @Override
    public void recordJudgeCacheHit() {
        judgeCacheHits.increment();
    }

    @Override
    public void recordJudgeFallback(String reason) {
        judgeFallbacks.increment();
        judgeFallbackReasons.computeIfAbsent(
                reason == null ? "unknown" : reason, k -> new LongAdder()).increment();
        if ("timeout".equals(reason)) {
            judgeTimeouts.increment();
        } else if ("circuit-open".equals(reason)) {
            judgeCircuitOpen.increment();
        }
    }

    @Override
    public void recordJudgeTokens(int promptTokens, int completionTokens) {
        if (promptTokens > 0) {
            judgePromptTokens.add(promptTokens);
        }
        if (completionTokens > 0) {
            judgeCompletionTokens.add(completionTokens);
        }
    }

    @Override
    public void recordJudgeCost(double estimatedCostUsd) {
        if (Double.isFinite(estimatedCostUsd) && estimatedCostUsd > 0.0) {
            judgeEstimatedCostUsd.add(estimatedCostUsd);
        }
    }

    /**
     * Returns an immutable snapshot of current metrics.
     *
     * @return metrics snapshot
     */
    public MetricsSnapshot getSnapshot() {
        return new MetricsSnapshot(
                totalBlocked.sum(),
                totalModified.sum(),
                totalPassed.sum(),
                totalErrors.sum(),
                toMap(blockedByRail),
                toMap(modifiedByRail),
                toMap(errorsByRail),
                viewGenerationNanos.sum(),
                toMap(viewsGenerated),
                toMap(viewEvaluations),
                toMap(viewMatches),
                toMap(viewEvaluationNanos),
                toMap(viewLimits),
                totalReviews.sum(),
                toMap(reviewsByRail),
                toMap(decisions),
                toMap(riskScoreBuckets),
                totalFailOpen.sum(),
                toMap(failOpenByRail),
                policyEvaluations.sum(),
                toMap(policyMatches),
                judgeOpportunities.sum(),
                judgeEscalations.sum(),
                judgeCacheHits.sum(),
                judgeFallbacks.sum(),
                judgeTimeouts.sum(),
                judgeCircuitOpen.sum(),
                judgePromptTokens.sum(),
                judgeCompletionTokens.sum(),
                judgeEstimatedCostUsd.sum(),
                toMap(judgeEscalationsByTrigger),
                toMap(judgeFallbackReasons)
        );
    }

    /**
     * Resets all counters to zero.
     */
    public void reset() {
        totalBlocked.reset();
        totalModified.reset();
        totalPassed.reset();
        totalErrors.reset();
        viewGenerationNanos.reset();
        totalReviews.reset();
        totalMonitorEvents.reset();
        monitorEventsByRail.clear();
        blockedByRail.clear();
        modifiedByRail.clear();
        errorsByRail.clear();
        viewsGenerated.clear();
        viewEvaluations.clear();
        viewMatches.clear();
        viewEvaluationNanos.clear();
        viewLimits.clear();
        reviewsByRail.clear();
        decisions.clear();
        riskScoreBuckets.clear();
        totalFailOpen.reset();
        failOpenByRail.clear();
        policyEvaluations.reset();
        policyMatches.clear();
        judgeOpportunities.reset();
        judgeEscalations.reset();
        judgeCacheHits.reset();
        judgeFallbacks.reset();
        judgeTimeouts.reset();
        judgeCircuitOpen.reset();
        judgePromptTokens.reset();
        judgeCompletionTokens.reset();
        judgeEstimatedCostUsd.reset();
        judgeEscalationsByTrigger.clear();
        judgeFallbackReasons.clear();
    }

    private Map<String, Long> toMap(ConcurrentHashMap<String, LongAdder> source) {
        Map<String, Long> result = new java.util.HashMap<>();
        source.forEach((k, v) -> result.put(k, v.sum()));
        return result;
    }
}
