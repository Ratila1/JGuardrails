package io.jguardrails.pipeline;

import io.jguardrails.audit.AuditEntry;
import io.jguardrails.core.BlockedRequestException;
import io.jguardrails.core.InputRail;
import io.jguardrails.core.OutputRail;
import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailMode;
import io.jguardrails.core.RailResult;
import io.jguardrails.decision.Decision;
import io.jguardrails.decision.DecisionAction;
import io.jguardrails.decision.DecisionEngine;
import io.jguardrails.judge.JudgeEvaluation;
import io.jguardrails.judge.JudgeOrchestrator;
import io.jguardrails.metrics.MetricsContext;
import io.jguardrails.normalize.DetectionView;
import io.jguardrails.normalize.DetectionViews;
import io.jguardrails.normalize.TextNormalizer;
import io.jguardrails.policy.PolicyEngine;
import io.jguardrails.policy.PolicyEvaluation;
import io.jguardrails.risk.RiskBuckets;
import io.jguardrails.signal.Severity;
import io.jguardrails.signal.Signal;
import io.jguardrails.signal.SignalCollector;
import io.jguardrails.stage.GuardrailStage;
import io.jguardrails.stage.RailStageAdapter;
import io.jguardrails.stage.StageInput;
import io.jguardrails.stage.StagePhase;
import io.jguardrails.stage.StageResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/**
 * The central guardrail pipeline.
 *
 * <p>Processes text through a priority-ordered chain of legacy rails and explicit
 * {@link GuardrailStage}s. Each step produces signals; the {@link DecisionEngine} turns all
 * signals accumulated so far into an {@link DecisionAction}.</p>
 *
 * <ul>
 *   <li>{@code ALLOW} — continue with the current text;</li>
 *   <li>{@code MODIFY} — apply the sanitizer's proposed text and continue;</li>
 *   <li>{@code REVIEW} — stop automatic processing and mark the result for manual review;</li>
 *   <li>{@code BLOCK} — stop and return the blocked response.</li>
 * </ul>
 *
 * <p><strong>Important:</strong> the pipeline does <em>not</em> call the LLM itself.
 * That is the responsibility of the calling code or an adapter (Spring AI, LangChain4j).
 * Check {@link PipelineExecutionResult#isStopped()} before forwarding text to an LLM.</p>
 *
 * <p>Create instances via the fluent builder:</p>
 * <pre>{@code
 * GuardrailPipeline pipeline = GuardrailPipeline.builder()
 *     .addInputRail(JailbreakDetector.builder().build())
 *     .addInputRail(PiiMasker.builder()
 *         .entities(PiiEntity.EMAIL, PiiEntity.PHONE)
 *         .build())
 *     .addOutputRail(ToxicityChecker.builder().build())
 *     .onBlocked(ctx -> "Sorry, I cannot process this request.")
 *     .build();
 *
 * PipelineExecutionResult inputResult = pipeline.processInput(userMessage, context);
 * if (inputResult.isStopped()) {
 *     return inputResult.getText();
 * }
 *
 * String llmResponse = myLlmClient.chat(inputResult.getText());
 * PipelineExecutionResult outputResult = pipeline.processOutput(llmResponse, userMessage, context);
 * return outputResult.getText();
 * }</pre>
 *
 * <p>This class is immutable and thread-safe.</p>
 */
