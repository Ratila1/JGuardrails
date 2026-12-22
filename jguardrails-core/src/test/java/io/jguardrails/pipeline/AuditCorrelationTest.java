package io.jguardrails.pipeline;

import io.jguardrails.audit.AuditEntry;
import io.jguardrails.audit.InMemoryAuditLogger;
import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailResult;
import io.jguardrails.core.InputRail;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("M8 correlation and audit metadata")
class AuditCorrelationTest {

    @Test
    @DisplayName("audit entries carry correlation id, session, action and risk without raw text")
    void auditCarriesCorrelationAndDecision() {
        InMemoryAuditLogger audit = new InMemoryAuditLogger();
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputRail(new InputRail() {
                    @Override
                    public RailResult process(String input, RailContext context) {
                        return RailResult.block("blocker", "policy violation");
                    }

                    @Override
                    public String name() {
                        return "blocker";
                    }
                })
                .auditLogger(audit)
                .build();
        RailContext context = RailContext.builder()
                .sessionId("session-1")
                .correlationId("corr-123")
                .build();

        pipeline.processInput("secret raw user text", context);

        assertThat(audit.getEntries()).hasSize(1);
        AuditEntry entry = audit.getEntries().get(0);
        assertThat(entry.getType()).isEqualTo(AuditEntry.Type.BLOCKED);
        assertThat(entry.getCorrelationId()).isEqualTo("corr-123");
        assertThat(entry.getSessionId()).isEqualTo("session-1");
        assertThat(entry.getDecisionAction()).isEqualTo("BLOCK");
        assertThat(entry.getRiskScore()).isNotNull();
        assertThat(entry.getOriginalText()).isNull();
        assertThat(entry.toString()).doesNotContain("secret raw user text");
    }

    @Test
    @DisplayName("correlation and session ids are visible in MDC during execution and restored after")
    void mdcScopeCarriesCorrelationAndRestoresPreviousValues() {
        AtomicReference<String> observedCorrelation = new AtomicReference<>();
        AtomicReference<String> observedSession = new AtomicReference<>();
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputRail(new InputRail() {
                    @Override
                    public RailResult process(String input, RailContext context) {
                        observedCorrelation.set(MDC.get("correlationId"));
                        observedSession.set(MDC.get("sessionId"));
                        return RailResult.pass(input, name());
                    }

                    @Override
                    public String name() {
                        return "mdc-probe";
                    }
                })
                .build();
        RailContext context = RailContext.builder()
                .sessionId("session-mdc").correlationId("corr-mdc").build();
        MDC.put("correlationId", "outer-corr");
        try {
            PipelineExecutionResult result = pipeline.processInput("hello", context);
            assertThat(result.getDecision()).isPresent();
            assertThat(observedCorrelation).hasValue("corr-mdc");
            assertThat(observedSession).hasValue("session-mdc");
            assertThat(MDC.get("correlationId")).isEqualTo("outer-corr");
            assertThat(MDC.get("sessionId")).isNull();
        } finally {
            MDC.clear();
        }
    }
}
