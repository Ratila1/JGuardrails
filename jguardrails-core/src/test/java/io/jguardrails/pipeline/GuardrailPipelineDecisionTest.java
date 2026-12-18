package io.jguardrails.pipeline;

import io.jguardrails.audit.AuditEntry;
import io.jguardrails.audit.InMemoryAuditLogger;
import io.jguardrails.core.InputRail;
import io.jguardrails.core.OutputRail;
import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailResult;
import io.jguardrails.decision.Decision;
import io.jguardrails.decision.DecisionAction;
import io.jguardrails.decision.ThresholdProfiles;
import io.jguardrails.metrics.DefaultMetrics;
import io.jguardrails.risk.RiskModel;
import io.jguardrails.signal.Severity;
import io.jguardrails.signal.Signal;
import io.jguardrails.stage.GuardrailStage;
import io.jguardrails.stage.StageInput;
import io.jguardrails.stage.StageResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("GuardrailPipeline — M4 risk and decision engine")
class GuardrailPipelineDecisionTest {

    private static final RiskModel CUSTOM_MODEL = RiskModel.builder()
            .weight("custom", 1.0)
            .severityFactor(Severity.HIGH, 1.0)
            .build();

    @Test
    @DisplayName("legacy PASS maps to ALLOW")
    void legacyPassMapsToAllow() {
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputRail(passRail("pass"))
                .build();

        PipelineExecutionResult result = pipeline.processInput("hello", RailContext.empty());

        assertThat(result.getDecision()).isPresent();
        Decision decision = result.getDecision().orElseThrow();
        assertThat(decision.action()).isEqualTo(DecisionAction.ALLOW);
        assertThat(decision.riskScore()).isZero();
        assertThat(result.isBlocked()).isFalse();
        assertThat(result.isStopped()).isFalse();
    }

    @Test
    @DisplayName("legacy BLOCK maps to BLOCK with a hard-deny signal")
    void legacyBlockMapsToBlock() {
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputRail(blockRail("blocker"))
                .build();

        PipelineExecutionResult result = pipeline.processInput("bad", RailContext.empty());

        assertThat(result.isBlocked()).isTrue();
        assertThat(result.isStopped()).isTrue();
        Decision decision = result.getDecision().orElseThrow();
        assertThat(decision.action()).isEqualTo(DecisionAction.BLOCK);
        assertThat(decision.explanation()).contains("hard-deny");
        assertThat(decision.riskScore()).isGreaterThan(0.0);
        assertThat(decision.risk().hardDeny()).isTrue();
        assertThat(decision.risk().contributions()).isNotEmpty();
    }

    @Test
    @DisplayName("legacy MODIFY maps to MODIFY")
    void legacyModifyMapsToModify() {
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputRail(modifyRail("masker", "masked"))
                .build();

        PipelineExecutionResult result = pipeline.processInput("secret", RailContext.empty());

        Decision decision = result.getDecision().orElseThrow();
        assertThat(decision.action()).isEqualTo(DecisionAction.MODIFY);
        assertThat(decision.risk().sanitizer()).isTrue();
        assertThat(result.getText()).isEqualTo("masked");
        assertThat(result.isBlocked()).isFalse();
        assertThat(result.isStopped()).isFalse();
    }

