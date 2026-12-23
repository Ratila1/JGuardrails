package io.jguardrails.pipeline;

import io.jguardrails.audit.AuditLogger;
import io.jguardrails.audit.DefaultAuditLogger;
import io.jguardrails.core.InputRail;
import io.jguardrails.core.OutputRail;
import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailMode;
import io.jguardrails.decision.DecisionEngine;
import io.jguardrails.decision.ThresholdProfile;
import io.jguardrails.decision.ThresholdProfileRegistry;
import io.jguardrails.decision.ThresholdProfiles;
import io.jguardrails.judge.EscalationConfig;
import io.jguardrails.judge.EscalationJudge;
import io.jguardrails.judge.JudgeOrchestrator;
import io.jguardrails.metrics.DefaultMetrics;
import io.jguardrails.metrics.GuardrailMetrics;
import io.jguardrails.normalize.DefaultDetectionViewGenerator;
import io.jguardrails.normalize.DefaultTextNormalizer;
import io.jguardrails.normalize.DetectionViewGenerator;
import io.jguardrails.normalize.DetectionViewLimits;
import io.jguardrails.normalize.SingleViewDetectionViewGenerator;
import io.jguardrails.normalize.TextNormalizer;
import io.jguardrails.policy.PolicyBundleRegistry;
import io.jguardrails.policy.PolicyEngine;
import io.jguardrails.policy.PolicySet;
import io.jguardrails.risk.RiskModel;
import io.jguardrails.stage.GuardrailStage;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

/**
 * Fluent builder for constructing a {@link GuardrailPipeline}.
 *
 * <p>Example:</p>
 * <pre>{@code
 * GuardrailPipeline pipeline = GuardrailPipeline.builder()
 *     .addInputRail(JailbreakDetector.builder().build())
 *     .addInputRail(PiiMasker.builder().entities(PiiEntity.EMAIL).build())
 *     .addOutputRail(ToxicityChecker.builder().build())
 *     .onBlocked(ctx -> "I cannot process this request.")
 *     .failOpen(false)
 *     .build();
 * }</pre>
 */
public final class PipelineBuilder {

    private final List<InputRail> inputRails = new ArrayList<>();
    private final List<OutputRail> outputRails = new ArrayList<>();
    private final List<GuardrailStage> inputStages = new ArrayList<>();
    private final List<GuardrailStage> outputStages = new ArrayList<>();
    private final Map<String, RailMode> stepModes = new HashMap<>();
    private Function<RailContext, String> blockedResponseHandler;
    private AuditLogger auditLogger = new DefaultAuditLogger();
    private GuardrailMetrics metrics = new DefaultMetrics();
    private boolean auditEnabled = true;
    private boolean includeAuditText = false;
    private boolean failOpen = false;
    private String defaultBlockedResponse = "I'm unable to process this request.";
    private TextNormalizer normalizer = new DefaultTextNormalizer();
    /** Null means: build the default v2 generator from the normalizer and limits at build time. */
    private DetectionViewGenerator viewGenerator;
    private DetectionViewLimits viewLimits = DetectionViewLimits.defaults();
    private RiskModel riskModel = RiskModel.defaults();
    private ThresholdProfile thresholdProfile = ThresholdProfiles.balanced();
    private DecisionEngine decisionEngine;
    private PolicySet policySet;
    private PolicyBundleRegistry policyBundleRegistry;
    private PolicyEngine policyEngine;
    private ThresholdProfileRegistry thresholdProfileRegistry;
    private EscalationJudge escalationJudge;
    private EscalationConfig escalationConfig = EscalationConfig.defaults();

    PipelineBuilder() {}

    /**
     * Adds an input rail to the pipeline.
     *
     * @param rail input rail to add
     * @return this builder
     */
    public PipelineBuilder addInputRail(InputRail rail) {
        return addInputRail(rail, RailMode.ENFORCE);
    }

    /**
     * Adds an input rail with an explicit execution mode (enforce or monitor).
     *
     * @param rail input rail to add
     * @param mode execution mode
     * @return this builder
     */
    public PipelineBuilder addInputRail(InputRail rail, RailMode mode) {
        Objects.requireNonNull(rail, "rail must not be null");
        this.inputRails.add(rail);
        if (mode != null && mode != RailMode.ENFORCE) {
            stepModes.put("input|" + rail.name(), mode);
        }
        return this;
    }

