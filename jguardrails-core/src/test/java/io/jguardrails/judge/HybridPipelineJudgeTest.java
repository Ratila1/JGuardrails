package io.jguardrails.judge;

import io.jguardrails.audit.AuditEntry;
import io.jguardrails.audit.InMemoryAuditLogger;
import io.jguardrails.core.RailContext;
import io.jguardrails.decision.DecisionAction;
import io.jguardrails.metrics.DefaultMetrics;
import io.jguardrails.metrics.MetricsSnapshot;
import io.jguardrails.pipeline.GuardrailPipeline;
import io.jguardrails.pipeline.PipelineExecutionResult;
import io.jguardrails.policy.PolicyFacts;
import io.jguardrails.policy.PolicyLoader;
import io.jguardrails.signal.Severity;
import io.jguardrails.signal.Signal;
import io.jguardrails.stage.GuardrailStage;
import io.jguardrails.stage.StageInput;
import io.jguardrails.stage.StageResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Hybrid judge pipeline integration (M7)")
class HybridPipelineJudgeTest {

    @Test
    @DisplayName("pattern-only path never invokes the judge")
    void patternOnlyPathNoLlm() {
        AtomicInteger calls = new AtomicInteger();
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .escalationJudge(fixedJudge(calls, 0.9))
                .build();

        PipelineExecutionResult result = pipeline.processInput("hello world", RailContext.empty());

        assertThat(calls).hasValue(0);
        assertThat(result.getDecision().orElseThrow().action()).isEqualTo(DecisionAction.ALLOW);
        assertThat(result.getJudgeEvaluation()).isEmpty();
    }

    @Test
    @DisplayName("judge signal is additive and high verdict escalates an ambiguous review")
    void ambiguousReviewEscalatesToBlock() {
        AtomicInteger calls = new AtomicInteger();
        InMemoryAuditLogger audit = new InMemoryAuditLogger();
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputStage(fixedSignalStage("topic-stage", "topic", 0.8, Severity.HIGH))
                .escalationJudge(fixedJudge(calls, 1.0))
                .auditLogger(audit)
                .build();

        PipelineExecutionResult result = pipeline.processInput("ambiguous request",
                RailContext.empty());

        assertThat(calls).hasValue(1);
        assertThat(result.getDecision().orElseThrow().action()).isEqualTo(DecisionAction.BLOCK);
        assertThat(result.isBlocked()).isTrue();
        assertThat(result.getSignals()).anyMatch(signal -> signal.category().equals("llm-judge"));
        JudgeEvaluation evaluation = result.getJudgeEvaluation().orElseThrow();
        assertThat(evaluation.escalated()).isTrue();
        assertThat(evaluation.trigger()).isEqualTo("ambiguous");
        assertThat(evaluation.called()).isTrue();
        assertThat(audit.getEntries()).singleElement().satisfies(entry -> {
            assertThat(entry.getType()).isEqualTo(AuditEntry.Type.BLOCKED);
            assertThat(entry.getRailName()).isEqualTo("llm-judge");
            assertThat(entry.getDecisionAction()).isEqualTo("BLOCK");
            assertThat(entry.getRiskScore()).isNotNull();
        });
    }

    @Test
    @DisplayName("a low-risk LLM verdict cannot unilaterally produce ALLOW")
    void lowVerdictCannotForceAllow() {
        AtomicInteger calls = new AtomicInteger();
        InMemoryAuditLogger audit = new InMemoryAuditLogger();
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputStage(fixedSignalStage("topic-stage", "topic", 0.8, Severity.HIGH))
                .escalationJudge(fixedJudge(calls, 0.0))
                .auditLogger(audit)
                .build();

        PipelineExecutionResult result = pipeline.processInput("ambiguous request",
                RailContext.empty());

        assertThat(calls).hasValue(1);
        assertThat(result.getDecision().orElseThrow().action())
                .isEqualTo(DecisionAction.REVIEW);
        assertThat(result.isReviewRequired()).isTrue();
        assertThat(result.getJudgeEvaluation()).isPresent();
        assertThat(result.getJudgeEvaluation().orElseThrow().verdict().risk()).isZero();
        assertThat(audit.getEntries()).singleElement().satisfies(entry -> {
            assertThat(entry.getType()).isEqualTo(AuditEntry.Type.REVIEW);
            assertThat(entry.getRailName()).isEqualTo("topic-stage");
            assertThat(entry.getDecisionAction()).isEqualTo("REVIEW");
        });
    }

    @Test
    @DisplayName("clear hard/block decisions do not spend a judge call")
    void clearBlockSkipsJudge() {
        AtomicInteger calls = new AtomicInteger();
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputStage(fixedSignalStage("error-stage", "error", 0.95, Severity.CRITICAL))
                .escalationJudge(fixedJudge(calls, 0.0))
                .build();

        PipelineExecutionResult result = pipeline.processInput("blocked", RailContext.empty());

        assertThat(result.isBlocked()).isTrue();
        assertThat(calls).hasValue(0);
        assertThat(result.getJudgeEvaluation()).isEmpty();
    }

