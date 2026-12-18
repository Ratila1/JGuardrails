package io.jguardrails.risk;

import io.jguardrails.signal.Severity;
import io.jguardrails.signal.Signal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

@DisplayName("RiskScorer")
class RiskScorerTest {

    @Test
    @DisplayName("empty signals produce a zero assessment")
    void emptySignals() {
        RiskAssessment assessment = new RiskScorer(RiskModel.defaults()).assess(List.of());

        assertThat(assessment.rawScore()).isZero();
        assertThat(assessment.effectiveScore()).isZero();
        assertThat(assessment.isCalibrated()).isFalse();
        assertThat(assessment.calibratedScore()).isNull();
        assertThat(assessment.contributions()).isEmpty();
        assertThat(assessment.groups()).isEmpty();
        assertThat(assessment.modelVersion()).isEqualTo(RiskModel.DEFAULT_VERSION);
        assertThat(assessment.hardDeny()).isFalse();
        assertThat(assessment.sanitizer()).isFalse();
    }

    @Test
    @DisplayName("weights and severity factors form a contribution")
    void weightsAndSeverity() {
        RiskModel model = RiskModel.builder()
                .weight("custom", 0.80)
                .severityFactor(Severity.MEDIUM, 0.50)
                .build();
        Signal signal = signal("detector", "custom", 0.50, Severity.MEDIUM);

        RiskAssessment assessment = new RiskScorer(model).assess(List.of(signal));

        assertThat(assessment.contributions()).singleElement().satisfies(contribution -> {
            assertThat(contribution.weight()).isEqualTo(0.80);
            assertThat(contribution.severityFactor()).isEqualTo(0.50);
            assertThat(contribution.weightedScore()).isCloseTo(0.20, within(0.0001));
            assertThat(contribution.family()).isEqualTo("detector|custom");
        });
        assertThat(assessment.rawScore()).isCloseTo(0.20, within(0.0001));
    }

    @Test
    @DisplayName("uses the maximum within one family instead of summing patterns")
    void usesMaximumWithinFamily() {
        RiskModel model = RiskModel.builder().weight("custom", 1.0).build();
        Signal strong = signal("detector", "custom", 1.0, Severity.HIGH);
        Signal weak = signal("detector", "custom", 0.5, Severity.HIGH);
        strong = withLabel(strong, "pattern:A");
        weak = withLabel(weak, "pattern:B");

        RiskAssessment assessment = new RiskScorer(model).assess(List.of(strong, weak));

        assertThat(assessment.contributions()).hasSize(2);
        assertThat(assessment.groups()).singleElement().satisfies(group -> {
            assertThat(group.family()).isEqualTo("detector|custom");
            assertThat(group.score()).isEqualTo(1.0);
            assertThat(group.signalCount()).isEqualTo(2);
        });
        assertThat(assessment.rawScore()).isEqualTo(1.0);
    }

    @Test
    @DisplayName("combines independent families with the saturating formula")
    void saturatingCombinationAcrossFamilies() {
        RiskModel model = RiskModel.builder()
                .weight("custom", 1.0)
                .severityFactor(Severity.HIGH, 1.0)
                .build();
        Signal first = signal("detector-a", "custom", 0.5, Severity.HIGH);
        Signal second = signal("detector-b", "custom", 0.5, Severity.HIGH);

        RiskAssessment assessment = new RiskScorer(model).assess(List.of(first, second));

        assertThat(assessment.groups()).hasSize(2);
        assertThat(assessment.groups()).allSatisfy(group ->
                assertThat(group.score()).isCloseTo(0.5, within(0.0001)));
        assertThat(assessment.rawScore()).isCloseTo(0.75, within(0.0001));
    }

    @Test
    @DisplayName("deduplicates the same finding seen in several views")
    void deduplicatesAcrossViews() {
        RiskModel model = RiskModel.builder().weight("custom", 1.0).build();
        Signal canonical = Signal.builder("detector", "custom")
                .score(0.9).severity(Severity.HIGH).label("pattern:A").view("canonical").build();
        Signal rot13 = Signal.builder("detector", "custom")
                .score(0.5).severity(Severity.HIGH).label("pattern:A").view("rot13").build();

        RiskAssessment assessment = new RiskScorer(model).assess(List.of(canonical, rot13));

        assertThat(assessment.contributions()).hasSize(1);
        assertThat(assessment.contributions().get(0).weightedScore())
                .isCloseTo(0.9, within(0.0001));
        assertThat(assessment.rawScore()).isCloseTo(0.9, within(0.0001));
    }

    @Test
    @DisplayName("propagates hard-deny and sanitizer flags and orders strongest first")
    void flagsAndOrdering() {
        RiskModel model = RiskModel.builder()
                .weight("pii", 0.6)
                .weight("prompt_injection", 0.9)
                .build();
        Signal hardDeny = Signal.builder("jailbreak", "prompt_injection")
                .score(1.0).severity(Severity.HIGH)
                .label(Signal.HARD_DENY_LABEL).label("pattern:A").build();
        Signal sanitizer = Signal.builder("pii", "pii")
                .score(1.0).severity(Severity.LOW)
                .label(Signal.SANITIZER_LABEL).label("entity:EMAIL").build();

        RiskAssessment assessment = new RiskScorer(model).assess(List.of(sanitizer, hardDeny));

        assertThat(assessment.hardDeny()).isTrue();
        assertThat(assessment.sanitizer()).isTrue();
        assertThat(assessment.contributions()).extracting(RiskContribution::weightedScore)
                .containsExactly(0.9, 0.3);
        assertThat(assessment.groups()).extracting(RiskGroup::family)
                .containsExactly("jailbreak|prompt_injection", "pii|pii");
        assertThat(assessment.contributingSignals()).hasSize(2);
    }

    @Test
    @DisplayName("unknown categories use the default weight")
    void unknownCategoryUsesDefaultWeight() {
        RiskModel model = RiskModel.builder().defaultWeight(0.25).build();
        Signal signal = signal("detector", "unknown-category", 1.0, Severity.HIGH);

        RiskAssessment assessment = new RiskScorer(model).assess(List.of(signal));

        assertThat(assessment.contributions()).singleElement()
                .extracting(RiskContribution::weight).isEqualTo(0.25);
        assertThat(assessment.rawScore()).isCloseTo(0.25, within(0.0001));
    }

    @Test
    @DisplayName("RiskModel rejects out-of-range weights and factors")
    void validatesModelConfiguration() {
        org.assertj.core.api.Assertions.assertThatThrownBy(
                        () -> RiskModel.builder().weight("x", 1.1).build())
                .isInstanceOf(IllegalArgumentException.class);
        org.assertj.core.api.Assertions.assertThatThrownBy(
                        () -> RiskModel.builder().severityFactor(Severity.HIGH, -0.1).build())
                .isInstanceOf(IllegalArgumentException.class);
        org.assertj.core.api.Assertions.assertThatThrownBy(
                        () -> RiskModel.builder().defaultWeight(2.0).build())
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static Signal signal(String source, String category, double score, Severity severity) {
        return Signal.builder(source, category).score(score).severity(severity).build();
    }

    private static Signal withLabel(Signal signal, String label) {
        return Signal.builder(signal.source(), signal.category())
                .score(signal.score())
                .severity(signal.severity())
                .labels(signal.labels())
                .label(label)
                .build();
    }
}
