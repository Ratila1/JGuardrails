package io.jguardrails.decision;

/**
 * Configurable risk thresholds for one operating profile.
 *
 * <p>For a score {@code s}:</p>
 * <ul>
 *   <li>{@code s < allowBelow} → ALLOW;</li>
 *   <li>{@code allowBelow <= s < blockFrom} → REVIEW;</li>
 *   <li>{@code s >= blockFrom} → BLOCK.</li>
 * </ul>
 *
 * <p>Hard-deny signals and sanitizer stages are handled by {@link DecisionEngine} before these
 * thresholds are consulted.</p>
 *
 * @param name        profile name
 * @param allowBelow  score below which the action is ALLOW
 * @param blockFrom   score at or above which the action is BLOCK
 */
public record ThresholdProfile(String name, double allowBelow, double blockFrom) {

    public ThresholdProfile {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("name must not be blank");
        }
        if (!Double.isFinite(allowBelow) || !Double.isFinite(blockFrom)) {
            throw new IllegalArgumentException("thresholds must be finite");
        }
        if (allowBelow < 0.0 || blockFrom > 1.0 || allowBelow > blockFrom) {
            throw new IllegalArgumentException(
                    "thresholds must satisfy 0.0 <= allowBelow <= blockFrom <= 1.0");
        }
    }

    /**
     * Maps a score to a threshold-based action.
     *
     * @param score effective risk score
     * @return ALLOW, REVIEW or BLOCK
     */
    public DecisionAction scoreAction(double score) {
        if (!Double.isFinite(score)) {
            throw new IllegalArgumentException("score must be finite");
        }
        double clamped = Math.max(0.0, Math.min(1.0, score));
        if (clamped < allowBelow) {
            return DecisionAction.ALLOW;
        }
        if (clamped >= blockFrom) {
            return DecisionAction.BLOCK;
        }
        return DecisionAction.REVIEW;
    }
}
