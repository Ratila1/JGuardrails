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
import io.jguardrails.signal.Signal;
import io.jguardrails.stage.GuardrailStage;
import io.jguardrails.stage.StageInput;
import io.jguardrails.stage.StageResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Monitor/enforce rail modes")
class MonitorModeTest {

    private static final InputRail BLOCKING_RAIL = new InputRail() {
        @Override public String name() { return "blocking-rail"; }
        @Override public RailResult process(String input, RailContext context) {
            return RailResult.block("blocking-rail", "synthetic block");
        }
    };

    private static final OutputRail REWRITING_RAIL = new OutputRail() {
        @Override public String name() { return "rewriting-rail"; }
        @Override public String signalCategory() { return "pii"; }
        @Override public RailResult process(String output, String originalInput, RailContext context) {
            return RailResult.modify("[REDACTED]", "rewriting-rail", "synthetic modify");
        }
    };

    private static final GuardrailStage SIGNAL_STAGE = new GuardrailStage() {
        @Override public String name() { return "signal-stage"; }
        @Override public StageResult evaluate(StageInput input, RailContext context) {
            return StageResult.of(java.util.List.of(
                    Signal.builder("signal-stage", "pii").score(0.9).build()));
        }
    };

    @Test
    @DisplayName("monitor input rail does not block, counts event and emits warning/audit")
    void monitorInputRailDoesNotBlock() {
        InMemoryAuditLogger audit = new InMemoryAuditLogger();
        DefaultMetrics metrics = new DefaultMetrics();
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputRail(BLOCKING_RAIL, RailMode.MONITOR)
                .metrics(metrics)
                .auditLogger(audit)
                .blockedResponse("BLOCKED")
                .build();

        PipelineExecutionResult result = pipeline.processInput("hello", RailContext.empty());

        assertThat(result.isStopped()).isFalse();
        assertThat(result.getText()).isEqualTo("hello");
        assertThat(result.getSignals()).isEmpty();
        assertThat(result.hasMonitorEvents()).isTrue();
        assertThat(result.getMonitorEvents()).singleElement().satisfies(event -> {
            assertThat(event.stepName()).isEqualTo("blocking-rail");
            assertThat(event.proposedAction()).isEqualTo(DecisionAction.BLOCK);
            assertThat(event.signals()).hasSize(1);
        });
        assertThat(result.getWarnings()).singleElement().asString().contains("Monitor mode");
        assertThat(metrics.getTotalMonitorEvents()).isEqualTo(1);
        assertThat(metrics.getMonitorEventsByRail()).containsKey("input|blocking-rail|BLOCK");
        assertThat(audit.getEntries(AuditEntry.Type.MONITORED)).hasSize(1);
    }

    @Test
    @DisplayName("enforce mode still blocks by default")
    void enforceModeBlocks() {
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputRail(BLOCKING_RAIL)
                .blockedResponse("BLOCKED")
                .build();
        PipelineExecutionResult result = pipeline.processInput("hello", RailContext.empty());
        assertThat(result.isBlocked()).isTrue();
        assertThat(result.getText()).isEqualTo("BLOCKED");
        assertThat(result.getMonitorEvents()).isEmpty();
    }

    @Test
    @DisplayName("monitor output rail does not modify output")
    void monitorOutputRailDoesNotModify() {
        DefaultMetrics metrics = new DefaultMetrics();
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addOutputRail(REWRITING_RAIL, RailMode.MONITOR)
                .metrics(metrics)
                .build();
        PipelineExecutionResult result = pipeline.processOutput("original output", "input",
                RailContext.empty());
        assertThat(result.isStopped()).isFalse();
        assertThat(result.getText()).isEqualTo("original output");
        assertThat(result.getMonitorEvents()).singleElement().satisfies(event -> {
            assertThat(event.proposedAction()).isEqualTo(DecisionAction.MODIFY);
        });
        assertThat(metrics.getTotalMonitorEvents()).isEqualTo(1);
    }

    @Test
    @DisplayName("monitor stage records signals without affecting decision")
    void monitorStageRecordsSignals() {
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputStage(SIGNAL_STAGE, RailMode.MONITOR)
                .build();
        PipelineExecutionResult result = pipeline.processInput("hello", RailContext.empty());
        assertThat(result.isStopped()).isFalse();
        assertThat(result.getSignals()).isEmpty();
        assertThat(result.getMonitorEvents()).singleElement().satisfies(event -> {
            assertThat(event.proposedAction()).isEqualTo(DecisionAction.REVIEW);
            assertThat(event.signals()).hasSize(1);
        });
    }

    @Test
    @DisplayName("mode can be set by step name")
    void modeByName() {
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputRail(BLOCKING_RAIL)
                .mode("blocking-rail", RailMode.MONITOR)
                .blockedResponse("BLOCKED")
                .build();
        assertThat(pipeline.processInput("hello", RailContext.empty()).isBlocked()).isFalse();
    }
}
