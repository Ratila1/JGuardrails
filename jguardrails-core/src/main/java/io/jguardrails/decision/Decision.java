package io.jguardrails.decision;

import io.jguardrails.risk.RiskAssessment;

import java.util.List;
import java.util.Objects;

/**
 * Final, explainable decision produced for a request.
 *
 * @param action          final action
 * @param risk            risk assessment behind the decision
 * @param profileName     threshold profile used
 * @param reasons         human-readable reasons, including signal/weight contributions
 * @param appliedPolicies applied policy rule references such as {@code ruleId@v1}; empty when no
 *                        policy rule was applied
 */
public record Decision(
        DecisionAction action,
        RiskAssessment risk,
        String profileName,
        List<String> reasons,
        List<String> appliedPolicies
) {

    public Decision {
        Objects.requireNonNull(action, "action must not be null");
        Objects.requireNonNull(risk, "risk must not be null");
        if (profileName == null || profileName.isBlank()) {
            throw new IllegalArgumentException("profileName must not be blank");
        }
        reasons = reasons == null ? List.of() : List.copyOf(reasons);
        appliedPolicies = appliedPolicies == null ? List.of() : List.copyOf(appliedPolicies);
    }

    /** @return the effective risk score used by the decision */
    public double riskScore() {
        return risk.effectiveScore();
    }

    /** @return human-readable explanation joining all reasons */
    public String explanation() {
        return String.join("; ", reasons);
    }

    /** @return {@code true} when the decision requires manual review */
    public boolean requiresReview() {
        return action == DecisionAction.REVIEW;
    }

    /** @return {@code true} when automatic processing must stop */
    public boolean requiresStop() {
        return action.requiresStop();
    }
}