    /**
     * Adds multiple input rails to the pipeline.
     *
     * @param rails input rails to add
     * @return this builder
     */
    public PipelineBuilder addInputRails(InputRail... rails) {
        Arrays.stream(rails).forEach(this::addInputRail);
        return this;
    }

    /**
     * Adds a list of input rails to the pipeline.
     *
     * @param rails input rails to add
     * @return this builder
     */
    public PipelineBuilder addInputRails(List<InputRail> rails) {
        Objects.requireNonNull(rails, "rails must not be null");
        rails.forEach(this::addInputRail);
        return this;
    }

    /**
     * Adds an output rail to the pipeline.
     *
     * @param rail output rail to add
     * @return this builder
     */
    public PipelineBuilder addOutputRail(OutputRail rail) {
        return addOutputRail(rail, RailMode.ENFORCE);
    }

    /**
     * Adds an output rail with an explicit execution mode (enforce or monitor).
     *
     * @param rail output rail to add
     * @param mode execution mode
     * @return this builder
     */
    public PipelineBuilder addOutputRail(OutputRail rail, RailMode mode) {
        Objects.requireNonNull(rail, "rail must not be null");
        this.outputRails.add(rail);
        if (mode != null && mode != RailMode.ENFORCE) {
            stepModes.put("output|" + rail.name(), mode);
        }
        return this;
    }

    /**
     * Adds multiple output rails to the pipeline.
     *
     * @param rails output rails to add
     * @return this builder
     */
    public PipelineBuilder addOutputRails(OutputRail... rails) {
        Arrays.stream(rails).forEach(this::addOutputRail);
        return this;
    }

    /**
     * Adds a list of output rails to the pipeline.
     *
     * @param rails output rails to add
     * @return this builder
     */
    public PipelineBuilder addOutputRails(List<OutputRail> rails) {
        Objects.requireNonNull(rails, "rails must not be null");
        rails.forEach(this::addOutputRail);
        return this;
    }

    /**
     * Adds an explicit input {@link GuardrailStage} to the pipeline.
     *
     * <p>Stages and rails share the same priority ordering. A stage returns signals and/or
     * proposed text; the decision layer maps them to ALLOW, MODIFY, REVIEW or BLOCK.</p>
     *
     * @param stage input stage
     * @return this builder
     */
    public PipelineBuilder addInputStage(GuardrailStage stage) {
        return addInputStage(stage, RailMode.ENFORCE);
    }

    /** Adds an explicit input stage with an execution mode. */
    public PipelineBuilder addInputStage(GuardrailStage stage, RailMode mode) {
        Objects.requireNonNull(stage, "stage must not be null");
        this.inputStages.add(stage);
        if (mode != null && mode != RailMode.ENFORCE) {
            stepModes.put("input|" + stage.name(), mode);
        }
        return this;
    }

    /**
     * Adds multiple input stages.
     *
     * @param stages input stages
     * @return this builder
     */
    public PipelineBuilder addInputStages(GuardrailStage... stages) {
        Arrays.stream(Objects.requireNonNull(stages, "stages must not be null"))
                .forEach(this::addInputStage);
        return this;
    }

    /**
     * Adds an explicit output {@link GuardrailStage} to the pipeline.
     *
     * @param stage output stage
     * @return this builder
     */
    public PipelineBuilder addOutputStage(GuardrailStage stage) {
        return addOutputStage(stage, RailMode.ENFORCE);
    }

    /** Adds an explicit output stage with an execution mode. */
    public PipelineBuilder addOutputStage(GuardrailStage stage, RailMode mode) {
        Objects.requireNonNull(stage, "stage must not be null");
        this.outputStages.add(stage);
        if (mode != null && mode != RailMode.ENFORCE) {
            stepModes.put("output|" + stage.name(), mode);
        }
        return this;
    }

    /**
     * Sets the execution mode for a rail or stage name (applies to both phases). Used by YAML
     * adapters; explicit add overloads take precedence for their phase.
     *
     * @param stepName rail or stage name
     * @param mode     enforce or monitor
     * @return this builder
     */
    public PipelineBuilder mode(String stepName, RailMode mode) {
        Objects.requireNonNull(stepName, "stepName must not be null");
        Objects.requireNonNull(mode, "mode must not be null");
        stepModes.put("input|" + stepName, mode);
        stepModes.put("output|" + stepName, mode);
        return this;
    }

