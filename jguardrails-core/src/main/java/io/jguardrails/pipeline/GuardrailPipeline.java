package io.jguardrails.pipeline;

import io.jguardrails.core.InputRail;
import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailMode;
import io.jguardrails.decision.Decision;
import io.jguardrails.decision.DecisionAction;
import io.jguardrails.judge.JudgeEvaluation;
import io.jguardrails.judge.JudgeOrchestrator;
import io.jguardrails.policy.PolicyEvaluation;
import io.jguardrails.signal.Signal;
import io.jguardrails.signal.SignalCollector;
import io.jguardrails.stage.StagePhase;
import org.slf4j.MDC;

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
 * {@link io.jguardrails.stage.GuardrailStage}s. Each step produces signals; the
 * {@link io.jguardrails.decision.DecisionEngine} turns all signals accumulated so far into a
 * {@link DecisionAction}.</p>
 *
 * <ul>
 *   <li>{@code ALLOW} — continue with the current text;</li>
 *   <li>{@code MODIFY} — apply the sanitizer's proposed text and continue;</li>
 *   <li>{@code REVIEW} — stop automatic processing and mark the result for manual review;</li>
 *   <li>{@code BLOCK} — stop and return the blocked response.</li>
 * </ul>
 *
 * <p><strong>Important:</strong> the pipeline does <em>not</em> call the LLM itself.
 * Check {@link PipelineExecutionResult#isStopped()} before forwarding text to an LLM.</p>
 *
 * <p>This class is immutable and thread-safe.</p>
 */
public final class GuardrailPipeline implements AutoCloseable {

    private final PipelineConfig config;
    private final JudgeOrchestrator judgeOrchestrator;
    private final List<PipelineStep> inputSteps;
    private final List<PipelineStep> outputSteps;
    private final PhaseExecutor executor;
    private final DecisionResolver resolver;
    private final AuditRecorder audit;
    private final ResultFactory results;

    GuardrailPipeline(PipelineConfig config) {
        this.config = Objects.requireNonNull(config, "config must not be null");
        Objects.requireNonNull(config.getDecisionEngine(), "decisionEngine must not be null");
        this.judgeOrchestrator = config.getJudgeOrchestrator();
        this.inputSteps = buildInputSteps(config);
        this.outputSteps = buildOutputSteps(config);
        this.resolver = new DecisionResolver(config);
        this.audit = new AuditRecorder(config);
        this.results = new ResultFactory(config);
        this.executor = new PhaseExecutor(config, resolver, audit, results);
    }

    private static List<PipelineStep> buildInputSteps(PipelineConfig config) {
        List<PipelineStep> steps = new ArrayList<>();
        for (var rail : config.getInputRails()) {
            steps.add(PipelineStep.inputRail(rail, config.modeFor("input", rail.name())));
        }
        for (var stage : config.getInputStages()) {
            steps.add(PipelineStep.stage(stage, config.modeFor("input", stage.name())));
        }
        steps.sort(Comparator.comparingInt(PipelineStep::priority));
        return List.copyOf(steps);
    }

    private static List<PipelineStep> buildOutputSteps(PipelineConfig config) {
        List<PipelineStep> steps = new ArrayList<>();
        for (var rail : config.getOutputRails()) {
            steps.add(PipelineStep.outputRail(rail, config.modeFor("output", rail.name())));
        }
        for (var stage : config.getOutputStages()) {
            steps.add(PipelineStep.stage(stage, config.modeFor("output", stage.name())));
        }
        steps.sort(Comparator.comparingInt(PipelineStep::priority));
        return List.copyOf(steps);
    }

    /** @return a new pipeline builder */
    public static PipelineBuilder builder() {
        return new PipelineBuilder();
    }

    /**
     * Returns the ordered input rails configured for this pipeline.
     *
     * @return immutable list of input rails
     */
    public List<InputRail> getInputRails() {
        return config.getInputRails();
    }

    /**
     * Returns the configured execution mode for the named input rail or stage.
     *
     * @param stepName input rail or stage name
     * @return configured mode, defaulting to {@link RailMode#ENFORCE}
     */
    public RailMode inputRailMode(String stepName) {
        Objects.requireNonNull(stepName, "stepName must not be null");
        return config.modeFor("input", stepName);
    }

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
            return executor.execute(PhaseSpec.input(input), inputSteps, input, context);
        }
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
            return executor.execute(PhaseSpec.output(output, originalInput),
                    outputSteps, output, context);
        }
    }

    /**
     * Executes a full guardrail-guarded LLM interaction in a single call.
     *
     * <p>The {@code llmInvoker} function is called only if input processing is not stopped
     * (ALLOW or MODIFY). Its output is then passed through output rails.</p>
     *
     * @param userInput  the raw user message
     * @param context    execution context
     * @param llmInvoker function that calls the LLM and returns its response
     * @return the final safe response (or blocked-response message)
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
        return processOutput(llmResponse, userInput, context).getText();
    }

    /**
     * Evaluates a set of signals with the pipeline's decision/policy engine without running
     * text rails. Used by extension layers such as tool-call guardrails.
     */
    public Decision evaluateSignals(java.util.Collection<Signal> signals, RailContext context) {
        Objects.requireNonNull(signals, "signals must not be null");
        Objects.requireNonNull(context, "context must not be null");
        SignalCollector collector = new SignalCollector();
        for (Signal signal : signals) {
            collector.add(signal);
        }
        return resolver.decide(collector, context).decision();
    }

    /**
     * Evaluates additional signals through the full decision/audit/metrics path without running
     * text rails, for extension layers such as tool-call guardrails.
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
        DecisionResolver.DecisionOutcome outcome = resolver.decide(collector, context);
        DecisionResolver.JudgeStep judged = resolver.applyJudge(StagePhase.INPUT,
                resultingText != null ? resultingText : originalText,
                outcome, collector, context, JudgeEvaluation.notRequested());
        outcome = judged.outcome();
        JudgeEvaluation judgeEvaluation = judged.evaluation();
        Decision decision = outcome.decision();
        PolicyEvaluation policyEvaluation = outcome.policyEvaluation();
        String effectiveSource = resolver.decisionSource(source, judgeEvaluation,
                judged.decisionChanged());
        PhaseSpec spec = PhaseSpec.input(originalText);

        if (decision.action() == DecisionAction.BLOCK) {
            var blockingResult = io.jguardrails.core.RailResult.block(
                    effectiveSource, decision.explanation());
            config.getMetrics().recordBlock(effectiveSource);
            audit.recordDecision(decision);
            audit.auditBlocked(originalText, effectiveSource, blockingResult.reason(),
                    context, decision);
            return results.buildResult(spec,
                    config.getBlockedResponseHandler().apply(context), true, blockingResult,
                    List.of(), collector, null, decision, policyEvaluation, judgeEvaluation,
                    List.of(), start);
        }
        if (decision.action() == DecisionAction.REVIEW) {
            config.getMetrics().recordReview(effectiveSource);
            audit.recordDecision(decision);
            audit.auditReview(originalText, effectiveSource, decision.explanation(),
                    context, decision);
            return results.buildResult(spec,
                    config.getBlockedResponseHandler().apply(context), false, null,
                    List.of(), collector, null, decision, policyEvaluation, judgeEvaluation,
                    List.of(), start);
        }
        if (decision.action() == DecisionAction.MODIFY) {
            if (resultingText == null) {
                decision = DecisionResolver.failClosedModifyDecision(decision);
                config.getMetrics().recordReview(effectiveSource);
                audit.recordDecision(decision);
                audit.auditReview(originalText, effectiveSource, decision.explanation(),
                        context, decision);
                return results.buildResult(spec,
                        config.getBlockedResponseHandler().apply(context), false, null,
                        List.of(), collector, null, decision, policyEvaluation,
                        judgeEvaluation, List.of(), start);
            }
            config.getMetrics().recordModification(effectiveSource);
            audit.auditModified(originalText, resultingText, effectiveSource,
                    decision.explanation(), context, decision);
            audit.recordDecision(decision);
            return results.buildResult(spec, resultingText, false, null, List.of(), collector,
                    null, decision, policyEvaluation, judgeEvaluation, List.of(), start);
        }
        audit.recordDecision(decision);
        config.getMetrics().recordPass("additional");
        return results.buildResult(spec,
                resultingText == null ? originalText : resultingText, false, null,
                List.of(), collector, null, decision, policyEvaluation, judgeEvaluation,
                List.of(), start);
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
}
