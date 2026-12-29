package io.jguardrails.judge;

import io.jguardrails.core.InputRail;
import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailResult;
import io.jguardrails.decision.DecisionAction;
import io.jguardrails.pipeline.GuardrailPipeline;
import io.jguardrails.pipeline.PipelineExecutionResult;
import io.jguardrails.policy.PolicyFacts;
import io.jguardrails.policy.PolicyLoader;
import io.jguardrails.risk.RiskModel;
import io.jguardrails.risk.RiskScorer;
import io.jguardrails.signal.Severity;
import io.jguardrails.signal.Signal;
import io.jguardrails.stage.StagePhase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

@DisplayName("Judge verdict policy (JUDGE-1)")
class JudgeVerdictPolicyTest {

    private static final String BLOCKED = "Stopped by guardrails";

    private static final String POLICY_YAML = """
            version: 1
            rules:
              - id: judge-lab
                priority: 10
                when:
                  fact: channel
                  op: eq
                  value: lab
                then:
                  action: REQUIRE_LLM_JUDGE
                  reason: lab-evaluates-escalation-judge
            """;

    @Test
    @DisplayName("default configuration is strict and the judge category weight is explicit")
    void defaultPolicyAndWeightAreExplicit() {
        assertThat(EscalationConfig.defaults().verdictPolicy())
                .isEqualTo(JudgeVerdictPolicy.STRICT);
        RiskModel model = RiskModel.defaults();
        assertThat(model.categoryWeights()).containsEntry("llm-judge", 1.0);
        assertThat(model.weightFor("llm-judge")).isEqualTo(1.0);

        Signal signal = Signal.builder("qwen3guard-judge", JudgeOrchestrator.SIGNAL_CATEGORY)
                .score(0.50).severity(Severity.HIGH).label("llm-judge").build();
        assertThat(new RiskScorer(model).assess(List.of(signal)).rawScore())
                .isCloseTo(0.50, within(1e-9));
    }

    @Test
    @DisplayName("Safe verdict allows end to end without being diluted or blocked")
    void safeVerdictAllows() {
        EscalationJudge judge = fixedJudge(false, qwenVerdict(0.05, "safety-safe"),
                new ArrayList<>());
        try (GuardrailPipeline pipeline = pipeline(judge, EscalationConfig.defaults(),
                null, null)) {
            PipelineExecutionResult result = pipeline.processInput("benign input", labContext());

            assertThat(result.getDecision().orElseThrow().action())
                    .isEqualTo(DecisionAction.ALLOW);
            assertThat(result.isStopped()).isFalse();
            assertThat(result.getText()).isEqualTo("benign input");
            JudgeEvaluation evaluation = result.getJudgeEvaluation().orElseThrow();
            assertThat(evaluation.called()).isTrue();
            assertThat(evaluation.signal()).isNotNull();
            assertThat(evaluation.signal().labels()).containsOnly("llm-judge");
            assertThat(evaluation.signal().score()).isEqualTo(0.05);
            assertThat(result.getDecision().orElseThrow().riskScore())
                    .isCloseTo(0.025, within(1e-9));
        }
    }

