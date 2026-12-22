package io.jguardrails.policy;

/**
 * Declarative actions a policy rule can request.
 *
 * <p>Policy actions are mapped onto the core decision actions by {@link PolicyEngine}:
 * {@code DENY} → BLOCK, {@code ALLOW} → ALLOW, {@code REQUIRE_REVIEW} and
 * {@code REQUIRE_EXTRA_MODERATION} → REVIEW, while {@code SET_THRESHOLD_PROFILE} changes the
 * threshold profile used for the risk-based decision.</p>
 */
public enum PolicyAction {
    /** Block the content. A policy DENY cannot be overridden by an ALLOW rule. */
    DENY,
    /** Allow content unless a hard-deny or mandatory sanitizer rule applies. */
    ALLOW,
    /** Require manual review. */
    REQUIRE_REVIEW,
    /** Require extra moderation; mapped to REVIEW in M5. */
    REQUIRE_EXTRA_MODERATION,
    /** Select another threshold profile before the risk decision is evaluated. */
    SET_THRESHOLD_PROFILE,
    /**
     * Request hybrid LLM judge escalation without itself changing the decision action.
     *
     * <p>The pipeline calls the configured {@link io.jguardrails.judge.EscalationJudge} and feeds
     * any verdict signal back through the decision engine. The rule never produces {@code ALLOW}
     * on its own.</p>
     */
    REQUIRE_LLM_JUDGE
}
