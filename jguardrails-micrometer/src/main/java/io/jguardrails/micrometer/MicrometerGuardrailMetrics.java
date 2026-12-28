package io.jguardrails.micrometer;

import io.jguardrails.decision.DecisionAction;
import io.jguardrails.metrics.GuardrailMetrics;
import io.jguardrails.policy.PolicyAction;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;

import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

/**
 * {@link GuardrailMetrics} implementation backed by Micrometer.
 *
 * <p>Works with Prometheus, OTLP/OpenTelemetry, StatsD and other Micrometer registries.
 * Card tags are restricted to the finite operational set {@code rail}, {@code phase} and
 * {@code action}. Phase and action tag values are normalized to closed enums; view ids, rule
 * ids, user ids, session ids and raw prompt text are never exported as tags or metric names.</p>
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
        counter("jguardrails.passes", "phase", phase(railName)).increment();
    }

    @Override
    public void recordError(String railName) {
        counter("jguardrails.errors", "rail", safe(railName)).increment();
    }

    @Override
    public void recordMonitor(String phase, String railName, String proposedAction) {
        counter("jguardrails.monitor",
                "rail", safe(railName),
                "phase", phase(phase),
                "action", decisionAction(proposedAction)).increment();
    }

    @Override
    public void recordDetectionViewGenerated(String viewId) {
        counter("jguardrails.detection.views.generated").increment();
    }

    @Override
    public void recordDetectionViewEvaluated(String railName, String viewId,
                                             long durationNanos) {
        String rail = safe(railName);
        counter("jguardrails.detection.view.evaluated", "rail", rail).increment();
        if (durationNanos > 0) {
            Timer.builder("jguardrails.detection.view.evaluation")
                    .tag("rail", rail)
                    .register(registry)
                    .record(durationNanos, TimeUnit.NANOSECONDS);
        }
    }

    @Override
    public void recordDetectionViewMatched(String railName, String viewId) {
        counter("jguardrails.detection.view.matched", "rail", safe(railName)).increment();
    }

    @Override
    public void recordDetectionViewLimit(String limitName) {
        counter("jguardrails.detection.view.limits").increment();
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
        counter("jguardrails.decisions", "action", decisionAction(action == null ? null : action.name()))
                .increment();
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
        counter("jguardrails.policy.evaluations").increment();
    }

    @Override
    public void recordPolicyMatch(String ruleId, String action) {
        counter("jguardrails.policy.matches", "action", policyAction(action)).increment();
    }

    @Override
    public void recordRiskScore(double score, String profile, DecisionAction action) {
        if (!Double.isFinite(score)) {
            return;
        }
        DistributionSummary.builder("jguardrails.risk.score")
                .tag("action", decisionAction(action == null ? null : action.name()))
                .register(registry)
                .record(Math.max(0.0, Math.min(1.0, score)));
    }

    @Override
    public void recordJudgeOpportunity() {
        counter("jguardrails.judge.opportunities").increment();
    }

    @Override
    public void recordJudgeEscalation(String trigger) {
        counter("jguardrails.judge.escalations").increment();
    }

    @Override
    public void recordJudgeCacheHit() {
        counter("jguardrails.judge.cache.hits").increment();
    }

    @Override
    public void recordJudgeFallback(String reason) {
        counter("jguardrails.judge.fallbacks").increment();
    }

    @Override
    public void recordJudgeTokens(int promptTokens, int completionTokens) {
        if (promptTokens > 0) {
            counter("jguardrails.judge.tokens.prompt").increment(promptTokens);
        }
        if (completionTokens > 0) {
            counter("jguardrails.judge.tokens.completion").increment(completionTokens);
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

    private static String phase(String value) {
        if (value == null) {
            return "unknown";
        }
        return switch (value.trim().toLowerCase(Locale.ROOT)) {
            case "input" -> "input";
            case "output" -> "output";
            case "additional" -> "additional";
            default -> "unknown";
        };
    }

    private static String decisionAction(String value) {
        if (value == null || value.isBlank()) {
            return "UNKNOWN";
        }
        try {
            return DecisionAction.valueOf(value.trim().toUpperCase(Locale.ROOT)).name();
        } catch (IllegalArgumentException e) {
            return "UNKNOWN";
        }
    }

    private static String policyAction(String value) {
        if (value == null || value.isBlank()) {
            return "UNKNOWN";
        }
        try {
            return PolicyAction.valueOf(value.trim().toUpperCase(Locale.ROOT)).name();
        } catch (IllegalArgumentException e) {
            return "UNKNOWN";
        }
    }

    private static String safe(String value) {
        return value == null || value.isBlank() ? "unknown" : value;
    }
}