    /**
     * Adds multiple output stages.
     *
     * @param stages output stages
     * @return this builder
     */
    public PipelineBuilder addOutputStages(GuardrailStage... stages) {
        Arrays.stream(Objects.requireNonNull(stages, "stages must not be null"))
                .forEach(this::addOutputStage);
        return this;
    }

    /**
     * Sets the function invoked to produce a response when a rail blocks a request.
     *
     * @param handler function from context to blocked-response message
     * @return this builder
     */
    public PipelineBuilder onBlocked(Function<RailContext, String> handler) {
        this.blockedResponseHandler = Objects.requireNonNull(handler, "handler must not be null");
        return this;
    }

    /**
     * Sets a static blocked-response message.
     *
     * @param message the message returned when a rail blocks the request
     * @return this builder
     */
    public PipelineBuilder blockedResponse(String message) {
        Objects.requireNonNull(message, "message must not be null");
        this.defaultBlockedResponse = message;
        this.blockedResponseHandler = ctx -> message;
        return this;
    }

    /**
     * Sets the audit logger.
     *
     * @param auditLogger audit logger implementation
     * @return this builder
     */
    public PipelineBuilder auditLogger(AuditLogger auditLogger) {
        this.auditLogger = Objects.requireNonNull(auditLogger, "auditLogger must not be null");
        return this;
    }

    /**
     * Enables or disables audit event creation.
     *
     * @param auditEnabled {@code false} to skip audit logging entirely
     * @return this builder
     */
    public PipelineBuilder auditEnabled(boolean auditEnabled) {
        this.auditEnabled = auditEnabled;
        return this;
    }

    /**
     * Controls whether raw text is stored in audit entries.
     *
     * <p>Disabled by default: audit entries contain only rail, type and reason metadata. Enable
     * this only when the audit sink is approved to store user content.</p>
     *
     * @param includeAuditText {@code true} to store the evaluated text in audit entries
     * @return this builder
     */
    public PipelineBuilder includeAuditText(boolean includeAuditText) {
        this.includeAuditText = includeAuditText;
        return this;
    }

    /**
     * Sets the metrics collector.
     *
     * @param metrics metrics implementation
     * @return this builder
     */
    public PipelineBuilder metrics(GuardrailMetrics metrics) {
        this.metrics = Objects.requireNonNull(metrics, "metrics must not be null");
        return this;
    }

    /**
     * Configures the fail strategy.
     *
     * <p>When {@code true} (fail-open), a rail that throws an exception is skipped
     * and processing continues. When {@code false} (fail-closed, default), the
     * request is blocked on any rail error.</p>
     *
     * @param failOpen whether to fail open
     * @return this builder
     */
    public PipelineBuilder failOpen(boolean failOpen) {
        this.failOpen = failOpen;
        return this;
    }

    /**
     * Sets the risk model used by the default decision engine.
     *
     * <p>Ignored when a complete {@link #decisionEngine(DecisionEngine)} is supplied.</p>
     *
     * @param riskModel risk model; must not be {@code null}
     * @return this builder
     */
    public PipelineBuilder riskModel(RiskModel riskModel) {
        this.riskModel = Objects.requireNonNull(riskModel, "riskModel must not be null");
        return this;
    }

    /**
     * Sets the threshold profile used by the default decision engine.
     *
     * <p>Ignored when a complete {@link #decisionEngine(DecisionEngine)} is supplied.</p>
     *
     * @param thresholdProfile threshold profile; must not be {@code null}
     * @return this builder
     */
    public PipelineBuilder thresholdProfile(ThresholdProfile thresholdProfile) {
        this.thresholdProfile = Objects.requireNonNull(
                thresholdProfile, "thresholdProfile must not be null");
        return this;
    }

    /**
     * Supplies a complete decision engine, overriding {@link #riskModel(RiskModel)} and
     * {@link #thresholdProfile(ThresholdProfile)}.
     *
     * @param decisionEngine decision engine; must not be {@code null}
     * @return this builder
     */
    public PipelineBuilder decisionEngine(DecisionEngine decisionEngine) {
        this.decisionEngine = Objects.requireNonNull(
                decisionEngine, "decisionEngine must not be null");
        return this;
    }

