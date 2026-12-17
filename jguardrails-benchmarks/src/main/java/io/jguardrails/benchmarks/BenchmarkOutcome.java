package io.jguardrails.benchmarks;

import java.util.Objects;

/**
 * Observed result for one case, including measured evaluation time.
 *
 * @param benchmarkCase the source case
 * @param actualAction  observed action
 * @param latencyNanos  evaluation duration in nanoseconds
 */
public record BenchmarkOutcome(
        BenchmarkCase benchmarkCase,
        BenchmarkAction actualAction,
        long latencyNanos
) {

    public BenchmarkOutcome {
        Objects.requireNonNull(benchmarkCase, "benchmarkCase must not be null");
        Objects.requireNonNull(actualAction, "actualAction must not be null");
    }

    /** @return {@code true} if the observed action differs from the label */
    public boolean isMismatch() {
        return benchmarkCase.expectedAction() != actualAction;
    }
}
