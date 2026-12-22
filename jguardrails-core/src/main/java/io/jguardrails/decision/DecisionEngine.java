package io.jguardrails.decision;

import io.jguardrails.risk.RiskAssessment;
import io.jguardrails.risk.RiskBuckets;
import io.jguardrails.risk.RiskContribution;
import io.jguardrails.risk.RiskGroup;
import io.jguardrails.risk.RiskModel;
import io.jguardrails.risk.RiskScorer;
import io.jguardrails.signal.Signal;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Turns signals into an explainable {@link Decision}.
 *
 * <p>Decision order:</p>
 * <ol>
 *   <li>Any hard-deny signal → {@link DecisionAction#BLOCK}; hard-deny cannot be overridden by
 *       score, threshold profile or a sanitizer.</li>
 *   <li>A sanitizer signal with no hard-deny → {@link DecisionAction#MODIFY}; sanitizer stages
 *       keep their legacy MODIFY outcome.</li>
 *   <li>Otherwise the effective risk score is mapped through the configured
 *       {@link ThresholdProfile} to ALLOW, REVIEW or BLOCK.</li>
 * </ol>
 *
 * <p>The engine is immutable and thread-safe.</p>
 */
public final class DecisionEngine {

    private final RiskScorer scorer;
    private final ThresholdProfile profile;

    /**
     * Creates a decision engine.
     *
     * @param model   risk model
     * @param profile threshold profile
     */
    public DecisionEngine(RiskModel model, ThresholdProfile profile) {
        this(new RiskScorer(model), profile);
    }

    /**
     * Creates a decision engine.
     *
     * @param scorer  risk scorer
     * @param profile threshold profile
     */
    public DecisionEngine(RiskScorer scorer, ThresholdProfile profile) {
        this.scorer = Objects.requireNonNull(scorer, "scorer must not be null");
        this.profile = Objects.requireNonNull(profile, "profile must not be null");
    }

    /** @return risk scorer */
    public RiskScorer scorer() {
        return scorer;
    }

    /** @return threshold profile */
    public ThresholdProfile profile() {
        return profile;
    }

    /**
     * Assesses signals without deciding.
     *
     * @param signals signals
     * @return risk assessment
     */
    public RiskAssessment assess(Collection<Signal> signals) {
        return scorer.assess(signals);
    }

    /**
     * Assesses and decides in one call.
     *
     * @param signals signals
     * @return decision
     */
    public Decision decide(Collection<Signal> signals) {
        return decide(scorer.assess(signals));
    }

    /**
     * Decides from a prepared risk assessment using the engine's configured profile.
     *
     * @param risk risk assessment
     * @return decision with reasons and applied policy list
     */
    public Decision decide(RiskAssessment risk) {
        return decide(risk, profile);
    }

    /**
     * Decides from a prepared risk assessment using an explicit threshold profile.
     *
     * <p>Used by the policy engine when a {@code SET_THRESHOLD_PROFILE} rule selects another
     * operating profile without changing the risk model.</p>
     *
     * @param risk    risk assessment
     * @param profile threshold profile to apply
     * @return decision with reasons and applied policy list
     */
    public Decision decide(RiskAssessment risk, ThresholdProfile profile) {
        Objects.requireNonNull(risk, "risk must not be null");
        Objects.requireNonNull(profile, "profile must not be null");
        List<String> reasons = new ArrayList<>();

        if (risk.hardDeny()) {
            reasons.add("hard-deny signal present");
            for (RiskContribution contribution : risk.contributions()) {
                if (contribution.hardDeny()) {
                    reasons.add(describeContribution(contribution));
                }
            }
            return new Decision(DecisionAction.BLOCK, risk, profile.name(), reasons, List.of());
        }

        if (hasRequireReview(risk)) {
            reasons.add("signal requires review regardless of threshold profile");
            for (RiskContribution contribution : risk.contributions()) {
                if (contribution.signal().hasLabel(Signal.REQUIRE_REVIEW_LABEL)) {
                    reasons.add(describeContribution(contribution));
                }
            }
            return new Decision(DecisionAction.REVIEW, risk, profile.name(), reasons, List.of());
        }

        if (risk.sanitizer()) {
            reasons.add("sanitizer stage proposed a modification");
            for (RiskContribution contribution : risk.contributions()) {
                if (contribution.sanitizer()) {
                    reasons.add(describeContribution(contribution));
                }
            }
            return new Decision(DecisionAction.MODIFY, risk, profile.name(), reasons, List.of());
        }

        double score = risk.effectiveScore();
        DecisionAction action = profile.scoreAction(score);
        reasons.add(String.format(Locale.ROOT,
                "risk score %.3f (bucket %s) -> %s under profile '%s' "
                        + "(allow < %.2f, block >= %.2f)",
                score, RiskBuckets.bucket(score), action, profile.name(),
                profile.allowBelow(), profile.blockFrom()));
        for (RiskGroup group : risk.groups()) {
            if (reasons.size() >= 7) {
                break;
            }
            reasons.add(describeGroup(group));
        }
        return new Decision(action, risk, profile.name(), reasons, List.of());
    }

    private static boolean hasRequireReview(RiskAssessment risk) {
        return risk.contributingSignals().stream()
                .anyMatch(signal -> signal.hasLabel(Signal.REQUIRE_REVIEW_LABEL));
    }

    private static String describeContribution(RiskContribution contribution) {
        Signal signal = contribution.signal();
        String view = signal.view() == null ? "unknown" : signal.view();
        String labels = signal.labels().isEmpty() ? "-" : String.join(",", signal.labels());
        return String.format(Locale.ROOT,
                "%s/%s view=%s labels=[%s] score=%.3f weight=%.2f severityFactor=%.2f "
                        + "weighted=%.3f",
                signal.source(), signal.category(), view, labels, signal.score(),
                contribution.weight(), contribution.severityFactor(),
                contribution.weightedScore());
    }

    private static String describeGroup(RiskGroup group) {
        RiskContribution strongest = group.strongest().orElse(null);
        if (strongest == null) {
            return String.format(Locale.ROOT, "family %s score=%.3f",
                    group.family(), group.score());
        }
        Signal signal = strongest.signal();
        return String.format(Locale.ROOT,
                "family %s score=%.3f signals=%d top=%s/%s view=%s weight=%.2f "
                        + "severityFactor=%.2f weighted=%.3f",
                group.family(), group.score(), group.signalCount(), signal.source(),
                signal.category(), signal.view() == null ? "unknown" : signal.view(),
                strongest.weight(), strongest.severityFactor(), strongest.weightedScore());
    }
}
