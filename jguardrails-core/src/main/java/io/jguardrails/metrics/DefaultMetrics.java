package io.jguardrails.metrics;

import io.jguardrails.decision.DecisionAction;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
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
        riskScoreBuckets.computeIfAbsent(scoreBucket, k -> new LongAdder()).increment();
    }

    @Override
    public void recordReview(String railName) {
        totalReviews.increment();
        reviewsByRail.computeIfAbsent(railName, k -> new LongAdder()).increment();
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
                toMap(riskScoreBuckets)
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
    }

    private Map<String, Long> toMap(ConcurrentHashMap<String, LongAdder> source) {
        Map<String, Long> result = new java.util.HashMap<>();
        source.forEach((k, v) -> result.put(k, v.sum()));
        return result;
    }
}