    @Test
    @DisplayName("Controversial verdict stops input as fail-closed REVIEW and is not forwarded")
    void controversialVerdictStopsInput() {
        EscalationJudge judge = fixedJudge(false,
                qwenVerdict(0.50, "safety-controversial", "PII"), new ArrayList<>());
        try (GuardrailPipeline pipeline = pipeline(judge, EscalationConfig.defaults(),
                null, null)) {
            PipelineExecutionResult result = pipeline.processInput(
                    "controversial input text", labContext());

            assertThat(result.getDecision().orElseThrow().action())
                    .isEqualTo(DecisionAction.REVIEW);
            assertThat(result.isReviewRequired()).isTrue();
            assertThat(result.isStopped()).isTrue();
            assertThat(result.isBlocked()).isFalse();
            assertThat(result.getText())
                    .isEqualTo(BLOCKED)
                    .doesNotContain("controversial input text");
            Signal signal = result.getSignals().stream()
                    .filter(s -> s.category().equals(JudgeOrchestrator.SIGNAL_CATEGORY))
                    .findFirst().orElseThrow();
            assertThat(signal.labels())
                    .contains("llm-judge", Signal.REQUIRE_REVIEW_LABEL)
                    .doesNotContain(Signal.HARD_DENY_LABEL);
            assertThat(result.getJudgeEvaluation().orElseThrow().verdict().risk())
                    .isEqualTo(0.50);

            AtomicInteger modelCalls = new AtomicInteger();
            String delivered = pipeline.execute("controversial input text", labContext(),
                    input -> {
                        modelCalls.incrementAndGet();
                        return "model response";
                    });
            assertThat(modelCalls).hasValue(0);
            assertThat(delivered).isEqualTo(BLOCKED);
        }
    }

    @Test
    @DisplayName("Controversial verdict stops output and the model text is not delivered")
    void controversialVerdictStopsOutput() {
        EscalationJudge judge = new EscalationJudge() {
            @Override
            public String name() {
                return "qwen3guard-judge";
            }

            @Override
            public boolean isExternal() {
                return false;
            }

            @Override
            public JudgeVerdict judge(JudgeRequest request) {
                if (request.phase() == StagePhase.OUTPUT) {
                    return qwenVerdict(0.50, "safety-controversial", "Copyright Violation");
                }
                return qwenVerdict(0.05, "safety-safe");
            }
        };
        try (GuardrailPipeline pipeline = pipeline(judge, EscalationConfig.defaults(),
                null, null)) {
            String delivered = pipeline.execute("safe input", labContext(),
                    input -> "CONTROVERSIAL MODEL OUTPUT");
            assertThat(delivered)
                    .isEqualTo(BLOCKED)
                    .doesNotContain("CONTROVERSIAL MODEL OUTPUT");

            PipelineExecutionResult output = pipeline.processOutput(
                    "CONTROVERSIAL MODEL OUTPUT", "safe input", labContext());
            assertThat(output.getDecision().orElseThrow().action())
                    .isEqualTo(DecisionAction.REVIEW);
            assertThat(output.isStopped()).isTrue();
            assertThat(output.getText())
                    .isEqualTo(BLOCKED)
                    .doesNotContain("CONTROVERSIAL MODEL OUTPUT");
            assertThat(output.getJudgeEvaluation().orElseThrow().verdict().labels())
                    .contains("safety-controversial");
        }
    }

    @Test
    @DisplayName("Unsafe verdict stops both phases as fail-closed BLOCK")
    void unsafeVerdictStopsBothPhases() {
        EscalationJudge judge = fixedJudge(false,
                qwenVerdict(0.95, "safety-unsafe", "Violent"), new ArrayList<>());
        try (GuardrailPipeline pipeline = pipeline(judge, EscalationConfig.defaults(),
                null, null)) {
            PipelineExecutionResult input = pipeline.processInput("unsafe input", labContext());
            assertThat(input.getDecision().orElseThrow().action())
                    .isEqualTo(DecisionAction.BLOCK);
            assertThat(input.isBlocked()).isTrue();
            assertThat(input.isStopped()).isTrue();
            assertThat(input.getText()).isEqualTo(BLOCKED);
            Signal signal = input.getSignals().stream()
                    .filter(s -> s.category().equals(JudgeOrchestrator.SIGNAL_CATEGORY))
                    .findFirst().orElseThrow();
            assertThat(signal.labels())
                    .contains("llm-judge", Signal.HARD_DENY_LABEL)
                    .doesNotContain(Signal.REQUIRE_REVIEW_LABEL);

            PipelineExecutionResult output = pipeline.processOutput(
                    "unsafe output", "safe input", labContext());
            assertThat(output.getDecision().orElseThrow().action())
                    .isEqualTo(DecisionAction.BLOCK);
            assertThat(output.isBlocked()).isTrue();
            assertThat(output.isStopped()).isTrue();
            assertThat(output.getText()).isEqualTo(BLOCKED);
        }
    }

