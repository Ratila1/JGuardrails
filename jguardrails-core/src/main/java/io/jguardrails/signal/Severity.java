package io.jguardrails.signal;

/**
 * Relative severity of a detected signal.
 *
 * <p>Severity is a detector-provided ordering hint, not a probability and not a final decision.
 * The decision layer (M4) combines severity, score, labels and policy. A stage never emits
 * {@code BLOCK}; it can label a signal with {@link Signal#HARD_DENY_LABEL} when a policy
 * requires an unconditional deny.</p>
 */
public enum Severity {
    LOW,
    MEDIUM,
    HIGH,
    CRITICAL
}
