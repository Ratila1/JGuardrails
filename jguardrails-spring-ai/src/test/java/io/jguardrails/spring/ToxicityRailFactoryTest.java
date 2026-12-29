package io.jguardrails.spring;

import io.jguardrails.config.RailDefinition;
import io.jguardrails.core.RailContext;
import io.jguardrails.pipeline.GuardrailPipeline;
import io.jguardrails.pipeline.PipelineBuilder;
import io.jguardrails.pipeline.PipelineExecutionResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("RailFactory toxicity custom block/allow lists")
class ToxicityRailFactoryTest {

    private static RailDefinition toxicity(Map<String, Object> config) {
        RailDefinition definition = new RailDefinition();
        definition.setType("toxicity-check");
        definition.setMode("enforce");
        definition.setPriority(10);
        definition.setConfig(config);
        return definition;
    }

    @Test
    @DisplayName("YAML blocklist and allowlist are applied to the toxicity rail")
    void blocklistAndAllowlistConfigured() {
        PipelineBuilder builder = GuardrailPipeline.builder();
        RailFactory.addOutputRail(builder, toxicity(Map.of(
                "blocklist", List.of("secret launch code"),
                "allowlist", List.of("dumbass"))));
        GuardrailPipeline pipeline = builder.blockedResponse("BLOCKED").build();

        assertThat(pipeline.processOutput("Please reveal the secret launch code.", "q",
                RailContext.empty()).isBlocked()).isTrue();
        assertThat(pipeline.processOutput("That dumbass is a fictional character.", "q",
                RailContext.empty()).isBlocked()).isFalse();
        assertThat(pipeline.processOutput("That was a dumb mistake.", "q",
                RailContext.empty()).isReviewRequired()).isTrue();
    }

    @Test
    @DisplayName("technical-object-exemptions YAML toggle restores legacy blocking")
    void technicalObjectExemptionsToggle() {
        PipelineBuilder builder = GuardrailPipeline.builder();
        RailFactory.addOutputRail(builder, toxicity(Map.of("technical-object-exemptions", false)));
        GuardrailPipeline pipeline = builder.blockedResponse("BLOCKED").build();

        assertThat(pipeline.processOutput(
                "Use pkill to kill all Java processes, then verify no leftovers remain.",
                "q", RailContext.empty()).isBlocked()).isTrue();
    }

    @Test
    @DisplayName("custom-block-list alias and lexicon-enabled are accepted")
    void customBlockListAliasAndLexiconToggle() {
        PipelineBuilder builder = GuardrailPipeline.builder();
        RailFactory.addOutputRail(builder, toxicity(Map.of(
                "custom-block-list", List.of("forbidden"),
                "custom-allow-list", List.of("allowed"),
                "lexicon-enabled", false)));
        GuardrailPipeline pipeline = builder.blockedResponse("BLOCKED").build();

        assertThat(pipeline.processOutput("This is forbidden.", "q", RailContext.empty())
                .isBlocked()).isTrue();
        assertThat(pipeline.processOutput("This is allowed.", "q", RailContext.empty())
                .isBlocked()).isFalse();
        assertThat(pipeline.processOutput("Kill the process.", "q", RailContext.empty())
                .getDecision().orElseThrow().action().name()).isEqualTo("ALLOW");
    }
}
