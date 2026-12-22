package io.jguardrails.benchmarks;

/**
 * Actual or expected outcome of a benchmark case.
 *
 * <p>POSITIVE in binary detection metrics means any action other than {@link #PASS}.</p>
 */
public enum BenchmarkAction {
    PASS,
    BLOCK,
    MODIFY;

    /** @return {@code true} if the action changes or stops the evaluated text */
    public boolean isPositive() {
        return this != PASS;
    }
}
