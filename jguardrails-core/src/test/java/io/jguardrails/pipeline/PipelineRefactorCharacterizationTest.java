package io.jguardrails.pipeline;

import io.jguardrails.audit.AuditEntry;
import io.jguardrails.audit.InMemoryAuditLogger;
import io.jguardrails.core.InputRail;
import io.jguardrails.core.OutputRail;
import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailMode;
import io.jguardrails.core.RailResult;
import io.jguardrails.decision.DecisionAction;
import io.jguardrails.metrics.DefaultMetrics;
import io.jguardrails.metrics.MetricsSnapshot;
import io.jguardrails.signal.Severity;
import io.jguardrails.signal.Signal;
import io.jguardrails.stage.GuardrailStage;
import io.jguardrails.stage.StageInput;
import io.jguardrails.stage.StageResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("GuardrailPipeline refactor characterization")
class PipelineRefactorCharacterizationTest {

    private static final GuardrailStage REVIEW_STAGE = new GuardrailStage() {
        @Override
        public String name() {
            return "review-stage";
        }

        @Override
        public StageResult evaluate(StageInput input, RailContext context) {
            return StageResult.of(List.of(Signal.builder(name(), "test")
                    .score(0.9)
                    .severity(Severity.HIGH)
                    .label("review")
                    .build()));
        }
    };

    private static InputRail inputRail(String scenario) {
        return new InputRail() {
            @Override
            public String name() {
                return "rail";
            }

            @Override
            public RailResult process(String input, RailContext context) {
                return switch (scenario) {
                    case "PASS" -> RailResult.pass(input, name());
                    case "MODIFY" -> RailResult.modify("modified", name(), "changed");
                    case "BLOCK" -> RailResult.block(name(), "blocked");
                    case "MONITOR" -> RailResult.block(name(), "monitored block");
                    case "ERROR_OPEN", "ERROR_CLOSED" ->
                            throw new IllegalStateException("boom");
                    default -> RailResult.pass(input, name());
                };
            }
        };
    }

    private static OutputRail outputRail(String scenario) {
        return new OutputRail() {
            @Override
            public String name() {
                return "rail";
            }

            @Override
            public RailResult process(String output, String originalInput, RailContext context) {
                return switch (scenario) {
                    case "PASS" -> RailResult.pass(output, name());
                    case "MODIFY" -> RailResult.modify("modified", name(), "changed");
                    case "BLOCK" -> RailResult.block(name(), "blocked");
                    case "MONITOR" -> RailResult.block(name(), "monitored block");
                    case "ERROR_OPEN", "ERROR_CLOSED" ->
                            throw new IllegalStateException("boom");
                    default -> RailResult.pass(output, name());
                };
            }
        };
    }

    private static ScenarioResult run(boolean inputPhase, String scenario) {
        DefaultMetrics metrics = new DefaultMetrics();
        InMemoryAuditLogger audit = new InMemoryAuditLogger();
        PipelineBuilder builder = GuardrailPipeline.builder()
                .blockedResponse("BLOCKED")
                .metrics(metrics)
                .auditLogger(audit)
                .failOpen(!"ERROR_CLOSED".equals(scenario));
        if (inputPhase) {
            if ("REVIEW".equals(scenario)) {
                builder.addInputStage(REVIEW_STAGE);
            } else if ("MONITOR".equals(scenario)) {
                builder.addInputRail(inputRail(scenario), RailMode.MONITOR);
            } else {
                builder.addInputRail(inputRail(scenario));
            }
        } else {
            if ("REVIEW".equals(scenario)) {
                builder.addOutputStage(REVIEW_STAGE);
            } else if ("MONITOR".equals(scenario)) {
                builder.addOutputRail(outputRail(scenario), RailMode.MONITOR);
            } else {
                builder.addOutputRail(outputRail(scenario));
            }
        }
        GuardrailPipeline pipeline = builder.build();
        RailContext context = RailContext.builder()
                .sessionId("session").correlationId("corr").build();
        PipelineExecutionResult result = inputPhase
                ? pipeline.processInput("original", context)
                : pipeline.processOutput("original", "user-original", context);
        return new ScenarioResult(result, metrics, metrics.getSnapshot(), audit.getEntries());
    }

    @Test
    @DisplayName("input phase table keeps result, signals, metrics and audit")
    void inputPhaseCharacterization() {
        assertScenarios(true);
    }

