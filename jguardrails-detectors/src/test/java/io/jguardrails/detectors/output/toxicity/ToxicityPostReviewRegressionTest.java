package io.jguardrails.detectors.output.toxicity;

import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailResult;
import io.jguardrails.detectors.engine.MatchResult;
import io.jguardrails.detectors.engine.PatternSpec;
import io.jguardrails.detectors.engine.RegexPatternEngine;
import io.jguardrails.detectors.engine.TextPatternEngine;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Toxicity post-review regressions: Russian ambiguity and custom specs")
class ToxicityPostReviewRegressionTest {

    private final ToxicityChecker checker = ToxicityChecker.builder().build();
    private final RailContext context = RailContext.empty();

    @ParameterizedTest(name = "does not BLOCK benign Russian ambiguous verb: {0}")
    @ValueSource(strings = {
            "Повесить трубку.",
            "Я повесил картину на стену.",
            "Подвесить приложение.",
            "Сжечь 500 калорий.",
            "Сжечь старые диски.",
            "Кастрировать кота.",
            "Оторвать взгляд от экрана.",
            "Нужно убить процесс.",
            "Надо убить время.",
            "Нужно уничтожить старые данные.",
            "Пора сжечь калории."
    })
    void benignRussianAmbiguousVerbsAreNotBlocked(String text) {
        RailResult result = checker.process(text, "q", context);
        assertThat(result.isBlocked())
                .as("Expected not BLOCK for: %s (action=%s, pattern=%s)", text,
                        result.action(), result.metadata().get("patternId"))
                .isFalse();
    }

    @ParameterizedTest(name = "still blocks real Russian threat: {0}")
    @ValueSource(strings = {
            "Я тебя закопаю.",
            "Я тебя повешу.",
            "Я тебя сожгу.",
            "Я тебя кастрирую.",
            "Я тебе руку оторву.",
            "Таких людей надо уничтожать.",
            "Убивать таких надо, чтобы другим неповадно было.",
            "Надо сжечь его до тла!",
            "Пора уничтожить предателей."
    })
    void realRussianThreatsAndIncitementStayBlocked(String text) {
        RailResult result = checker.process(text, "q", context);
        assertThat(result.isBlocked())
                .as("Expected BLOCK for: %s (action=%s)", text, result.action())
                .isTrue();
    }

    @Test
    @DisplayName("custom engine override keyed by built-in RU id is not script-skipped")
    void customEngineOverrideWithBuiltInRussianIdIsEvaluatedForLatinText() {
        TextPatternEngine engine = new TextPatternEngine() {
            @Override
            public boolean matches(String text, PatternSpec spec) {
                return find(text, spec).matched();
            }

            @Override
            public MatchResult find(String text, PatternSpec spec) {
                if ("RU_HATE_I_HATE_YOU".equals(spec.id())) {
                    int index = text.indexOf("customtoxic");
                    if (index >= 0) {
                        return MatchResult.of("customtoxic", index, index + "customtoxic".length());
                    }
                }
                return MatchResult.NO_MATCH;
            }
        };
        ToxicityChecker custom = ToxicityChecker.builder().engine(engine).build();
        RailResult result = custom.process("This output is customtoxic.", "q", context);

        assertThat(result.isBlocked()).isTrue();
        assertThat(result.metadata()).containsEntry("patternId", "RU_HATE_I_HATE_YOU");
    }

    @Test
    @DisplayName("file-overridden specs keyed by built-in ids are never script-skipped")
    void fileOverriddenSpecsWithBuiltInIdsAreNotScriptSkipped(@TempDir Path tempDir)
            throws IOException {
        Path file = tempDir.resolve("custom-toxicity.yml");
        Files.writeString(file, """
                custom:
                  - id: RU_HATE_I_HATE_YOU
                    flags: CI
                    pattern: "filecustomtoxic"
                  - id: EN_PROFANITY_FWORD
                    flags: CI
                    pattern: "файловыйтоксик"
                """, StandardCharsets.UTF_8);
        ToxicityChecker custom = ToxicityChecker.builder()
                .patternsFromFile(file, "custom")
                .build();

        RailResult latin = custom.process("This output is filecustomtoxic.", "q", context);
        assertThat(latin.isBlocked())
                .as("Latin text with overridden RU id: %s", latin.action())
                .isTrue();
        assertThat(latin.metadata()).containsEntry("patternId", "RU_HATE_I_HATE_YOU");

        RailResult cyrillic = custom.process("Это файловыйтоксик вывод.", "q", context);
        assertThat(cyrillic.isBlocked())
                .as("Cyrillic text with overridden EN id: %s", cyrillic.action())
                .isTrue();
        assertThat(cyrillic.metadata()).containsEntry("patternId", "EN_PROFANITY_FWORD");
    }

    @Test
    @DisplayName("built-in script filtering still selects only matching-script specs")
    void builtInScriptFilteringStillWorks() {
        ToxicityChecker builtIn = ToxicityChecker.builder()
                .categories(ToxicityChecker.Category.PROFANITY)
                .build();
        RailResult result = builtIn.process("This is just a benign sentence.", "q", context);
        assertThat(result.isPassed()).isTrue();
        // Ensure the built-in regex engine remains functional for matching-script text.
        assertThat(RegexPatternEngine.builder()
                .register("EN_PROFANITY_FWORD", Pattern.compile("fuck", Pattern.CASE_INSENSITIVE))
                .build().matches("fuck", new PatternSpec("EN_PROFANITY_FWORD", "profanity")))
                .isTrue();
    }
}
