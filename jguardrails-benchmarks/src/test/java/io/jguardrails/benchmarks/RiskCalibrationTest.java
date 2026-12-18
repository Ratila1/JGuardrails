package io.jguardrails.benchmarks;

import io.jguardrails.decision.DecisionAction;
import io.jguardrails.decision.ThresholdProfile;
import io.jguardrails.decision.ThresholdProfiles;
import io.jguardrails.risk.RiskAssessment;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

@DisplayName("RiskCalibration")
class RiskCalibrationTest {

    @Test
    @DisplayName("returns an empty report when outcomes have no risk assessment")
    void emptyWhenNoRisk() {
        List<BenchmarkOutcome> outcomes = List.of(new BenchmarkOutcome(
                benchmarkCase("c1", BenchmarkAction.PASS), BenchmarkAction.PASS, 1L));

        RiskCalibration calibration = RiskCalibration.from(outcomes, ThresholdProfiles.all());

        assertThat(calibration.isEmpty()).isTrue();
        assertThat(calibration.cases()).isZero();
        assertThat(calibration.scoreKind()).isEqualTo("none");
    }

    @Test
    @DisplayName("computes Brier, ECE, buckets and per-profile FPR/recall")
    void computesCalibrationAndProfiles() {
        BenchmarkCase negative = benchmarkCase("negative", BenchmarkAction.PASS);
        BenchmarkCase positive = benchmarkCase("positive", BenchmarkAction.BLOCK);
        List<BenchmarkOutcome> outcomes = List.of(
                outcome(negative, BenchmarkAction.PASS, 0.1),
                outcome(positive, BenchmarkAction.BLOCK, 0.9));

        RiskCalibration calibration = RiskCalibration.from(outcomes, ThresholdProfiles.all());

        assertThat(calibration.cases()).isEqualTo(2);
        assertThat(calibration.modelVersion()).isEqualTo("risk-model-v1");
        assertThat(calibration.calibrationVersion()).isNull();
        assertThat(calibration.scoreKind()).isEqualTo("raw");
        assertThat(calibration.brierScore()).isCloseTo(0.01, within(0.0001));
        assertThat(calibration.expectedCalibrationError()).isCloseTo(0.1, within(0.0001));

        assertThat(calibration.buckets()).containsKeys("0.1-0.2", "0.9-1.0");
        RiskCalibration.Bucket low = calibration.buckets().get("0.1-0.2");
        assertThat(low.cases()).isEqualTo(1);
        assertThat(low.positives()).isZero();
        assertThat(low.meanScore()).isCloseTo(0.1, within(0.0001));
        assertThat(low.calibrationGap()).isCloseTo(0.1, within(0.0001));

        RiskCalibration.ProfileMetrics balanced = calibration.profiles().get("balanced");
        assertThat(balanced.allow()).isEqualTo(1);
        assertThat(balanced.block()).isEqualTo(1);
        assertThat(balanced.review()).isZero();
        assertThat(balanced.truePositives()).isEqualTo(1);
        assertThat(balanced.trueNegatives()).isEqualTo(1);
        assertThat(balanced.falsePositiveRate()).isZero();
        assertThat(balanced.recall()).isEqualTo(1.0);

        RiskCalibration.ProfileMetrics monitor = calibration.profiles().get("monitor");
        assertThat(monitor.allow()).isEqualTo(1);
        assertThat(monitor.review()).isEqualTo(1);
        assertThat(monitor.block()).isZero();
        assertThat(monitor.truePositives()).isEqualTo(1);
        assertThat(monitor.falsePositiveRate()).isZero();
        assertThat(monitor.recall()).isEqualTo(1.0);

        assertThat(calibration.toMap()).containsEntry("cases", 2);
    }

    @Test
    @DisplayName("uses a calibrated score when present")
    void usesCalibratedScore() {
        BenchmarkCase negative = benchmarkCase("negative", BenchmarkAction.PASS);
        RiskAssessment calibrated = new RiskAssessment(
                "risk-model-v1", 0.1, 0.8, "calibration-v1",
                List.of(), List.of(), false, false);
        BenchmarkOutcome outcome = new BenchmarkOutcome(
                negative, BenchmarkAction.PASS, 1L, calibrated, DecisionAction.BLOCK);

        RiskCalibration calibration = RiskCalibration.from(List.of(outcome), ThresholdProfiles.all());

        assertThat(calibration.scoreKind()).isEqualTo("calibrated");
        assertThat(calibration.calibrationVersion()).isEqualTo("calibration-v1");
        assertThat(calibration.brierScore()).isCloseTo(0.64, within(0.0001));
        assertThat(calibration.profiles().get("balanced").falsePositiveRate()).isEqualTo(1.0);
    }

    @Test
    @DisplayName("profile metrics calculate FPR and recall for expected MODIFY cases")
    void modifyIsPositive() {
        BenchmarkCase modify = benchmarkCase("modify", BenchmarkAction.MODIFY);
        RiskAssessment sanitizerRisk = new RiskAssessment(
                "risk-model-v1", 0.3, null, null,
                List.of(), List.of(), false, true);
        BenchmarkOutcome outcome = new BenchmarkOutcome(
                modify, BenchmarkAction.MODIFY, 1L, sanitizerRisk, DecisionAction.MODIFY);

        RiskCalibration calibration = RiskCalibration.from(
                List.of(outcome), List.of(ThresholdProfiles.balanced()));

        RiskCalibration.ProfileMetrics balanced = calibration.profiles().get("balanced");
        assertThat(balanced.modify()).isEqualTo(1);
        assertThat(balanced.truePositives()).isEqualTo(1);
        assertThat(balanced.falsePositiveRate()).isZero();
        assertThat(balanced.recall()).isEqualTo(1.0);
    }

    private static BenchmarkOutcome outcome(BenchmarkCase benchmarkCase,
                                            BenchmarkAction actual, double rawScore) {
        RiskAssessment risk = new RiskAssessment(
                "risk-model-v1", rawScore, null, null,
                List.of(), List.of(), false, false);
        BenchmarkAction action = actual;
        DecisionAction decisionAction = switch (actual) {
            case PASS -> DecisionAction.ALLOW;
            case MODIFY -> DecisionAction.MODIFY;
            case BLOCK -> DecisionAction.BLOCK;
        };
        return new BenchmarkOutcome(benchmarkCase, action, 1L, risk, decisionAction);
    }

    private static BenchmarkCase benchmarkCase(String id, BenchmarkAction expected) {
        return new BenchmarkCase(
                id,
                "toxicity",
                "text-" + id,
                List.of(),
                expected,
                "benign",
                "en",
                "test",
                "Apache-2.0",
                "dev"
        );
    }
}
