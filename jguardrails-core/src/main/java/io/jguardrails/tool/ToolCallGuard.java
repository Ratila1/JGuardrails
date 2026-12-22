package io.jguardrails.tool;

import io.jguardrails.core.RailContext;
import io.jguardrails.decision.Decision;
import io.jguardrails.decision.DecisionEngine;
import io.jguardrails.decision.ThresholdProfiles;
import io.jguardrails.pipeline.GuardrailPipeline;
import io.jguardrails.pipeline.PipelineExecutionResult;
import io.jguardrails.risk.RiskModel;
import io.jguardrails.signal.Severity;
import io.jguardrails.signal.Signal;
import io.jguardrails.signal.SignalCollector;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Tool-call guardrail layer (M8).
 *
 * <p>Checks tool name, caller permissions, argument size and argument/result content. Tool
 * policy violations become hard-deny signals; argument text is optionally scanned by the
 * attached {@link GuardrailPipeline}; tool results are processed through output rails before
 * being returned to the application. Permission sets are trusted application facts and are
 * never inferred from tool arguments.</p>
 */
public final class ToolCallGuard {

    /** Context attribute recording the tool name during result checks. */
    public static final String TOOL_NAME_ATTRIBUTE = "jg.toolName";

    private final ToolGuardConfig config;
    private final GuardrailPipeline pipeline;
    private final DecisionEngine fallbackEngine;

    /**
     * Creates a tool guard without text-pipeline scanning.
     *
     * @param config tool policy configuration
     */
    public ToolCallGuard(ToolGuardConfig config) {
        this(config, null);
    }

    /**
     * Creates a tool guard with an attached pipeline for argument/result scanning.
     *
     * @param config   tool policy configuration
     * @param pipeline optional pipeline for argument input and tool result output checks
     */
    public ToolCallGuard(ToolGuardConfig config, GuardrailPipeline pipeline) {
        this.config = Objects.requireNonNull(config, "config must not be null");
        this.pipeline = pipeline;
        this.fallbackEngine = new DecisionEngine(RiskModel.defaults(), ThresholdProfiles.balanced());
    }

    /** @return tool policy configuration */
    public ToolGuardConfig config() {
        return config;
    }

    /**
     * Guards a tool invocation before execution.
     *
     * @param request tool request
     * @return tool decision including sanitized arguments when MODIFY applies
     */
    public ToolCallDecision evaluate(ToolCallRequest request) {
        Objects.requireNonNull(request, "request must not be null");
        RailContext context = request.context();
        SignalCollector signals = new SignalCollector();
        addPolicySignals(signals, request);

        PipelineExecutionResult inputResult = null;
        String effectiveArguments = request.arguments();
        if (pipeline != null && !request.arguments().isEmpty()) {
            inputResult = pipeline.processInput(request.arguments(), context);
            for (Signal signal : inputResult.getSignals()) {
                signals.add(signal);
            }
            if (!inputResult.isStopped()) {
                effectiveArguments = inputResult.getText();
            }
        }

        String candidateArguments = inputResult != null && !inputResult.isStopped()
                ? inputResult.getText()
                : request.arguments();
        Decision decision;
        if (pipeline != null) {
            PipelineExecutionResult combined = pipeline.evaluateAdditionalSignals(
                    signals.signals(), request.arguments(), candidateArguments, context,
                    "tool-guard");
            decision = combined.getDecision().orElseThrow();
            if (combined.isStopped()) {
                effectiveArguments = null;
            }
        } else {
            decision = fallbackEngine.decide(signals.signals());
        }
        if (decision.action() == io.jguardrails.decision.DecisionAction.BLOCK
                || decision.action() == io.jguardrails.decision.DecisionAction.REVIEW) {
            effectiveArguments = null;
        }
        return new ToolCallDecision(decision, signals.signals(), request.toolName(),
                request.arguments(), effectiveArguments, inputResult, null);
    }

    /**
     * Guards a tool result before returning it to the model/user. Requires an attached pipeline.
     *
     * @param toolName         tool that produced the result
     * @param resultText       raw tool result
     * @param originalArguments original arguments (used as original request context)
     * @param context          execution context
     * @return pipeline result from output guards
     */
    public PipelineExecutionResult processResult(String toolName, String resultText,
                                                 String originalArguments, RailContext context) {
        if (pipeline == null) {
            throw new IllegalStateException(
                    "ToolCallGuard requires an attached GuardrailPipeline to process tool results");
        }
        Objects.requireNonNull(toolName, "toolName must not be null");
        Objects.requireNonNull(resultText, "resultText must not be null");
        Objects.requireNonNull(originalArguments, "originalArguments must not be null");
        Objects.requireNonNull(context, "context must not be null");
        context.setAttribute(TOOL_NAME_ATTRIBUTE, toolName);
        return pipeline.processOutput(resultText, originalArguments, context);
    }

    private void addPolicySignals(SignalCollector signals, ToolCallRequest request) {
        String toolName = request.toolName();
        if (config.deniedTools().contains(toolName)) {
            signals.add(hardDeny("tool.denied",
                    "Tool '" + toolName + "' is explicitly denied", toolName));
        } else if (!config.isToolPermitted(toolName)) {
            signals.add(hardDeny("tool.unknown",
                    "Tool '" + toolName + "' is not permitted by the allow-list", toolName));
        }

        Set<String> required = config.requiredPermissionsFor(toolName);
        if (!required.isEmpty()) {
            List<String> missing = new ArrayList<>();
            for (String permission : required) {
                if (!request.grantedPermissions().contains(permission)) {
                    missing.add(permission);
                }
            }
            if (!missing.isEmpty()) {
                signals.add(hardDeny("tool.permission-denied",
                        "Missing permissions for tool '" + toolName + "': " + missing,
                        toolName));
            }
        }

        if (request.arguments().length() > config.maxArgumentChars()) {
            signals.add(hardDeny("tool.arguments-too-large",
                    "Tool arguments exceed max length " + config.maxArgumentChars(), toolName));
        }
    }

    private static Signal hardDeny(String label, String reason, String toolName) {
        return Signal.builder("tool-guard", "tool")
                .score(1.0)
                .severity(Severity.CRITICAL)
                .label(Signal.HARD_DENY_LABEL)
                .label(label)
                .view("original")
                .metadata("tool.name", toolName)
                .metadata(Signal.REASON_METADATA_KEY, reason)
                .build();
    }
}
