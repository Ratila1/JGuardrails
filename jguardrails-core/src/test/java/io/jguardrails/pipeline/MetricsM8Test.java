package io.jguardrails.pipeline;

import io.jguardrails.core.InputRail;
import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailResult;
import io.jguardrails.metrics.DefaultMetrics;
import io.jguardrails.metrics.MetricsSnapshot;
import io.jguardrails.policy.PolicyLoader;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("M8 operational metrics")
class MetricsM8Test {

    @Test
    @DisplayName("records fail-open and policy evaluation/match counters")
    void failOpenAndPolicyMetrics() {
        DefaultMetrics metrics = new DefaultMetrics();
        InputRail failing = new InputRail() {
            @Override
            public RailResult process(String input, RailContext context) {
                throw new IllegalStateException("boom");
            }

            @Override
            public String name() {
                return "failing-rail";
            }
        };
        var policy = PolicyLoader.loadFromString("""
                version: 1
                rules:
                  - id: always-allow
                    priority: 10
                    when: { fact: conversation.length, op: gte, value: 0 }
                    then: { action: ALLOW, reason: allow-for-metrics }
                """);
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputRail(failing)
                .failOpen(true)
                .policy(policy)
                .metrics(metrics)
                .build();

        PipelineExecutionResult result = pipeline.processInput("hello", RailContext.empty());
        MetricsSnapshot snapshot = metrics.getSnapshot();

        assertThat(result.getDecision().orElseThrow().action().name()).isEqualTo("ALLOW");
        assertThat(snapshot.totalFailOpen()).isEqualTo(1);
        assertThat(snapshot.failOpenByRail()).containsEntry("failing-rail", 1L);
        assertThat(snapshot.policyEvaluations()).isGreaterThanOrEqualTo(1);
        assertThat(snapshot.policyMatches()).containsEntry("always-allow|ALLOW", 1L);
    }

    @Test
    @DisplayName("records risk score observation once per decision without double-counting")
    void recordsRiskScoreOncePerDecision() {
        DefaultMetrics metrics = new DefaultMetrics();
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputStage(new io.jguardrails.stage.GuardrailStage() {
                    @Override
                    public String name() {
                        return "topic-stage";
                    }

                    @Override
                    public io.jguardrails.stage.StageResult evaluate(
                            io.jguardrails.stage.StageInput input, RailContext context) {
                        return io.jguardrails.stage.StageResult.of(java.util.List.of(
                                io.jguardrails.signal.Signal.builder(name(), "topic")
                                        .score(0.8)
                                        .severity(io.jguardrails.signal.Severity.HIGH)
                                        .label("topic-related")
                                        .view("original")
                                        .build()));
                    }
                })
                .metrics(metrics)
                .build();

        PipelineExecutionResult result = pipeline.processInput("hello", RailContext.empty());
        MetricsSnapshot snapshot = metrics.getSnapshot();
        String bucket = io.jguardrails.risk.RiskBuckets.bucket(
                result.getDecision().orElseThrow().riskScore());

        assertThat(snapshot.riskScoreBuckets()).containsEntry(bucket, 1L);
        assertThat(snapshot.decisions()).isNotEmpty();
    }
}
