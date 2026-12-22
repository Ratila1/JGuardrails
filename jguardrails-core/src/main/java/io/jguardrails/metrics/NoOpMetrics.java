package io.jguardrails.metrics;

/**
 * Metrics implementation that discards all events.
 *
 * <p>Use when metrics collection is disabled but a {@link GuardrailMetrics} instance is still
 * required by the pipeline builder.</p>
 */
public final class NoOpMetrics implements GuardrailMetrics {

    @Override
    public void recordBlock(String railName) {
        // intentionally empty
    }

    @Override
    public void recordModification(String railName) {
        // intentionally empty
    }

    @Override
    public void recordPass(String railName) {
        // intentionally empty
    }

    @Override
    public void recordError(String railName) {
        // intentionally empty
    }
}
