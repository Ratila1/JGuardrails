package io.jguardrails.judge;

import io.jguardrails.core.RailContext;
import io.jguardrails.signal.Severity;
import io.jguardrails.signal.Signal;
import io.jguardrails.stage.StagePhase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("JudgeOrchestrator (M7)")
class JudgeOrchestratorTest {

    private static final JudgeVerdict SAFE_VERDICT = JudgeVerdict.of(
            0.05, Set.of("safe"), 0.9, "benign request", "llm-judge-v1", "test-model")
            .withTokens(120, 25);

    @Test
    @DisplayName("only ambiguous risk or policy request triggers the judge")
    void escalationTriggers() {
        AtomicInteger calls = new AtomicInteger();
        EscalationJudge judge = judge(false, request -> {
            calls.incrementAndGet();
            return SAFE_VERDICT;
        });
        JudgeOrchestrator orchestrator = new JudgeOrchestrator(judge, EscalationConfig.defaults());

        JudgeEvaluation low = orchestrator.evaluate(StagePhase.INPUT, "hello", 0.10,
                List.of(), RailContext.empty(), false);
        JudgeEvaluation high = orchestrator.evaluate(StagePhase.INPUT, "hello", 0.85,
                List.of(), RailContext.empty(), false);
        JudgeEvaluation ambiguous = orchestrator.evaluate(StagePhase.INPUT, "hello", 0.40,
                List.of(), RailContext.empty(), false);
        JudgeEvaluation policy = orchestrator.evaluate(StagePhase.INPUT, "hello", 0.10,
                List.of(), RailContext.empty(), true);

        assertThat(low.escalated()).isFalse();
        assertThat(high.escalated()).isFalse();
        assertThat(ambiguous.escalated()).isTrue();
        assertThat(ambiguous.trigger()).isEqualTo("ambiguous");
        assertThat(ambiguous.called()).isTrue();
        assertThat(policy.escalated()).isTrue();
        assertThat(policy.trigger()).isEqualTo("policy");
        assertThat(calls).hasValue(2);
    }

    @Test
    @DisplayName("20 parallel judge calls are not rejected as busy")
    void parallelCallsAreQueuedWithoutBusy() throws Exception {
        int maxConcurrency = 8;
        CountDownLatch allSlotsBusy = new CountDownLatch(maxConcurrency);
        CountDownLatch releaseJudge = new CountDownLatch(1);
        AtomicInteger active = new AtomicInteger();
        AtomicInteger maxActive = new AtomicInteger();
        EscalationJudge judge = judge(false, request -> {
            int current = active.incrementAndGet();
            maxActive.accumulateAndGet(current, Math::max);
            allSlotsBusy.countDown();
            try {
                releaseJudge.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                active.decrementAndGet();
            }
            return SAFE_VERDICT;
        });
        EscalationConfig config = EscalationConfig.builder()
                .timeoutMs(3_000)
                .cacheTtlMs(0)
                .maxCallsPerMinute(100)
                .maxConcurrency(maxConcurrency)
                .build();
        JudgeOrchestrator orchestrator = new JudgeOrchestrator(judge, config);
        ExecutorService pool = Executors.newFixedThreadPool(20);
        try {
            CountDownLatch start = new CountDownLatch(1);
            List<Future<JudgeEvaluation>> futures = new ArrayList<>();
            for (int i = 0; i < 20; i++) {
                int index = i;
                futures.add(pool.submit(() -> {
                    start.await();
                    return orchestrator.evaluate(StagePhase.INPUT, "text-" + index,
                            0.40, List.of(), RailContext.empty(), false);
                }));
            }
            start.countDown();
            assertThat(allSlotsBusy.await(5, TimeUnit.SECONDS))
                    .as("all configured judge slots entered concurrently")
                    .isTrue();
            releaseJudge.countDown();
            for (Future<JudgeEvaluation> future : futures) {
                JudgeEvaluation evaluation = future.get(10, TimeUnit.SECONDS);
                assertThat(evaluation.called()).isTrue();
                assertThat(evaluation.fallbackReason()).isNotEqualTo("busy");
                assertThat(evaluation.verdict()).isNotNull();
            }
            assertThat(maxActive.get()).isLessThanOrEqualTo(maxConcurrency);
        } finally {
            releaseJudge.countDown();
            pool.shutdownNow();
            orchestrator.close();
        }
    }

    @Test
    @DisplayName("orchestrator is closeable and rejects subsequent work without hanging")
    void orchestratorIsCloseable() {
        EscalationJudge judge = judge(false, request -> SAFE_VERDICT);
        JudgeOrchestrator orchestrator = new JudgeOrchestrator(judge,
                EscalationConfig.builder().cacheTtlMs(0).build());
        assertThat(orchestrator).isInstanceOf(AutoCloseable.class);
        orchestrator.close();
        JudgeEvaluation evaluation = orchestrator.evaluate(StagePhase.INPUT, "after-close",
                0.40, List.of(), RailContext.empty(), false);
        assertThat(evaluation.fallbackReason()).isEqualTo("busy");
    }

