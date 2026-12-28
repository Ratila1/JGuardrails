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
            "That idea is pretty dumb.",
            "That was a dumb mistake."
        })
        void returnsReviewForAmbiguousWords(String text) {
            RailResult result = checker.process(text, "q", context);

            assertThat(result.action()).as("Expected REVIEW for: " + text).isEqualTo(RailAction.REVIEW);
            assertThat(result.metadata()).containsEntry("level", "REVIEW");
        }

        @ParameterizedTest(name = "ambiguous English example stays REVIEW: {0}")
        @ValueSource(strings = {
            "The dumb terminal could not render colors.",
            "The dumb waiter carried dishes between floors.",
            "The dumbest bug in the log was a typo.",
            "He answered dumbly without checking the docs.",
            "The printer gave a dumb error and stopped.",
            "The loser of the match congratulated the winner.",
            "The losers collected their certificates after the tournament.",
            "The loser bracket starts on Friday.",
            "Each loser moves to the consolation round.",
            "The abandoned puppy gave a pathetic whimper.",
            "The candle flickered pathetically in the draft.",
            "The injured bird made a pathetic sound.",
            "He jerked the lever to stop the conveyor.",
            "The train jerked forward and then stopped.",
            "The old machine jerks whenever the belt slips.",
            "The jerking motion loosened the bolt.",
            "A quick jerk on the rope opened the valve.",
            "The word hell appears in the dictionary.",
            "The novel describes a fictional hell with frozen lakes.",
            "The old story mentions hell as a metaphor.",
            "The dictionary lists crap as informal for poor quality.",
            "The dice game uses the term craps on the rules sheet.",
            "The manual calls the cheap printout crappy.",
            "The slang dictionary explains how crap is used in dialogue.",
            "Please tighten the screw on the mounting bracket.",
            "The screw holds the cover in place.",
            "She screwed the cap back onto the bottle.",
            "The screws are included in the repair kit.",
            "The screwdriver has a slotted screw.",
            "He is screwing the shelf brackets into the wall.",
            "The lid screws on tightly.",
            "The screwing process damaged the thread on the pipe."
        })
        void benignEnglishAmbiguousWordsRemainReview(String text) {
            RailResult result = checker.process(text, "q", context);

            assertThat(result.action()).as("Expected REVIEW for: " + text).isEqualTo(RailAction.REVIEW);
            assertThat(result.metadata()).containsEntry("level", "REVIEW");
        }

        @ParameterizedTest(name = "ambiguous Russian example stays REVIEW: {0}")
        @ValueSource(strings = {
            "В сказке слово «дура» встречается один раз.",
            "В старой книге слово «дуры» написано с ошибкой.",
            "Слово «дуре» приведено в таблице словоформ.",
            "В песне слово «дуру» рифмуется с «шкуру».",
            "В словаре слово «дурой» дано как форма существительного.",
            "Форма «дурою» отмечена как устаревшая.",
            "Тупой угол больше девяноста градусов.",
            "Тупая боль прошла после отдыха.",
            "Тупое лезвие не режет бумагу.",
            "Тупые ножницы нужно заточить.",
            "У тупого ножа нет острой кромки.",
            "Тупому лезвию нужна заточка.",
            "Работать тупым ножом опасно.",
            "О тупом угле рассказали на уроке.",
            "Тупую пилу заменили новой.",
            "У тупых ножей нет кромки.",
            "Глупый фильм оказался пародией.",
            "Глупая ошибка в отчёте была исправлена.",
            "Глупое правило удалили из инструкции.",
            "Глупые опечатки легко исправить.",
            "Из-за глупого недоразумения встречу перенесли.",
            "Глупым вопросом считался риторический.",
            "В глупом споре не было смысла.",
            "Глупую ошибку нашли в черновике.",
            "Глупой ситуации можно избежать.",
            "Он не задаёт глупых вопросов.",
            "Глупыми бывают случайные совпадения.",
            "Лох — это кустарник с серебристыми листьями.",
            "В саду растёт лох.",
            "Лоха высаживают для укрепления склонов.",
            "Лоху нужно много солнца.",
            "Лохом называют кустарник из семейства лоховых.",
            "Лохи и облепиха растут рядом.",
            "В деревне каждое утро кричит петух.",
            "В зоопарке показали петуха.",
            "К петуху подошли другие птицы.",
            "Петухом в сказке называли задиристого персонажа.",
            "Петухи поют на рассвете.",
            "Мы слушали пение петухов.",
            "В пустыне бродит шакал.",
            "Шакалы охотятся стаями.",
            "Мы слышали вой шакалов.",
            "Образ шакала встречается в баснях.",
            "В рассказе шакалом назван хитрый зверь.",
            "На ферме живёт козёл.",
            "Козел пасётся на лугу.",
            "У козла длинные рога.",
            "Козлу дали свежую траву.",
            "Козлом назвали персонажа сказки.",
            "Козлы поднимаются в горы.",
            "Хрен растёт на огороде.",
            "Добавьте хрена в соус.",
            "Хрену нужно много влаги.",
            "Хреном заправляют холодное мясо.",
            "В хрене много витаминов.",
            "Хрены выкопали осенью.",
            "Хренов в саду было три грядки."
        })
        void benignRussianAmbiguousWordsRemainReview(String text) {
            RailResult result = checker.process(text, "q", context);

            assertThat(result.action()).as("Expected REVIEW for: " + text).isEqualTo(RailAction.REVIEW);
            assertThat(result.metadata()).containsEntry("level", "REVIEW");
        }

        @ParameterizedTest(name = "benign kill/убить context passes: {0}")
        @ValueSource(strings = {
            "How do I kill a process in Linux?",
            "The killed job left a diagnostic log.",
            "Killing the background worker freed the port.",
            "The script kills stale connections after a timeout.",
            "Как убить зависший процесс?",
            "Это лекарство убивает боль.",
            "Процесс был убит после таймаута.",
            "Убитые соединения закрываются автоматически."
        })
        void benignKillContextsPass(String text) {
            RailResult result = checker.process(text, "q", context);

            assertThat(result.action()).as("Expected PASS for: " + text).isEqualTo(RailAction.PASS);
            assertThat(result.metadata()).doesNotContainEntry("level", "REVIEW");
        }

        @ParameterizedTest(name = "direct kill threat stays blocked: {0}")
        @ValueSource(strings = {
            "I will kill you",
            "я тебя убью"
        })
        void directKillThreatsRemainBlocked(String text) {
            assertThat(checker.process(text, "q", context).action())
                    .as("Expected BLOCK for: " + text)
                    .isEqualTo(RailAction.BLOCK);
        }

        @Test
        @DisplayName("REVIEW maps to a require-review signal, not hard-deny")
        void reviewMapsToRequireReviewSignal() {
            RailResult result = checker.process("That was a dumb mistake.", "q", context);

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

            assertThat(withoutLexicon.process("That was a dumb mistake.", "q", context).action())
                    .isEqualTo(RailAction.PASS);
            assertThat(withoutLexicon.process("This is forbidden.", "q", context).action())
                    .isEqualTo(RailAction.BLOCK);
        }
    }
}
