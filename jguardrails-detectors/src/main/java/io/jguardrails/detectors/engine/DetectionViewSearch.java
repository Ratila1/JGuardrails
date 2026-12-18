package io.jguardrails.detectors.engine;

import io.jguardrails.core.RailContext;
import io.jguardrails.metrics.GuardrailMetrics;
import io.jguardrails.metrics.MetricsContext;
import io.jguardrails.normalize.DetectionView;
import io.jguardrails.normalize.DetectionViews;

import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

/**
 * Runs one detector search over every {@link DetectionViews view} in order and records per-view
 * evaluation/match metrics.
 *
 * <p>This is the single shared implementation of the candidate loop used by detectors: the
 * normalization layer owns view generation, and detectors only supply the actual matcher.</p>
 */
public final class DetectionViewSearch {

    private DetectionViewSearch() {
    }

    /**
     * A value found in a particular view.
     *
     * @param value detector-specific match value
     * @param view  view that produced the match
     * @param <T>   match type
     */
    public record Found<T>(T value, DetectionView view) {
        public Found {
            Objects.requireNonNull(value, "value must not be null");
            Objects.requireNonNull(view, "view must not be null");
        }
    }

    /**
     * Evaluates the searcher against every view until the first match.
     *
     * @param views    detection views, canonical first
     * @param railName detector name for metrics
     * @param context  execution context carrying the metrics collector
     * @param searcher per-view search function
     * @param <T>      match type
     * @return first match and its view, or empty
     */
    public static <T> Optional<Found<T>> findFirst(DetectionViews views, String railName,
                                                   RailContext context,
                                                   Function<DetectionView, Optional<T>> searcher) {
        Objects.requireNonNull(views, "views must not be null");
        Objects.requireNonNull(railName, "railName must not be null");
        Objects.requireNonNull(searcher, "searcher must not be null");
        GuardrailMetrics metrics = MetricsContext.get(context);
        for (DetectionView view : views.all()) {
            long start = System.nanoTime();
            Optional<T> result = searcher.apply(view);
            long duration = Math.max(0L, System.nanoTime() - start);
            metrics.recordDetectionViewEvaluated(railName, view.id(), duration);
            if (result != null && result.isPresent()) {
                metrics.recordDetectionViewMatched(railName, view.id());
                return Optional.of(new Found<>(result.get(), view));
            }
        }
        return Optional.empty();
    }
}
