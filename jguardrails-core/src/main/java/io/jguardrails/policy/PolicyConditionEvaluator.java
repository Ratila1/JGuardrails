package io.jguardrails.policy;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Interprets the typed policy condition AST. Config values are compared as data only; nothing
 * from the policy document is ever evaluated as code or an expression.
 */
final class PolicyConditionEvaluator {

    private PolicyConditionEvaluator() {
    }

    /**
     * Evaluation result including leaf fact checks for explain output.
     *
     * @param matched     overall condition result
     * @param factMatches leaf comparisons
     */
    record Result(boolean matched, List<PolicyFactMatch> factMatches) {
    }

    static Result evaluate(PolicyCondition condition, Map<String, Object> facts) {
        Objects.requireNonNull(condition, "condition must not be null");
        Objects.requireNonNull(facts, "facts must not be null");

        if (condition instanceof PolicyCondition.All all) {
            boolean matched = true;
            List<PolicyFactMatch> checks = new ArrayList<>();
            for (PolicyCondition child : all.conditions()) {
                Result result = evaluate(child, facts);
                matched &= result.matched();
                checks.addAll(result.factMatches());
            }
            return new Result(matched, checks);
        }
        if (condition instanceof PolicyCondition.Any any) {
            boolean matched = false;
            List<PolicyFactMatch> checks = new ArrayList<>();
            for (PolicyCondition child : any.conditions()) {
                Result result = evaluate(child, facts);
                matched |= result.matched();
                checks.addAll(result.factMatches());
            }
            return new Result(matched, checks);
        }
        if (condition instanceof PolicyCondition.Not not) {
            Result child = evaluate(not.condition(), facts);
            return new Result(!child.matched(), child.factMatches());
        }
        PolicyCondition.Fact fact = (PolicyCondition.Fact) condition;
        return evaluateFact(fact, facts);
    }

    private static Result evaluateFact(PolicyCondition.Fact condition, Map<String, Object> facts) {
        Object actual = facts.get(condition.fact());
        boolean present = facts.containsKey(condition.fact()) && actual != null;
        boolean matched = switch (condition.operator()) {
            case EXISTS -> present;
            case EQ -> present && valuesEqual(actual, condition.value());
            case NEQ -> present && !valuesEqual(actual, condition.value());
            case GT -> bothNumbers(actual, condition.value())
                    && compare(actual, condition.value()) > 0;
            case GTE -> bothNumbers(actual, condition.value())
                    && compare(actual, condition.value()) >= 0;
            case LT -> bothNumbers(actual, condition.value())
                    && compare(actual, condition.value()) < 0;
            case LTE -> bothNumbers(actual, condition.value())
                    && compare(actual, condition.value()) <= 0;
            case IN -> present && in(actual, condition.value());
            case CONTAINS -> present && contains(actual, condition.value());
        };
        return new Result(matched, List.of(new PolicyFactMatch(
                condition.fact(), condition.operator(), condition.value(), actual, matched)));
    }

    private static boolean valuesEqual(Object actual, Object expected) {
        if (actual == null || expected == null) {
            return false;
        }
        if (actual instanceof Number actualNumber && expected instanceof Number expectedNumber) {
            return Double.compare(actualNumber.doubleValue(), expectedNumber.doubleValue()) == 0;
        }
        if (actual instanceof String actualString && expected instanceof String expectedString) {
            return actualString.equals(expectedString);
        }
        if (actual instanceof Boolean actualBoolean && expected instanceof Boolean expectedBoolean) {
            return actualBoolean.equals(expectedBoolean);
        }
        return actual.equals(expected);
    }

    private static boolean bothNumbers(Object actual, Object expected) {
        return actual instanceof Number && expected instanceof Number;
    }

    private static int compare(Object actual, Object expected) {
        if (actual instanceof Number actualNumber && expected instanceof Number expectedNumber) {
            return Double.compare(actualNumber.doubleValue(), expectedNumber.doubleValue());
        }
        return 0;
    }

    private static boolean in(Object actual, Object expected) {
        if (!(expected instanceof Collection<?> candidates)) {
            return false;
        }
        for (Object candidate : candidates) {
            if (valuesEqual(actual, candidate)) {
                return true;
            }
        }
        return false;
    }

    private static boolean contains(Object actual, Object expected) {
        if (actual instanceof String actualString && expected != null) {
            return actualString.contains(String.valueOf(expected));
        }
        if (actual instanceof Collection<?> values) {
            for (Object value : values) {
                if (valuesEqual(value, expected)) {
                    return true;
                }
            }
        }
        return false;
    }
}
