package io.jguardrails.benchmarks;

import io.jguardrails.decision.DecisionAction;
import io.jguardrails.risk.RiskAssessment;

import java.util.Objects;

/**
 * Observed result for one case, including measured evaluation time.
 *
 * @param benchmarkCase  the source case
 * @param actualAction   observed action
 * @param latencyNanos   evaluation duration in nanoseconds
 * @param riskAssessment risk assessment, or {@code null} when the evaluator does not expose one
 * @param decisionAction library decision action, or {@code null} when not exposed
 * @param piiObservation PII entity/span observation, or {@code null} when not collected
 */
public record BenchmarkOutcome(
        BenchmarkCase benchmarkCase,
        BenchmarkAction actualAction,
        long latencyNanos,
        RiskAssessment riskAssessment,
        DecisionAction decisionAction,
        PiiCaseObservation piiObservation
) {

    public BenchmarkOutcome {
        Objects.requireNonNull(benchmarkCase, "benchmarkCase must not be null");
        Objects.requireNonNull(actualAction, "actualAction must not be null");
    }

    /**
     * Backward-compatible constructor for evaluators that do not expose risk details.
     */
    public BenchmarkOutcome(BenchmarkCase benchmarkCase, BenchmarkAction actualAction,
                            long latencyNanos) {
        this(benchmarkCase, actualAction, latencyNanos, null, null, null);
    }

    /**
     * Backward-compatible constructor for evaluators without PII observations.
     */
    public BenchmarkOutcome(BenchmarkCase benchmarkCase, BenchmarkAction actualAction,
                            long latencyNanos, RiskAssessment riskAssessment,
                            DecisionAction decisionAction) {
        this(benchmarkCase, actualAction, latencyNanos, riskAssessment, decisionAction, null);
    }

    /** @return {@code true} if the observed action differs from the label */
    public boolean isMismatch() {
        return benchmarkCase.expectedAction() != actualAction;
    }

    /** @return {@code true} when a risk assessment is attached */
    public boolean hasRiskAssessment() {
        return riskAssessment != null;
    }
}
