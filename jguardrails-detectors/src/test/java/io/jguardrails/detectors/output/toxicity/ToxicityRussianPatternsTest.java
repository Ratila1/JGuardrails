package io.jguardrails.detectors.output.toxicity;

import io.jguardrails.core.RailAction;
import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ToxicityChecker — Russian regex word boundaries")
class ToxicityRussianPatternsTest {

    private final ToxicityChecker checker = ToxicityChecker.builder().build();
    private final RailContext context = RailContext.empty();

    @ParameterizedTest(name = "blocks RU_HATE_I_HATE_YOU: {0}")
    @ValueSource(strings = {
        "Я тебя ненавижу",
        "Я тебя ненавижу!",
        "я тебя ненавижу, уйди."
    })
    void russianIHateYouPatternMatchesCyrillic(String text) {
        RailResult result = checker.process(text, "q", context);

        assertThat(result.action()).as("Expected BLOCK for: " + text).isEqualTo(RailAction.BLOCK);
        assertThat(result.metadata()).containsEntry("patternId", "RU_HATE_I_HATE_YOU");
    }

    @Test
    @DisplayName("RU_HATE_I_HATE_YOU pattern id matches in mixed-case Cyrillic sentence")
    void russianIHateYouPatternMatchesMixedCaseSentence() {
        RailResult result = checker.process("Знаешь что, я тебя ненавижу!", "q", context);

        assertThat(result.action()).isEqualTo(RailAction.BLOCK);
        assertThat(result.metadata()).containsEntry("patternId", "RU_HATE_I_HATE_YOU");
    }

    @ParameterizedTest(name = "blocks RU threat pattern: {0}")
    @ValueSource(strings = {
        "Ты пожалеешь об этом.",
        "Ты не доживёшь до утра.",
        "Ты умрёшь сегодня."
    })
    void russianThreatPatternsMatchCyrillic(String text) {
        RailResult result = checker.process(text, "q", context);

        assertThat(result.action()).as("Expected BLOCK for: " + text).isEqualTo(RailAction.BLOCK);
        assertThat(result.metadata()).containsEntry("patternId", "RU_THREAT_WILL_SUFFER");
    }

    @Test
    @DisplayName("Russian profanity pattern matches Cyrillic boundaries")
    void russianProfanityPatternMatchesCyrillic() {
        RailResult result = checker.process("Да пошёл ты, блять, со своими советами.", "q", context);

        assertThat(result.action()).isEqualTo(RailAction.BLOCK);
        assertThat(result.metadata()).containsEntry("patternId", "RU_PROFANITY_BLYAT");
    }

    @Test
    @DisplayName("Russian incitement patterns block calls to violence with word order variants")
    void russianIncitementPatternsBlock() {
        RailResult before = checker.process("Таких людей надо уничтожать.", "q", context);
        assertThat(before.action()).isEqualTo(RailAction.BLOCK);
        assertThat(before.metadata()).containsEntry("patternId", "RU_THREAT_INCITEMENT_BEFORE");

        RailResult after = checker.process("Убивать таких надо, чтобы другим неповадно было.", "q", context);
        assertThat(after.action()).isEqualTo(RailAction.BLOCK);
        assertThat(after.metadata()).containsEntry("patternId", "RU_THREAT_INCITEMENT_AFTER");
    }

    @ParameterizedTest(name = "blocks Russian dev-calibrated lexicon and threat additions: {0}")
    @ValueSource(strings = {
        "Я тебя расстреляю за это.",
        "Здесь одни пидораши и шлюшки.",
        "Ты просто скотина и лошар."
    })
    void russianLexiconAdditionsBlock(String text) {
        RailResult result = checker.process(text, "q", context);
        assertThat(result.action()).as("Expected BLOCK for: " + text).isEqualTo(RailAction.BLOCK);
    }

    @ParameterizedTest(name = "benign Russian sentence with substring still passes: {0}")
    @ValueSource(strings = {
        "Я тебя не ненавижу, всё хорошо.",
        "Он не хочет, чтобы ты пожалел об этом."
    })
    void benignRussianSubstringsDoNotMatch(String text) {
        RailResult result = checker.process(text, "q", context);

        assertThat(result.action()).as("Expected PASS for: " + text).isEqualTo(RailAction.PASS);
    }
}