    @Test
    @DisplayName("a low-risk LLM verdict remains only an additional signal and never ALLOW")
    void verdictIsOnlyAnAdditionalSignal() {
        Signal patternSignal = Signal.builder("test-stage", "topic")
                .score(0.8).severity(Severity.HIGH).label("topic-related").build();
        EscalationJudge judge = judge(false, request -> SAFE_VERDICT);
        JudgeOrchestrator orchestrator = new JudgeOrchestrator(judge, EscalationConfig.defaults());

        JudgeEvaluation evaluation = orchestrator.evaluate(StagePhase.INPUT, "ambiguous text",
                0.40, List.of(patternSignal), RailContext.empty(), false);

        assertThat(evaluation.verdict()).isNotNull();
        assertThat(evaluation.signal()).isNotNull();
        assertThat(evaluation.signal().category()).isEqualTo("llm-judge");
        assertThat(evaluation.signal().source()).isEqualTo("test-judge");
        assertThat(evaluation.signal().score()).isEqualTo(0.05);
        assertThat(evaluation.signal().metadata())
                .containsEntry("judge.promptVersion", "llm-judge-v1")
                .containsEntry("judge.modelVersion", "test-model")
                .containsEntry("judge.rationale", "benign request");
        assertThat(evaluation.estimatedCostUsd()).isZero();
    }

    @Test
    @DisplayName("timeout produces configured fallback without hanging")
    void timeoutFallback() {
        CountDownLatch releaseJudge = new CountDownLatch(1);
        AtomicInteger calls = new AtomicInteger();
        EscalationJudge judge = judge(false, request -> {
            calls.incrementAndGet();
            try {
                releaseJudge.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return SAFE_VERDICT;
        });
        EscalationConfig config = EscalationConfig.builder()
                .timeoutMs(30)
                .fallback(JudgeFallback.REVIEW)
                .build();
        JudgeOrchestrator orchestrator = new JudgeOrchestrator(judge, config);
        try {
            JudgeEvaluation evaluation = orchestrator.evaluate(StagePhase.INPUT, "slow text",
                    0.40, List.of(), RailContext.empty(), false);

            assertThat(evaluation.escalated()).isTrue();
            assertThat(evaluation.fallback()).isTrue();
            assertThat(evaluation.fallbackReason()).isEqualTo("timeout");
            assertThat(evaluation.called()).isTrue();
            assertThat(evaluation.signal()).isNotNull();
            assertThat(evaluation.signal().labels()).contains("judge.fallback");
            assertThat(evaluation.signal().metadata())
                    .containsEntry(JudgeOrchestrator.FALLBACK_REASON_KEY, "timeout");
            assertThat(calls).hasValue(1);
        } finally {
            releaseJudge.countDown();
            orchestrator.close();
        }
    }

    @Test
    @DisplayName("provider refusal and malformed judge output apply fallback")
    void providerFailureFallbacks() {
        EscalationJudge refusing = judge(false, request -> {
            throw new JudgeException("provider-refusal", "refused");
        });
        EscalationJudge malformed = judge(false, request -> {
            throw new JudgeException("invalid-response", "malformed JSON");
        });
        JudgeOrchestrator refuseOrchestrator = new JudgeOrchestrator(refusing,
                EscalationConfig.builder().fallback(JudgeFallback.BLOCK).build());
        JudgeOrchestrator malformedOrchestrator = new JudgeOrchestrator(malformed,
                EscalationConfig.builder().fallback(JudgeFallback.IGNORE).build());

        JudgeEvaluation refused = refuseOrchestrator.evaluate(StagePhase.INPUT, "text", 0.40,
                List.of(), RailContext.empty(), false);
        JudgeEvaluation badJson = malformedOrchestrator.evaluate(StagePhase.INPUT, "text", 0.40,
                List.of(), RailContext.empty(), false);

        assertThat(refused.fallbackReason()).isEqualTo("provider-refusal");
        assertThat(refused.signal()).isNotNull();
        assertThat(refused.signal().labels()).contains(Signal.HARD_DENY_LABEL, "judge.fallback");
        assertThat(badJson.fallbackReason()).isEqualTo("invalid-response");
        assertThat(badJson.signal()).isNull();
    }

    @Test
    @DisplayName("circuit breaker opens after repeated failures and skips provider calls")
    void circuitBreaker() {
        AtomicInteger calls = new AtomicInteger();
        EscalationJudge judge = judge(false, request -> {
            calls.incrementAndGet();
            throw new JudgeException("provider-error", "boom");
        });
        EscalationConfig config = EscalationConfig.builder()
                .cacheTtlMs(0)
                .failureThreshold(2)
                .cooldownMs(60_000)
                .build();
        JudgeOrchestrator orchestrator = new JudgeOrchestrator(judge, config);

        JudgeEvaluation first = orchestrator.evaluate(StagePhase.INPUT, "one", 0.40,
                List.of(), RailContext.empty(), false);
        JudgeEvaluation second = orchestrator.evaluate(StagePhase.INPUT, "two", 0.40,
                List.of(), RailContext.empty(), false);
        JudgeEvaluation third = orchestrator.evaluate(StagePhase.INPUT, "three", 0.40,
                List.of(), RailContext.empty(), false);

        assertThat(first.fallbackReason()).isEqualTo("provider-error");
        assertThat(second.fallbackReason()).isEqualTo("provider-error");
        assertThat(third.fallbackReason()).isEqualTo("circuit-open");
        assertThat(third.fallback()).isTrue();
        assertThat(calls).hasValue(2);
    }

    @Test
    @DisplayName("results are cached by bounded hash key")
    void cacheHitAvoidsSecondCall() {
        AtomicInteger calls = new AtomicInteger();
        EscalationJudge judge = judge(false, request -> {
            calls.incrementAndGet();
            return SAFE_VERDICT;
        });
        EscalationConfig config = EscalationConfig.builder()
                .cacheMaxEntries(4)
                .cacheTtlMs(60_000)
                .build();
        JudgeOrchestrator orchestrator = new JudgeOrchestrator(judge, config);

        JudgeEvaluation first = orchestrator.evaluate(StagePhase.INPUT, "same", 0.40,
                List.of(), RailContext.empty(), false);
        JudgeEvaluation second = orchestrator.evaluate(StagePhase.INPUT, "same", 0.40,
                List.of(), RailContext.empty(), false);

        assertThat(first.called()).isTrue();
        assertThat(first.cacheHit()).isFalse();
        assertThat(second.called()).isFalse();
        assertThat(second.cacheHit()).isTrue();
        assertThat(second.fallbackReason()).isEqualTo("cache-hit");
        assertThat(second.signal()).isNotNull();
        assertThat(calls).hasValue(1);
    }

    @Test
    @DisplayName("rate limit bounds judge frequency")
    void rateLimit() {
        AtomicInteger calls = new AtomicInteger();
        EscalationJudge judge = judge(false, request -> {
            calls.incrementAndGet();
            return SAFE_VERDICT;
        });
        EscalationConfig config = EscalationConfig.builder()
                .cacheTtlMs(0)
                .maxCallsPerMinute(1)
                .build();
        JudgeOrchestrator orchestrator = new JudgeOrchestrator(judge, config);

        JudgeEvaluation first = orchestrator.evaluate(StagePhase.INPUT, "one", 0.40,
                List.of(), RailContext.empty(), false);
        JudgeEvaluation second = orchestrator.evaluate(StagePhase.INPUT, "two", 0.40,
                List.of(), RailContext.empty(), false);

        assertThat(first.called()).isTrue();
        assertThat(second.fallbackReason()).isEqualTo("rate-limited");
        assertThat(calls).hasValue(1);
    }

    @Test
    @DisplayName("external providers require opt-in and receive redacted minimized input")
    void externalProviderOptInAndRedaction() {
        AtomicInteger calls = new AtomicInteger();
        List<JudgeRequest> captured = new java.util.ArrayList<>();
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
                calls.incrementAndGet();
                captured.add(request);
                return SAFE_VERDICT;
            }
        };
        String text = "Email me at user@example.com or use card 4111 1111 1111 1111";

