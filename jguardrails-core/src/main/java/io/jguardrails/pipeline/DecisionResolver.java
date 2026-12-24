package io.jguardrails.pipeline;

import io.jguardrails.core.RailContext;
import io.jguardrails.decision.Decision;
import io.jguardrails.decision.DecisionAction;
import io.jguardrails.decision.DecisionEngine;
import io.jguardrails.judge.JudgeEvaluation;
import io.jguardrails.judge.JudgeOrchestrator;
import io.jguardrails.policy.PolicyEngine;
import io.jguardrails.policy.PolicyEvaluation;
import io.jguardrails.signal.SignalCollector;
import io.jguardrails.stage.StagePhase;

import java.util.ArrayList;
import java.util.List;

/**
 * Shared decision, policy and judge resolution for all pipeline phases.
 */
final class DecisionResolver {

    private final PipelineConfig config;
    private final DecisionEngine decisionEngine;
    private final PolicyEngine policyEngine;
    private final JudgeOrchestrator judgeOrchestrator;

    DecisionResolver(PipelineConfig config) {
        this.config = config;
        this.decisionEngine = config.getDecisionEngine();
        this.policyEngine = config.getPolicyEngine();
        this.judgeOrchestrator = config.getJudgeOrchestrator();
    }

    DecisionOutcome decide(SignalCollector signals, RailContext context) {
        if (policyEngine != null) {
            PolicyEvaluation evaluation = policyEngine.evaluate(signals.signals(), context);
            recordPolicyMetrics(evaluation);
            return new DecisionOutcome(evaluation.decision(), evaluation);
        }
        return new DecisionOutcome(decisionEngine.decide(signals.signals()), null);
    }

    JudgeStep applyJudge(StagePhase phase, String text, DecisionOutcome outcome,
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

    String decisionSource(String fallbackSource, JudgeEvaluation evaluation,
                          boolean judgeChanged) {
        return judgeChanged ? "llm-judge" : fallbackSource;
    }

    String finalDecisionSource() {
        return policyEngine != null ? "policy" : "decision-engine";
    }

    static Decision failClosedModifyDecision(Decision decision) {
        List<String> reasons = new ArrayList<>(decision.reasons());
        reasons.add("MODIFY decision without replacement text converted to REVIEW (fail-closed)");
        return new Decision(DecisionAction.REVIEW, decision.risk(), decision.profileName(),
                reasons, decision.appliedPolicies());
    }

    private void recordPolicyMetrics(PolicyEvaluation evaluation) {
        var metrics = config.getMetrics();
        metrics.recordPolicyEvaluation(evaluation.policyVersion(),
                evaluation.matchedRules().size());
        for (var match : evaluation.matchedRules()) {
            metrics.recordPolicyMatch(match.rule().id(), match.rule().action().name());
        }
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

    record DecisionOutcome(Decision decision, PolicyEvaluation policyEvaluation) {
    }

    record JudgeStep(DecisionOutcome outcome, JudgeEvaluation evaluation,
                     boolean decisionChanged) {
    }
}
