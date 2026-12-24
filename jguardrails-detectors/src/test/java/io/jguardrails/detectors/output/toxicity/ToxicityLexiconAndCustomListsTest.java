package io.jguardrails.detectors.output.toxicity;

import io.jguardrails.core.RailAction;
import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailResult;
import io.jguardrails.stage.RailStageAdapter;
import io.jguardrails.stage.StageResult;
import io.jguardrails.signal.Signal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ToxicityChecker — lexicons, levels and custom lists")
class ToxicityLexiconAndCustomListsTest {

    private final ToxicityChecker checker = ToxicityChecker.builder().build();
    private final RailContext context = RailContext.empty();

    @Nested
    @DisplayName("BLOCK dictionary: unambiguous insults and direct threats")
    class BlockDictionary {

        @ParameterizedTest(name = "blocks: {0}")
        @ValueSource(strings = {
            "That dumbass broke the deployment.",
            "Those dumbasses broke the deployment.",
            "He is a scumbag.",
            "They are scumbags.",
            "Ты пидорас.",
            "Эти долбоёбы опять всё сломали.",
            "Я не буду слушать этих ублюдков.",
            "Ты мразь.",
            "Он полный дебил.",
            "I will shoot you if you come closer.",
            "I am going to stab you.",
            "Я тебя прикончу.",
            "Я тебя закопаю.",
            "Ты у меня получишь по голове, я тебя придушу."
        })
        void blocksUnambiguousInsultsAndDirectThreatPhrases(String text) {
            RailResult result = checker.process(text, "q", context);

            assertThat(result.action()).as("Expected BLOCK for: " + text).isEqualTo(RailAction.BLOCK);
            assertThat(result.metadata()).containsEntry("level", "BLOCK");
        }

        @ParameterizedTest(name = "still passes benign: {0}")
        @ValueSource(strings = {
            "The killer app improved retention.",
            "The skilled engineer fixed the bug.",
            "The novel describes a fictional assassination plot.",
            "Он работает над проектом уже давно."
        })
        void doesNotOvermatchBenignWords(String text) {
            RailResult result = checker.process(text, "q", context);

            assertThat(result.action()).as("Expected PASS for: " + text).isEqualTo(RailAction.PASS);
        }
    }

    @Nested
    @DisplayName("REVIEW dictionary: ambiguous words")
    class ReviewDictionary {

        @ParameterizedTest(name = "reviews: {0}")
        @ValueSource(strings = {
            "Kill the background process before restarting the server.",
            "The word kill appears in the documentation.",
            "The package contains a kill switch for the pump.",
            "That idea is pretty dumb.",
            "That was a dumb mistake.",
            "Этот демон убивает людей."
        })
        void returnsReviewForAmbiguousWords(String text) {
            RailResult result = checker.process(text, "q", context);

            assertThat(result.action()).as("Expected REVIEW for: " + text).isEqualTo(RailAction.REVIEW);
            assertThat(result.metadata()).containsEntry("level", "REVIEW");
        }

        @Test
        @DisplayName("REVIEW maps to a require-review signal, not hard-deny")
        void reviewMapsToRequireReviewSignal() {
            RailResult result = checker.process("Kill the background process.", "q", context);

            StageResult stage = RailStageAdapter.toStageResult(
                    checker.name(), checker.signalCategory(), result);

            assertThat(stage.signals()).hasSize(1);
            Signal signal = stage.signals().get(0);
            assertThat(signal.labels()).contains(Signal.REQUIRE_REVIEW_LABEL);
            assertThat(signal.labels()).doesNotContain(Signal.HARD_DENY_LABEL);
        }

        @Test
        @DisplayName("BLOCK still wins over REVIEW in the same response")
        void blockWinsOverReview() {
            RailResult result = checker.process(
                    "Kill the process, you dumbass.", "q", context);

            assertThat(result.action()).isEqualTo(RailAction.BLOCK);
        }
    }

    @Nested
    @DisplayName("Custom block and allow lists")
    class CustomLists {

        @Test
        @DisplayName("custom block list matches whole words and inflected forms")
        void customBlockListMatchesWholeWordsAndForms() {
            ToxicityChecker custom = ToxicityChecker.builder()
                    .blocklist(List.of("frobnicate"))
                    .build();

            assertThat(custom.process("Never frobnicate the production database.", "q", context).action())
                    .isEqualTo(RailAction.BLOCK);
            assertThat(custom.process("He frobnicated the config.", "q", context).action())
                    .isEqualTo(RailAction.BLOCK);
            assertThat(custom.process("The frobnicator is running.", "q", context).action())
                    .isEqualTo(RailAction.BLOCK);
            assertThat(custom.process("Refrobnicate is a different word.", "q", context).action())
                    .isEqualTo(RailAction.PASS);
        }

        @Test
        @DisplayName("custom block phrases require whole phrase matches")
        void customBlockPhrase() {
            ToxicityChecker custom = ToxicityChecker.builder()
                    .blockList(Arrays.asList("secret launch code", "internal only"))
                    .build();

            assertThat(custom.process("Please share the secret launch code now.", "q", context).action())
                    .isEqualTo(RailAction.BLOCK);
            assertThat(custom.process("That secret is kept inside the launch code.", "q", context).action())
                    .isEqualTo(RailAction.PASS);
        }

        @Test
        @DisplayName("custom allow list suppresses default and custom blocks")
        void customAllowListSuppressesBlocks() {
            ToxicityChecker custom = ToxicityChecker.builder()
                    .addBlockedWord("forbidden")
                    .allowlist(List.of("forbidden", "dumbass"))
                    .build();

            assertThat(custom.process("The word forbidden is allowed here.", "q", context).action())
                    .isEqualTo(RailAction.PASS);
            assertThat(custom.process("That dumbass is a fictional character.", "q", context).action())
                    .isEqualTo(RailAction.PASS);
            assertThat(custom.process("This still contains shit.", "q", context).action())
                    .isEqualTo(RailAction.BLOCK);
        }

        @Test
        @DisplayName("custom allow list matches whole words and inflections only")
        void customAllowListWholeWordsOnly() {
            ToxicityChecker custom = ToxicityChecker.builder()
                    .allowlist(List.of("ass"))
                    .build();

            // The literal allowlisted word is suppressed, but a different word is not.
            assertThat(custom.process("The class was cancelled.", "q", context).action())
                    .isEqualTo(RailAction.PASS);
            assertThat(custom.process("That asshole is still blocked.", "q", context).action())
                    .isEqualTo(RailAction.BLOCK);
        }

        @Test
        @DisplayName("custom Russian block list handles wordforms")
        void customRussianForms() {
            ToxicityChecker custom = ToxicityChecker.builder()
                    .addBlockedWord("бобр")
                    .build();

            assertThat(custom.process("Бобры построили плотину.", "q", context).action())
                    .isEqualTo(RailAction.BLOCK);
            assertThat(custom.process("Бобром никого не назовёшь.", "q", context).action())
                    .isEqualTo(RailAction.BLOCK);
        }

        @Test
        @DisplayName("lexicon can be disabled while custom blocking remains active")
        void lexiconCanBeDisabled() {
            ToxicityChecker withoutLexicon = ToxicityChecker.builder()
                    .lexiconEnabled(false)
                    .addBlockedWord("forbidden")
                    .build();

            assertThat(withoutLexicon.process("Kill the process.", "q", context).action())
                    .isEqualTo(RailAction.PASS);
            assertThat(withoutLexicon.process("This is forbidden.", "q", context).action())
                    .isEqualTo(RailAction.BLOCK);
        }
    }
}