        JudgeOrchestrator denied = new JudgeOrchestrator(external, EscalationConfig.builder()
                .cacheTtlMs(0).allowExternalProvider(false).build());
        JudgeEvaluation blockedCall = denied.evaluate(StagePhase.INPUT, text, 0.40,
                List.of(), RailContext.empty(), false);

        assertThat(blockedCall.fallbackReason()).isEqualTo("external-provider-disabled");
        assertThat(calls).hasValue(0);

        JudgeOrchestrator allowed = new JudgeOrchestrator(external, EscalationConfig.builder()
                .cacheTtlMs(0).allowExternalProvider(true).maxInputChars(200).build());
        RailContext context = RailContext.builder()
                .conversationContext(io.jguardrails.context.ConversationContext.builder()
                        .message(new io.jguardrails.context.ConversationMessage(
                                "m1", io.jguardrails.context.MessageRole.USER,
                                "context email context@example.org",
                                io.jguardrails.context.TrustLevel.UNTRUSTED, "chat", null))
                        .build())
                .build();
        JudgeEvaluation result = allowed.evaluate(StagePhase.INPUT,
                text + " " + "x".repeat(500), 0.40, List.of(), context, false);

        assertThat(result.called()).isTrue();
        assertThat(calls).hasValue(1);
        assertThat(captured).hasSize(1);
        assertThat(captured.get(0).text())
                .doesNotContain("user@example.com")
                .doesNotContain("4111 1111 1111 1111")
                .contains("[EMAIL REDACTED]")
                .contains("[CARD REDACTED]")
                .hasSizeLessThanOrEqualTo(200);
        assertThat(captured.get(0).contextExcerpt())
                .doesNotContain("context@example.org")
                .hasSizeLessThanOrEqualTo(1000);
    }

    private static EscalationJudge judge(boolean external,
                                         Function<JudgeRequest, JudgeVerdict> function) {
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
                return function.apply(request);
            }
        };
    }
}
