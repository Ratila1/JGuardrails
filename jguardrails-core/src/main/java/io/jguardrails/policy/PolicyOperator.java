package io.jguardrails.policy;

import java.util.Locale;

/**
 * Operators supported by the policy condition AST.
 *
 * <p>The set is deliberately small and interpreted by Java code; config values are never
 * evaluated as expressions.</p>
 */
public enum PolicyOperator {
    EQ("eq"),
    NEQ("neq"),
    GT("gt"),
    GTE("gte"),
    LT("lt"),
    LTE("lte"),
    IN("in"),
    CONTAINS("contains"),
    EXISTS("exists");

    private final String id;

    PolicyOperator(String id) {
        this.id = id;
    }

    /** @return YAML identifier */
    public String id() {
        return id;
    }

    /**
     * Parses an operator identifier.
     *
     * @param value YAML operator value
     * @return operator
     * @throws PolicyException when the operator is unknown
     */
    public static PolicyOperator fromYaml(String value) {
        if (value == null || value.isBlank()) {
            throw new PolicyException("Policy condition operator must not be blank");
        }
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        for (PolicyOperator operator : values()) {
            if (operator.id.equals(normalized)) {
                return operator;
            }
        }
        throw new PolicyException("Unknown policy operator: " + value);
    }
}
