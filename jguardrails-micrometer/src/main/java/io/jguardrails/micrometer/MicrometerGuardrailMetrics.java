package io.jguardrails.micrometer;

import io.jguardrails.decision.DecisionAction;
import io.jguardrails.metrics.GuardrailMetrics;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;

import java.util.Objects;
import java.util.concurrent.TimeUnit;

/**
 * {@link GuardrailMetrics} implementation backed by Micrometer.
 *
 * <p>Works with Prometheus, OTLP/OpenTelemetry, StatsD and other Micrometer registries. Card
 * tags are restricted to bounded operational values (action, profile, score bucket, view id,
 * rail name, rule id, stable failure reason) and never include user text, session ids or raw
 * prompt content.</p>
 */
public final class MicrometerGuardrailMetrics implements GuardrailMetrics {

    private final MeterRegistry registry;

    /**
     * Creates a Micrometer metrics adapter.
     *
     * @param registry micrometer registry
     */
    public MicrometerGuardrailMetrics(MeterRegistry registry) {
        this.registry = Objects.requireNonNull(registry, "registry must not be null");
    }

    /** @return underlying registry */
    public MeterRegistry registry() {
        return registry;
    }

    @Override
    public void recordBlock(String railName) {
        counter("jguardrails.blocks", "rail", safe(railName)).increment();
    }

    @Override
    public void recordModification(String railName) {
        counter("jguardrails.modifications", "rail", safe(railName)).increment();
    }

    @Override
    public void recordPass(String railName) {
        counter("jguardrails.passes", "phase", safe(railName)).increment();
    }

    @Override
    public void recordError(String railName) {
        counter("jguardrails.errors", "rail", safe(railName)).increment();
    }

    @Override
    public void recordDetectionViewGenerated(String viewId) {
        counter("jguardrails.detection.views.generated", "view", safe(viewId)).increment();
    }

    @Override
    public void recordDetectionViewEvaluated(String railName, String viewId,
                                            long durationNanos) {
        String rail = safe(railName);
        String view = safe(viewId);
        counter("jguardrails.detection.view.evaluated", "rail", rail, "view", view).increment();
        if (durationNanos > 0) {
            Timer.builder("jguardrails.detection.view.evaluation")
                    .tag("rail", rail)
                    .tag("view", view)
                    .register(registry)
                    .record(durationNanos, TimeUnit.NANOSECONDS);
        }
    }

    @Override
    public void recordDetectionViewMatched(String railName, String viewId) {
        counter("jguardrails.detection.view.matched",
                "rail", safe(railName), "view", safe(viewId)).increment();
    }

    @Override
    public void recordDetectionViewLimit(String limitName) {
        counter("jguardrails.detection.view.limits", "limit", safe(limitName)).increment();
    }

    @Override
    public void recordDetectionViewGeneration(long durationNanos) {
        if (durationNanos > 0) {
            Timer.builder("jguardrails.detection.view.generation")
                    .register(registry)
                    .record(durationNanos, TimeUnit.NANOSECONDS);
        }
    }

    @Override
    public void recordDecision(DecisionAction action, String profile, String scoreBucket) {
        String actionName = action == null ? "UNKNOWN" : action.name();
        String profileName = safe(profile);
        String bucket = safe(scoreBucket);
        counter("jguardrails.decisions",
                "action", actionName, "profile", profileName, "bucket", bucket).increment();
    }

    @Override
    public void recordReview(String railName) {
        counter("jguardrails.reviews", "rail", safe(railName)).increment();
    }

    @Override
    public void recordFailOpen(String railName) {
        counter("jguardrails.failopen", "rail", safe(railName)).increment();
    }

    @Override
    public void recordPolicyEvaluation(int policyVersion, int matchedRules) {
        counter("jguardrails.policy.evaluations", "version", Integer.toString(policyVersion))
                .increment();
    }

    @Override
    public void recordPolicyMatch(String ruleId, String action) {
        counter("jguardrails.policy.matches",
                "rule", safe(ruleId), "action", safe(action)).increment();
    }

    @Override
    public void recordRiskScore(double score, String profile, DecisionAction action) {
        if (!Double.isFinite(score)) {
            return;
        }
        DistributionSummary.builder("jguardrails.risk.score")
                .tag("profile", safe(profile))
                .tag("action", action == null ? "UNKNOWN" : action.name())
                .register(registry)
                .record(Math.max(0.0, Math.min(1.0, score)));
    }

    @Override
    public void recordJudgeOpportunity() {
        counter("jguardrails.judge.opportunities").increment();
    }

    @Override
    public void recordJudgeEscalation(String trigger) {
        counter("jguardrails.judge.escalations", "trigger", safe(trigger)).increment();
    }

    @Override
    public void recordJudgeCacheHit() {
        counter("jguardrails.judge.cache.hits").increment();
    }

    @Override
    public void recordJudgeFallback(String reason) {
        counter("jguardrails.judge.fallbacks", "reason", safe(reason)).increment();
    }

    @Override
    public void recordJudgeTokens(int promptTokens, int completionTokens) {
        if (promptTokens > 0) {
            counter("jguardrails.judge.tokens", "kind", "prompt").increment(promptTokens);
        }
        if (completionTokens > 0) {
            counter("jguardrails.judge.tokens", "kind", "completion").increment(completionTokens);
        }
    }

    @Override
    public void recordJudgeCost(double estimatedCostUsd) {
        if (Double.isFinite(estimatedCostUsd) && estimatedCostUsd > 0.0) {
            counter("jguardrails.judge.cost.usd").increment(estimatedCostUsd);
        }
    }

    private Counter counter(String name, String... tags) {
        Counter.Builder builder = Counter.builder(name);
        for (int i = 0; i + 1 < tags.length; i += 2) {
            builder.tag(tags[i], tags[i + 1]);
        }
        return builder.register(registry);
    }

    private static String safe(String value) {
        return value == null || value.isBlank() ? "unknown" : value;
    }
}
