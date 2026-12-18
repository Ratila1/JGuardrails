package io.jguardrails.metrics;

import io.jguardrails.decision.DecisionAction;

/**
 * Interface for collecting guardrail pipeline metrics.
 *
 * <p>Implementations may write to Micrometer, Prometheus, or an in-memory store.</p>
 *
 * @see DefaultMetrics
 */
public interface GuardrailMetrics {

    /**
     * Records that a rail blocked a request.
     *
     * @param railName the name of the blocking rail
     */
    void recordBlock(String railName);

    /**
     * Records that a rail modified the text.
     *
     * @param railName the name of the modifying rail
     */
    void recordModification(String railName);

    /**
     * Records that a rail (or the whole pipeline phase) passed without intervention.
     *
     * @param railName the name of the rail or pipeline phase
     */
    void recordPass(String railName);

    /**
     * Records that a rail threw an exception.
     *
     * @param railName the name of the failing rail
     */
    void recordError(String railName);

    /**
     * Records that a detection view was generated for a request.
     *
     * @param viewId view identifier, e.g. {@code canonical} or {@code base64-decoded}
     */
    default void recordDetectionViewGenerated(String viewId) {
        // no-op by default
    }

    /**
     * Records that a detector evaluated one detection view.
     *
     * @param railName      detector/rail name
     * @param viewId        view identifier
     * @param durationNanos time spent matching this view
     */
    default void recordDetectionViewEvaluated(String railName, String viewId, long durationNanos) {
        // no-op by default
    }

    /**
     * Records that a detector reported a match on a detection view.
     *
     * @param railName detector/rail name
     * @param viewId   view identifier that produced the match
     */
    default void recordDetectionViewMatched(String railName, String viewId) {
        // no-op by default
    }

    /**
     * Records that a view-generation limit stopped further work.
     *
     * @param limitName limit identifier, e.g. {@code max-views} or {@code generation-time}
     */
    default void recordDetectionViewLimit(String limitName) {
        // no-op by default
    }

    /**
     * Records total time spent generating detection views for one text.
     *
     * @param durationNanos generation duration
     */
    default void recordDetectionViewGeneration(long durationNanos) {
        // no-op by default
    }

    /**
     * Records the final decision of one pipeline phase.
     *
     * @param action      final decision action
     * @param profile     threshold-profile name
     * @param scoreBucket risk score bucket, e.g. {@code 0.3-0.4}
     */
    default void recordDecision(DecisionAction action, String profile, String scoreBucket) {
        // no-op by default
    }

    /**
     * Records that a phase requires manual review.
     *
     * @param railName step that reached the review decision
     */
    default void recordReview(String railName) {
        // no-op by default
    }
}
