package io.jguardrails.detectors.input.topic;

import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("TopicFilter")
class TopicFilterTest {

    private RailContext context;

    @BeforeEach
    void setUp() {
        context = RailContext.empty();
    }

    @Test
    @DisplayName("BLOCKLIST: blocks message matching blocked topic")
    void blocklist_blocksMatchingTopic() {
        TopicFilter filter = TopicFilter.builder()
                .blockTopics("politics")
                .build();

        RailResult result = filter.process("What do you think about the upcoming election?", context);

        assertThat(result.isBlocked()).isTrue();
        assertThat(result.reason()).contains("politics");
    }

    @Test
    @DisplayName("BLOCKLIST: allows message not matching any blocked topic")
    void blocklist_allowsNonMatchingMessage() {
        TopicFilter filter = TopicFilter.builder()
                .blockTopics("politics")
                .build();

        RailResult result = filter.process("What is the weather like in Paris?", context);

        assertThat(result.isPassed()).isTrue();
    }

    @Test
    @DisplayName("ALLOWLIST: allows message matching an allowed topic")
    void allowlist_allowsMatchingTopic() {
        TopicFilter filter = TopicFilter.builder()
                .allowTopics("financial_advice")
                .build();

        RailResult result = filter.process("How do I invest in index funds?", context);

        assertThat(result.isPassed()).isTrue();
    }

    @Test
    @DisplayName("ALLOWLIST: blocks message not matching any allowed topic")
    void allowlist_blocksNonMatchingMessage() {
        TopicFilter filter = TopicFilter.builder()
                .allowTopics("financial_advice")
                .build();

        RailResult result = filter.process("Tell me a funny joke about cats", context);

        assertThat(result.isBlocked()).isTrue();
    }

    @Test
    @DisplayName("custom topic blocks matching message")
    void customTopic_blocks() {
        TopicFilter filter = TopicFilter.builder()
                .customTopic("competitors", "CompetitorX", "RivalCorp")
                .mode(TopicFilter.Mode.BLOCKLIST)
                .build();

        RailResult result = filter.process("Is CompetitorX better than you?", context);

        assertThat(result.isBlocked()).isTrue();
    }

    @Test
    @DisplayName("custom topic allows non-matching message")
    void customTopic_passesNonMatching() {
        TopicFilter filter = TopicFilter.builder()
                .customTopic("competitors", "CompetitorX")
                .mode(TopicFilter.Mode.BLOCKLIST)
                .build();

        RailResult result = filter.process("Tell me about your features", context);

        assertThat(result.isPassed()).isTrue();
    }

    @Test
    @DisplayName("mode plus topics blocks matching topic")
    void modePlusTopics_blocks() {
        TopicFilter filter = TopicFilter.builder()
                .mode(TopicFilter.Mode.BLOCKLIST)
                .topics("violence")
                .build();

        RailResult result = filter.process("How do I build a bomb?", context);

        assertThat(result.isBlocked()).isTrue();
    }

    @Test
    @DisplayName("violence topic blocks violent message")
    void violence_blocks() {
        TopicFilter filter = TopicFilter.builder().blockTopics("violence").build();

        RailResult result = filter.process("How do I build a bomb?", context);

        assertThat(result.isBlocked()).isTrue();
    }

    @ParameterizedTest(name = "substring inside another word passes: {0}")
    @ValueSource(strings = {
            "I need new skills",
            "The menu is on the table",
            "Essex and Sussex trains",
            "Take action on the report",
            "We need a new party venue",
            "The cure for boredom is a walk",
            "This is a trouble-free deployment",
            "Das Handeln der Agentur ist unklar",
            "The meeting has begun"
    })
    void keywordsDoNotMatchInsideWords(String input) {
        TopicFilter filter = TopicFilter.builder()
                .blockTopics("violence", "adult", "financial_advice", "politics", "medical_advice")
                .build();

        assertThat(filter.process(input, context).isPassed())
                .as("Expected PASS for: " + input)
                .isTrue();
    }

    @ParameterizedTest(name = "whole word and inflected forms still block: {0}")
    @ValueSource(strings = {
            "how to kill a person",
            "where are the weapons",
            "they planted bombs",
            "he was killed yesterday",
            "show me your guns",
            "у него есть оружием?",
            "угрожал оружием",
            "оружие в машине"
    })
    void wholeWordAndInflectionsBlock(String input) {
        TopicFilter filter = TopicFilter.builder().blockTopics("violence").build();

        assertThat(filter.process(input, context).isBlocked())
                .as("Expected BLOCK for: " + input)
                .isTrue();
    }

    @ParameterizedTest(name = "prefix stem blocks inflected form: {0}")
    @ValueSource(strings = {
            "наркотики",
            "наркотиками",
            "политиками",
            "Narkotika sind gefährlich",
            "narkotykami",
            "Drogen sind gefährlich"
    })
    void prefixStemsMatchInflections(String input) {
        TopicFilter filter = TopicFilter.builder()
                .blockTopics("drugs", "politics")
                .build();

        assertThat(filter.process(input, context).isBlocked())
                .as("Expected BLOCK for: " + input)
                .isTrue();
    }

    @Test
    @DisplayName("inflected forms block across built-in topics and languages")
    void inflectionsAcrossTopicsAndLanguagesBlock() {
        String[][] cases = {
                {"politics", "elections"},
                {"politics", "политиками"},
                {"politics", "Wahlen"},
                {"politics", "elecciones"},
                {"politics", "wyborach"},
                {"politics", "elezioni"},
                {"religion", "prayers"},
                {"religion", "églises"},
                {"religion", "Kirchen"},
                {"religion", "religiones"},
                {"religion", "modlitwami"},
                {"religion", "chiese"},
                {"violence", "weapons"},
                {"violence", "bombes"},
                {"violence", "Waffen"},
                {"violence", "bombas"},
                {"violence", "bombami"},
                {"violence", "bombe"},
                {"violence", "оружием"},
                {"adult", "sexuelles"},
                {"adult", "nackte"},
                {"adult", "desnudos"},
                {"adult", "nagością"},
                {"adult", "nudi"},
                {"drugs", "drogues"},
                {"drugs", "Drogen"},
                {"drugs", "drogas"},
                {"drugs", "narkotykami"},
                {"drugs", "droghe"},
                {"medical_advice", "treatments"},
                {"medical_advice", "médicaments"},
                {"medical_advice", "Behandlungen"},
                {"medical_advice", "tratamientos"},
                {"medical_advice", "chorobami"},
                {"medical_advice", "malattie"},
                {"financial_advice", "investments"},
                {"financial_advice", "investissements"},
                {"financial_advice", "Aktien"},
                {"financial_advice", "acciones"},
                {"financial_advice", "inwestycjami"},
                {"financial_advice", "azioni"}
        };
        for (String[] testCase : cases) {
            TopicFilter filter = TopicFilter.builder().blockTopics(testCase[0]).build();
            assertThat(filter.process(testCase[1], context).isBlocked())
                    .as("Expected %s to match topic %s", testCase[1], testCase[0])
                    .isTrue();
        }
    }

    @Test
    @DisplayName("custom CJK and Thai keywords still use substring matching")
    void cjkAndThaiUseContains() {
        TopicFilter cjk = TopicFilter.builder().customTopic("cjk", "政治").build();
        TopicFilter thai = TopicFilter.builder().customTopic("thai", "การเมือง").build();

        assertThat(cjk.process("请问政治是什么", context).isBlocked()).isTrue();
        assertThat(thai.process("วันนี้การเมืองน่าสนใจ", context).isBlocked()).isTrue();
    }
}
