package io.jguardrails.judge;

/** Configurable behavior when an escalation judge is unavailable or returns invalid output. */
public enum JudgeFallback {
    /** Continue with local signals only; no judge signal is added. */
    IGNORE,
    /** Add a medium-confidence fallback signal that is intended to trigger review. */
    REVIEW,
    /** Add a hard-deny signal; use only when escalation is mandatory for the deployment. */
    BLOCK
}