    @Test
    @DisplayName("a soft stage signal in the review band stops with REVIEW")
    void softSignalInReviewBand() {
        DefaultMetrics metrics = new DefaultMetrics();
        InMemoryAuditLogger audit = new InMemoryAuditLogger();
        GuardrailStage stage = stage("soft-stage", 10,
                (input, context) -> StageResult.of(List.of(softSignal("soft-stage", 0.5))));
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputStage(stage)
                .riskModel(CUSTOM_MODEL)
                .thresholdProfile(ThresholdProfiles.balanced())
                .metrics(metrics)
                .auditLogger(audit)
                .blockedResponse("Stopped for review")
                .build();

        PipelineExecutionResult result = pipeline.processInput("text", RailContext.empty());

        assertThat(result.isBlocked()).isFalse();
        assertThat(result.isReviewRequired()).isTrue();
        assertThat(result.isStopped()).isTrue();
        assertThat(result.getText()).isEqualTo("Stopped for review");
        assertThat(result.getBlockingResult()).isEmpty();
        Decision decision = result.getDecision().orElseThrow();
        assertThat(decision.action()).isEqualTo(DecisionAction.REVIEW);
        assertThat(decision.reasons()).anyMatch(reason -> reason.contains("0.5-0.6"));
        assertThat(metrics.getSnapshot().totalReviews()).isEqualTo(1);
        assertThat(metrics.getSnapshot().reviewsByRail()).containsEntry("soft-stage", 1L);
        assertThat(metrics.getSnapshot().decisions())
                .containsEntry("REVIEW|balanced|0.5-0.6", 1L);
        assertThat(metrics.getSnapshot().riskScoreBuckets()).containsEntry("0.5-0.6", 1L);
        assertThat(audit.getEntries(AuditEntry.Type.REVIEW)).hasSize(1);
    }

    @Test
    @DisplayName("a soft stage signal above the block threshold blocks")
    void softSignalAboveBlockThreshold() {
        DefaultMetrics metrics = new DefaultMetrics();
        GuardrailStage stage = stage("block-stage", 10,
                (input, context) -> StageResult.of(List.of(softSignal("block-stage", 0.8))));
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputStage(stage)
                .riskModel(CUSTOM_MODEL)
                .thresholdProfile(ThresholdProfiles.balanced())
                .metrics(metrics)
                .blockedResponse("Blocked by risk")
                .build();

        PipelineExecutionResult result = pipeline.processInput("text", RailContext.empty());

        assertThat(result.isBlocked()).isTrue();
        assertThat(result.getText()).isEqualTo("Blocked by risk");
        assertThat(result.getDecision().orElseThrow().action()).isEqualTo(DecisionAction.BLOCK);
        assertThat(result.getBlockingResult()).isPresent();
        assertThat(result.getBlockingResult().orElseThrow().railName()).isEqualTo("block-stage");
        assertThat(metrics.getSnapshot().blockedByRail()).containsEntry("block-stage", 1L);
        assertThat(metrics.getSnapshot().decisions())
                .containsEntry("BLOCK|balanced|0.8-0.9", 1L);
    }

    @Test
    @DisplayName("threshold profile changes the decision for the same signal")
    void profileChangesDecision() {
        GuardrailStage stage = stage("soft-stage", 10,
                (input, context) -> StageResult.of(List.of(softSignal("soft-stage", 0.2))));

        GuardrailPipeline strict = GuardrailPipeline.builder()
                .addInputStage(stage)
                .riskModel(CUSTOM_MODEL)
                .thresholdProfile(ThresholdProfiles.strict())
                .build();
        GuardrailPipeline monitor = GuardrailPipeline.builder()
                .addInputStage(stage)
                .riskModel(CUSTOM_MODEL)
                .thresholdProfile(ThresholdProfiles.monitor())
                .build();

        PipelineExecutionResult strictResult = strict.processInput("text", RailContext.empty());
        PipelineExecutionResult monitorResult = monitor.processInput("text", RailContext.empty());

        assertThat(strictResult.getDecision().orElseThrow().action())
                .isEqualTo(DecisionAction.REVIEW);
        assertThat(strictResult.isStopped()).isTrue();
        assertThat(monitorResult.getDecision().orElseThrow().action())
                .isEqualTo(DecisionAction.ALLOW);
        assertThat(monitorResult.isStopped()).isFalse();
        assertThat(monitorResult.getText()).isEqualTo("text");
    }

