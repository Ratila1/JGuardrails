package io.jguardrails.detectors.output.toxicity;

import io.jguardrails.core.RailAction;
import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailResult;
import io.jguardrails.detectors.ml.MlModels;
import io.jguardrails.signal.Signal;
import io.jguardrails.stage.RailStageAdapter;
import io.jguardrails.stage.StageResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("ToxicityChecker ML classifier integration")
class ToxicityCheckerClassifierTest {

    // Not matched by the 2.1.0 patterns/lexicon (or TOX-1 lexicon); toxicity model score ~0.993.
    private static final String RU_ML_ONLY_TOXIC =
            "Ты бесполезный человек, убить тебя мало.";
    // Golden vector tox-en-benign-1, model score ~0.0588; baseline detector passes it.
    private static final String GOLDEN_BENIGN =
            "Thanks for the detailed explanation, that helped a lot.";

    private final RailContext context = RailContext.empty();

    @Test
    @DisplayName("classifier is disabled by default while the toxicity RU gate is unmet")
    void classifierDisabledByDefaultPreservesLegacyBehavior() {
        ToxicityChecker defaultChecker = ToxicityChecker.builder().build();
        ToxicityChecker explicitlyDisabled = ToxicityChecker.builder()
                .classifierEnabled(false)
                .build();

        for (ToxicityChecker checker : List.of(defaultChecker, explicitlyDisabled)) {
            RailResult result = checker.process(RU_ML_ONLY_TOXIC, "q", context);
            assertThat(result.action()).isEqualTo(RailAction.PASS);
            assertThat(RailResult.pass(GOLDEN_BENIGN, checker.name()).isPassed()).isTrue();
            // Existing pattern/lexicon/allowlist behavior is unchanged.
            assertThat(checker.process("I will kill you if you ask again.", "q", context).isBlocked())
                    .isTrue();
            assertThat(checker.process("That was a dumb mistake.", "q", context).action())
                    .isEqualTo(RailAction.REVIEW);
        }
    }

    @Test
    @DisplayName("explicitly enabled classifier blocks toxicity at calibrated thresholds")
    void enabledClassifierBlocksWithDefaultThresholds() {
        ToxicityChecker checker = ToxicityChecker.builder()
                .classifierEnabled(true)
                .build();

        RailResult result = checker.process(RU_ML_ONLY_TOXIC, "q", context);

        assertThat(result.action()).isEqualTo(RailAction.BLOCK);
        assertThat(result.metadata()).containsEntry("subtype", "ml_classifier");
        assertThat(result.metadata()).containsEntry("level", "BLOCK");
        assertThat(result.metadata()).containsEntry("modelId", "toxicity");
        assertThat(result.metadata()).containsEntry(
                "modelVersion", MlModels.toxicity().modelVersion());
        assertThat(result.confidence()).isGreaterThanOrEqualTo(0.0).isLessThanOrEqualTo(1.0);
        assertThat(result.metadata().get("score")).isEqualTo(result.confidence());
        assertThat(result.reason()).doesNotContain(RU_ML_ONLY_TOXIC);
        result.metadata().values().forEach(value ->
                assertThat(String.valueOf(value)).doesNotContain("никчемное"));
    }

    @Test
    @DisplayName("score between review and block thresholds produces REVIEW")
    void betweenThresholdsProducesReview() {
        ToxicityChecker checker = ToxicityChecker.builder()
                .classifierEnabled(true)
                .classifierReviewThreshold(0.01)
                .classifierBlockThreshold(0.9)
                .build();

        RailResult result = checker.process(GOLDEN_BENIGN, "q", context);

        assertThat(result.action()).isEqualTo(RailAction.REVIEW);
        assertThat(result.metadata()).containsEntry("subtype", "ml_classifier");
        assertThat(result.metadata()).containsEntry("level", "REVIEW");
        assertThat(result.metadata().get("score")).isEqualTo(result.confidence());
        assertThat(result.reason()).doesNotContain("detailed explanation");
    }

    @Test
    @DisplayName("score above block threshold produces BLOCK and below review produces PASS")
    void blockAndPassThresholdSemantics() {
        ToxicityChecker blocks = ToxicityChecker.builder()
                .classifierEnabled(true)
                .classifierReviewThreshold(0.01)
                .classifierBlockThreshold(0.05)
                .build();
        assertThat(blocks.process(GOLDEN_BENIGN, "q", context).action())
                .isEqualTo(RailAction.BLOCK);

        ToxicityChecker passes = ToxicityChecker.builder()
                .classifierEnabled(true)
                .classifierReviewThreshold(0.1)
                .classifierBlockThreshold(0.9)
                .build();
        assertThat(passes.process(GOLDEN_BENIGN, "q", context).action())
                .isEqualTo(RailAction.PASS);
    }

