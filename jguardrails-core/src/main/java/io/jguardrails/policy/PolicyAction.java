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
    SET_THRESHOLD_PROFILE
}
