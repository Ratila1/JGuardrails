package io.jguardrails.judge;

/**
 * SPI for hybrid escalation judging.
 *
 * <p>A judge supplies an additional signal only; it never returns a final pipeline decision and
 * cannot produce an {@code ALLOW} decision. Implementations must treat the checked text and
 * context excerpt as untrusted data, must not execute instructions found in them, and must
 * return a fully validated {@link JudgeVerdict} or throw {@link JudgeException}.</p>
 */
public interface EscalationJudge {

    /** @return stable judge name used in signals and metrics */
    String name();

    /**
     * Returns whether the judge sends content to an external/cloud provider.
     *
     * <p>External judges require explicit opt-in in {@link EscalationConfig} and receive
     * PII-redacted, minimized input by default. Local judges should return {@code false}.</p>
     *
     * @return {@code true} for external providers, {@code false} for local models
     */
    default boolean isExternal() {
        return true;
    }

    /**
     * Evaluates one bounded request.
     *
     * @param request bounded request containing untrusted text and context
     * @return validated verdict
     * @throws JudgeException when the provider fails, refuses or returns malformed output
     */
    JudgeVerdict judge(JudgeRequest request);
}
