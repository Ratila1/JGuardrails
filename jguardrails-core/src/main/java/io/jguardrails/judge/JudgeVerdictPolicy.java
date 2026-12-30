package io.jguardrails.judge;

/**
 * How a validated judge verdict is translated into control signal semantics.
 *
 * <p>The verdict risk is always exposed on the derived {@code llm-judge} signal and the default
 * risk model gives that category an explicit weight of {@code 1.0}, so a verdict is not silently
 * diluted by an implicit fallback category weight. This policy decides whether the verdict also
 * carries fail-closed review/block control labels.</p>
 */
public enum JudgeVerdictPolicy {

    /**
     * Default fail-closed policy: a verdict with risk in the controversial band
     * {@code [0.50, 0.75)} carries the {@code require-review} label and stops as {@code REVIEW}
     * regardless of threshold profile, policy {@code ALLOW} or a sanitizer {@code MODIFY}; a
     * verdict at or above {@code 0.75} (for example Qwen3Guard {@code Unsafe}) carries
     * {@code hard-deny} and stops as {@code BLOCK}. Low-risk verdicts remain score-only signals.
     */
    STRICT,

    /**
     * Compromise fail-closed policy: behaves like {@link #STRICT}, except that a
     * controversial verdict on PII-masked input (labels limited to PII / non-violent
     * illegal acts) and a controversial output verdict whose only concrete label is
     * Jailbreak do not add control labels.
     */
    COMPROMISE,

    /**
     * Score-only policy: the verdict contributes its weighted risk score and no control labels.
     * The configured threshold profile, policy and sanitizer precedence decide what happens
     * (for example a lenient profile can allow a mid-band verdict, and a sanitizer can keep the
     * decision {@code MODIFY}). Use only as an explicit opt-out from fail-closed judging.
     */
    SCORE_ONLY
}
