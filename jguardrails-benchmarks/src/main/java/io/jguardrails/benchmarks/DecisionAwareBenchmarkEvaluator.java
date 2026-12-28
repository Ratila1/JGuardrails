package io.jguardrails.benchmarks;

import io.jguardrails.decision.DecisionAction;
import io.jguardrails.risk.RiskAssessment;

import java.util.Objects;

/**
 * Evaluator that exposes the risk assessment and decision action behind the benchmark action.
 *
 * <p>{@link BenchmarkAction} is kept for backward-compatible classification metrics. The
 * detailed view additionally carries the uncalibrated risk assessment for calibration reports.</p>
 */
public interface DecisionAwareBenchmarkEvaluator extends BenchmarkEvaluator {

    /**
     * Evaluates one case with risk/decision details.
     *
     * @param benchmarkCase case to evaluate
     * @return detailed evaluation
     */
    Evaluation evaluateDetailed(BenchmarkCase benchmarkCase);

    @Override
    default BenchmarkAction evaluate(BenchmarkCase benchmarkCase) {
        return evaluateDetailed(benchmarkCase).action();
    }

    /**
     * Detailed evaluation result.
     *
     * @param action         benchmark-level action
     * @param riskAssessment risk assessment for the case
     * @param decisionAction library decision action
     * @param piiObservation PII entity/span observation, or {@code null} when not collected
     */
    record Evaluation(BenchmarkAction action, RiskAssessment riskAssessment,
                      DecisionAction decisionAction, PiiCaseObservation piiObservation) {
        public Evaluation {
            Objects.requireNonNull(action, "action must not be null");
            Objects.requireNonNull(riskAssessment, "riskAssessment must not be null");
            Objects.requireNonNull(decisionAction, "decisionAction must not be null");
        }

        /** Backward-compatible constructor without PII observations. */
        public Evaluation(BenchmarkAction action, RiskAssessment riskAssessment,
                          DecisionAction decisionAction) {
            this(action, riskAssessment, decisionAction, null);
        }
    }
}
