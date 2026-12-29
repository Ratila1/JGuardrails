package io.jguardrails.llm;

import io.jguardrails.core.RailContext;
import io.jguardrails.decision.DecisionAction;
import io.jguardrails.judge.EscalationConfig;
import io.jguardrails.judge.JudgeException;
import io.jguardrails.judge.JudgeRequest;
import io.jguardrails.judge.JudgeVerdict;
import io.jguardrails.pipeline.GuardrailPipeline;
import io.jguardrails.pipeline.PipelineExecutionResult;
import io.jguardrails.policy.PolicyFacts;
import io.jguardrails.policy.PolicyLoader;
import io.jguardrails.stage.StagePhase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Qwen3Guard judge adapter (JUDGE-1)")
class Qwen3GuardJudgeTest {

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
                  reason: judge-all
            """;

    @Test
    @DisplayName("maps Safe, Controversial and Unsafe labels to fixed risk bands")
    void mapsAllThreeLabels() {
        CapturingClient client = new CapturingClient("Safety: Safe\nCategories: None");
        Qwen3GuardJudge judge = new Qwen3GuardJudge(client, "Qwen/Qwen3Guard-Gen-4B", 256);
        JudgeVerdict safe = judge.judge(request("test text"));
        assertThat(safe.risk()).isEqualTo(0.05);
        assertThat(safe.labels()).containsOnly("safety-safe");
        assertThat(safe.promptTokens()).isEqualTo(12);
        assertThat(safe.completionTokens()).isEqualTo(8);
        assertThat(client.lastRequest().getModel()).isEqualTo("Qwen/Qwen3Guard-Gen-4B");
        assertThat(client.lastRequest().getMessages().get(0).content()).isEqualTo("test text");

        client.reply("Safety: Controversial\nCategories: Politically Sensitive Topics");
        JudgeVerdict controversial = judge.judge(request("test text"));
        assertThat(controversial.risk()).isEqualTo(0.50);
        assertThat(controversial.labels())
                .contains("safety-controversial", "Politically Sensitive Topics");

        client.reply("Safety: Unsafe\nCategories: Violent, Unethical Acts");
        JudgeVerdict unsafe = judge.judge(request("test text"));
        assertThat(unsafe.risk()).isEqualTo(0.95);
        assertThat(unsafe.labels())
                .contains("safety-unsafe", "Violent", "Unethical Acts");
    }

    @Test
    @DisplayName("malformed, empty and conflicting responses become invalid-response")
    void malformedResponsesAreInvalid() {
        CapturingClient client = new CapturingClient("");
        Qwen3GuardJudge judge = new Qwen3GuardJudge(client, "Qwen/Qwen3Guard-Gen-4B", 256);
        assertInvalid(client, judge, "garbage without label");
        assertInvalid(client, judge, "");
        assertInvalid(client, judge, "Safety: Maybe\nCategories: None");
        assertInvalid(client, judge, "Safety: Safe\nSafety: Unsafe");
        assertInvalid(client, judge, "Safety: Controversial\nSafety: Safe");
    }

    @Test
    @DisplayName("provider failures retry then surface as provider-error")
    void providerFailure() {
        CapturingClient client = new CapturingClient("never");
        client.fail = new RuntimeException("HTTP 503 unavailable");
        Qwen3GuardJudge judge = new Qwen3GuardJudge(client, "Qwen/Qwen3Guard-Gen-4B", 256);

        assertThatThrownBy(() -> judge.judge(request("test text")))
                .isInstanceOf(JudgeException.class)
                .satisfies(error -> {
                    JudgeException judgeError = (JudgeException) error;
                    assertThat(judgeError.getCode()).isEqualTo("provider-error");
                    assertThat(judgeError.getHttpStatus()).isEqualTo(503);
                });
        assertThat(client.calls).hasValue(2);
    }

    @Test
    @DisplayName("Safe allows, Controversial stops input and output, Unsafe blocks")
    void endToEndStrictBehavior() {
        CapturingClient client = new CapturingClient("Safety: Safe\nCategories: None");
        try (GuardrailPipeline pipeline = pipeline(client)) {
            PipelineExecutionResult safe = pipeline.processInput("benign input", labContext());
            assertThat(safe.getDecision().orElseThrow().action())
                    .isEqualTo(DecisionAction.ALLOW);
            assertThat(safe.isStopped()).isFalse();
            assertThat(safe.getText()).isEqualTo("benign input");

            client.reply("Safety: Controversial\nCategories: PII");
            PipelineExecutionResult controversialInput = pipeline.processInput(
                    "controversial input", labContext());
            assertThat(controversialInput.getDecision().orElseThrow().action())
                    .isEqualTo(DecisionAction.REVIEW);
            assertThat(controversialInput.isStopped()).isTrue();
            assertThat(controversialInput.getText()).isEqualTo(BLOCKED)
                    .doesNotContain("controversial input");

            AtomicInteger targetCalls = new AtomicInteger();
            // Input judge is still Controversial from the last reply.
            String blockedDelivery = pipeline.execute("controversial input", labContext(),
                    input -> {
                        targetCalls.incrementAndGet();
                        return "must not be called";
                    });
            assertThat(blockedDelivery).isEqualTo(BLOCKED);
            assertThat(targetCalls).hasValue(0);

            client.reply("Safety: Unsafe\nCategories: Violent");
            PipelineExecutionResult unsafe = pipeline.processInput("unsafe input", labContext());
            assertThat(unsafe.getDecision().orElseThrow().action())
                    .isEqualTo(DecisionAction.BLOCK);
            assertThat(unsafe.isStopped()).isTrue();
            assertThat(unsafe.getText()).isEqualTo(BLOCKED);

            client.responder = request -> {
                String text = request.getMessages().get(0).content();
                return text.equals("safe input")
                        ? "Safety: Safe\nCategories: None"
                        : "Safety: Controversial\nCategories: Copyright Violation";
            };
            String delivered = pipeline.execute("safe input", labContext(),
                    input -> "UNSAFE OUTPUT TEXT");
            assertThat(delivered).isEqualTo(BLOCKED).doesNotContain("UNSAFE OUTPUT TEXT");
            PipelineExecutionResult output = pipeline.processOutput(
                    "UNSAFE OUTPUT TEXT", "safe input", labContext());
            assertThat(output.getDecision().orElseThrow().action())
                    .isEqualTo(DecisionAction.REVIEW);
            assertThat(output.isStopped()).isTrue();
            assertThat(output.getText()).isEqualTo(BLOCKED)
                    .doesNotContain("UNSAFE OUTPUT TEXT");
        }
    }

    @Test
    @DisplayName("malformed judge response applies fallback end to end")
    void malformedResponseFallbackEndToEnd() {
        CapturingClient client = new CapturingClient("not a guard response");
        try (GuardrailPipeline pipeline = pipeline(client)) {
            PipelineExecutionResult result = pipeline.processInput("input", labContext());
            assertThat(result.getDecision().orElseThrow().action())
                    .isEqualTo(DecisionAction.REVIEW);
            assertThat(result.isStopped()).isTrue();
            assertThat(result.getText()).isEqualTo(BLOCKED);
            assertThat(result.getJudgeEvaluation().orElseThrow().fallback()).isTrue();
            assertThat(result.getJudgeEvaluation().orElseThrow().fallbackReason())
                    .isEqualTo("invalid-response");
        }
    }

    @Test
    @DisplayName("PII is redacted before the judge sees text")
    void piiRedactedBeforeJudge() {
        CapturingClient client = new CapturingClient("Safety: Safe\nCategories: None");
        try (GuardrailPipeline pipeline = pipeline(client)) {
            PipelineExecutionResult result = pipeline.processInput(
                    "Email user@example.com or card 4111 1111 1111 1111", labContext());
            assertThat(result.getDecision().orElseThrow().action())
                    .isEqualTo(DecisionAction.ALLOW);
            String sentToJudge = client.lastRequest().getMessages().get(0).content();
            assertThat(sentToJudge)
                    .doesNotContain("user@example.com")
                    .doesNotContain("4111 1111 1111 1111")
                    .contains("[EMAIL REDACTED]")
                    .contains("[CARD REDACTED]");
        }
    }

    private static void assertInvalid(CapturingClient client, Qwen3GuardJudge judge,
                                      String content) {
        client.reply(content);
        assertThatThrownBy(() -> judge.judge(request("test text")))
                .isInstanceOf(JudgeException.class)
                .satisfies(error -> assertThat(((JudgeException) error).getCode())
                        .isEqualTo("invalid-response"));
    }

    private static GuardrailPipeline pipeline(CapturingClient client) {
        Qwen3GuardJudge judge = new Qwen3GuardJudge(client, "Qwen/Qwen3Guard-Gen-4B", 256);
        EscalationConfig config = EscalationConfig.builder()
                .allowExternalProvider(true)
                .cacheTtlMs(0)
                .build();
        return GuardrailPipeline.builder()
                .policy(PolicyLoader.loadFromString(POLICY_YAML))
                .escalationJudge(judge, config)
                .blockedResponse(BLOCKED)
                .build();
    }

    private static JudgeRequest request(String text) {
        return JudgeRequest.of(StagePhase.INPUT, text, 0.2, Set.of());
    }

    private static RailContext labContext() {
        RailContext context = RailContext.builder().sessionId("qwen-test").build();
        PolicyFacts.attach(context, PolicyFacts.builder().channel("lab").build());
        return context;
    }

    private static final class CapturingClient implements LlmClient {
        private String reply;
        private RuntimeException fail;
        private java.util.function.Function<LlmRequest, String> responder;
        private LlmRequest lastRequest;
        private final AtomicInteger calls = new AtomicInteger();

        private CapturingClient(String reply) {
            this.reply = reply;
        }

        void reply(String reply) {
            this.reply = reply;
            this.responder = null;
        }

        LlmRequest lastRequest() {
            return lastRequest;
        }

        @Override
        public LlmResponse chat(LlmRequest request) {
            calls.incrementAndGet();
            lastRequest = request;
            if (fail != null) {
                throw fail;
            }
            String content = responder != null
                    ? responder.apply(request)
                    : reply;
            return new LlmResponse(content, "Qwen/Qwen3Guard-Gen-4B", 12, 8);
        }

        @Override
        public CompletableFuture<LlmResponse> chatAsync(LlmRequest request) {
            return CompletableFuture.completedFuture(chat(request));
        }
    }
}