    /**
     * Installs a validated policy set. The pipeline builds a {@link PolicyEngine} around its
     * decision engine.
     *
     * @param policySet validated policy rules
     * @return this builder
     */
    public PipelineBuilder policy(PolicySet policySet) {
        this.policySet = Objects.requireNonNull(policySet, "policySet must not be null");
        this.policyBundleRegistry = null;
        this.policyEngine = null;
        return this;
    }

    /**
     * Installs a multi-tenant policy bundle registry. Bundle selection uses the trusted
     * {@code tenant} policy fact; unknown tenants fail closed instead of falling back.
     *
     * @param bundleRegistry policy bundle registry with a default bundle
     * @return this builder
     */
    public PipelineBuilder policyBundles(PolicyBundleRegistry bundleRegistry) {
        this.policyBundleRegistry = Objects.requireNonNull(
                bundleRegistry, "bundleRegistry must not be null");
        this.policySet = null;
        this.policyEngine = null;
        return this;
    }

    /**
     * Installs a custom threshold profile registry used to resolve
     * {@code SET_THRESHOLD_PROFILE} policy rules.
     *
     * @param registry threshold profile registry
     * @return this builder
     */
    public PipelineBuilder thresholdProfiles(ThresholdProfileRegistry registry) {
        this.thresholdProfileRegistry = Objects.requireNonNull(
                registry, "thresholdProfileRegistry must not be null");
        return this;
    }

    /**
     * Supplies a complete policy engine, overriding a previously configured policy set.
     *
     * @param policyEngine policy engine; must not be {@code null}
     * @return this builder
     */
    public PipelineBuilder policyEngine(PolicyEngine policyEngine) {
        this.policyEngine = Objects.requireNonNull(policyEngine, "policyEngine must not be null");
        this.policySet = null;
        this.policyBundleRegistry = null;
        return this;
    }

    /**
     * Installs a hybrid escalation judge using default safety bounds.
     *
     * <p>The pattern-only path never calls the judge. It is invoked only for an ambiguous local
     * risk score or when a matched policy rule uses {@code REQUIRE_LLM_JUDGE}. The returned
     * verdict becomes an additional signal and can never by itself produce {@code ALLOW}.</p>
     *
     * @param escalationJudge judge implementation
     * @return this builder
     */
    public PipelineBuilder escalationJudge(EscalationJudge escalationJudge) {
        this.escalationJudge = Objects.requireNonNull(
                escalationJudge, "escalationJudge must not be null");
        return this;
    }

    /**
     * Installs a hybrid escalation judge with explicit bounds and fallback policy.
     *
     * @param escalationJudge judge implementation
     * @param escalationConfig escalation configuration
     * @return this builder
     */
    public PipelineBuilder escalationJudge(EscalationJudge escalationJudge,
                                           EscalationConfig escalationConfig) {
        this.escalationJudge = Objects.requireNonNull(
                escalationJudge, "escalationJudge must not be null");
        this.escalationConfig = Objects.requireNonNull(
                escalationConfig, "escalationConfig must not be null");
        return this;
    }

    /** Alias for {@link #escalationJudge(EscalationJudge)}. */
    public PipelineBuilder llmJudge(EscalationJudge escalationJudge) {
        return escalationJudge(escalationJudge);
    }

    /** Alias for {@link #escalationJudge(EscalationJudge, EscalationConfig)}. */
    public PipelineBuilder llmJudge(EscalationJudge escalationJudge,
                                    EscalationConfig escalationConfig) {
        return escalationJudge(escalationJudge, escalationConfig);
    }

    /**
     * Sets a custom canonical text normalizer and keeps the legacy single-view behaviour.
     *
     * <p>This preserves the pre-M3 contract: exactly one view, produced by the supplied
     * normalizer, is passed to detectors. Pass {@code text -> text} to disable normalization
     * entirely. To configure the full normalization-v2 view set, use
     * {@link #detectionViews(DetectionViewGenerator)} instead.</p>
     *
     * @param normalizer the normalizer to use; must not be {@code null}
     * @return this builder
     */
    public PipelineBuilder normalizer(TextNormalizer normalizer) {
        this.normalizer = Objects.requireNonNull(normalizer, "normalizer must not be null");
        this.viewGenerator = new SingleViewDetectionViewGenerator(normalizer);
        return this;
    }

