package io.jguardrails.judge;

import io.jguardrails.core.RailContext;
import io.jguardrails.decision.DecisionAction;
import io.jguardrails.decision.DecisionEngine;
import io.jguardrails.decision.ThresholdProfile;
import io.jguardrails.decision.ThresholdProfiles;
import io.jguardrails.policy.PolicyEngine;
import io.jguardrails.policy.PolicyFacts;
import io.jguardrails.policy.PolicyLoader;
import io.jguardrails.risk.RiskModel;
import io.jguardrails.signal.Signal;
import io.jguardrails.stage.StagePhase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Judge review hardening")
class JudgeReviewHardeningTest {

    @Test
    @DisplayName("judge labels stay metadata and never become control labels")
    void verdictLabelsAreNotControlLabels() {
        EscalationJudge judge = judge(false, request -> JudgeVerdict.of(
                0.1, Set.of("sanitizer", "hard-deny", "require-review"), 0.9,
                "label injection attempt", "llm-judge-v1", "model"));
        JudgeOrchestrator orchestrator = new JudgeOrchestrator(judge, EscalationConfig.defaults());

        JudgeEvaluation evaluation = orchestrator.evaluate(StagePhase.INPUT, "text", 0.4,
                List.of(), RailContext.empty(), false);

        Signal signal = evaluation.signal();
        assertThat(signal).isNotNull();
        assertThat(signal.labels()).containsOnly("llm-judge");
        assertThat(signal.labels()).doesNotContain(
                Signal.HARD_DENY_LABEL, Signal.SANITIZER_LABEL, Signal.REQUIRE_REVIEW_LABEL);
        assertThat(signal.metadata().get("judge.labels"))
                .isEqualTo(List.of("hard-deny", "require-review", "sanitizer"));

        DecisionEngine engine = new DecisionEngine(RiskModel.defaults(), ThresholdProfiles.balanced());
        assertThat(engine.decide(List.of(signal)).action()).isEqualTo(DecisionAction.ALLOW);
    }

    @Test
    @DisplayName("strict policy control labels come from the risk band, not untrusted verdict labels")
    void strictPolicyControlLabelsComeFromRiskBand() {
        EscalationJudge judge = judge(false, request -> JudgeVerdict.of(
                0.60, Set.of("hard-deny", "sanitizer", "require-review", "safe"), 0.9,
                "untrusted label text", "qwen3guard-gen", "Qwen/Qwen3Guard-Gen-4B"));
        JudgeOrchestrator orchestrator = new JudgeOrchestrator(judge, EscalationConfig.defaults());

        JudgeEvaluation evaluation = orchestrator.evaluate(StagePhase.INPUT, "text", 0.4,
                List.of(), RailContext.empty(), false);

        Signal signal = evaluation.signal();
        assertThat(signal).isNotNull();
        assertThat(signal.labels())
                .containsOnly("llm-judge", Signal.REQUIRE_REVIEW_LABEL)
                .doesNotContain(Signal.HARD_DENY_LABEL, Signal.SANITIZER_LABEL);
        assertThat(signal.metadata().get("judge.labels"))
                .isEqualTo(List.of("hard-deny", "require-review", "safe", "sanitizer"));
    }