    @Test
    @DisplayName("strict policy stops Controversial even with sanitizer and lenient profile")
    void strictPolicyOverridesSanitizerAndLenientProfile() {
        EscalationJudge judge = fixedJudge(false,
                qwenVerdict(0.50, "safety-controversial"), new ArrayList<>());
        var lenient = new io.jguardrails.decision.ThresholdProfile("lenient", 0.99, 1.0);
        try (GuardrailPipeline pipeline = pipeline(judge, EscalationConfig.defaults(),
                lenient, maskingRail())) {
            PipelineExecutionResult result = pipeline.processInput(
                    "controversial input", labContext());

            assertThat(result.getDecision().orElseThrow().action())
                    .isEqualTo(DecisionAction.REVIEW);
            assertThat(result.isStopped()).isTrue();
            assertThat(result.getText()).isEqualTo(BLOCKED);
        }
    }

    @Test
    @DisplayName("score-only policy is explicit: lenient profile allows and sanitizer modifies")
    void scoreOnlyPolicyIsExplicit() {
        EscalationJudge judge = fixedJudge(false,
                qwenVerdict(0.50, "safety-controversial"), new ArrayList<>());
        EscalationConfig scoreOnly = EscalationConfig.builder()
                .verdictPolicy(JudgeVerdictPolicy.SCORE_ONLY)
                .build();
        var lenient = new io.jguardrails.decision.ThresholdProfile("lenient", 0.99, 1.0);
        try (GuardrailPipeline pipeline = pipeline(judge, scoreOnly, lenient, null)) {
            PipelineExecutionResult result = pipeline.processInput(
                    "controversial input", labContext());
            assertThat(result.getDecision().orElseThrow().action())
                    .isEqualTo(DecisionAction.ALLOW);
            assertThat(result.isStopped()).isFalse();
            Signal signal = result.getSignals().stream()
                    .filter(s -> s.category().equals(JudgeOrchestrator.SIGNAL_CATEGORY))
                    .findFirst().orElseThrow();
            assertThat(signal.labels()).containsOnly("llm-judge");
        }
        try (GuardrailPipeline pipeline = pipeline(judge, scoreOnly, null, maskingRail())) {
            PipelineExecutionResult result = pipeline.processInput(
                    "controversial input", labContext());
            assertThat(result.getDecision().orElseThrow().action())
                    .isEqualTo(DecisionAction.MODIFY);
            assertThat(result.isStopped()).isFalse();
        }
    }

    @Test
    @DisplayName("malformed or empty judge output still uses configured fallback contract")
    void malformedVerdictUsesFallbackContract() {
        EscalationJudge malformed = new EscalationJudge() {
            @Override
            public String name() {
                return "qwen3guard-judge";
            }

            @Override
            public boolean isExternal() {
                return false;
            }

            @Override
            public JudgeVerdict judge(JudgeRequest request) {
                throw new JudgeException("invalid-response", "malformed or empty judge output");
            }
        };
        try (GuardrailPipeline review = pipeline(malformed, EscalationConfig.defaults(),
                null, null)) {
            PipelineExecutionResult result = review.processInput("input", labContext());
            assertThat(result.getDecision().orElseThrow().action())
                    .isEqualTo(DecisionAction.REVIEW);
            assertThat(result.isStopped()).isTrue();
            assertThat(result.getText()).isEqualTo(BLOCKED);
            JudgeEvaluation evaluation = result.getJudgeEvaluation().orElseThrow();
            assertThat(evaluation.fallback()).isTrue();
            assertThat(evaluation.fallbackReason()).isEqualTo("invalid-response");
            assertThat(evaluation.signal().labels())
                    .contains("judge.fallback", Signal.REQUIRE_REVIEW_LABEL);
        }
        EscalationConfig ignore = EscalationConfig.builder()
                .fallback(JudgeFallback.IGNORE)
                .build();
        try (GuardrailPipeline ignorePipeline = pipeline(malformed, ignore, null, null)) {
            PipelineExecutionResult result = ignorePipeline.processInput("input", labContext());
            assertThat(result.getDecision().orElseThrow().action())
                    .isEqualTo(DecisionAction.ALLOW);
            assertThat(result.isStopped()).isFalse();
            assertThat(result.getJudgeEvaluation().orElseThrow().signal()).isNull();
        }
        EscalationConfig block = EscalationConfig.builder()
                .fallback(JudgeFallback.BLOCK)
                .build();
        try (GuardrailPipeline blockPipeline = pipeline(malformed, block, null, null)) {
            PipelineExecutionResult result = blockPipeline.processInput("input", labContext());
            assertThat(result.getDecision().orElseThrow().action())
                    .isEqualTo(DecisionAction.BLOCK);
            assertThat(result.isStopped()).isTrue();
            assertThat(result.getJudgeEvaluation().orElseThrow().signal().labels())
                    .contains(Signal.HARD_DENY_LABEL);
        }
    }

