package io.jguardrails.decision;

import io.jguardrails.risk.RiskAssessment;
import io.jguardrails.risk.RiskModel;
import io.jguardrails.risk.RiskScorer;
import io.jguardrails.signal.Severity;
import io.jguardrails.signal.Signal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("DecisionEngine")
class DecisionEngineTest {

    private static final RiskModel UNIT_MODEL = RiskModel.builder()
            .weight("custom", 1.0)
            .severityFactor(Severity.HIGH, 1.0)
            .build();

    @Test
    @DisplayName("maps scores to ALLOW, REVIEW and BLOCK under balanced thresholds")
    void balancedThresholds() {
        DecisionEngine engine = new DecisionEngine(UNIT_MODEL, ThresholdProfiles.balanced());

        Decision allow = engine.decide(List.of(signal(0.2)));
        Decision review = engine.decide(List.of(signal(0.5)));
        Decision block = engine.decide(List.of(signal(0.8)));

        assertThat(allow.action()).isEqualTo(DecisionAction.ALLOW);
        assertThat(review.action()).isEqualTo(DecisionAction.REVIEW);
        assertThat(block.action()).isEqualTo(DecisionAction.BLOCK);
        assertThat(review.requiresStop()).isTrue();
        assertThat(allow.requiresStop()).isFalse();
    }

    @Test
    @DisplayName("profile thresholds change the same score's action")
    void profileChangesAction() {
        Signal signal = signal(0.2);

        Decision strict = new DecisionEngine(UNIT_MODEL, ThresholdProfiles.strict())
                .decide(List.of(signal));
        Decision balanced = new DecisionEngine(UNIT_MODEL, ThresholdProfiles.balanced())
                .decide(List.of(signal));
        Decision monitor = new DecisionEngine(UNIT_MODEL, ThresholdProfiles.monitor())
                .decide(List.of(signal));

        assertThat(strict.action()).isEqualTo(DecisionAction.REVIEW);
        assertThat(balanced.action()).isEqualTo(DecisionAction.ALLOW);
        assertThat(monitor.action()).isEqualTo(DecisionAction.ALLOW);
        assertThat(strict.profileName()).isEqualTo("strict");
    }

    @Test
    @DisplayName("hard-deny wins over low score, monitor profile and sanitizer")
    void hardDenyWins() {
        Signal hardDeny = Signal.builder("detector", "custom")
                .score(0.01).severity(Severity.LOW)
                .label(Signal.HARD_DENY_LABEL)
                .label("pattern:X")
                .view("canonical")
                .build();
        Signal sanitizer = Signal.builder("pii", "pii")
                .score(0.1).severity(Severity.LOW)
                .label(Signal.SANITIZER_LABEL).build();
        DecisionEngine engine = new DecisionEngine(RiskModel.defaults(),
                ThresholdProfiles.monitor());

        Decision decision = engine.decide(List.of(sanitizer, hardDeny));

        assertThat(decision.action()).isEqualTo(DecisionAction.BLOCK);
        assertThat(decision.explanation()).contains("hard-deny");
        assertThat(decision.appliedPolicies()).isEmpty();
    }

    @Test
    @DisplayName("sanitizer maps to MODIFY before score thresholds")
    void sanitizerMapsToModify() {
        Signal sanitizer = Signal.builder("pii-masker", "pii")
                .score(1.0).severity(Severity.LOW)
                .label(Signal.SANITIZER_LABEL)
                .view("original")
                .metadata(Signal.REASON_METADATA_KEY, "masked")
                .build();
        DecisionEngine engine = new DecisionEngine(RiskModel.defaults(),
                ThresholdProfiles.strict());

        Decision decision = engine.decide(List.of(sanitizer));

        assertThat(decision.action()).isEqualTo(DecisionAction.MODIFY);
        assertThat(decision.explanation()).contains("sanitizer");
        assertThat(decision.riskScore()).isGreaterThan(0.0);
    }

    @Test
    @DisplayName("decision explains the contributing signals and weights")
    void decisionExplainsContributions() {
        Signal signal = Signal.builder("detector", "custom")
                .score(0.8).severity(Severity.HIGH).view("base64-decoded").build();

        Decision decision = new DecisionEngine(UNIT_MODEL, ThresholdProfiles.balanced())
                .decide(List.of(signal));

        assertThat(decision.action()).isEqualTo(DecisionAction.BLOCK);
        assertThat(decision.reasons()).hasSizeGreaterThan(1);
        assertThat(decision.explanation())
                .contains("risk score 0.800")
                .contains("bucket 0.8-0.9")
                .contains("profile 'balanced'")
                .contains("detector/custom")
                .contains("weight=1.00")
                .contains("weighted=0.800");
    }

    @Test
    @DisplayName("calibrated score is used when present")
    void calibratedScoreIsUsed() {
        RiskAssessment assessment = new RiskAssessment(
                "risk-model-v1",
                0.1,
                0.8,
                "calibration-v1",
                List.of(),
                List.of(),
                false,
                false);
        Decision decision = new DecisionEngine(UNIT_MODEL, ThresholdProfiles.balanced())
                .decide(assessment);

        assertThat(decision.action()).isEqualTo(DecisionAction.BLOCK);
        assertThat(decision.riskScore()).isEqualTo(0.8);
    }

    @Test
    @DisplayName("threshold profile validation and named profiles")
    void profileValidation() {
        assertThat(ThresholdProfiles.byName("BALANCED")).contains(ThresholdProfiles.BALANCED);
        assertThat(ThresholdProfiles.byName("unknown")).isEmpty();
        assertThat(ThresholdProfiles.all()).hasSize(3);
        assertThatThrownBy(() -> new ThresholdProfile("bad", 0.8, 0.2))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ThresholdProfile("bad", -0.1, 0.5))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ThresholdProfile("bad", 0.2, 1.1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(ThresholdProfiles.balanced().scoreAction(0.3))
                .isEqualTo(DecisionAction.REVIEW);
        assertThat(ThresholdProfiles.balanced().scoreAction(0.7))
                .isEqualTo(DecisionAction.BLOCK);
        assertThat(ThresholdProfiles.balanced().scoreAction(0.29))
                .isEqualTo(DecisionAction.ALLOW);
    }

    private static Signal signal(double score) {
        return Signal.builder("detector", "custom")
                .score(score).severity(Severity.HIGH).build();
    }
}
