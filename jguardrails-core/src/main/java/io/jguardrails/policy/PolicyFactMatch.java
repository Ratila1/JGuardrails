package io.jguardrails.policy;

/**
 * Evaluation of one leaf fact comparison, retained for explain/dry-run output.
 *
 * @param fact     fact name
 * @param operator comparison operator
 * @param expected expected literal value
 * @param actual   resolved actual value, or {@code null} when the fact is absent
 * @param matched  result of the comparison
 */
public record PolicyFactMatch(
        String fact,
        PolicyOperator operator,
        Object expected,
        Object actual,
        boolean matched
) {
}
