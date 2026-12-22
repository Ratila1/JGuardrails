package io.jguardrails.policy;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Validated, immutable policy document.
 *
 * <p>Rules are sorted by descending priority. Rule ids and priorities must be unique: an
 * ambiguous priority is rejected at load time rather than resolved by declaration order.</p>
 */
public final class PolicySet {

    private final int version;
    private final List<PolicyRule> rules;

    /**
     * Creates a validated policy set.
     *
     * @param version policy document version
     * @param rules   rules; must not be empty
     */
    public PolicySet(int version, List<PolicyRule> rules) {
        if (version < 1) {
            throw new IllegalArgumentException("policy version must be >= 1");
        }
        if (rules == null || rules.isEmpty()) {
            throw new IllegalArgumentException("policy must define at least one rule");
        }
        Set<String> ids = new HashSet<>();
        Set<Integer> priorities = new HashSet<>();
        List<PolicyRule> sorted = new ArrayList<>(rules);
        for (PolicyRule rule : sorted) {
            if (!ids.add(rule.id())) {
                throw new PolicyException("Duplicate policy rule id: " + rule.id());
            }
            if (!priorities.add(rule.priority())) {
                throw new PolicyException(
                        "Duplicate policy priority " + rule.priority()
                                + " (rule '" + rule.id() + "'). "
                                + "Give each rule a distinct priority so conflict resolution is deterministic.");
            }
        }
        sorted.sort(Comparator.comparingInt(PolicyRule::priority).reversed());
        this.version = version;
        this.rules = List.copyOf(sorted);
    }

    /** @return policy document version */
    public int version() {
        return version;
    }

    /** @return immutable rules ordered by descending priority */
    public List<PolicyRule> rules() {
        return rules;
    }
}
