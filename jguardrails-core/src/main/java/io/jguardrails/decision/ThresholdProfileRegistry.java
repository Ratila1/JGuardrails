package io.jguardrails.decision;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Immutable registry of named threshold profiles.
 *
 * <p>Built-in profiles can be extended with deployment- or tenant-specific profiles without
 * forking the core. Profile names are matched case-insensitively and must be unique.</p>
 */
public final class ThresholdProfileRegistry {

    private static final ThresholdProfileRegistry DEFAULT = builder().build();

    private final Map<String, ThresholdProfile> profiles;

    private ThresholdProfileRegistry(Builder builder) {
        this.profiles = Collections.unmodifiableMap(new LinkedHashMap<>(builder.profiles));
    }

    /** @return registry with the built-in strict/balanced/monitor profiles */
    public static ThresholdProfileRegistry defaults() {
        return DEFAULT;
    }

    /** @return a new builder pre-populated with the built-in profiles */
    public static Builder builder() {
        Builder builder = new Builder();
        for (ThresholdProfile profile : ThresholdProfiles.all()) {
            builder.register(profile);
        }
        return builder;
    }

    /** @return a new empty builder (caller adds all profiles explicitly) */
    public static Builder emptyBuilder() {
        return new Builder();
    }

    /**
     * Finds a profile by name.
     *
     * @param name profile name (case-insensitive)
     * @return optional profile
     */
    public Optional<ThresholdProfile> byName(String name) {
        if (name == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(profiles.get(normalize(name)));
    }

    /**
     * Requires a profile by name.
     *
     * @param name profile name
     * @return profile
     * @throws IllegalArgumentException when unknown
     */
    public ThresholdProfile require(String name) {
        return byName(name).orElseThrow(() -> new IllegalArgumentException(
                "Unknown threshold profile '" + name + "' (supported: " + names() + ")"));
    }

    /** @return all registered profiles in registration order */
    public List<ThresholdProfile> all() {
        return List.copyOf(profiles.values());
    }

    /** @return registered profile names in lower-case */
    public List<String> names() {
        return List.copyOf(profiles.keySet());
    }

    private static String normalize(String name) {
        return name.trim().toLowerCase(Locale.ROOT);
    }

    /** Builder for {@link ThresholdProfileRegistry}. */
    public static final class Builder {
        private final Map<String, ThresholdProfile> profiles = new LinkedHashMap<>();

        private Builder() {
        }

        /**
         * Registers a profile, replacing a previous profile with the same name.
         *
         * @param profile profile to register
         * @return this builder
         */
        public Builder register(ThresholdProfile profile) {
            Objects.requireNonNull(profile, "profile must not be null");
            profiles.put(normalize(profile.name()), profile);
            return this;
        }

        /**
         * Registers or replaces a profile with explicit thresholds.
         *
         * @param name       profile name
         * @param allowBelow score below which ALLOW applies
         * @param blockFrom  score at or above which BLOCK applies
         * @return this builder
         */
        public Builder register(String name, double allowBelow, double blockFrom) {
            return register(new ThresholdProfile(name, allowBelow, blockFrom));
        }

        /** @return immutable registry */
        public ThresholdProfileRegistry build() {
            if (profiles.isEmpty()) {
                throw new IllegalArgumentException("threshold profile registry must not be empty");
            }
            return new ThresholdProfileRegistry(this);
        }
    }
}
