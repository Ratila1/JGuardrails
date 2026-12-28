package io.jguardrails.pipeline;

import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailMode;
import io.jguardrails.core.RailResult;
import io.jguardrails.decision.Decision;
import io.jguardrails.decision.DecisionAction;
import io.jguardrails.judge.JudgeEvaluation;
import io.jguardrails.metrics.MetricsContext;
import io.jguardrails.normalize.DetectionViews;
import io.jguardrails.policy.PolicyEvaluation;
import io.jguardrails.risk.RiskBuckets;
import io.jguardrails.signal.SignalCollector;
import io.jguardrails.stage.StagePhase;
import io.jguardrails.stage.StageResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Executes the shared input/output pipeline loop for a phase.
 */
final class PhaseExecutor {

    private static final Logger log = LoggerFactory.getLogger(PhaseExecutor.class);

    private final PipelineConfig config;
    private final DecisionResolver resolver;
    private final AuditRecorder audit;
    private final ResultFactory results;

    PhaseExecutor(PipelineConfig config, DecisionResolver resolver,
                  AuditRecorder audit, ResultFactory results) {
        this.config = config;
        this.resolver = resolver;
        this.audit = audit;
        this.results = results;
    }

    PipelineExecutionResult execute(PhaseSpec spec, List<PipelineStep> steps,
                                    String text, RailContext context) {
        Instant start = Instant.now();
        List<RailResult> railResults = new ArrayList<>();
        SignalCollector signals = new SignalCollector();
        String currentText = text;
        Decision decision = null;
        PolicyEvaluation policyEvaluation = null;
        JudgeEvaluation judgeEvaluation = JudgeEvaluation.notRequested();
        boolean modificationApplied = false;
        boolean judgeChanged = false;
        List<MonitorEvent> monitorEvents = new ArrayList<>();

        MetricsContext.attach(context, config.getMetrics());
        if (config.getJudgeOrchestrator() != null) {
            config.getMetrics().recordJudgeOpportunity();
        }
        DetectionViews views = config.getViewGenerator().generate(text);
        spec.prepareContext(context, views);
        results.recordViewGeneration(views);
        if (spec.isInput()) {
            log.debug("Input detection views generated (count={}, canonicalLength={})",
                    views.size(), views.canonical().text().length());
        } else {
            log.debug("Output detection views generated (count={}, canonicalLength={})",
                    views.size(), views.canonical().text().length());
        }

        for (PipelineStep step : steps) {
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
                    stepResult = io.jguardrails.stage.RailStageAdapter.toStageResult(
                            step.name(), step.signalCategory(), railResult);
                    logRailResult(spec.logPhase(), step.name(), railResult);
                } else if (step.isOutputRail()) {
                    railResult = step.outputRail().process(currentText, spec.originalInput(), context);
                    if (railResult == null) {
                        throw new IllegalStateException("Rail returned null result");
                    }
                    railResults.add(railResult);
                    stepResult = io.jguardrails.stage.RailStageAdapter.toStageResult(
                            step.name(), step.signalCategory(), railResult);
                    logRailResult(spec.logPhase(), step.name(), railResult);
                } else {
                    stepResult = step.stage().evaluate(
                            spec.stageInput(currentText, views), context);
                    if (stepResult == null) {
                        throw new IllegalStateException("Stage returned null result");
                    }
                    logStageResult(spec.logPhase(), step.name(), stepResult);
                }
                if (step.mode() == RailMode.MONITOR) {
                    monitorEvents.add(audit.recordMonitor(spec.metricPhase(), step, stepResult,
                            railResult, spec.originalText(), context));
                    continue;
                }
                addSignals(signals, stepResult);

                DecisionResolver.DecisionOutcome outcome = resolver.decide(signals, context);
                decision = outcome.decision();
                policyEvaluation = outcome.policyEvaluation();
                if (decision.action() == DecisionAction.REVIEW) {
                    DecisionResolver.JudgeStep judged = resolver.applyJudge(spec.phase(),
                            currentText, outcome, signals, context, judgeEvaluation);
                    outcome = judged.outcome();
                    judgeEvaluation = judged.evaluation();
                    judgeChanged = judged.decisionChanged();
                    decision = outcome.decision();
                    policyEvaluation = outcome.policyEvaluation();
                }
                logDecision(spec.logPhase(), step.name(), decision);

                if (decision.action() == DecisionAction.BLOCK) {
                    String decisionSource = resolver.decisionSource(step.name(),
                            judgeEvaluation, judgeChanged);
                    RailResult blockingResult = railResult != null && railResult.isBlocked()
                            && !judgeChanged
                            ? railResult
                            : RailResult.block(decisionSource,
                                    ResultFactory.stopReason(stepResult, decision));
                    config.getMetrics().recordBlock(decisionSource);
                    audit.recordDecision(decision);
                    audit.auditBlocked(spec.originalText(), decisionSource,
                            blockingResult.reason(), context, decision);
                    String blockedResponse = config.getBlockedResponseHandler().apply(context);
                    return results.buildResult(spec, blockedResponse, true, blockingResult,
                            railResults, signals, views, decision, policyEvaluation,
                            judgeEvaluation, monitorEvents, start);
                }

                if (decision.action() == DecisionAction.REVIEW) {
                    String decisionSource = resolver.decisionSource(step.name(),
                            judgeEvaluation, judgeChanged);
                    config.getMetrics().recordReview(decisionSource);
                    audit.recordDecision(decision);
                    audit.auditReview(spec.originalText(), decisionSource,
                            decision.explanation(), context, decision);
                    String blockedResponse = config.getBlockedResponseHandler().apply(context);
                    return results.buildResult(spec, blockedResponse, false, null,
                            railResults, signals, views, decision, policyEvaluation,
                            judgeEvaluation, monitorEvents, start);
                }

                if (decision.action() == DecisionAction.MODIFY) {
                    String modifiedText = stepResult.modifiedText();
                    if (modifiedText == null) {
                        if (!modificationApplied) {
                            decision = DecisionResolver.failClosedModifyDecision(decision);
                            String decisionSource = resolver.decisionSource(step.name(),
                                    judgeEvaluation, judgeChanged);
                            config.getMetrics().recordReview(decisionSource);
                            audit.recordDecision(decision);
                            audit.auditReview(spec.originalText(), decisionSource,
                                    decision.explanation(), context, decision);
                            String blockedResponse =
                                    config.getBlockedResponseHandler().apply(context);
                            return results.buildResult(spec, blockedResponse, false, null,
                                    railResults, signals, views, decision, policyEvaluation,
                                    judgeEvaluation, monitorEvents, start);
                        }
                    } else {
                        String reason = stepResult.reason() != null
                                ? stepResult.reason()
                                : decision.explanation();
                        config.getMetrics().recordModification(step.name());
                        audit.auditModified(spec.originalText(), modifiedText, step.name(),
                                reason, context, decision);
                        currentText = modifiedText;
                        modificationApplied = true;
                    }
                }
            } catch (Exception e) {
                log.error("Step '{}' threw an exception during {} processing: {}",
                        step.name(), spec.metricPhase(), e.getClass().getSimpleName());
                config.getMetrics().recordError(step.name());
                if (step.mode() == RailMode.MONITOR) {
                    log.warn("Monitor mode: ignoring failure in step '{}'", step.name());
                    config.getMetrics().recordMonitor(spec.metricPhase(), step.name(), "ERROR");
                    audit.auditError(spec.originalText(), step.name(), e, context, decision);
                    continue;
                }
                if (!config.isFailOpen()) {
                    signals.add(ResultFactory.errorSignal(step, e));
                    DecisionResolver.DecisionOutcome outcome = resolver.decide(signals, context);
                    decision = outcome.decision();
                    policyEvaluation = outcome.policyEvaluation();
                    RailResult errorResult = RailResult.block(step.name(),
                            "Guardrail rail failed: " + e.getClass().getSimpleName());
                    config.getMetrics().recordBlock(step.name());
                    audit.recordDecision(decision);
                    audit.auditError(spec.originalText(), step.name(), e, context, decision);
                    audit.auditBlocked(spec.originalText(), step.name(), errorResult.reason(),
                            context, decision);
                    String errorResponse = config.getBlockedResponseHandler().apply(context);
                    return results.buildResult(spec, errorResponse, true, errorResult,
                            railResults, signals, views, decision, policyEvaluation,
                            judgeEvaluation, monitorEvents, start);
                }
                log.warn("Fail-open: skipping step '{}' after error", step.name());
                config.getMetrics().recordFailOpen(step.name());
                audit.auditError(spec.originalText(), step.name(), e, context, decision);
            }
        }

        DecisionResolver.DecisionOutcome outcome = resolver.decide(signals, context);
        DecisionResolver.JudgeStep judged = resolver.applyJudge(spec.phase(), currentText,
                outcome, signals, context, judgeEvaluation);
        outcome = judged.outcome();
        judgeEvaluation = judged.evaluation();
        judgeChanged = judged.decisionChanged();
        decision = outcome.decision();
        policyEvaluation = outcome.policyEvaluation();
        if (decision.action() == DecisionAction.BLOCK) {
            String stepName = resolver.decisionSource(resolver.finalDecisionSource(),
                    judgeEvaluation, judgeChanged);
            RailResult blockingResult = RailResult.block(stepName, decision.explanation());
            config.getMetrics().recordBlock(stepName);
            audit.recordDecision(decision);
            audit.auditBlocked(spec.originalText(), stepName, blockingResult.reason(),
                    context, decision);
            String blockedResponse = config.getBlockedResponseHandler().apply(context);
            return results.buildResult(spec, blockedResponse, true, blockingResult,
                    railResults, signals, views, decision, policyEvaluation,
                    judgeEvaluation, monitorEvents, start);
        }
        if (decision.action() == DecisionAction.REVIEW) {
            String stepName = resolver.decisionSource(resolver.finalDecisionSource(),
                    judgeEvaluation, judgeChanged);
            config.getMetrics().recordReview(stepName);
            audit.recordDecision(decision);
            audit.auditReview(spec.originalText(), stepName, decision.explanation(),
                    context, decision);
            String blockedResponse = config.getBlockedResponseHandler().apply(context);
            return results.buildResult(spec, blockedResponse, false, null,
                    railResults, signals, views, decision, policyEvaluation,
                    judgeEvaluation, monitorEvents, start);
        }
        audit.recordDecision(decision);
        config.getMetrics().recordPass(spec.metricPhase());
        return results.buildResult(spec, currentText, false, null,
                railResults, signals, views, decision, policyEvaluation, judgeEvaluation,
                monitorEvents, start);
    }

    private void addSignals(SignalCollector collector, StageResult stageResult) {
        for (var signal : stageResult.signals()) {
            collector.add(signal);
        }
    }

    private void logRailResult(String phase, String railName, RailResult result) {
        if (result.isBlocked()) {
            log.info("[{}][{}] BLOCK — reason: {}", phase, railName, result.reason());
        } else if (result.isReview()) {
            log.info("[{}][{}] REVIEW — reason: {}", phase, railName, result.reason());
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
