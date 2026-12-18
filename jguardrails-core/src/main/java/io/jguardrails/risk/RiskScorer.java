package io.jguardrails.risk;

import io.jguardrails.signal.Signal;
import io.jguardrails.signal.SignalCollector;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Aggregates signals into a {@link RiskAssessment}.
 *
 * <p>Algorithm:</p>
 * <ol>
 *   <li>Deduplicate signals by {@link Signal#dedupKey()} so the same finding seen in several
 *       normalization views is counted once.</li>
 *   <li>For each signal compute
 *       {@code weightedScore = score * categoryWeight * severityFactor} (clamped to
 *       {@code [0, 1]}). The family key is {@code source|category}.</li>
 *   <li>Within a family take the <strong>maximum</strong> weighted score, never the sum of
 *       multiple patterns.</li>
 *   <li>Across independent families combine with the saturating formula
 *       {@code 1 - product(1 - familyScore)}.</li>
 * </ol>
 *
 * <p>The scorer is immutable and thread-safe.</p>
 */
public final class RiskScorer {

    private final RiskModel model;

    /**
     * Creates a scorer.
     *
     * @param model risk model; must not be {@code null}
     */
    public RiskScorer(RiskModel model) {
        this.model = Objects.requireNonNull(model, "model must not be null");
    }

    /** @return the risk model used by this scorer */
    public RiskModel model() {
        return model;
    }

    /**
     * Assesses risk for a collection of signals.
     *
     * @param signals signals to aggregate; may be empty
     * @return immutable risk assessment
     */
    public RiskAssessment assess(java.util.Collection<Signal> signals) {
        Objects.requireNonNull(signals, "signals must not be null");
        SignalCollector collector = new SignalCollector();
        for (Signal signal : signals) {
            collector.add(Objects.requireNonNull(signal, "signal must not be null"));
        }

        List<RiskContribution> contributions = new ArrayList<>();
        Map<String, List<RiskContribution>> byFamily = new LinkedHashMap<>();
        boolean hardDeny = false;
        boolean sanitizer = false;

        for (Signal signal : collector.signals()) {
            String family = signal.source() + '|' + signal.category();
            double weight = model.weightFor(signal.category());
            double severityFactor = model.severityFactor(signal.severity());
            double weighted = clamp(signal.score() * weight * severityFactor);
            RiskContribution contribution = new RiskContribution(
                    signal, family, weight, severityFactor, weighted);
            contributions.add(contribution);
            byFamily.computeIfAbsent(family, ignored -> new ArrayList<>()).add(contribution);
            hardDeny |= signal.isHardDeny();
            sanitizer |= signal.hasLabel(Signal.SANITIZER_LABEL);
        }

        contributions.sort(contributionOrder());

        List<RiskGroup> groups = new ArrayList<>(byFamily.size());
        double product = 1.0;
        for (Map.Entry<String, List<RiskContribution>> entry : byFamily.entrySet()) {
            List<RiskContribution> familyContributions = new ArrayList<>(entry.getValue());
            familyContributions.sort(contributionOrder());
            double familyScore = familyContributions.stream()
                    .mapToDouble(RiskContribution::weightedScore)
                    .max()
                    .orElse(0.0);
            groups.add(new RiskGroup(entry.getKey(), clamp(familyScore), familyContributions));
            product *= (1.0 - familyScore);
        }
        groups.sort(Comparator.comparingDouble(RiskGroup::score).reversed()
                .thenComparing(RiskGroup::family));
        double rawScore = clamp(1.0 - product);

        return new RiskAssessment(
                model.version(),
                rawScore,
                null,
                null,
                contributions,
                groups,
                hardDeny,
                sanitizer);
    }

    private static Comparator<RiskContribution> contributionOrder() {
        return Comparator.comparingDouble(RiskContribution::weightedScore).reversed()
                .thenComparing(c -> c.signal().dedupKey());
    }

    private static double clamp(double value) {
        return Math.max(0.0, Math.min(1.0, value));
    }
}
