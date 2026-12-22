package io.jguardrails.pipeline;

import io.jguardrails.audit.AuditEntry;
import io.jguardrails.audit.InMemoryAuditLogger;
import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailResult;
import io.jguardrails.core.InputRail;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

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
}
