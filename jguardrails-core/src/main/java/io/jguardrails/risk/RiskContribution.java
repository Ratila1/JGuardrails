package io.jguardrails.risk;

import io.jguardrails.signal.Signal;

import java.util.Objects;

/**
 * One signal's contribution to the risk score.
 *
 * <p>{@code weightedScore = signal.score * weight * severityFactor}, clamped to {@code [0, 1]}.
 * Within a family the maximum weighted score is used, so repeating the same pattern through
 * several views cannot multiply risk.</p>
 *
 * @param signal         source signal
 * @param family         aggregation family ({@code source|category})
 * @param weight         category weight from {@link RiskModel}
 * @param severityFactor severity multiplier from {@link RiskModel}
 * @param weightedScore  clamped contribution in {@code [0, 1]}
 */
public record RiskContribution(
        Signal signal,
        String family,
        double weight,
        double severityFactor,
        double weightedScore
) {

    public RiskContribution {
        Objects.requireNonNull(signal, "signal must not be null");
        if (family == null || family.isBlank()) {
            throw new IllegalArgumentException("family must not be blank");
        }
        requireUnit(weight, "weight");
        requireUnit(severityFactor, "severityFactor");
        requireUnit(weightedScore, "weightedScore");
    }

    /** @return {@code true} when the signal carries the hard-deny label */
    public boolean hardDeny() {
        return signal.isHardDeny();
    }

    /** @return {@code true} when the signal was produced by a sanitizer stage */
    public boolean sanitizer() {
        return signal.hasLabel(Signal.SANITIZER_LABEL);
    }

    private static void requireUnit(double value, String name) {
        if (!Double.isFinite(value) || value < 0.0 || value > 1.0) {
            throw new IllegalArgumentException(name + " must be finite and within [0.0, 1.0]");
        }
    }
}
