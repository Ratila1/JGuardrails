package io.jguardrails.pipeline;

import io.jguardrails.audit.AuditEntry;
import io.jguardrails.audit.InMemoryAuditLogger;
import io.jguardrails.core.InputRail;
import io.jguardrails.core.OutputRail;
import io.jguardrails.core.RailContext;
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

@DisplayName("Review hardening: fail-closed errors, audit metadata, MODIFY replacement")
class ReviewHardeningTest {

    @Test
    @DisplayName("fail-closed input rail error records block metrics and BLOCKED/ERROR audit")
    void failClosedInputErrorRecordsBlockAndAudit() {
        DefaultMetrics metrics = new DefaultMetrics();
        InMemoryAuditLogger audit = new InMemoryAuditLogger();
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputRail(new InputRail() {
                    @Override
                    public RailResult process(String input, RailContext context) {
                        throw new IllegalStateException("boom");
                    }

                    @Override
                    public String name() {
                        return "broken-input";
                    }
                })
                .failOpen(false)
                .metrics(metrics)
                .auditLogger(audit)
                .build();
        RailContext context = RailContext.builder()
                .sessionId("session-1").correlationId("corr-1").build();

        PipelineExecutionResult result = pipeline.processInput("secret payload", context);

        assertThat(result.isBlocked()).isTrue();
        MetricsSnapshot snapshot = metrics.getSnapshot();
        assertThat(snapshot.totalErrors()).isEqualTo(1);
        assertThat(snapshot.totalBlocked()).isEqualTo(1);
        assertThat(snapshot.blockedByRail()).containsEntry("broken-input", 1L);
        assertThat(audit.getEntries()).extracting(AuditEntry::getType)
                .containsExactly(AuditEntry.Type.ERROR, AuditEntry.Type.BLOCKED);
        for (AuditEntry entry : audit.getEntries()) {
            assertThat(entry.getCorrelationId()).isEqualTo("corr-1");
            assertThat(entry.getSessionId()).isEqualTo("session-1");
            assertThat(entry.getDecisionAction()).isEqualTo("BLOCK");
            assertThat(entry.getRiskScore()).isNotNull();
            assertThat(entry.getOriginalText()).isNull();
        }
    }

    @Test
    @DisplayName("fail-closed output rail error records block metrics and audit")
    void failClosedOutputErrorRecordsBlockAndAudit() {
        DefaultMetrics metrics = new DefaultMetrics();
        InMemoryAuditLogger audit = new InMemoryAuditLogger();
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addOutputRail(new OutputRail() {
                    @Override
                    public RailResult process(String output, String originalInput,
                                              RailContext context) {
                        throw new IllegalStateException("boom");
                    }

                    @Override
                    public String name() {
                        return "broken-output";
                    }
                })
                .failOpen(false)
                .metrics(metrics)
                .auditLogger(audit)
                .build();
        RailContext context = RailContext.builder().sessionId("s").correlationId("c").build();

        PipelineExecutionResult result = pipeline.processOutput("out", "in", context);

        assertThat(result.isBlocked()).isTrue();
        assertThat(metrics.getSnapshot().blockedByRail()).containsEntry("broken-output", 1L);
        assertThat(audit.getEntries()).extracting(AuditEntry::getType)
                .containsExactly(AuditEntry.Type.ERROR, AuditEntry.Type.BLOCKED);
        assertThat(audit.getEntries()).allMatch(entry ->
                "BLOCK".equals(entry.getDecisionAction()) && entry.getRiskScore() != null);
    }

    @Test
    @DisplayName("MODIFIED audit entries include correlation, session, decision action and risk score")
    void modifiedAuditCarriesDecisionMetadata() {
        InMemoryAuditLogger audit = new InMemoryAuditLogger();
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputRail(new InputRail() {
                    @Override
                    public RailResult process(String input, RailContext context) {
                        return RailResult.modify("[EMAIL REDACTED]", name(), "masked pii");
                    }

                    @Override
                    public String name() {
                        return "masker";
                    }
                })
                .auditLogger(audit)
                .build();
        RailContext context = RailContext.builder()
                .sessionId("s-1").correlationId("c-1").build();

        pipeline.processInput("secret@example.com", context);

        assertThat(audit.getEntries()).hasSize(1);
        AuditEntry entry = audit.getEntries().get(0);
        assertThat(entry.getType()).isEqualTo(AuditEntry.Type.MODIFIED);
        assertThat(entry.getCorrelationId()).isEqualTo("c-1");
        assertThat(entry.getSessionId()).isEqualTo("s-1");
        assertThat(entry.getDecisionAction()).isEqualTo("MODIFY");
        assertThat(entry.getRiskScore()).isNotNull();
        assertThat(entry.getOriginalText()).isNull();
        assertThat(entry.getResultText()).isNull();
    }

    @Test
    @DisplayName("MODIFY without replacement text is converted to REVIEW fail-closed")
    void modifyWithoutReplacementIsReview() {
        InMemoryAuditLogger audit = new InMemoryAuditLogger();
        GuardrailStage sanitizerWithoutText = new GuardrailStage() {
            @Override
            public String name() {
                return "sanitizer-without-text";
            }

            @Override
            public StageResult evaluate(StageInput input, RailContext context) {
                return StageResult.of(List.of(Signal.builder(name(), "pii")
                        .score(0.5).severity(Severity.LOW)
                        .label(Signal.SANITIZER_LABEL).view("original").build()));
            }
        };
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputStage(sanitizerWithoutText)
                .auditLogger(audit)
                .blockedResponse("Blocked safely")
                .build();

        PipelineExecutionResult result = pipeline.processInput("secret", RailContext.empty());

        assertThat(result.isReviewRequired()).isTrue();
        assertThat(result.isStopped()).isTrue();
        assertThat(result.getDecision().orElseThrow().action())
                .isEqualTo(DecisionAction.REVIEW);
        assertThat(result.getText()).isEqualTo("Blocked safely");
        assertThat(audit.getEntries()).singleElement().satisfies(entry -> {
            assertThat(entry.getType()).isEqualTo(AuditEntry.Type.REVIEW);
            assertThat(entry.getDecisionAction()).isEqualTo("REVIEW");
        });
    }
}
