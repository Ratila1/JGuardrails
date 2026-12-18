package io.jguardrails.policy;

import java.util.Objects;

/**
 * One validated policy rule.
 *
 * @param id        unique rule id
 * @param priority  resolution priority; higher wins, priorities must be unique in a policy set
 * @param condition typed condition AST
 * @param action    requested action
 * @param reason    human-readable reason included in decisions
 * @param profile   threshold profile name for {@link PolicyAction#SET_THRESHOLD_PROFILE}
 */
public record PolicyRule(
        String id,
        int priority,
        PolicyCondition condition,
        PolicyAction action,
        String reason,
        String profile
) {

    public PolicyRule {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("rule id must not be blank");
        }
        Objects.requireNonNull(condition, "condition must not be null");
        Objects.requireNonNull(action, "action must not be null");
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("reason must not be blank");
        }
        if (action == PolicyAction.SET_THRESHOLD_PROFILE) {
            if (profile == null || profile.isBlank()) {
                throw new IllegalArgumentException(
                        "SET_THRESHOLD_PROFILE requires a profile name");
            }
        } else if (profile != null && !profile.isBlank()) {
            throw new IllegalArgumentException(
                    "profile is only allowed for SET_THRESHOLD_PROFILE");
        }
    }

    /**
     * Returns a reference carrying the rule id and policy version, e.g. {@code rule@v1}.
     *
     * @param policyVersion policy document version
     * @return decision policy reference
     */
    public String reference(int policyVersion) {
        return id + "@v" + policyVersion;
    }
}
