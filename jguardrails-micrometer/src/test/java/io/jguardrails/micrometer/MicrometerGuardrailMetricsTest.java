package io.jguardrails.micrometer;

import io.jguardrails.decision.DecisionAction;
import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.Tag;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("MicrometerGuardrailMetrics")
class MicrometerGuardrailMetricsTest {

    private static final Set<String> ALLOWED_TAG_KEYS = Set.of("rail", "phase", "action");

    @Test
    @DisplayName("records meters using only finite rail, phase and action tags")
    void recordsMetersWithOnlyFiniteTags() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        MicrometerGuardrailMetrics metrics = new MicrometerGuardrailMetrics(registry);

        metrics.recordBlock("jailbreak");
        metrics.recordModification("pii-mask");
        metrics.recordPass("input");
        metrics.recordPass("some raw prompt text");
        metrics.recordError("topic-filter");
        metrics.recordMonitor("input", "topic-filter", "BLOCK");
        metrics.recordMonitor("output", "toxicity-check", "raw action text");
        metrics.recordDetectionViewGenerated("canonical");
        metrics.recordDetectionViewEvaluated("pii-mask", "canonical", 1_000_000L);
        metrics.recordDetectionViewMatched("pii-mask", "base64-decoded");
        metrics.recordDetectionViewLimit("max-views");
        metrics.recordDetectionViewGeneration(2_000_000L);
        metrics.recordDecision(DecisionAction.BLOCK, "user@example.com", "0.7-0.8");
        metrics.recordReview("policy");
        metrics.recordFailOpen("topic-filter");
        metrics.recordPolicyEvaluation(2, 1);
        metrics.recordPolicyMatch("deny-web", "DENY");
        metrics.recordRiskScore(0.75, "balanced", DecisionAction.BLOCK);
        metrics.recordJudgeOpportunity();
        metrics.recordJudgeEscalation("ambiguous");
        metrics.recordJudgeCacheHit();
        metrics.recordJudgeFallback("timeout");
        metrics.recordJudgeTokens(100, 40);
        metrics.recordJudgeCost(0.0025);

        assertThat(registry.get("jguardrails.blocks").tag("rail", "jailbreak").counter().count())
                .isEqualTo(1.0);
        assertThat(registry.get("jguardrails.modifications").tag("rail", "pii-mask")
                .counter().count()).isEqualTo(1.0);
        assertThat(registry.get("jguardrails.passes").tag("phase", "input").counter().count())
                .isEqualTo(1.0);
        assertThat(registry.get("jguardrails.passes").tag("phase", "unknown").counter().count())
                .isEqualTo(1.0);
        assertThat(registry.get("jguardrails.errors").tag("rail", "topic-filter")
                .counter().count()).isEqualTo(1.0);
        assertThat(registry.get("jguardrails.monitor")
                .tags("rail", "topic-filter", "phase", "input", "action", "BLOCK")
                .counter().count()).isEqualTo(1.0);
        assertThat(registry.get("jguardrails.monitor")
                .tags("rail", "toxicity-check", "phase", "output", "action", "UNKNOWN")
                .counter().count()).isEqualTo(1.0);
        assertThat(registry.get("jguardrails.detection.views.generated").counter().count())
                .isEqualTo(1.0);
        assertThat(registry.get("jguardrails.detection.view.evaluated").tag("rail", "pii-mask")
                .counter().count()).isEqualTo(1.0);
        assertThat(registry.get("jguardrails.detection.view.evaluation").tag("rail", "pii-mask")
                .timer().count()).isEqualTo(1L);
        assertThat(registry.get("jguardrails.detection.view.matched").tag("rail", "pii-mask")
                .counter().count()).isEqualTo(1.0);
        assertThat(registry.get("jguardrails.detection.view.limits").counter().count())
                .isEqualTo(1.0);
        assertThat(registry.get("jguardrails.detection.view.generation").timer().count())
                .isEqualTo(1L);
        assertThat(registry.get("jguardrails.decisions").tag("action", "BLOCK")
                .counter().count()).isEqualTo(1.0);
        assertThat(registry.get("jguardrails.reviews").tag("rail", "policy").counter().count())
                .isEqualTo(1.0);
        assertThat(registry.get("jguardrails.failopen").tag("rail", "topic-filter")
                .counter().count()).isEqualTo(1.0);
        assertThat(registry.get("jguardrails.policy.evaluations").counter().count())
                .isEqualTo(1.0);
        assertThat(registry.get("jguardrails.policy.matches").tag("action", "DENY")
                .counter().count()).isEqualTo(1.0);
        assertThat(registry.get("jguardrails.risk.score").tag("action", "BLOCK")
                .summary().totalAmount()).isEqualTo(0.75);
        assertThat(registry.get("jguardrails.judge.opportunities").counter().count())
                .isEqualTo(1.0);
        assertThat(registry.get("jguardrails.judge.escalations").counter().count())
                .isEqualTo(1.0);
        assertThat(registry.get("jguardrails.judge.cache.hits").counter().count())
                .isEqualTo(1.0);
        assertThat(registry.get("jguardrails.judge.fallbacks").counter().count())
                .isEqualTo(1.0);
        assertThat(registry.get("jguardrails.judge.tokens.prompt").counter().count())
                .isEqualTo(100.0);
        assertThat(registry.get("jguardrails.judge.tokens.completion").counter().count())
                .isEqualTo(40.0);
        assertThat(registry.get("jguardrails.judge.cost.usd").counter().count())
                .isEqualTo(0.0025);

        for (Meter meter : registry.getMeters()) {
            for (Tag tag : meter.getId().getTags()) {
                assertThat(ALLOWED_TAG_KEYS).contains(tag.getKey());
            }
        }
        assertThat(registry.getMeters())
                .allSatisfy(meter -> assertThat(meter.getId().getTags())
                        .allSatisfy(tag -> assertThat(tag.getValue())
                                .doesNotContain("user@example.com", "raw prompt text",
                                        "raw action text", "base64-decoded", "max-views",
                                        "deny-web", "0.7-0.8", "balanced", "timeout", "ambiguous")));
    }

    @Test
    @DisplayName("records positive detection view generation durations")
    void recordsPositiveDurations() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        MicrometerGuardrailMetrics metrics = new MicrometerGuardrailMetrics(registry);

        metrics.recordDetectionViewEvaluated("pii-mask", "view", -1L);
        metrics.recordDetectionViewGeneration(0L);

        assertThat(registry.getMeters()).noneMatch(meter -> meter instanceof Timer);
        assertThat(registry.get("jguardrails.detection.view.evaluated").tag("rail", "pii-mask")
                .counter().count()).isEqualTo(1.0);
    }
}