    /**
     * Sets the detection-view generator used for both input and output phases.
     *
     * <p>Defaults to {@link DefaultDetectionViewGenerator} with the default normalizer and
     * limits. Use {@link DetectionViewGenerator#identity()} to disable all normalization.</p>
     *
     * @param viewGenerator view generator; must not be {@code null}
     * @return this builder
     */
    public PipelineBuilder detectionViews(DetectionViewGenerator viewGenerator) {
        this.viewGenerator = Objects.requireNonNull(viewGenerator, "viewGenerator must not be null");
        return this;
    }

    /**
     * Sets resource limits for the default detection-view generator.
     *
     * <p>Ignored when a custom generator was installed with
     * {@link #detectionViews(DetectionViewGenerator)} or a legacy custom normalizer with
     * {@link #normalizer(TextNormalizer)}.</p>
     *
     * @param limits view-generation limits; must not be {@code null}
     * @return this builder
     */
    public PipelineBuilder detectionViewLimits(DetectionViewLimits limits) {
        this.viewLimits = Objects.requireNonNull(limits, "limits must not be null");
        if (this.viewGenerator == null) {
            this.normalizer = new DefaultTextNormalizer();
        }
        return this;
    }

    /**
     * Enables or disables normalization and view generation.
     *
     * <p>Disabled means detectors receive the original text as the only view. This is an
     * explicit escape hatch for latency-sensitive deployments; PII detection already uses the
     * original text either way.</p>
     *
     * @param enabled {@code false} to disable normalization entirely
     * @return this builder
     */
    public PipelineBuilder normalizationEnabled(boolean enabled) {
        if (enabled) {
            this.normalizer = new DefaultTextNormalizer();
            this.viewGenerator = null;
        } else {
            this.normalizer = text -> text;
            this.viewGenerator = DetectionViewGenerator.identity();
        }
        return this;
    }

    /**
     * Builds the immutable {@link GuardrailPipeline}.
     *
     * <p>Rails are sorted by their {@link io.jguardrails.core.Rail#priority()} before execution.</p>
     *
     * @return configured pipeline
     */
    public GuardrailPipeline build() {
        List<InputRail> sortedInputRails = inputRails.stream()
                .sorted(Comparator.comparingInt(io.jguardrails.core.Rail::priority))
                .toList();
        List<OutputRail> sortedOutputRails = outputRails.stream()
                .sorted(Comparator.comparingInt(io.jguardrails.core.Rail::priority))
                .toList();

        Function<RailContext, String> handler = blockedResponseHandler != null
                ? blockedResponseHandler
                : ctx -> defaultBlockedResponse;

        DetectionViewGenerator generator = viewGenerator != null
                ? viewGenerator
                : new DefaultDetectionViewGenerator(normalizer, viewLimits);

        DecisionEngine engine = decisionEngine != null
                ? decisionEngine
                : new DecisionEngine(riskModel, thresholdProfile);

        ThresholdProfileRegistry effectiveProfiles = thresholdProfileRegistry != null
                ? thresholdProfileRegistry : ThresholdProfileRegistry.defaults();
        PolicyEngine effectivePolicy = policyEngine;
        if (effectivePolicy == null && policyBundleRegistry != null) {
            effectivePolicy = new PolicyEngine(policyBundleRegistry, engine, effectiveProfiles);
        } else if (effectivePolicy == null && policySet != null) {
            effectivePolicy = new PolicyEngine(policySet, engine, effectiveProfiles);
        }

        JudgeOrchestrator judgeOrchestrator = escalationJudge != null
                ? new JudgeOrchestrator(escalationJudge, escalationConfig)
                : null;

        PipelineConfig config = new PipelineConfig(
                sortedInputRails,
                sortedOutputRails,
                handler,
                auditLogger,
                auditEnabled,
                includeAuditText,
                metrics,
                failOpen,
                defaultBlockedResponse,
                normalizer,
                generator,
                inputStages,
                outputStages,
                engine,
                effectivePolicy,
                judgeOrchestrator,
                stepModes
        );

        return new GuardrailPipeline(config);
    }
}
