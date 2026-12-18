package io.jguardrails.policy;

import java.util.List;
import java.util.Objects;

/**
 * Evaluation of one policy rule, including the fact checks that produced the result.
 *
 * @param rule        evaluated rule
 * @param matched     whether the rule condition matched
 * @param factMatches leaf fact comparisons in evaluation order
 */
public record PolicyRuleMatch(
        PolicyRule rule,
        boolean matched,
        List<PolicyFactMatch> factMatches
) {

    public PolicyRuleMatch {
        Objects.requireNonNull(rule, "rule must not be null");
        factMatches = factMatches == null ? List.of() : List.copyOf(factMatches);
    }

    /** @return rule id */
    public String ruleId() {
        return rule.id();
    }

    /** @return rule priority */
    public int priority() {
        return rule.priority();
    }
}
