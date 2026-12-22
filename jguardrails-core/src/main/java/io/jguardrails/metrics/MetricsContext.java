package io.jguardrails.metrics;

import io.jguardrails.core.RailContext;

import java.util.Objects;

/**
 * Internal bridge that makes the pipeline's metrics collector available to detectors through
 * {@link RailContext} without changing the rail interfaces.
 *
 * <p>Pipelines attach the collector before running rails. Detectors that cannot find one use a
 * no-op collector, so standalone detector tests need no setup.</p>
 */
public final class MetricsContext {

    /** Context attribute key under which the pipeline stores its metrics collector. */
    public static final String CONTEXT_KEY = "jg.metrics";

    private static final GuardrailMetrics NO_OP = new NoOpMetrics();

    private MetricsContext() {
    }

    /**
     * Attaches a metrics collector to the execution context.
     *
     * @param context execution context
     * @param metrics metrics collector
     */
    public static void attach(RailContext context, GuardrailMetrics metrics) {
        Objects.requireNonNull(context, "context must not be null");
        Objects.requireNonNull(metrics, "metrics must not be null");
        context.setAttribute(CONTEXT_KEY, metrics);
    }

    /**
     * Returns the attached collector or a shared no-op implementation.
     *
     * @param context execution context
     * @return metrics collector; never {@code null}
     */
    public static GuardrailMetrics get(RailContext context) {
        if (context == null) {
            return NO_OP;
        }
        return context.getAttribute(CONTEXT_KEY, GuardrailMetrics.class).orElse(NO_OP);
    }
}