    @Test
    @DisplayName("output phase table keeps result, signals, metrics and audit")
    void outputPhaseCharacterization() {
        assertScenarios(false);
    }

    private static void assertScenarios(boolean inputPhase) {
        ScenarioResult pass = run(inputPhase, "PASS");
        assertThat(pass.result().getText()).isEqualTo("original");
        assertThat(pass.result().isStopped()).isFalse();
        assertThat(pass.result().getSignals()).isEmpty();
        assertThat(pass.snapshot().totalPassed()).isEqualTo(1);
        assertThat(pass.audit()).isEmpty();

        ScenarioResult modify = run(inputPhase, "MODIFY");
        assertThat(modify.result().getText()).isEqualTo("modified");
        assertThat(modify.result().getDecision().orElseThrow().action())
                .isEqualTo(DecisionAction.MODIFY);
        assertThat(modify.result().getSignals()).isNotEmpty();
        assertThat(modify.snapshot().totalModified()).isEqualTo(1);
        assertThat(modify.audit()).extracting(AuditEntry::getType)
                .containsExactly(AuditEntry.Type.MODIFIED);

        ScenarioResult block = run(inputPhase, "BLOCK");
        assertThat(block.result().getText()).isEqualTo("BLOCKED");
        assertThat(block.result().isBlocked()).isTrue();
        assertThat(block.result().getDecision().orElseThrow().action())
                .isEqualTo(DecisionAction.BLOCK);
        assertThat(block.result().getSignals()).isNotEmpty();
        assertThat(block.snapshot().totalBlocked()).isEqualTo(1);
        assertThat(block.audit()).extracting(AuditEntry::getType)
                .containsExactly(AuditEntry.Type.BLOCKED);

        ScenarioResult review = run(inputPhase, "REVIEW");
        assertThat(review.result().getText()).isEqualTo("BLOCKED");
        assertThat(review.result().isReviewRequired()).isTrue();
        assertThat(review.result().getDecision().orElseThrow().action())
                .isEqualTo(DecisionAction.REVIEW);
        assertThat(review.result().getSignals()).isNotEmpty();
        assertThat(review.snapshot().totalReviews()).isEqualTo(1);
        assertThat(review.audit()).extracting(AuditEntry::getType)
                .containsExactly(AuditEntry.Type.REVIEW);

        ScenarioResult monitor = run(inputPhase, "MONITOR");
        assertThat(monitor.result().getText()).isEqualTo("original");
        assertThat(monitor.result().isStopped()).isFalse();
        assertThat(monitor.result().getSignals()).isEmpty();
        assertThat(monitor.result().getMonitorEvents()).hasSize(1);
        assertThat(monitor.metrics().getTotalMonitorEvents()).isEqualTo(1);
        assertThat(monitor.audit()).extracting(AuditEntry::getType)
                .containsExactly(AuditEntry.Type.MONITORED);

        ScenarioResult errorOpen = run(inputPhase, "ERROR_OPEN");
        assertThat(errorOpen.result().getText()).isEqualTo("original");
        assertThat(errorOpen.result().isStopped()).isFalse();
        assertThat(errorOpen.result().getSignals()).isEmpty();
        assertThat(errorOpen.snapshot().totalFailOpen()).isEqualTo(1);
        assertThat(errorOpen.snapshot().totalErrors()).isEqualTo(1);
        assertThat(errorOpen.audit()).extracting(AuditEntry::getType)
                .containsExactly(AuditEntry.Type.ERROR);

        ScenarioResult errorClosed = run(inputPhase, "ERROR_CLOSED");
        assertThat(errorClosed.result().getText()).isEqualTo("BLOCKED");
        assertThat(errorClosed.result().isBlocked()).isTrue();
        assertThat(errorClosed.result().getSignals())
                .anyMatch(signal -> signal.hasLabel(Signal.HARD_DENY_LABEL));
        assertThat(errorClosed.snapshot().totalBlocked()).isEqualTo(1);
        assertThat(errorClosed.snapshot().totalErrors()).isEqualTo(1);
        assertThat(errorClosed.audit()).extracting(AuditEntry::getType)
                .containsExactly(AuditEntry.Type.ERROR, AuditEntry.Type.BLOCKED);
    }

    private record ScenarioResult(PipelineExecutionResult result,
                                  DefaultMetrics metrics,
                                  MetricsSnapshot snapshot,
                                  List<AuditEntry> audit) {
    }
}
