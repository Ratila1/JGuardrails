package io.jguardrails.benchmarks;

/**
 * Evaluates one benchmark case and returns the observed action.
 */
@FunctionalInterface
public interface BenchmarkEvaluator {

    /**
     * Evaluates one case.
     *
     * @param benchmarkCase case to evaluate
     * @return observed action; never {@code null}
     */
    BenchmarkAction evaluate(BenchmarkCase benchmarkCase);
}