public final class GuardrailPipeline implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(GuardrailPipeline.class);

    private final PipelineConfig config;
    private final DecisionEngine decisionEngine;
    private final PolicyEngine policyEngine;
    private final JudgeOrchestrator judgeOrchestrator;
    private final List<PipelineStep> inputSteps;
    private final List<PipelineStep> outputSteps;

    GuardrailPipeline(PipelineConfig config) {
        this.config = Objects.requireNonNull(config, "config must not be null");
        this.decisionEngine = Objects.requireNonNull(
                config.getDecisionEngine(), "decisionEngine must not be null");
        this.policyEngine = config.getPolicyEngine();
        this.judgeOrchestrator = config.getJudgeOrchestrator();
        this.inputSteps = buildInputSteps(config);
        this.outputSteps = buildOutputSteps(config);
    }

    private static List<PipelineStep> buildInputSteps(PipelineConfig config) {
        List<PipelineStep> steps = new ArrayList<>();
        for (InputRail rail : config.getInputRails()) {
            steps.add(PipelineStep.inputRail(rail,
                    config.modeFor("input", rail.name())));
        }
        for (GuardrailStage stage : config.getInputStages()) {
            steps.add(PipelineStep.stage(stage,
                    config.modeFor("input", stage.name())));
        }
        steps.sort(Comparator.comparingInt(PipelineStep::priority));
        return List.copyOf(steps);
    }

    private static List<PipelineStep> buildOutputSteps(PipelineConfig config) {
        List<PipelineStep> steps = new ArrayList<>();
        for (OutputRail rail : config.getOutputRails()) {
            steps.add(PipelineStep.outputRail(rail,
                    config.modeFor("output", rail.name())));
        }
        for (GuardrailStage stage : config.getOutputStages()) {
            steps.add(PipelineStep.stage(stage,
                    config.modeFor("output", stage.name())));
        }
        steps.sort(Comparator.comparingInt(PipelineStep::priority));
        return List.copyOf(steps);
    }

    // -------------------------------------------------------------------------
    // Factory
    // -------------------------------------------------------------------------

    /**
     * Creates a new pipeline builder.
     *
     * @return new builder
     */
    public static PipelineBuilder builder() {
        return new PipelineBuilder();
    }

    // -------------------------------------------------------------------------
    // Pipeline execution
    // -------------------------------------------------------------------------

    /**
     * Releases runtime resources owned by this pipeline, including the escalation judge thread
     * pool.
     */
    @Override
    public void close() {
        if (judgeOrchestrator != null) {
            judgeOrchestrator.close();
        }
    }

    /**
     * Returns the configured safe blocked-response message for the supplied context.
     *
     * @param context execution context
     * @return configured blocked response
     */
    public String blockedResponse(RailContext context) {
        Objects.requireNonNull(context, "context must not be null");
        return config.getBlockedResponseHandler().apply(context);
    }

    /**
     * Processes user input through all configured input rails and stages.
     *
     * @param input   user message text
     * @param context execution context
     * @return execution result; check {@link PipelineExecutionResult#isStopped()} before calling
     *         an LLM
     */
    public PipelineExecutionResult processInput(String input, RailContext context) {
        Objects.requireNonNull(input, "input must not be null");
        Objects.requireNonNull(context, "context must not be null");
        try (MdcScope ignored = MdcScope.open(context)) {
            return processInputInternal(input, context);
        }
    }

    private PipelineExecutionResult processInputInternal(String input, RailContext context) {
        Instant start = Instant.now();
        List<RailResult> railResults = new ArrayList<>();
        SignalCollector signals = new SignalCollector();
        String currentText = input;
        Decision decision = null;
        PolicyEvaluation policyEvaluation = null;
        JudgeEvaluation judgeEvaluation = JudgeEvaluation.notRequested();
        boolean modificationApplied = false;
        boolean judgeChanged = false;
        List<MonitorEvent> monitorEvents = new ArrayList<>();

        // Attach metrics for detectors and generate the complete view set once for this phase.
        // PII masking rails always receive the un-normalized currentText (original).
        MetricsContext.attach(context, config.getMetrics());
        if (judgeOrchestrator != null) {
            config.getMetrics().recordJudgeOpportunity();
        }
        DetectionViews views = config.getViewGenerator().generate(input);
        context.setAttribute(TextNormalizer.CONTEXT_KEY, views.canonical().text());
        context.setAttribute(DetectionViews.INPUT_CONTEXT_KEY, views);
        recordViewGeneration(views);
        log.debug("Input detection views generated (count={}, canonicalLength={})",
                views.size(), views.canonical().text().length());

        for (PipelineStep step : inputSteps) {
            if (!step.isEnabled()) {
                continue;
            }
            try {
                RailResult railResult = null;
                StageResult stepResult;
                if (step.isInputRail()) {
                    railResult = step.inputRail().process(currentText, context);
                    if (railResult == null) {
                        throw new IllegalStateException("Rail returned null result");
                    }
                    railResults.add(railResult);
                    stepResult = RailStageAdapter.toStageResult(
                            step.name(), step.signalCategory(), railResult);
                    logRailResult("INPUT", step.name(), railResult);
                } else {
                    stepResult = step.stage().evaluate(
                            new StageInput(StagePhase.INPUT, currentText, input, views), context);
                    if (stepResult == null) {
                        throw new IllegalStateException("Stage returned null result");
                    }
                    logStageResult("INPUT", step.name(), stepResult);
                }
                if (step.mode() == RailMode.MONITOR) {
                    monitorEvents.add(recordMonitor("input", step, stepResult, railResult,
                            input, context));
                    continue;
                }
                addSignals(signals, stepResult);

                DecisionOutcome outcome = decide(signals, context);
                decision = outcome.decision();
                policyEvaluation = outcome.policyEvaluation();
                if (decision.action() == DecisionAction.REVIEW) {
                    JudgeStep judged = applyJudge(StagePhase.INPUT, currentText, outcome,
                            signals, context, judgeEvaluation);
                    outcome = judged.outcome();
                    judgeEvaluation = judged.evaluation();
                    judgeChanged = judged.decisionChanged();
                    decision = outcome.decision();
                    policyEvaluation = outcome.policyEvaluation();
                }
                logDecision("INPUT", step.name(), decision);

                if (decision.action() == DecisionAction.BLOCK) {
                    String decisionSource = decisionSource(step.name(), judgeEvaluation,
                            judgeChanged);
                    RailResult blockingResult = railResult != null && railResult.isBlocked()
                            && !judgeChanged
                            ? railResult
                            : RailResult.block(decisionSource,
                                    stopReason(stepResult, decision));
                    config.getMetrics().recordBlock(decisionSource);
                    recordDecision(decision);
                    auditBlocked(input, decisionSource, blockingResult.reason(),
                            context, decision);
                    String blockedResponse = config.getBlockedResponseHandler().apply(context);
                    return buildResult(blockedResponse, input, true, blockingResult,
                            railResults, signals, views, decision, policyEvaluation,
                            judgeEvaluation, monitorEvents, start);
                }

                if (decision.action() == DecisionAction.REVIEW) {
                    String decisionSource = decisionSource(step.name(), judgeEvaluation,
                            judgeChanged);
                    config.getMetrics().recordReview(decisionSource);
                    recordDecision(decision);
                    auditReview(input, decisionSource, decision.explanation(),
                            context, decision);
                    String blockedResponse = config.getBlockedResponseHandler().apply(context);
                    return buildResult(blockedResponse, input, false, null,
                            railResults, signals, views, decision, policyEvaluation,
                            judgeEvaluation, monitorEvents, start);
                }

                if (decision.action() == DecisionAction.MODIFY) {
                    String modifiedText = stepResult.modifiedText();
                    if (modifiedText == null) {
                        if (!modificationApplied) {
                            decision = failClosedModifyDecision(decision);
                            String decisionSource = decisionSource(step.name(), judgeEvaluation,
                                    judgeChanged);
                            config.getMetrics().recordReview(decisionSource);
                            recordDecision(decision);
                            auditReview(input, decisionSource, decision.explanation(),
                                    context, decision);
                            String blockedResponse =
                                    config.getBlockedResponseHandler().apply(context);
                            return buildResult(blockedResponse, input, false, null,
                                    railResults, signals, views, decision, policyEvaluation,
                                    judgeEvaluation, monitorEvents, start);
                        }
                    } else {
                        String reason = stepResult.reason() != null
                                ? stepResult.reason()
                                : decision.explanation();
                        config.getMetrics().recordModification(step.name());
                        auditModified(input, modifiedText, step.name(), reason,
                                context, decision);
                        currentText = modifiedText;
                        modificationApplied = true;
                    }
                }
            } catch (Exception e) {
                log.error("Step '{}' threw an exception during input processing: {}",
                        step.name(), e.getClass().getSimpleName());
                config.getMetrics().recordError(step.name());
                if (step.mode() == RailMode.MONITOR) {
                    log.warn("Monitor mode: ignoring failure in step '{}'", step.name());
                    config.getMetrics().recordMonitor("input", step.name(), "ERROR");
                    auditError(input, step.name(), e, context, decision);
                    continue;
                }
                if (!config.isFailOpen()) {
                    signals.add(errorSignal(step, e));
                    DecisionOutcome outcome = decide(signals, context);
                    decision = outcome.decision();
                    policyEvaluation = outcome.policyEvaluation();
                    RailResult errorResult = RailResult.block(step.name(),
                            "Guardrail rail failed: " + e.getClass().getSimpleName());
                    config.getMetrics().recordBlock(step.name());
                    recordDecision(decision);
                    auditError(input, step.name(), e, context, decision);
                    auditBlocked(input, step.name(), errorResult.reason(), context, decision);
                    String errorResponse = config.getBlockedResponseHandler().apply(context);
                    return buildResult(errorResponse, input, true, errorResult,
                            railResults, signals, views, decision, policyEvaluation,
                            judgeEvaluation, monitorEvents, start);
                }
                log.warn("Fail-open: skipping step '{}' after error", step.name());
                config.getMetrics().recordFailOpen(step.name());
                auditError(input, step.name(), e, context, decision);
            }
        }

        DecisionOutcome outcome = decide(signals, context);
        JudgeStep judged = applyJudge(StagePhase.INPUT, currentText, outcome, signals, context,
                judgeEvaluation);
        outcome = judged.outcome();
        judgeEvaluation = judged.evaluation();
        judgeChanged = judged.decisionChanged();
        decision = outcome.decision();
        policyEvaluation = outcome.policyEvaluation();
        if (decision.action() == DecisionAction.BLOCK) {
            String stepName = decisionSource(finalDecisionSource(), judgeEvaluation,
                    judgeChanged);
            RailResult blockingResult = RailResult.block(stepName, decision.explanation());
            config.getMetrics().recordBlock(stepName);
            recordDecision(decision);
            auditBlocked(input, stepName, blockingResult.reason(), context, decision);
            String blockedResponse = config.getBlockedResponseHandler().apply(context);
            return buildResult(blockedResponse, input, true, blockingResult,
                    railResults, signals, views, decision, policyEvaluation,
                    judgeEvaluation, monitorEvents, start);
        }
        if (decision.action() == DecisionAction.REVIEW) {
            String stepName = decisionSource(finalDecisionSource(), judgeEvaluation,
                    judgeChanged);
            config.getMetrics().recordReview(stepName);
            recordDecision(decision);
            auditReview(input, stepName, decision.explanation(), context, decision);
            String blockedResponse = config.getBlockedResponseHandler().apply(context);
            return buildResult(blockedResponse, input, false, null,
                    railResults, signals, views, decision, policyEvaluation,
                    judgeEvaluation, monitorEvents, start);
        }
        recordDecision(decision);
        config.getMetrics().recordPass("input");
        return buildResult(currentText, input, false, null,
                railResults, signals, views, decision, policyEvaluation, judgeEvaluation, monitorEvents, start);
    }

    /**
     * Processes LLM output through all configured output rails and stages.
     *
     * @param output        LLM response text
     * @param originalInput the original user request (for relevance checks)
     * @param context       execution context
     * @return execution result with processed text
     */
    public PipelineExecutionResult processOutput(String output, String originalInput,
                                                 RailContext context) {
        Objects.requireNonNull(output, "output must not be null");
        Objects.requireNonNull(originalInput, "originalInput must not be null");
        Objects.requireNonNull(context, "context must not be null");
        try (MdcScope ignored = MdcScope.open(context)) {
            return processOutputInternal(output, originalInput, context);
        }
    }

    private PipelineExecutionResult processOutputInternal(String output, String originalInput,
                                                          RailContext context) {
        Instant start = Instant.now();
        List<RailResult> railResults = new ArrayList<>();
        SignalCollector signals = new SignalCollector();
        String currentText = output;
        Decision decision = null;
        PolicyEvaluation policyEvaluation = null;
        JudgeEvaluation judgeEvaluation = JudgeEvaluation.notRequested();
        boolean modificationApplied = false;
        boolean judgeChanged = false;
        List<MonitorEvent> monitorEvents = new ArrayList<>();

        // Output rails get their own view set; input views remain available under their key.
        MetricsContext.attach(context, config.getMetrics());
        if (judgeOrchestrator != null) {
            config.getMetrics().recordJudgeOpportunity();
        }
        DetectionViews views = config.getViewGenerator().generate(output);
        context.setAttribute(DetectionViews.OUTPUT_CONTEXT_KEY, views);
        recordViewGeneration(views);
        log.debug("Output detection views generated (count={}, canonicalLength={})",
                views.size(), views.canonical().text().length());

        for (PipelineStep step : outputSteps) {
            if (!step.isEnabled()) {
                continue;
            }
            try {
                RailResult railResult = null;
                StageResult stepResult;
                if (step.isOutputRail()) {
                    railResult = step.outputRail().process(currentText, originalInput, context);
                    if (railResult == null) {
                        throw new IllegalStateException("Rail returned null result");
                    }
                    railResults.add(railResult);
                    stepResult = RailStageAdapter.toStageResult(
                            step.name(), step.signalCategory(), railResult);
                    logRailResult("OUTPUT", step.name(), railResult);
                } else {
                    stepResult = step.stage().evaluate(
                            new StageInput(StagePhase.OUTPUT, currentText, originalInput, views),
                            context);
                    if (stepResult == null) {
                        throw new IllegalStateException("Stage returned null result");
                    }
                    logStageResult("OUTPUT", step.name(), stepResult);
                }
                if (step.mode() == RailMode.MONITOR) {
                    monitorEvents.add(recordMonitor("output", step, stepResult, railResult,
                            output, context));
                    continue;
                }
                addSignals(signals, stepResult);

                DecisionOutcome outcome = decide(signals, context);
                decision = outcome.decision();
                policyEvaluation = outcome.policyEvaluation();
                if (decision.action() == DecisionAction.REVIEW) {
                    JudgeStep judged = applyJudge(StagePhase.OUTPUT, currentText, outcome,
                            signals, context, judgeEvaluation);
                    outcome = judged.outcome();
                    judgeEvaluation = judged.evaluation();
                    judgeChanged = judged.decisionChanged();
                    decision = outcome.decision();
                    policyEvaluation = outcome.policyEvaluation();
                }
                logDecision("OUTPUT", step.name(), decision);

                if (decision.action() == DecisionAction.BLOCK) {
                    String decisionSource = decisionSource(step.name(), judgeEvaluation,
                            judgeChanged);
                    RailResult blockingResult = railResult != null && railResult.isBlocked()
                            && !judgeChanged
                            ? railResult
                            : RailResult.block(decisionSource,
                                    stopReason(stepResult, decision));
                    config.getMetrics().recordBlock(decisionSource);
                    recordDecision(decision);
                    auditBlocked(output, decisionSource, blockingResult.reason(),
                            context, decision);
                    String blockedResponse = config.getBlockedResponseHandler().apply(context);
                    return buildResult(blockedResponse, output, true, blockingResult,
                            railResults, signals, views, decision, policyEvaluation,
                            judgeEvaluation, monitorEvents, start);
                }

                if (decision.action() == DecisionAction.REVIEW) {
                    String decisionSource = decisionSource(step.name(), judgeEvaluation,
                            judgeChanged);
                    config.getMetrics().recordReview(decisionSource);
                    recordDecision(decision);
                    auditReview(output, decisionSource, decision.explanation(),
                            context, decision);
                    String blockedResponse = config.getBlockedResponseHandler().apply(context);
                    return buildResult(blockedResponse, output, false, null,
                            railResults, signals, views, decision, policyEvaluation,
                            judgeEvaluation, monitorEvents, start);
                }

                if (decision.action() == DecisionAction.MODIFY) {
                    String modifiedText = stepResult.modifiedText();
                    if (modifiedText == null) {
                        if (!modificationApplied) {
                            decision = failClosedModifyDecision(decision);
                            String decisionSource = decisionSource(step.name(), judgeEvaluation,
                                    judgeChanged);
                            config.getMetrics().recordReview(decisionSource);
                            recordDecision(decision);
                            auditReview(output, decisionSource, decision.explanation(),
                                    context, decision);
                            String blockedResponse =
                                    config.getBlockedResponseHandler().apply(context);
                            return buildResult(blockedResponse, output, false, null,
                                    railResults, signals, views, decision, policyEvaluation,
                                    judgeEvaluation, monitorEvents, start);
                        }
                    } else {
                        String reason = stepResult.reason() != null
                                ? stepResult.reason()
                                : decision.explanation();
                        config.getMetrics().recordModification(step.name());
                        auditModified(output, modifiedText, step.name(), reason,
                                context, decision);
                        currentText = modifiedText;
                        modificationApplied = true;
                    }
                }
            } catch (Exception e) {
                log.error("Step '{}' threw an exception during output processing: {}",
                        step.name(), e.getClass().getSimpleName());
                config.getMetrics().recordError(step.name());
                if (step.mode() == RailMode.MONITOR) {
                    log.warn("Monitor mode: ignoring failure in step '{}'", step.name());
                    config.getMetrics().recordMonitor("output", step.name(), "ERROR");
                    auditError(output, step.name(), e, context, decision);
                    continue;
                }
                if (!config.isFailOpen()) {
                    signals.add(errorSignal(step, e));
                    DecisionOutcome outcome = decide(signals, context);
                    decision = outcome.decision();
                    policyEvaluation = outcome.policyEvaluation();
                    RailResult errorResult = RailResult.block(step.name(),
                            "Guardrail rail failed: " + e.getClass().getSimpleName());
                    config.getMetrics().recordBlock(step.name());
                    recordDecision(decision);
                    auditError(output, step.name(), e, context, decision);
                    auditBlocked(output, step.name(), errorResult.reason(), context, decision);
                    String errorResponse = config.getBlockedResponseHandler().apply(context);
                    return buildResult(errorResponse, output, true, errorResult,
                            railResults, signals, views, decision, policyEvaluation,
                            judgeEvaluation, monitorEvents, start);
                }
                log.warn("Fail-open: skipping step '{}' after error", step.name());
                config.getMetrics().recordFailOpen(step.name());
                auditError(output, step.name(), e, context, decision);
            }
        }

        DecisionOutcome outcome = decide(signals, context);
        JudgeStep judged = applyJudge(StagePhase.OUTPUT, currentText, outcome, signals, context,
                judgeEvaluation);
        outcome = judged.outcome();
        judgeEvaluation = judged.evaluation();
        judgeChanged = judged.decisionChanged();
        decision = outcome.decision();
        policyEvaluation = outcome.policyEvaluation();
        if (decision.action() == DecisionAction.BLOCK) {
            String stepName = decisionSource(finalDecisionSource(), judgeEvaluation,
                    judgeChanged);
            RailResult blockingResult = RailResult.block(stepName, decision.explanation());
            config.getMetrics().recordBlock(stepName);
            recordDecision(decision);
            auditBlocked(output, stepName, blockingResult.reason(), context, decision);
            String blockedResponse = config.getBlockedResponseHandler().apply(context);
            return buildResult(blockedResponse, output, true, blockingResult,
                    railResults, signals, views, decision, policyEvaluation,
                    judgeEvaluation, monitorEvents, start);
        }
        if (decision.action() == DecisionAction.REVIEW) {
            String stepName = decisionSource(finalDecisionSource(), judgeEvaluation,
                    judgeChanged);
            config.getMetrics().recordReview(stepName);
            recordDecision(decision);
            auditReview(output, stepName, decision.explanation(), context, decision);
            String blockedResponse = config.getBlockedResponseHandler().apply(context);
            return buildResult(blockedResponse, output, false, null,
                    railResults, signals, views, decision, policyEvaluation,
                    judgeEvaluation, monitorEvents, start);
        }
        recordDecision(decision);
        config.getMetrics().recordPass("output");
        return buildResult(currentText, output, false, null,
                railResults, signals, views, decision, policyEvaluation,
                judgeEvaluation, monitorEvents, start);
    }

    /**
     * Executes a full guardrail-guarded LLM interaction in a single call.
     *
     * <p>The {@code llmInvoker} function is called only if input processing is not stopped
     * (ALLOW or MODIFY). Its output is then passed through output rails.</p>
     *
     * @param userInput   the raw user message
     * @param context     execution context
     * @param llmInvoker  function that calls the LLM and returns its response
     * @return the final safe response (or blocked-response message)
     * @throws BlockedRequestException if throwOnBlock is configured (not default)
     */
    public String execute(String userInput, RailContext context,
                          Function<String, String> llmInvoker) {
        Objects.requireNonNull(userInput, "userInput must not be null");
        Objects.requireNonNull(context, "context must not be null");
        Objects.requireNonNull(llmInvoker, "llmInvoker must not be null");

        PipelineExecutionResult inputResult = processInput(userInput, context);
        if (inputResult.isStopped()) {
            return inputResult.getText();
        }

        String llmResponse = llmInvoker.apply(inputResult.getText());

        PipelineExecutionResult outputResult = processOutput(llmResponse, userInput, context);
        return outputResult.getText();
    }

    // -------------------------------------------------------------------------
    // Internal helpers
    // -------------------------------------------------------------------------

    /**
     * Evaluates a set of signals with the pipeline's decision/policy engine without running
     * text rails. Used by extension layers such as tool-call guardrails.
     *
     * @param signals additional signals
     * @param context execution context
     * @return final decision (or deduplicated risk decision when no policy is configured)
     */
    public Decision evaluateSignals(java.util.Collection<Signal> signals, RailContext context) {
        Objects.requireNonNull(signals, "signals must not be null");
        Objects.requireNonNull(context, "context must not be null");
        SignalCollector collector = new SignalCollector();
        for (Signal signal : signals) {
            collector.add(signal);
        }
        return decide(collector, context).decision();
    }

    /**
     * Evaluates additional signals through the full decision/audit/metrics path without running
     * text rails, for extension layers such as tool-call guardrails.
     *
     * @param signals        additional guard signals
     * @param originalText   original content being guarded
     * @param resultingText  proposed sanitized content, or {@code null} when none is available
     * @param context        execution context
     * @param stepName       guard step name used in metrics and audit
     * @return complete pipeline result with decision, signals, metrics and audit side effects
     */
    public PipelineExecutionResult evaluateAdditionalSignals(
            java.util.Collection<Signal> signals, String originalText, String resultingText,
            RailContext context, String stepName) {
        Objects.requireNonNull(signals, "signals must not be null");
        Objects.requireNonNull(originalText, "originalText must not be null");
        Objects.requireNonNull(context, "context must not be null");
        String source = stepName == null || stepName.isBlank() ? "additional-guard" : stepName;
        Instant start = Instant.now();
        SignalCollector collector = new SignalCollector();
        for (Signal signal : signals) {
            collector.add(signal);
        }
        if (judgeOrchestrator != null) {
            config.getMetrics().recordJudgeOpportunity();
        }
        DecisionOutcome outcome = decide(collector, context);
        JudgeStep judged = applyJudge(StagePhase.INPUT,
                resultingText != null ? resultingText : originalText,
                outcome, collector, context, JudgeEvaluation.notRequested());
        outcome = judged.outcome();
        JudgeEvaluation judgeEvaluation = judged.evaluation();
        List<MonitorEvent> monitorEvents = List.of();
        Decision decision = outcome.decision();
        PolicyEvaluation policyEvaluation = outcome.policyEvaluation();
        String effectiveSource = decisionSource(source, judgeEvaluation,
                judged.decisionChanged());

        if (decision.action() == DecisionAction.BLOCK) {
            RailResult blockingResult = RailResult.block(effectiveSource, decision.explanation());
            config.getMetrics().recordBlock(effectiveSource);
            recordDecision(decision);
            auditBlocked(originalText, effectiveSource, blockingResult.reason(), context, decision);
            return buildResult(config.getBlockedResponseHandler().apply(context), originalText,
                    true, blockingResult, List.of(), collector, null, decision,
                    policyEvaluation, judgeEvaluation, monitorEvents, start);
        }
        if (decision.action() == DecisionAction.REVIEW) {
            config.getMetrics().recordReview(effectiveSource);
            recordDecision(decision);
            auditReview(originalText, effectiveSource, decision.explanation(), context, decision);
            return buildResult(config.getBlockedResponseHandler().apply(context), originalText,
                    false, null, List.of(), collector, null, decision, policyEvaluation,
                    judgeEvaluation, monitorEvents, start);
        }
        if (decision.action() == DecisionAction.MODIFY) {
            if (resultingText == null) {
                decision = failClosedModifyDecision(decision);
                config.getMetrics().recordReview(effectiveSource);
                recordDecision(decision);
                auditReview(originalText, effectiveSource, decision.explanation(), context,
                        decision);
                return buildResult(config.getBlockedResponseHandler().apply(context),
                        originalText, false, null, List.of(), collector, null, decision,
                        policyEvaluation, judgeEvaluation, monitorEvents, start);
            }
            config.getMetrics().recordModification(effectiveSource);
            auditModified(originalText, resultingText, effectiveSource, decision.explanation(),
                    context, decision);
            recordDecision(decision);
            return buildResult(resultingText, originalText, false, null, List.of(), collector,
                    null, decision, policyEvaluation, judgeEvaluation, monitorEvents, start);
        }
        recordDecision(decision);
        config.getMetrics().recordPass("additional");
        return buildResult(resultingText == null ? originalText : resultingText, originalText,
                false, null, List.of(), collector, null, decision, policyEvaluation,
                judgeEvaluation, monitorEvents, start);
    }

    private DecisionOutcome decide(SignalCollector signals, RailContext context) {
        if (policyEngine != null) {
            PolicyEvaluation evaluation = policyEngine.evaluate(signals.signals(), context);
            recordPolicyMetrics(evaluation);
            return new DecisionOutcome(evaluation.decision(), evaluation);
        }
        return new DecisionOutcome(decisionEngine.decide(signals.signals()), null);
    }

    private void recordPolicyMetrics(PolicyEvaluation evaluation) {
        var metrics = config.getMetrics();
        metrics.recordPolicyEvaluation(evaluation.policyVersion(),
                evaluation.matchedRules().size());
        for (var match : evaluation.matchedRules()) {
            metrics.recordPolicyMatch(match.rule().id(), match.rule().action().name());
        }
    }

    private JudgeStep applyJudge(StagePhase phase, String text, DecisionOutcome outcome,
                                 SignalCollector signals, RailContext context,
                                 JudgeEvaluation previous) {
        if (judgeOrchestrator == null || previous.escalated()) {
            return new JudgeStep(outcome, previous, false);
        }
        Decision decision = outcome.decision();
        if (decision.action() == DecisionAction.BLOCK || decision.risk().hardDeny()) {
            return new JudgeStep(outcome, previous, false);
        }
        boolean policyRequested = outcome.policyEvaluation() != null
                && outcome.policyEvaluation().llmJudgeRequested();
        JudgeEvaluation evaluation = judgeOrchestrator.evaluate(phase, text,
                decision.riskScore(), signals.signals(), context, policyRequested);
        if (!evaluation.escalated()) {
            return new JudgeStep(outcome, evaluation, false);
        }
        recordJudgeMetrics(evaluation);
        if (!evaluation.hasSignal()) {
            return new JudgeStep(outcome, evaluation, false);
        }
        signals.add(evaluation.signal());
        DecisionOutcome updated = decide(signals, context);
        boolean decisionChanged = updated.decision().action() != decision.action();
        return new JudgeStep(updated, evaluation, decisionChanged);
    }

    private void recordJudgeMetrics(JudgeEvaluation evaluation) {
        var metrics = config.getMetrics();
        metrics.recordJudgeEscalation(evaluation.trigger());
        if (evaluation.cacheHit()) {
            metrics.recordJudgeCacheHit();
        }
        if (evaluation.fallback()) {
            metrics.recordJudgeFallback(evaluation.fallbackReason());
        }
        if (evaluation.called()) {
            metrics.recordJudgeTokens(evaluation.promptTokens(), evaluation.completionTokens());
            metrics.recordJudgeCost(evaluation.estimatedCostUsd());
        }
    }

    private String decisionSource(String fallbackSource, JudgeEvaluation evaluation,
                                  boolean judgeChanged) {
        return judgeChanged ? "llm-judge" : fallbackSource;
    }

    private static Decision failClosedModifyDecision(Decision decision) {
        List<String> reasons = new ArrayList<>(decision.reasons());
        reasons.add("MODIFY decision without replacement text converted to REVIEW (fail-closed)");
        return new Decision(DecisionAction.REVIEW, decision.risk(), decision.profileName(),
                reasons, decision.appliedPolicies());
    }

    private String finalDecisionSource() {
        return policyEngine != null ? "policy" : "decision-engine";
    }

    private PipelineExecutionResult buildResult(
            String text, String originalText, boolean blocked, RailResult blockingResult,
            List<RailResult> railResults, SignalCollector signals, DetectionViews views,
            Decision decision, PolicyEvaluation policyEvaluation, JudgeEvaluation judgeEvaluation,
            List<MonitorEvent> monitorEvents, Instant start) {
        return PipelineExecutionResult.builder()
                .text(text)
                .originalText(originalText)
                .blocked(blocked)
                .blockingResult(blockingResult)
                .railResults(railResults)
                .signals(signals.signals())
                .detectionViews(views)
                .decision(decision)
                .policyEvaluation(policyEvaluation)
                .judgeEvaluation(judgeEvaluation != null && judgeEvaluation.escalated()
                        ? judgeEvaluation : null)
                .monitorEvents(monitorEvents == null ? List.of() : monitorEvents)
                .executionTime(Duration.between(start, Instant.now()))
                .build();
    }

    private MonitorEvent recordMonitor(String phase, PipelineStep step, StageResult stepResult,
                                       RailResult railResult, String originalText,
                                       RailContext context) {
        DecisionAction proposed = proposedMonitorAction(stepResult, railResult);
        String reason = railResult != null && railResult.reason() != null
                ? railResult.reason()
                : stepResult.reason();
        MonitorEvent event = new MonitorEvent(phase, step.name(), step.signalCategory(),
                proposed, reason, stepResult.signals());
        config.getMetrics().recordMonitor(phase, step.name(), proposed.name());
        if (config.isAuditEnabled()) {
            config.getAuditLogger().log(AuditEntry.monitored(
                    auditText(originalText), step.name(), reason,
                    correlationId(context), sessionId(context), proposed.name()));
        }
        log.warn("{}", event.warning());
        return event;
    }

    private static DecisionAction proposedMonitorAction(StageResult stepResult,
                                                         RailResult railResult) {
        if (railResult != null) {
            if (railResult.isBlocked()) {
                return DecisionAction.BLOCK;
            }
            if (railResult.isModified()) {
                return DecisionAction.MODIFY;
            }
            return DecisionAction.ALLOW;
        }
        if (stepResult.modifiedText() != null) {
            return DecisionAction.MODIFY;
        }
        if (stepResult.signals().stream().anyMatch(Signal::isHardDeny)) {
            return DecisionAction.BLOCK;
        }
        if (!stepResult.signals().isEmpty()) {
            return DecisionAction.REVIEW;
        }
        return DecisionAction.ALLOW;
    }

    private record DecisionOutcome(Decision decision, PolicyEvaluation policyEvaluation) {
    }

    private record JudgeStep(DecisionOutcome outcome, JudgeEvaluation evaluation,
                             boolean decisionChanged) {
    }

    private void recordViewGeneration(DetectionViews views) {
        var metrics = config.getMetrics();
        for (DetectionView view : views.all()) {
            metrics.recordDetectionViewGenerated(view.id());
        }
        for (String limit : views.limitsReached()) {
            metrics.recordDetectionViewLimit(limit);
        }
        metrics.recordDetectionViewGeneration(views.generationTime().toNanos());
    }

    private void addSignals(SignalCollector collector, StageResult stageResult) {
        for (Signal signal : stageResult.signals()) {
            collector.add(signal);
        }
    }

    private void recordDecision(Decision decision) {
        var metrics = config.getMetrics();
        metrics.recordDecision(
                decision.action(),
                decision.profileName(),
                RiskBuckets.bucket(decision.riskScore()));
        metrics.recordRiskScore(decision.riskScore(), decision.profileName(), decision.action());
    }

    private static final class MdcScope implements AutoCloseable {
        private final String previousCorrelationId;
        private final String previousSessionId;
        private final boolean correlationPresent;
        private final boolean sessionPresent;

        private MdcScope(String previousCorrelationId, String previousSessionId,
                         boolean correlationPresent, boolean sessionPresent) {
            this.previousCorrelationId = previousCorrelationId;
            this.previousSessionId = previousSessionId;
            this.correlationPresent = correlationPresent;
            this.sessionPresent = sessionPresent;
        }

        static MdcScope open(RailContext context) {
            String previousCorrelation = MDC.get("correlationId");
            String previousSession = MDC.get("sessionId");
            boolean correlationPresent = context.getCorrelationId().isPresent();
            boolean sessionPresent = context.getSessionId().isPresent();
            if (correlationPresent) {
                MDC.put("correlationId", context.getCorrelationId().get());
            }
            if (sessionPresent) {
                MDC.put("sessionId", context.getSessionId().get());
            }
            return new MdcScope(previousCorrelation, previousSession,
                    correlationPresent, sessionPresent);
        }

        @Override
        public void close() {
            if (correlationPresent) {
                restore("correlationId", previousCorrelationId);
            }
            if (sessionPresent) {
                restore("sessionId", previousSessionId);
            }
        }

        private static void restore(String key, String previous) {
            if (previous == null) {
                MDC.remove(key);
            } else {
                MDC.put(key, previous);
            }
        }
    }

    private static String stopReason(StageResult stageResult, Decision decision) {
        if (stageResult.reason() != null && !stageResult.reason().isBlank()) {
            return stageResult.reason();
        }
        return decision.explanation();
    }

    private static Signal errorSignal(PipelineStep step, Exception exception) {
        String reason = "Step execution failed: " + exception.getClass().getSimpleName();
        return Signal.builder(step.name(), "error")
                .score(1.0)
                .severity(Severity.CRITICAL)
                .label(Signal.HARD_DENY_LABEL)
                .view("original")
                .metadata(Signal.REASON_METADATA_KEY, reason)
                .build();
    }

    private void auditBlocked(String text, String railName, String reason,
                              RailContext context, Decision decision) {
        if (config.isAuditEnabled()) {
            config.getAuditLogger().log(AuditEntry.blocked(
                    auditText(text), railName, reason,
                    correlationId(context), sessionId(context),
                    decisionRisk(decision), decisionAction(decision)));
        }
    }

    private void auditReview(String text, String stepName, String reason,
                             RailContext context, Decision decision) {
        if (config.isAuditEnabled()) {
            config.getAuditLogger().log(AuditEntry.review(
                    auditText(text), stepName, reason,
                    correlationId(context), sessionId(context),
                    decisionRisk(decision), decisionAction(decision)));
        }
    }

    private void auditModified(String originalText, String resultText, String railName,
                               String reason, RailContext context, Decision decision) {
        if (config.isAuditEnabled()) {
            config.getAuditLogger().log(AuditEntry.modified(
                    auditText(originalText), auditText(resultText), railName, reason,
                    correlationId(context), sessionId(context),
                    decisionRisk(decision), decisionAction(decision)));
        }
    }

    private void auditError(String text, String railName, Exception exception,
                            RailContext context, Decision decision) {
        if (config.isAuditEnabled()) {
            config.getAuditLogger().log(AuditEntry.error(
                    auditText(text),
                    railName,
                    "Rail execution failed: " + exception.getClass().getSimpleName(),
                    correlationId(context), sessionId(context),
                    decisionRisk(decision), decisionAction(decision)));
        }
    }

    private static String correlationId(RailContext context) {
        return context.getCorrelationId().orElse(null);
    }

    private static String sessionId(RailContext context) {
        return context.getSessionId().orElse(null);
    }

    private static Double decisionRisk(Decision decision) {
        return decision == null ? null : decision.riskScore();
    }

    private static String decisionAction(Decision decision) {
        return decision == null ? null : decision.action().name();
    }

    private String auditText(String text) {
        return config.isIncludeAuditText() ? text : null;
    }

    private void logRailResult(String phase, String railName, RailResult result) {
        if (result.isBlocked()) {
            log.info("[{}][{}] BLOCK — reason: {}", phase, railName, result.reason());
        } else if (result.isModified()) {
            log.debug("[{}][{}] MODIFY — reason: {}", phase, railName, result.reason());
        } else {
            log.debug("[{}][{}] PASS", phase, railName);
        }
    }

    private void logStageResult(String phase, String stageName, StageResult result) {
        log.debug("[{}][{}] STAGE signals={} modified={}",
                phase, stageName, result.signals().size(), result.isModifying());
    }

    private void logDecision(String phase, String stepName, Decision decision) {
        log.debug("[{}][{}] decision={} profile={} risk={} bucket={} reasons={}",
                phase, stepName, decision.action(), decision.profileName(),
                String.format(java.util.Locale.ROOT, "%.3f", decision.riskScore()),
                RiskBuckets.bucket(decision.riskScore()),
                decision.explanation());
    }
}