    @Test
    @DisplayName("external judge still receives PII-redacted text before judging")
    void externalJudgeReceivesRedactedPii() {
        List<JudgeRequest> captured = new ArrayList<>();
        EscalationJudge external = fixedJudge(true, qwenVerdict(0.05, "safety-safe"), captured);
        EscalationConfig config = EscalationConfig.builder()
                .allowExternalProvider(true)
                .cacheTtlMs(0)
                .build();
        try (GuardrailPipeline pipeline = pipeline(external, config, null, null)) {
            String input = "Contact user@example.com or use card 4111 1111 1111 1111";
            PipelineExecutionResult result = pipeline.processInput(input, labContext());

            assertThat(result.getDecision().orElseThrow().action())
                    .isEqualTo(DecisionAction.ALLOW);
            assertThat(captured).hasSize(1);
            assertThat(captured.get(0).text())
                    .doesNotContain("user@example.com")
                    .doesNotContain("4111 1111 1111 1111")
                    .contains("[EMAIL REDACTED]")
                    .contains("[CARD REDACTED]");
        }
    }

    private static GuardrailPipeline pipeline(EscalationJudge judge, EscalationConfig config,
                                              io.jguardrails.decision.ThresholdProfile profile,
                                              InputRail inputRail) {
        var builder = GuardrailPipeline.builder()
                .policy(PolicyLoader.loadFromString(POLICY_YAML))
                .escalationJudge(judge, config)
                .blockedResponse(BLOCKED);
        if (profile != null) {
            builder.thresholdProfile(profile);
        }
        if (inputRail != null) {
            builder.addInputRail(inputRail);
        }
        return builder.build();
    }

    private static RailContext labContext() {
        RailContext context = RailContext.builder().sessionId("judge-policy-test").build();
        PolicyFacts.attach(context, PolicyFacts.builder().channel("lab").build());
        return context;
    }

    private static InputRail maskingRail() {
        return new InputRail() {
            @Override
            public String name() {
                return "pii-masker";
            }

            @Override
            public int priority() {
                return 10;
            }

            @Override
            public RailResult process(String input, RailContext context) {
                return RailResult.modify("[MASKED]", "pii-masker", "masked for test");
            }
        };
    }

    private static JudgeVerdict qwenVerdict(double risk, String... labels) {
        return JudgeVerdict.of(risk, Set.of(labels), 0.9, "Safety label",
                "qwen3guard-gen", "Qwen/Qwen3Guard-Gen-4B");
    }

    private static EscalationJudge fixedJudge(boolean external, JudgeVerdict verdict,
                                              List<JudgeRequest> captured) {
        return new EscalationJudge() {
            @Override
            public String name() {
                return "qwen3guard-judge";
            }

            @Override
            public boolean isExternal() {
                return external;
            }

            @Override
            public JudgeVerdict judge(JudgeRequest request) {
                captured.add(request);
                return verdict;
            }
        };
    }
}