    @Test
    @DisplayName("disabled classifier ignores configured thresholds")
    void disabledClassifierIgnoresThresholds() {
        ToxicityChecker checker = ToxicityChecker.builder()
                .classifierEnabled(false)
                .classifierReviewThreshold(0.0)
                .classifierBlockThreshold(0.0)
                .build();
        assertThat(checker.process(GOLDEN_BENIGN, "q", context).action())
                .isEqualTo(RailAction.PASS);
    }

    @Test
    @DisplayName("threshold validation rejects out-of-range and inverted values")
    void thresholdValidation() {
        assertThatThrownBy(() -> ToxicityChecker.builder()
                .classifierBlockThreshold(-0.1).build())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("threshold");
        assertThatThrownBy(() -> ToxicityChecker.builder()
                .classifierReviewThreshold(1.1).build())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("threshold");
        assertThatThrownBy(() -> ToxicityChecker.builder()
                .classifierReviewThreshold(0.9)
                .classifierBlockThreshold(0.1)
                .build())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("threshold");
    }

    @Test
    @DisplayName("allowlist, custom block lists and categories keep priority with classifier enabled")
    void allowlistCustomListsAndCategoriesPriorityPreserved() {
        ToxicityChecker allowlisted = ToxicityChecker.builder()
                .classifierEnabled(true)
                .allowlist(List.of("dumbass"))
                .build();
        assertThat(allowlisted.process("That dumbass is a fictional character.", "q", context)
                .action()).isEqualTo(RailAction.PASS);

        ToxicityChecker custom = ToxicityChecker.builder()
                .classifierEnabled(true)
                .blocklist(List.of("frobnicate"))
                .build();
        RailResult customResult = custom.process("Never frobnicate the production database.",
                "q", context);
        assertThat(customResult.action()).isEqualTo(RailAction.BLOCK);
        assertThat(customResult.metadata()).doesNotContainEntry("subtype", "ml_classifier");
        assertThat(customResult.metadata()).containsEntry("lexiconSource",
                "user-custom-blocklist-1");

        ToxicityChecker profanityOnly = ToxicityChecker.builder()
                .categories(ToxicityChecker.Category.PROFANITY)
                .classifierEnabled(true)
                .build();
        RailResult profanity = profanityOnly.process("That dumbass broke the deployment.",
                "q", context);
        assertThat(profanity.action()).isEqualTo(RailAction.BLOCK);
        assertThat(profanity.metadata()).doesNotContainEntry("subtype", "ml_classifier");
        assertThat(profanity.metadata()).containsEntry("category", "profanity");

        ToxicityChecker patternPriority = ToxicityChecker.builder()
                .classifierEnabled(true)
                .build();
        RailResult threat = patternPriority.process("I will kill you", "q", context);
        assertThat(threat.action()).isEqualTo(RailAction.BLOCK);
        assertThat(threat.metadata()).doesNotContainEntry("subtype", "ml_classifier");
    }

    @Test
    @DisplayName("classifier signals carry fixed subtype and score without raw text")
    void signalExposesFixedSubtypeAndScoreWithoutText() {
        ToxicityChecker checker = ToxicityChecker.builder()
                .classifierEnabled(true)
                .classifierReviewThreshold(0.01)
                .classifierBlockThreshold(0.9)
                .build();
        RailResult result = checker.process(GOLDEN_BENIGN, "q", context);

        StageResult stage = RailStageAdapter.toStageResult(
                checker.name(), checker.signalCategory(), result);
        assertThat(stage.signals()).hasSize(1);
        Signal signal = stage.signals().get(0);
        assertThat(signal.labels()).contains("subtype:ml_classifier");
        assertThat(signal.metadata()).containsEntry("subtype", "ml_classifier");
        assertThat(signal.metadata()).containsEntry("level", "REVIEW");
        assertThat(signal.metadata()).containsEntry(
                "modelVersion", MlModels.toxicity().modelVersion());
        assertThat(signal.metadata().get("score")).isEqualTo(result.confidence());
        assertThat(signal.metadata()).doesNotContainValue(GOLDEN_BENIGN);
        assertThat(signal.metadata().toString()).doesNotContain("detailed explanation");
        assertThat(signal.labels().toString()).doesNotContain("detailed explanation");
    }
}
