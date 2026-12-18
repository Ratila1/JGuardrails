package io.jguardrails.decision;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Built-in risk-threshold profiles.
 *
 * <p>The values are initial operating points for the uncalibrated risk model. They are not
 * probabilities and must be evaluated on a labelled corpus before changing. Hard-deny signals
 * remain blocked under every profile.</p>
 */
public final class ThresholdProfiles {

    /** Strict profile: lower allow/block thresholds. */
    public static final ThresholdProfile STRICT =
            new ThresholdProfile("strict", 0.15, 0.45);

    /** Balanced default profile: REVIEW in [0.30, 0.70). */
    public static final ThresholdProfile BALANCED =
            new ThresholdProfile("balanced", 0.30, 0.70);

    /** Monitor profile: mostly ALLOW/REVIEW; only the maximum soft score blocks. */
    public static final ThresholdProfile MONITOR =
            new ThresholdProfile("monitor", 0.50, 1.00);

    private ThresholdProfiles() {
    }

    /** @return strict profile */
    public static ThresholdProfile strict() {
        return STRICT;
    }

    /** @return balanced profile */
    public static ThresholdProfile balanced() {
        return BALANCED;
    }

    /** @return monitor profile */
    public static ThresholdProfile monitor() {
        return MONITOR;
    }

    /** @return all built-in profiles in documentation order */
    public static List<ThresholdProfile> all() {
        return List.of(STRICT, BALANCED, MONITOR);
    }

    /**
     * Finds a built-in profile by name.
     *
     * @param name profile name (case-insensitive)
     * @return optional profile
     */
    public static Optional<ThresholdProfile> byName(String name) {
        if (name == null) {
            return Optional.empty();
        }
        String normalized = name.trim().toLowerCase(Locale.ROOT);
        return all().stream()
                .filter(profile -> profile.name().equals(normalized))
                .findFirst();
    }
}
