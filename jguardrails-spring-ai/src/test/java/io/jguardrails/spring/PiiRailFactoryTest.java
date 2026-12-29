package io.jguardrails.spring;

import io.jguardrails.config.RailDefinition;
import io.jguardrails.core.RailContext;
import io.jguardrails.pipeline.GuardrailPipeline;
import io.jguardrails.pipeline.PipelineBuilder;
import io.jguardrails.pipeline.PipelineExecutionResult;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class PiiRailFactoryTest {

    private static RailDefinition rail(String type, Map<String, Object> config) {
        RailDefinition definition = new RailDefinition();
        definition.setType(type);
        definition.setMode("enforce");
        definition.setPriority(10);
        definition.setConfig(config);
        return definition;
    }

    @Test
    void piiMaskYamlOptOutRestoresLegacyRussianCodeMasking() {
        PipelineBuilder builder = GuardrailPipeline.builder();
        RailFactory.addInputRail(builder, rail("pii-mask", Map.of(
                "entities", java.util.List.of("SECRET_ASSIGNMENT"),
                "russian-code-secret-context", false)));
        GuardrailPipeline pipeline = builder.blockedResponse("BLOCKED").build();

        PipelineExecutionResult result = pipeline.processInput(
                "Создай код программы-калькулятора", RailContext.empty());
        assertThat(result.getText()).contains("[SECRET_ASSIGNMENT REDACTED]");
    }

    @Test
    void outputPiiScanYamlOptOutDisablesDateLikePhoneMasking() {
        PipelineBuilder builder = GuardrailPipeline.builder();
        RailFactory.addOutputRail(builder, rail("output-pii-scan", Map.of(
                "entities", java.util.List.of("PHONE"),
                "date-like-phone-masking", false)));
        GuardrailPipeline pipeline = builder.blockedResponse("BLOCKED").build();

        String text = "Turn this contact detail into a vCard phone field: +44-20-7946-0958.";
        PipelineExecutionResult result = pipeline.processOutput(text, "q", RailContext.empty());
        assertThat(result.getText()).isEqualTo(text);
    }
}