    @Test
    @DisplayName("policy REQUIRE_LLM_JUDGE triggers escalation even outside the risk band")
    void policyTriggersJudge() {
        AtomicInteger calls = new AtomicInteger();
        var policy = PolicyLoader.loadFromString("""
                version: 1
                rules:
                  - id: judge-web
                    priority: 10
                    when:
                      fact: channel
                      op: eq
                      value: web
                    then:
                      action: REQUIRE_LLM_JUDGE
                      reason: web-channel-needs-judge
                """);
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .policy(policy)
                .escalationJudge(fixedJudge(calls, 0.9))
                .build();
        RailContext context = RailContext.empty();
        PolicyFacts.attach(context, PolicyFacts.builder().channel("web").build());

        PipelineExecutionResult result = pipeline.processInput("hello", context);

        assertThat(calls).hasValue(1);
        JudgeEvaluation evaluation = result.getJudgeEvaluation().orElseThrow();
        assertThat(evaluation.trigger()).isEqualTo("policy");
        assertThat(evaluation.called()).isTrue();
        assertThat(result.getPolicyEvaluation().orElseThrow().llmJudgeRequested()).isTrue();
        assertThat(result.getPolicyEvaluation().orElseThrow().facts())
                .containsEntry("channel", "web");
        // High-risk verdict (0.9) is fail-closed hard-deny under the default strict
        // verdict policy; the verdict is no longer diluted below the block threshold.
        assertThat(result.getDecision().orElseThrow().action())
                .isEqualTo(DecisionAction.BLOCK);
    }

    @Test
    @DisplayName("metrics expose measured escalation rate, tokens and estimated cost")
    void metricsMeasureEscalationRateAndCost() {
        AtomicInteger calls = new AtomicInteger();
        DefaultMetrics metrics = new DefaultMetrics();
        EscalationConfig config = EscalationConfig.builder()
                .costPer1kTokens(0.001, 0.002)
                .cacheTtlMs(60_000)
                .build();
        EscalationJudge judge = new EscalationJudge() {
            @Override
            public String name() {
                return "metrics-judge";
            }

            @Override
            public boolean isExternal() {
                return false;
            }

            @Override
            public JudgeVerdict judge(JudgeRequest request) {
                calls.incrementAndGet();
                return JudgeVerdict.of(0.1, Set.of("safe"), 0.9, "safe", "llm-judge-v1",
                        "local-model").withTokens(100, 50);
            }
        };
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputStage(fixedSignalStage("topic-stage", "topic", 0.8, Severity.HIGH))
                .escalationJudge(judge, config)
                .metrics(metrics)
                .build();

        pipeline.processInput("same input", RailContext.empty());
        PipelineExecutionResult second = pipeline.processInput("same input", RailContext.empty());

        assertThat(calls).hasValue(1);
        assertThat(second.getJudgeEvaluation().orElseThrow().cacheHit()).isTrue();
        MetricsSnapshot snapshot = metrics.getSnapshot();
        assertThat(snapshot.judgeOpportunities()).isEqualTo(2);
        assertThat(snapshot.judgeEscalations()).isEqualTo(2);
        assertThat(snapshot.judgeCacheHits()).isEqualTo(1);
        assertThat(snapshot.judgeEscalationRate()).isEqualTo(1.0);
        assertThat(snapshot.judgePromptTokens()).isEqualTo(100);
        assertThat(snapshot.judgeCompletionTokens()).isEqualTo(50);
        assertThat(snapshot.judgeTotalTokens()).isEqualTo(150);
        assertThat(snapshot.judgeEstimatedCostUsd()).isCloseTo(0.0002, within(1e-9));
    }

    private static EscalationJudge fixedJudge(AtomicInteger calls, double risk) {
        JudgeVerdict verdict = JudgeVerdict.of(risk, Set.of("judged"), 0.8,
                "fixed verdict", "llm-judge-v1", "test-model");
        return new EscalationJudge() {
            @Override
            public String name() {
                return "test-judge";
            }

            @Override
            public boolean isExternal() {
                return false;
            }

            @Override
            public JudgeVerdict judge(JudgeRequest request) {
                calls.incrementAndGet();
                return verdict;
            }
        };
    }

    private static GuardrailStage fixedSignalStage(String name, String category, double score,
                                                   Severity severity) {
        return new GuardrailStage() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public int priority() {
                return 1;
            }

            @Override
            public StageResult evaluate(StageInput input, RailContext context) {
                return StageResult.of(List.of(Signal.builder(name, category)
                        .score(score)
                        .severity(severity)
                        .label("fixed")
                        .view("original")
                        .build()));
            }
        };
    }

    private static org.assertj.core.data.Offset<Double> within(double value) {
        return org.assertj.core.data.Offset.offset(value);
    }
}
