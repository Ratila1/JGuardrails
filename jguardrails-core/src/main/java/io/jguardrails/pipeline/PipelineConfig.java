package io.jguardrails.pipeline;

import io.jguardrails.audit.AuditLogger;
import io.jguardrails.core.RailMode;
import io.jguardrails.core.InputRail;
import io.jguardrails.core.OutputRail;
import io.jguardrails.core.RailContext;
import io.jguardrails.decision.DecisionEngine;
import io.jguardrails.judge.JudgeOrchestrator;
import io.jguardrails.metrics.GuardrailMetrics;
import io.jguardrails.normalize.DetectionViewGenerator;
import io.jguardrails.normalize.TextNormalizer;
import io.jguardrails.policy.PolicyEngine;
import io.jguardrails.stage.GuardrailStage;

import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Immutable configuration snapshot for a {@link GuardrailPipeline}.
 *
 * <p>Built via {@link PipelineBuilder} and used internally by the pipeline.</p>
 */
public final class PipelineConfig {

    private final List<InputRail> inputRails;
    private final List<OutputRail> outputRails;
    private final List<GuardrailStage> inputStages;
    private final List<GuardrailStage> outputStages;
    private final DecisionEngine decisionEngine;
    private final PolicyEngine policyEngine;
    private final Function<RailContext, String> blockedResponseHandler;
    private final AuditLogger auditLogger;
    private final boolean auditEnabled;
    private final boolean includeAuditText;
    private final GuardrailMetrics metrics;
    private final boolean failOpen;
    private final String defaultBlockedResponse;
    private final TextNormalizer normalizer;
    private final DetectionViewGenerator viewGenerator;
    private final JudgeOrchestrator judgeOrchestrator;
    private final Map<String, RailMode> stepModes;

    PipelineConfig(
            List<InputRail> inputRails,
            List<OutputRail> outputRails,
            Function<RailContext, String> blockedResponseHandler,
            AuditLogger auditLogger,
            boolean auditEnabled,
            boolean includeAuditText,
            GuardrailMetrics metrics,
            boolean failOpen,
            String defaultBlockedResponse,
            TextNormalizer normalizer,
            DetectionViewGenerator viewGenerator,
            List<GuardrailStage> inputStages,
            List<GuardrailStage> outputStages,
            DecisionEngine decisionEngine,
            PolicyEngine policyEngine,
            JudgeOrchestrator judgeOrchestrator,
            Map<String, RailMode> stepModes) {
        this.inputRails = List.copyOf(inputRails);
        this.outputRails = List.copyOf(outputRails);
        this.inputStages = List.copyOf(inputStages);
        this.outputStages = List.copyOf(outputStages);
        this.decisionEngine = decisionEngine;
        this.policyEngine = policyEngine;
        this.blockedResponseHandler = blockedResponseHandler;
        this.auditLogger = auditLogger;
        this.auditEnabled = auditEnabled;
        this.includeAuditText = includeAuditText;
        this.metrics = metrics;
        this.failOpen = failOpen;
        this.defaultBlockedResponse = defaultBlockedResponse;
        this.normalizer = normalizer;
        this.viewGenerator = viewGenerator;
        this.judgeOrchestrator = judgeOrchestrator;
        this.stepModes = stepModes == null ? Map.of() : Map.copyOf(stepModes);
    }

    /** Returns the configured mode for a phase step; defaults to {@link RailMode#ENFORCE}. */
    public RailMode modeFor(String phase, String stepName) {
        return stepModes.getOrDefault(phase + "|" + stepName, RailMode.ENFORCE);
    }

    /** @return ordered list of input rails */
    public List<InputRail> getInputRails() {
        return inputRails;
    }

    /** @return ordered list of output rails */
    public List<OutputRail> getOutputRails() {
        return outputRails;
    }

    /** @return ordered list of explicit input stages */
    public List<GuardrailStage> getInputStages() {
        return inputStages;
    }

    /** @return ordered list of explicit output stages */
    public List<GuardrailStage> getOutputStages() {
        return outputStages;
    }

    /** @return decision engine used to turn signals into actions */
    public DecisionEngine getDecisionEngine() {
        return decisionEngine;
    }

    /** @return policy engine, or {@code null} when policy is not configured */
    public PolicyEngine getPolicyEngine() {
        return policyEngine;
    }

    /** @return handler that produces the blocked-response message */
    public Function<RailContext, String> getBlockedResponseHandler() {
        return blockedResponseHandler;
    }

    /** @return audit logger */
    public AuditLogger getAuditLogger() {
        return auditLogger;
    }

    /** @return whether audit events should be created */
    public boolean isAuditEnabled() {
        return auditEnabled;
    }

    /** @return whether raw text should be stored in audit entries */
    public boolean isIncludeAuditText() {
        return includeAuditText;
    }

    /** @return metrics collector */
    public GuardrailMetrics getMetrics() {
        return metrics;
    }

    /**
     * Returns whether to fail open (allow) or fail closed (block) when a rail throws an exception.
     *
     * @return {@code true} to pass on rail error, {@code false} to block
     */
    public boolean isFailOpen() {
        return failOpen;
    }

    /** @return the default blocked-response message */
    public String getDefaultBlockedResponse() {
        return defaultBlockedResponse;
    }

    /**
     * Returns the text normalizer configured for canonical normalization.
     *
     * @return text normalizer
     */
    public TextNormalizer getNormalizer() {
        return normalizer;
    }

    /**
     * Returns the generator that produces all detection views for a text.
     *
     * @return detection-view generator
     */
    public DetectionViewGenerator getViewGenerator() {
        return viewGenerator;
    }

    /**
     * Returns the hybrid judge orchestrator, or {@code null} when no escalation judge is
     * configured.
     *
     * @return judge orchestrator or {@code null}
     */
    public JudgeOrchestrator getJudgeOrchestrator() {
        return judgeOrchestrator;
    }
}
