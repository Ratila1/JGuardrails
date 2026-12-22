package io.jguardrails.micrometer;

import io.jguardrails.decision.DecisionAction;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("MicrometerGuardrailMetrics")
class MicrometerGuardrailMetricsTest {

    @Test
    @DisplayName("records decision, policy, fail-open and judge metrics with bounded tags")
    void recordsMeters() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        MicrometerGuardrailMetrics metrics = new MicrometerGuardrailMetrics(registry);

        metrics.recordBlock("jailbreak");
        metrics.recordReview("policy");
        metrics.recordFailOpen("topic-filter");
        metrics.recordDecision(DecisionAction.BLOCK, "balanced", "0.7-0.8");
        metrics.recordPolicyEvaluation(2, 1);
        metrics.recordPolicyMatch("deny-web", "DENY");
        metrics.recordRiskScore(0.75, "balanced", DecisionAction.BLOCK);
        metrics.recordJudgeOpportunity();
        metrics.recordJudgeEscalation("ambiguous");
        metrics.recordJudgeFallback("timeout");
        metrics.recordJudgeTokens(100, 40);
        metrics.recordJudgeCost(0.0025);
        metrics.recordDetectionViewEvaluated("pii-mask", "canonical", 1_000_000L);

        assertThat(registry.get("jguardrails.blocks").tag("rail", "jailbreak").counter().count())
                .isEqualTo(1.0);
        assertThat(registry.get("jguardrails.reviews").tag("rail", "policy").counter().count())
                .isEqualTo(1.0);
        assertThat(registry.get("jguardrails.failopen").tag("rail", "topic-filter")
                .counter().count()).isEqualTo(1.0);
        assertThat(registry.get("jguardrails.decisions")
                .tags("action", "BLOCK", "profile", "balanced", "bucket", "0.7-0.8")
                .counter().count()).isEqualTo(1.0);
        assertThat(registry.get("jguardrails.policy.matches")
                .tags("rule", "deny-web", "action", "DENY").counter().count()).isEqualTo(1.0);
        assertThat(registry.get("jguardrails.risk.score").summary().totalAmount()).isEqualTo(0.75);
        assertThat(registry.get("jguardrails.judge.tokens").tag("kind", "prompt")
                .counter().count()).isEqualTo(100.0);
        assertThat(registry.get("jguardrails.judge.tokens").tag("kind", "completion")
                .counter().count()).isEqualTo(40.0);
        assertThat(registry.get("jguardrails.judge.cost.usd").counter().count())
                .isEqualTo(0.0025);
        assertThat(registry.get("jguardrails.judge.fallbacks").tag("reason", "timeout")
                .counter().count()).isEqualTo(1.0);
        assertThat(registry.get("jguardrails.detection.view.evaluation")
                .tags("rail", "pii-mask", "view", "canonical").timer().count()).isEqualTo(1L);
    }
}
