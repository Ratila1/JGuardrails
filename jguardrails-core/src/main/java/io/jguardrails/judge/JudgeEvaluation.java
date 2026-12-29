package io.jguardrails.judge;

import io.jguardrails.signal.Signal;

/**
 * Result of one escalation decision for a pipeline phase.
 *
 * @param escalated       whether the judge path was triggered (including cache/fallback)
 * @param called          whether the judge provider was actually invoked
 * @param cacheHit        whether a cached verdict was used
 * @param fallback        whether fallback behavior was applied
 * @param trigger         escalation trigger: {@code ambiguous}, {@code policy} or {@code none}
 * @param verdict         validated verdict when available, otherwise {@code null}
 * @param signal          signal contributed to the decision engine, or {@code null}
 * @param promptTokens    prompt tokens reported by the provider
 * @param completionTokens completion tokens reported by the provider
 * @param estimatedCostUsd estimated cost using configured per-token prices
 * @param fallbackReason  stable reason code for fallback/cache/no-call cases, or {@code null}
 * @param errorType       exception type of a failed provider call, when known
 * @param httpStatus      HTTP status of a failed provider call, when available
 * @param durationMs      duration of a failed provider call in milliseconds, when available
 */
public record JudgeEvaluation(
        boolean escalated,
        boolean called,
        boolean cacheHit,
        boolean fallback,
        String trigger,
        JudgeVerdict verdict,
        Signal signal,
        int promptTokens,
        int completionTokens,
        double estimatedCostUsd,
        String fallbackReason,
        String errorType,
        Integer httpStatus,
        Long durationMs
) {

    public JudgeEvaluation(boolean escalated, boolean called, boolean cacheHit, boolean fallback,
                           String trigger, JudgeVerdict verdict, Signal signal,
                           int promptTokens, int completionTokens, double estimatedCostUsd,
                           String fallbackReason) {
        this(escalated, called, cacheHit, fallback, trigger, verdict, signal,
                promptTokens, completionTokens, estimatedCostUsd, fallbackReason,
                null, null, null);
    }

    public JudgeEvaluation {
        trigger = trigger == null ? "none" : trigger;
        if (promptTokens < 0 || completionTokens < 0) {
            throw new IllegalArgumentException("token counts must be >= 0");
        }
        if (!Double.isFinite(estimatedCostUsd) || estimatedCostUsd < 0.0) {
            throw new IllegalArgumentException("estimatedCostUsd must be finite and >= 0");
        }
        if (durationMs != null && durationMs < 0) {
            throw new IllegalArgumentException("durationMs must be >= 0");
        }
    }

    /** @return evaluation when no escalation was requested */
    public static JudgeEvaluation notRequested() {
        return new JudgeEvaluation(false, false, false, false, "none",
                null, null, 0, 0, 0.0, null);
    }

    /** @return whether a judge signal was contributed */
    public boolean hasSignal() {
        return signal != null;
    }
}