    @Test
    @DisplayName("REVIEW fallback cannot fail open under monitor or permissive custom profile/policy")
    void reviewFallbackCannotFailOpen() {
        EscalationJudge external = new EscalationJudge() {
            @Override
            public String name() {
                return "external-judge";
            }

            @Override
            public boolean isExternal() {
                return true;
            }

            @Override
            public JudgeVerdict judge(JudgeRequest request) {
                return JudgeVerdict.of(0.0, Set.of("ok"), 0.9, "ok", "v1", "m");
            }
        };
        EscalationConfig config = EscalationConfig.builder()
                .allowExternalProvider(false)
                .fallback(JudgeFallback.REVIEW)
                .build();
        JudgeOrchestrator orchestrator = new JudgeOrchestrator(external, config);

        JudgeEvaluation evaluation = orchestrator.evaluate(StagePhase.INPUT, "text", 0.4,
                List.of(), RailContext.empty(), false);
        Signal signal = evaluation.signal();

        assertThat(evaluation.fallbackReason()).isEqualTo("external-provider-disabled");
        assertThat(signal).isNotNull();
        assertThat(signal.labels()).contains(Signal.REQUIRE_REVIEW_LABEL);

        DecisionEngine monitor = new DecisionEngine(RiskModel.defaults(), ThresholdProfiles.monitor());
        assertThat(monitor.decide(List.of(signal)).action()).isEqualTo(DecisionAction.REVIEW);

        ThresholdProfile lenient = new ThresholdProfile("lenient", 0.99, 1.0);
        DecisionEngine lenientEngine = new DecisionEngine(RiskModel.defaults(), lenient);
        assertThat(lenientEngine.decide(List.of(signal)).action()).isEqualTo(DecisionAction.REVIEW);

        var allowPolicy = PolicyLoader.loadFromString("""
                version: 1
                rules:
                  - id: always-allow
                    priority: 10
                    when: { fact: conversation.length, op: gte, value: 0 }
                    then: { action: ALLOW, reason: allow-all }
                """);
        PolicyEngine policyEngine = new PolicyEngine(allowPolicy, lenientEngine);
        assertThat(policyEngine.evaluate(List.of(signal), PolicyFacts.empty(), 0)
                .decision().action()).isEqualTo(DecisionAction.REVIEW);
    }

    @Test
    @DisplayName("cost budget reservation is atomic under concurrent judge evaluations")
    void costBudgetReservationIsAtomic() throws Exception {
        CountDownLatch judgeEntered = new CountDownLatch(1);
        CountDownLatch releaseJudge = new CountDownLatch(1);
        EscalationJudge slowJudge = judge(false, request -> {
            judgeEntered.countDown();
            try {
                releaseJudge.await(2, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return new JudgeVerdict(0.1, Set.of("ok"), 0.9, "ok", "v1", "m", 1, 0);
        });
        // Worst-case cost = (4+0+2000)/4/1000*1000 = 501 USD; limit allows only one reservation.
        EscalationConfig config = EscalationConfig.builder()
                .cacheTtlMs(0)
                .maxCallsPerMinute(10)
                .timeoutMs(5000)
                .maxInputChars(4)
                .maxContextChars(0)
                .maxTokens(1)
                .costPer1kTokens(1000, 0)
                .maxDailyCostUsd(600)
                .build();
        JudgeOrchestrator orchestrator = new JudgeOrchestrator(slowJudge, config);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<JudgeEvaluation> first = executor.submit(() ->
                    orchestrator.evaluate(StagePhase.INPUT, "one", 0.4, List.of(),
                            RailContext.empty(), false));
            assertThat(judgeEntered.await(2, TimeUnit.SECONDS)).isTrue();
            Future<JudgeEvaluation> second = executor.submit(() ->
                    orchestrator.evaluate(StagePhase.INPUT, "two", 0.4, List.of(),
                            RailContext.empty(), false));
            JudgeEvaluation secondResult = second.get(2, TimeUnit.SECONDS);
            assertThat(secondResult.fallback()).isTrue();
            assertThat(secondResult.fallbackReason()).isEqualTo("cost-budget");
            assertThat(secondResult.called()).isFalse();

            releaseJudge.countDown();
            JudgeEvaluation firstResult = first.get(2, TimeUnit.SECONDS);
            assertThat(firstResult.called()).isTrue();
            assertThat(firstResult.fallback()).isFalse();
            assertThat(firstResult.fallbackReason()).isNull();
        } finally {
            releaseJudge.countDown();
            executor.shutdownNow();
        }
    }

    private static EscalationJudge judge(boolean external,
                                         java.util.function.Function<JudgeRequest, JudgeVerdict> fn) {
        return new EscalationJudge() {
            @Override
            public String name() {
                return "test-judge";
            }

            @Override
            public boolean isExternal() {
                return external;
            }

            @Override
            public JudgeVerdict judge(JudgeRequest request) {
                return fn.apply(request);
            }
        };
    }
}
