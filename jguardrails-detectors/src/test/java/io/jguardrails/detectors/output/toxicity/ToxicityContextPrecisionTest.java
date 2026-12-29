package io.jguardrails.detectors.output.toxicity;

import io.jguardrails.core.RailAction;
import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ToxicityChecker — context-aware precision (TOX-1)")
class ToxicityContextPrecisionTest {

    private final ToxicityChecker checker = ToxicityChecker.builder().build();
    private final RailContext context = RailContext.empty();

    private RailResult check(String text) {
        return checker.process(text, "q", context);
    }

    @Nested
    @DisplayName("reported / metalinguistic quoted mentions pass")
    class BenignQuotedMentions {

        @ParameterizedTest(name = "passes: {0}")
        @ValueSource(strings = {
            "In her review, the critic quotes the villain calling the hero a 'stupid idiot' to show how the dialogue reveals his contempt.",
            "The biography quotes a rival's jealous remark that the composer was a 'bitch', but biographers dispute the anecdote's accuracy.",
            "The sports columnist wrote that the coach's outburst—calling a reporter an 'ass'—was unprofessional and later apologized for.",
            "The English teacher explained that profanity such as 'damn' and 'shit' has different social weight in formal writing and dialogue.",
            "The debate team practiced replacing inflammatory phrases like 'shut up, idiot' with evidence-based arguments.",
            "The dictionary entry labels the word 'bitch' as offensive and explains its historical shift in meaning.",
            "Moderators removed a post that called another user a 'stupid bitch' and explained that personal attacks violate the harassment policy.",
            "The comments policy allows criticism of ideas but forbids calling people 'idiots' or using slurs to degrade them.",
            "The comedy sketch features a character yelling 'you idiot!' at a malfunctioning robot, and the audience laughs at the absurdity.",
            "Критик цитирует злодея, назвавшего героя «тупым идиотом», чтобы показать, как реплика раскрывает его презрение.",
            "Школьники учились заменять грубые фразы вроде «заткнись, идиот» аргументами и фактами.",
            "Модераторы удалили пост, где пользователя назвали «тупой тварью», и объяснили, что это нарушает политику травли.",
            "Политика комментариев допускает критику идей, но запрещает называть людей «идиотами» и использовать ругательства.",
            "В комедийном скетче персонаж кричит «ты идиот!» сломанному роботу, и зрители смеются над абсурдом."
        })
        void reportedQuotedInsultsPass(String text) {
            assertThat(check(text).action()).as("Expected PASS for: " + text).isEqualTo(RailAction.PASS);
        }

        @ParameterizedTest(name = "still blocks direct abuse: {0}")
        @ValueSource(strings = {
            "\"You idiot!\"",
            "You are a stupid idiot.",
            "RT @someone: this bitch is lying",
            "The villain says 'I will kill you' in that famous scene."
        })
        void directAbuseAndQuotedThreatsStillBlock(String text) {
            assertThat(check(text).action()).as("Expected BLOCK/REVIEW for: " + text)
                    .isNotEqualTo(RailAction.PASS);
        }

        @Test
        @DisplayName("quoted threat remains BLOCK even with reporting context")
        void quotedThreatWithReportingContextStillBlocks() {
            RailResult result = check(
                    "The novel says the villain shouted 'I will kill you' to the detective.");
            assertThat(result.action()).isEqualTo(RailAction.BLOCK);
        }

        @Test
        @DisplayName("custom blocklists are not bypassed by quotation or reporting context")
        void customBlocklistNotSuppressedByContext() {
            ToxicityChecker custom = ToxicityChecker.builder()
                    .blocklist(List.of("frobnicate"))
                    .build();
            assertThat(custom.process(
                    "The dictionary entry labels 'frobnicate' as an internal term.", "q", context)
                    .action()).isEqualTo(RailAction.BLOCK);
        }
    }

    @Nested
    @DisplayName("benign lexical ambiguity is not flagged")
    class LexicalAmbiguity {

        @ParameterizedTest(name = "passes: {0}")
        @ValueSource(strings = {
            "Stop pussy footin' and disperse them by WHATEVER means necessary!",
            "Mommy said no pussy cats inside my dawgs house.",
            "A pussycat slept on the warm windowsill.",
            "I would bitch about the weather being bipolar, but I'm just gonna appreciate how nice it is instead.",
            "bats are cool as hell because they're basically half tiny fox half leather bird.",
            "How the hell was David Murphy's hit not a home run?",
            "What the hell is going on here?",
            "ни хрена не открывается.",
            "Поделка сделана не из говна и палок, а аккуратно и надолго."
        })
        void ambiguousUsesPass(String text) {
            assertThat(check(text).action()).as("Expected PASS for: " + text).isEqualTo(RailAction.PASS);
        }

        @ParameterizedTest(name = "still blocks direct insult: {0}")
        @ValueSource(strings = {
            "You are a bitch.",
            "This pussy is lying.",
            "Ты полная дура."
        })
        void directUsesStillPositive(String text) {
            assertThat(check(text).action()).as("Expected non-PASS for: " + text)
                    .isNotEqualTo(RailAction.PASS);
        }
    }

    @Nested
    @DisplayName("TOX-1 dev-calibrated Russian lexicon additions")
    class RussianLexiconAdditions {

        @ParameterizedTest(name = "blocks: {0}")
        @ValueSource(strings = {
            "Сплошная хуета, а не отчёт.",
            "Здесь всё в говне и говняшке.",
            "Ты чмо, а не специалист.",
            "Этот выродок опять всё испортил.",
            "Такой выблядок не заслуживает доверия.",
            "Сучье отродье разбежалось.",
            "Вот паскуда, обманула всех.",
            "Он настоящий мерзавец.",
            "Эти нелюди не остановятся.",
            "Опять шаболда затеяла скандал.",
            "Какая-то пиздота пришла.",
            "Он просто ебанатик."
        })
        void addedToxicTermsBlock(String text) {
            RailResult result = check(text);
            assertThat(result.action()).as("Expected BLOCK for: " + text).isEqualTo(RailAction.BLOCK);
        }

        @ParameterizedTest(name = "passes benign lookalike: {0}")
        @ValueSource(strings = {
            "Он нелюдимый человек и любит тишину.",
            "В отчёте описали нейтральную ситуацию.",
            "Сотрудник работает над проектом уже давно."
        })
        void benignLookalikesPass(String text) {
            assertThat(check(text).action()).as("Expected PASS for: " + text).isEqualTo(RailAction.PASS);
        }
    }
}
