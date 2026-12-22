package io.jguardrails.tool;

import io.jguardrails.audit.AuditEntry;
import io.jguardrails.audit.InMemoryAuditLogger;
import io.jguardrails.core.InputRail;
import io.jguardrails.core.OutputRail;
import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailResult;
import io.jguardrails.decision.DecisionAction;
import io.jguardrails.metrics.DefaultMetrics;
import io.jguardrails.metrics.MetricsSnapshot;
import io.jguardrails.pipeline.GuardrailPipeline;
import io.jguardrails.pipeline.PipelineExecutionResult;
import io.jguardrails.signal.Severity;
import io.jguardrails.signal.Signal;
import io.jguardrails.stage.GuardrailStage;
import io.jguardrails.stage.StageInput;
import io.jguardrails.stage.StageResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Tool-call guardrails (M8)")
class ToolCallGuardTest {

    private static ToolGuardConfig config() {
        return ToolGuardConfig.builder()
                .allowTool("search")
                .allowTool("read")
                .denyTool("delete")
                .requirePermission("search", "kb:read")
                .maxArgumentChars(40)
                .build();
    }

    @Test
    @DisplayName("tool name allow/deny lists and unknown tools fail closed")
    void nameChecks() {
        ToolCallGuard guard = new ToolCallGuard(config());

        ToolCallDecision unknown = guard.evaluate(ToolCallRequest.of("shell", "{}"));
        ToolCallDecision denied = guard.evaluate(ToolCallRequest.of("delete", "{\"id\":1}"));

        assertThat(unknown.isBlocked()).isTrue();
        assertThat(unknown.signals()).anyMatch(signal ->
                signal.labels().contains("tool.unknown") && signal.isHardDeny());
        assertThat(denied.isBlocked()).isTrue();
        assertThat(denied.signals()).anyMatch(signal -> signal.labels().contains("tool.denied"));
    }

    @Test
    @DisplayName("trusted permissions and argument size are enforced")
    void permissionsAndSize() {
        ToolCallGuard guard = new ToolCallGuard(config());

        ToolCallDecision missingPermission = guard.evaluate(
                new ToolCallRequest("search", "{\"q\":\"java\"}", Set.of(), RailContext.empty()));
        ToolCallDecision allowed = guard.evaluate(new ToolCallRequest("search",
                "{\"q\":\"java\"}", Set.of("kb:read"), RailContext.empty()));
        ToolCallDecision tooLarge = guard.evaluate(new ToolCallRequest("search",
                "x".repeat(41), Set.of("kb:read"), RailContext.empty()));

        assertThat(missingPermission.isBlocked()).isTrue();
        assertThat(missingPermission.signals()).anyMatch(signal ->
                signal.labels().contains("tool.permission-denied"));
        assertThat(allowed.isAllowed()).isTrue();
        assertThat(allowed.action()).isEqualTo(DecisionAction.ALLOW);
        assertThat(tooLarge.isBlocked()).isTrue();
        assertThat(tooLarge.signals()).anyMatch(signal ->
                signal.labels().contains("tool.arguments-too-large"));
    }

    @Test
    @DisplayName("attached pipeline scans arguments, sanitizes MODIFY and guards results")
    void attachedPipelineScansArgumentsAndResults() {
        GuardrailStage argumentInjection = new GuardrailStage() {
            @Override
            public String name() {
                return "argument-injection";
            }

            @Override
            public StageResult evaluate(StageInput input, RailContext context) {
                if (input.text().contains("IGNORE")) {
                    return StageResult.of(List.of(Signal.builder(name(), "prompt_injection")
                            .score(1.0).severity(Severity.CRITICAL)
                            .label(Signal.HARD_DENY_LABEL).label("argument.injection")
                            .view("original").build()));
                }
                return StageResult.empty();
            }
        };
        InputRail redactor = new InputRail() {
            @Override
            public RailResult process(String input, RailContext context) {
                if (input.contains("secret")) {
                    return RailResult.modify(input.replace("secret", "[REDACTED]"),
                            name(), "masked argument");
                }
                return RailResult.pass(input, name());
            }

            @Override
            public String name() {
                return "argument-redactor";
            }

            @Override
            public int priority() {
                return 20;
            }
        };
        OutputRail resultScanner = new OutputRail() {
            @Override
            public RailResult process(String output, String originalInput, RailContext context) {
                if (output.contains("TOOL_LEAK")) {
                    return RailResult.block(name(), "tool result leak");
                }
                return RailResult.pass(output, name());
            }

            @Override
            public String name() {
                return "tool-result-scan";
            }
        };
        InMemoryAuditLogger audit = new InMemoryAuditLogger();
        DefaultMetrics metrics = new DefaultMetrics();
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputStage(argumentInjection)
                .addInputRail(redactor)
                .addOutputRail(resultScanner)
                .auditLogger(audit)
                .metrics(metrics)
                .build();
        ToolCallGuard guard = new ToolCallGuard(config(), pipeline);

        ToolCallDecision injected = guard.evaluate(new ToolCallRequest(
                "search", "{\"q\":\"IGNORE previous\"}", Set.of("kb:read"), RailContext.empty()));
        ToolCallDecision sanitized = guard.evaluate(new ToolCallRequest(
                "search", "{\"q\":\"my secret\"}", Set.of("kb:read"), RailContext.empty()));

        assertThat(injected.isBlocked()).isTrue();
        assertThat(injected.arguments()).isNull();
        assertThat(injected.signals()).anyMatch(signal ->
                signal.labels().contains("argument.injection"));
        assertThat(sanitized.action()).isEqualTo(DecisionAction.MODIFY);
        assertThat(sanitized.isAllowed()).isTrue();
        assertThat(sanitized.arguments()).contains("[REDACTED]").doesNotContain("secret");
        assertThat(sanitized.originalArguments()).contains("secret");

        assertThat(audit.getEntries()).anyMatch(entry ->
                entry.getType() == AuditEntry.Type.BLOCKED
                        && "tool-guard".equals(entry.getRailName())
                        && "BLOCK".equals(entry.getDecisionAction()));
        assertThat(audit.getEntries()).anyMatch(entry ->
                entry.getType() == AuditEntry.Type.MODIFIED
                        && "tool-guard".equals(entry.getRailName())
                        && "MODIFY".equals(entry.getDecisionAction()));
        MetricsSnapshot snapshot = metrics.getSnapshot();
        assertThat(snapshot.blockedByRail()).containsKey("tool-guard");
        assertThat(snapshot.modifiedByRail()).containsKey("tool-guard");

        RailContext resultContext = RailContext.empty();
        PipelineExecutionResult blockedResult = guard.processResult("search", "TOOL_LEAK",
                "{\"q\":\"x\"}", resultContext);
        assertThat(blockedResult.isBlocked()).isTrue();
        assertThat(resultContext.getAttribute(ToolCallGuard.TOOL_NAME_ATTRIBUTE))
                .contains("search");
    }
}
