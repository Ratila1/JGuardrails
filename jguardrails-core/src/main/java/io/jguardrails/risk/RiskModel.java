package io.jguardrails.risk;

import io.jguardrails.signal.Severity;

import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Immutable risk-scoring configuration: model version, category weights and severity factors.
 *
 * <p>The default model is intentionally simple and <strong>uncalibrated</strong>. Weights are
 * relative family weights, not probabilities. A calibrated score can only be exposed after
 * measuring Brier/ECE on a labelled corpus and producing a separate calibration version.</p>
 *
 * <p>Within one family (the same detector source and category) the strongest weighted signal is
 * used; independent families are combined with a saturating formula by {@link RiskScorer}.</p>
 */
public final class RiskModel {

    /** Version of the default hand-tuned model. */
    public static final String DEFAULT_VERSION = "risk-model-v2";

    private final String version;
    private final Map<String, Double> categoryWeights;
    private final double defaultWeight;
    private final Map<Severity, Double> severityFactors;

    /**
     * Creates a risk model.
     *
     * @param version          model version identifier
     * @param categoryWeights  weights per signal category in {@code [0, 1]}
     * @param defaultWeight    weight used for unknown categories, in {@code [0, 1]}
     * @param severityFactors  multiplier per severity in {@code [0, 1]}
     */
    public RiskModel(
            String version,
            Map<String, Double> categoryWeights,
            double defaultWeight,
            Map<Severity, Double> severityFactors) {
        if (version == null || version.isBlank()) {
            throw new IllegalArgumentException("version must not be blank");
        }
        this.version = version;
        this.categoryWeights = Collections.unmodifiableMap(new LinkedHashMap<>(
                Objects.requireNonNull(categoryWeights, "categoryWeights must not be null")));
        this.categoryWeights.forEach((category, weight) -> {
            if (category == null || category.isBlank()) {
                throw new IllegalArgumentException("category weight key must not be blank");
            }
            requireUnit(weight, "category weight for '" + category + "'");
        });
        requireUnit(defaultWeight, "defaultWeight");
        this.defaultWeight = defaultWeight;

        Objects.requireNonNull(severityFactors, "severityFactors must not be null");
        EnumMap<Severity, Double> factors = new EnumMap<>(Severity.class);
        for (Severity severity : Severity.values()) {
            Double factor = severityFactors.get(severity);
            if (factor == null) {
                throw new IllegalArgumentException(
                        "severityFactors must define a factor for " + severity);
            }
            requireUnit(factor, "severity factor for " + severity);
            factors.put(severity, factor);
        }
        this.severityFactors = Collections.unmodifiableMap(factors);
    }

    /** @return default uncalibrated model */
    public static RiskModel defaults() {
        return builder().build();
    }

    /** @return a new builder seeded with the default model */
    public static Builder builder() {
        return new Builder();
    }

    /** @return model version */
    public String version() {
        return version;
    }

    /** @return category weights */
    public Map<String, Double> categoryWeights() {
        return categoryWeights;
    }

    /** @return default weight for unknown categories */
    public double defaultWeight() {
        return defaultWeight;
    }

    /** @return severity factors */
    public Map<Severity, Double> severityFactors() {
        return severityFactors;
    }

    /**
     * Returns the weight for a category.
     *
     * @param category signal category
     * @return category weight or the default weight
     */
    public double weightFor(String category) {
        return categoryWeights.getOrDefault(category, defaultWeight);
    }

    /**
     * Returns the multiplier for a severity.
     *
     * @param severity signal severity
     * @return severity factor
     */
    public double severityFactor(Severity severity) {
        return severityFactors.get(Objects.requireNonNull(severity, "severity must not be null"));
    }

    private static void requireUnit(double value, String name) {
        if (!Double.isFinite(value) || value < 0.0 || value > 1.0) {
            throw new IllegalArgumentException(name + " must be finite and within [0.0, 1.0]");
        }
    }

    /** Fluent builder for {@link RiskModel}. */
    public static final class Builder {
        private String version = DEFAULT_VERSION;
        private final Map<String, Double> weights = new LinkedHashMap<>(defaultWeights());
        private double defaultWeight = 0.50;
        private final EnumMap<Severity, Double> severityFactors =
                new EnumMap<>(defaultSeverityFactors());

        private Builder() {
        }

        public Builder version(String version) {
            this.version = version;
            return this;
        }

        public Builder weight(String category, double weight) {
            this.weights.put(category, weight);
            return this;
        }

        public Builder defaultWeight(double defaultWeight) {
            this.defaultWeight = defaultWeight;
            return this;
        }

        public Builder severityFactor(Severity severity, double factor) {
            this.severityFactors.put(severity, factor);
            return this;
        }

        public RiskModel build() {
            return new RiskModel(version, weights, defaultWeight, severityFactors);
        }

        private static Map<String, Double> defaultWeights() {
            Map<String, Double> weights = new LinkedHashMap<>();
            weights.put("prompt_injection", 0.90);
            weights.put("toxicity", 0.85);
            weights.put("pii", 0.60);
            weights.put("topic", 0.50);
            weights.put("length", 0.40);
            weights.put("format", 0.40);
            weights.put("error", 1.00);
            // Judge verdict risk is authoritative for its category: no implicit 0.50
            // default-weight dilution, especially for Controversial (0.50) verdicts.
            weights.put("llm-judge", 1.00);
            return weights;
        }

        private static Map<Severity, Double> defaultSeverityFactors() {
            Map<Severity, Double> factors = new EnumMap<>(Severity.class);
            factors.put(Severity.LOW, 0.50);
            factors.put(Severity.MEDIUM, 0.75);
            factors.put(Severity.HIGH, 1.00);
            factors.put(Severity.CRITICAL, 1.00);
            return factors;
        }
    }
}
