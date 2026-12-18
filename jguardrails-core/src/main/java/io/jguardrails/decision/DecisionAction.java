package io.jguardrails.decision;

/**
 * Final action produced by the decision layer.
 */
public enum DecisionAction {

    /** Text may continue unchanged. */
    ALLOW,

    /** A sanitizer stage produced a modified text that must be used. */
    MODIFY,

    /** Manual review is required; automatic processing should stop. */
    REVIEW,

    /** Text must not continue automatically. */
    BLOCK;

    /**
     * @return {@code true} when automatic processing must stop (BLOCK or REVIEW)
     */
    public boolean requiresStop() {
        return this == BLOCK || this == REVIEW;
    }
}
