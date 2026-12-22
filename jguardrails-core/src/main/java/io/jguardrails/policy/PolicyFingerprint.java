package io.jguardrails.policy;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

/**
 * Deterministic fingerprints and rule-level diffs for policy versioning and audit.
 */
public final class PolicyFingerprint {

    private PolicyFingerprint() {
    }

    /**
     * Computes a canonical SHA-256 fingerprint of a policy set.
     *
     * <p>The fingerprint includes policy version and every rule's id, priority, condition,
     * action, reason and profile. Whitespace is normalized only through typed AST values.</p>
     *
     * @param policySet policy set
     * @return lowercase hexadecimal SHA-256
     */
    public static String sha256(PolicySet policySet) {
        Objects.requireNonNull(policySet, "policySet must not be null");
        String canonical = canonical(policySet);
        try {
            java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-256");
            return java.util.HexFormat.of().formatHex(
                    digest.digest(canonical.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    /**
     * Computes rule-level changes between two policy sets.
     *
     * @param before old policy set (may be {@code null} for first load)
     * @param after  new policy set
     * @return immutable change summary
     */
    public static PolicyDiff diff(PolicySet before, PolicySet after) {
        Objects.requireNonNull(after, "after must not be null");
        java.util.Map<String, String> oldRules = new java.util.LinkedHashMap<>();
        if (before != null) {
            for (PolicyRule rule : before.rules()) {
                oldRules.put(rule.id(), ruleCanonical(rule));
            }
        }
        java.util.Map<String, String> newRules = new java.util.LinkedHashMap<>();
        for (PolicyRule rule : after.rules()) {
            newRules.put(rule.id(), ruleCanonical(rule));
        }
        Set<String> added = new TreeSet<>();
        Set<String> removed = new TreeSet<>();
        Set<String> changed = new TreeSet<>();
        for (String id : newRules.keySet()) {
            if (!oldRules.containsKey(id)) {
                added.add(id);
            } else if (!oldRules.get(id).equals(newRules.get(id))) {
                changed.add(id);
            }
        }
        for (String id : oldRules.keySet()) {
            if (!newRules.containsKey(id)) {
                removed.add(id);
            }
        }
        return new PolicyDiff(added, removed, changed);
    }

    private static String canonical(PolicySet policySet) {
        StringBuilder out = new StringBuilder("version=").append(policySet.version()).append('\n');
        for (PolicyRule rule : policySet.rules()) {
            out.append(ruleCanonical(rule)).append('\n');
        }
        return out.toString();
    }

    private static String ruleCanonical(PolicyRule rule) {
        return "id=" + rule.id()
                + "|priority=" + rule.priority()
                + "|action=" + rule.action()
                + "|reason=" + rule.reason()
                + "|profile=" + (rule.profile() == null ? "" : rule.profile())
                + "|when=" + conditionCanonical(rule.condition());
    }

    private static String conditionCanonical(PolicyCondition condition) {
        if (condition instanceof PolicyCondition.All all) {
            List<String> parts = new ArrayList<>();
            for (PolicyCondition child : all.conditions()) {
                parts.add(conditionCanonical(child));
            }
            return "all(" + String.join(",", parts) + ")";
        }
        if (condition instanceof PolicyCondition.Any any) {
            List<String> parts = new ArrayList<>();
            for (PolicyCondition child : any.conditions()) {
                parts.add(conditionCanonical(child));
            }
            return "any(" + String.join(",", parts) + ")";
        }
        if (condition instanceof PolicyCondition.Not not) {
            return "not(" + conditionCanonical(not.condition()) + ")";
        }
        PolicyCondition.Fact fact = (PolicyCondition.Fact) condition;
        return "fact(" + fact.fact() + "," + fact.operator() + ","
                + valueCanonical(fact.value()) + ")";
    }

    private static String valueCanonical(Object value) {
        if (value == null) {
            return "null";
        }
        if (value instanceof List<?> list) {
            List<String> parts = new ArrayList<>();
            for (Object item : list) {
                parts.add(valueCanonical(item));
            }
            return "[" + String.join(",", parts) + "]";
        }
        return value.getClass().getSimpleName() + ":" + value;
    }

    /**
     * Rule-level change summary.
     *
     * @param added   added rule ids
     * @param removed removed rule ids
     * @param changed changed rule ids
     */
    public record PolicyDiff(Set<String> added, Set<String> removed, Set<String> changed) {
        public PolicyDiff {
            added = Set.copyOf(added);
            removed = Set.copyOf(removed);
            changed = Set.copyOf(changed);
        }

        /** @return {@code true} when no rule was added, removed or changed */
        public boolean isEmpty() {
            return added.isEmpty() && removed.isEmpty() && changed.isEmpty();
        }
    }
}
