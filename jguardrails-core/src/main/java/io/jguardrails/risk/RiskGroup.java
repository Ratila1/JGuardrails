package io.jguardrails.risk;

import java.util.List;

/**
 * Aggregated contribution of one family ({@code source|category}).
 *
 * @param family        aggregation family
 * @param score         maximum weighted signal contribution in the family
 * @param contributions all signals in the family, strongest first
 */
public record RiskGroup(String family, double score, List<RiskContribution> contributions) {

    public RiskGroup {
        if (family == null || family.isBlank()) {
            throw new IllegalArgumentException("family must not be blank");
        }
        if (!Double.isFinite(score) || score < 0.0 || score > 1.0) {
            throw new IllegalArgumentException("score must be finite and within [0.0, 1.0]");
        }
        contributions = contributions == null ? List.of() : List.copyOf(contributions);
    }

    /**
     * Returns the strongest contribution in this family.
     *
     * @return strongest contribution, or empty when the group has no contributions
     */
    public java.util.Optional<RiskContribution> strongest() {
        return contributions.stream()
                .max(java.util.Comparator.comparingDouble(RiskContribution::weightedScore));
    }

    /** @return number of signals aggregated into this family */
    public int signalCount() {
        return contributions.size();
    }
}
