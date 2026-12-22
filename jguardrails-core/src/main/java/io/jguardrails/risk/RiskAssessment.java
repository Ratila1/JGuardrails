package io.jguardrails.risk;

import io.jguardrails.signal.Signal;

import java.util.List;
import java.util.Objects;

/**
 * Complete risk assessment for one request.
 *
 * <p>{@link #rawScore()} is the saturating combination of family contributions. It is an
 * uncalibrated model score, not a probability. {@link #calibratedScore()} is only populated when
 * a calibration version has been fitted; otherwise it is {@code null} and
 * {@link #effectiveScore()} falls back to the raw score.</p>
 *
 * @param modelVersion       risk-model version that produced the score
 * @param rawScore           uncalibrated score in {@code [0, 1]}
 * @param calibratedScore    calibrated score in {@code [0, 1]}, or {@code null}
 * @param calibrationVersion calibration version, or {@code null}
 * @param contributions      all signal contributions, strongest first
 * @param groups             per-family aggregation, strongest family first
 * @param hardDeny           whether any contributing signal carries a hard-deny label
 * @param sanitizer          whether any contributing signal carries a sanitizer label
 */
public record RiskAssessment(
        String modelVersion,
        double rawScore,
        Double calibratedScore,
        String calibrationVersion,
        List<RiskContribution> contributions,
        List<RiskGroup> groups,
        boolean hardDeny,
        boolean sanitizer
) {

    public RiskAssessment {
        if (modelVersion == null || modelVersion.isBlank()) {
            throw new IllegalArgumentException("modelVersion must not be blank");
        }
        requireUnit(rawScore, "rawScore");
        if (calibratedScore != null) {
            requireUnit(calibratedScore, "calibratedScore");
        }
        contributions = contributions == null ? List.of() : List.copyOf(contributions);
        groups = groups == null ? List.of() : List.copyOf(groups);
    }

    /** @return the score used by threshold decisions */
    public double effectiveScore() {
        return calibratedScore != null ? calibratedScore : rawScore;
    }

    /** @return {@code true} when a calibrated score is available */
    public boolean isCalibrated() {
        return calibratedScore != null;
    }

    /** @return immutable list of contributing signals in contribution order */
    public List<Signal> contributingSignals() {
        return contributions.stream().map(RiskContribution::signal).toList();
    }

    /**
     * Creates an empty assessment for the given model version.
     *
     * @param modelVersion model version
     * @return empty assessment with score 0
     */
    public static RiskAssessment empty(String modelVersion) {
        return new RiskAssessment(modelVersion, 0.0, null, null,
                List.of(), List.of(), false, false);
    }

    private static void requireUnit(double value, String name) {
        if (!Double.isFinite(value) || value < 0.0 || value > 1.0) {
            throw new IllegalArgumentException(name + " must be finite and within [0.0, 1.0]");
        }
    }
}
