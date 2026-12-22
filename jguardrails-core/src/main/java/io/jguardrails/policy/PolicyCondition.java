package io.jguardrails.policy;

import java.util.List;
import java.util.Objects;

/**
 * Typed policy condition AST. There is no expression language: every node is interpreted by the
 * policy evaluator with a fixed set of operators.
 */
public sealed interface PolicyCondition
        permits PolicyCondition.All, PolicyCondition.Any, PolicyCondition.Not, PolicyCondition.Fact {

    /**
     * Logical conjunction.
     *
     * @param conditions non-empty child conditions
     */
    record All(List<PolicyCondition> conditions) implements PolicyCondition {
        public All {
            Objects.requireNonNull(conditions, "conditions must not be null");
            if (conditions.isEmpty()) {
                throw new IllegalArgumentException("all requires at least one condition");
            }
            conditions = List.copyOf(conditions);
        }
    }

    /**
     * Logical disjunction.
     *
     * @param conditions non-empty child conditions
     */
    record Any(List<PolicyCondition> conditions) implements PolicyCondition {
        public Any {
            Objects.requireNonNull(conditions, "conditions must not be null");
            if (conditions.isEmpty()) {
                throw new IllegalArgumentException("any requires at least one condition");
            }
            conditions = List.copyOf(conditions);
        }
    }

    /**
     * Logical negation.
     *
     * @param condition child condition
     */
    record Not(PolicyCondition condition) implements PolicyCondition {
        public Not {
            Objects.requireNonNull(condition, "condition must not be null");
        }
    }

    /**
     * Comparison against a resolved fact.
     *
     * @param fact     fact name
     * @param operator comparison operator
     * @param value    literal expected value; {@code null} for {@code exists}
     */
    record Fact(String fact, PolicyOperator operator, Object value) implements PolicyCondition {
        public Fact {
            if (fact == null || fact.isBlank()) {
                throw new IllegalArgumentException("fact must not be blank");
            }
            Objects.requireNonNull(operator, "operator must not be null");
            if (value instanceof List<?> list) {
                value = List.copyOf(list);
            }
        }
    }
}