    @Test
    @DisplayName("a sanitizer stage returns MODIFY and applies its proposed text")
    void sanitizerStageReturnsModify() {
        DefaultMetrics metrics = new DefaultMetrics();
        Signal sanitizer = Signal.builder("sanitizer-stage", "pii")
                .score(1.0).severity(Severity.LOW)
                .label(Signal.SANITIZER_LABEL)
                .view("original")
                .build();
        GuardrailStage stage = stage("sanitizer-stage", 10,
                (input, context) -> StageResult.modify(
                        List.of(sanitizer), "SANITIZED", "masked PII"));
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputStage(stage)
                .metrics(metrics)
                .build();

        PipelineExecutionResult result = pipeline.processInput("secret", RailContext.empty());

        assertThat(result.getDecision().orElseThrow().action())
                .isEqualTo(DecisionAction.MODIFY);
        assertThat(result.getText()).isEqualTo("SANITIZED");
        assertThat(result.isStopped()).isFalse();
        assertThat(metrics.getSnapshot().modifiedByRail()).containsEntry("sanitizer-stage", 1L);
    }

    @Test
    @DisplayName("rails and stages execute in priority order")
    void railsAndStagesSharePriorityOrder() {
        StringBuilder order = new StringBuilder();
        InputRail rail10 = rail("rail-10", 10, input -> {
            order.append("rail-10,");
            return RailResult.pass(input, "rail-10");
        });
        GuardrailStage stage5 = stage("stage-5", 5, (input, context) -> {
            order.append("stage-5,");
            return StageResult.empty();
        });
        GuardrailStage stage20 = stage("stage-20", 20, (input, context) -> {
            order.append("stage-20,");
            return StageResult.empty();
        });
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputRail(rail10)
                .addInputStage(stage5)
                .addInputStage(stage20)
                .build();

        pipeline.processInput("text", RailContext.empty());

        assertThat(order.toString()).isEqualTo("stage-5,rail-10,stage-20,");
    }

    @Test
    @DisplayName("output stages also receive the decision engine")
    void outputStageCanReview() {
        GuardrailStage stage = stage("output-stage", 10,
                (input, context) -> StageResult.of(List.of(softSignal("output-stage", 0.5))));
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addOutputStage(stage)
                .riskModel(CUSTOM_MODEL)
                .thresholdProfile(ThresholdProfiles.balanced())
                .blockedResponse("Output stopped")
                .build();

        PipelineExecutionResult result = pipeline.processOutput(
                "model output", "user input", RailContext.empty());

        assertThat(result.getDecision().orElseThrow().action())
                .isEqualTo(DecisionAction.REVIEW);
        assertThat(result.isReviewRequired()).isTrue();
        assertThat(result.isStopped()).isTrue();
        assertThat(result.getText()).isEqualTo("Output stopped");
    }

    @Test
    @DisplayName("execute() does not call the LLM when review is required")
    void executeStopsOnReview() {
        GuardrailStage stage = stage("soft-stage", 10,
                (input, context) -> StageResult.of(List.of(softSignal("soft-stage", 0.5))));
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputStage(stage)
                .riskModel(CUSTOM_MODEL)
                .blockedResponse("Review required")
                .build();
        boolean[] called = {false};

        String response = pipeline.execute("text", RailContext.empty(), input -> {
            called[0] = true;
            return "LLM response";
        });

        assertThat(response).isEqualTo("Review required");
        assertThat(called[0]).isFalse();
    }

    private static Signal softSignal(String source, double score) {
        return Signal.builder(source, "custom")
                .score(score)
                .severity(Severity.HIGH)
                .build();
    }

    private static GuardrailStage stage(String name, int priority,
                                        BiFunction<StageInput, RailContext, StageResult> evaluator) {
        return new GuardrailStage() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public int priority() {
                return priority;
            }

            @Override
            public StageResult evaluate(StageInput input, RailContext context) {
                return evaluator.apply(input, context);
            }
        };
    }

    private static InputRail passRail(String name) {
        return rail(name, 100, input -> RailResult.pass(input, name));
    }

    private static InputRail blockRail(String name) {
        return rail(name, 100, input -> RailResult.block(name, "blocked for test"));
    }

    private static InputRail modifyRail(String name, String replacement) {
        return rail(name, 100, input -> RailResult.modify(replacement, name, "modified for test"));
    }

    private static InputRail rail(String name, int priority,
                                  Function<String, RailResult> processor) {
        return new InputRail() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public int priority() {
                return priority;
            }

            @Override
            public RailResult process(String input, RailContext context) {
                return processor.apply(input);
            }
        };
    }
}
