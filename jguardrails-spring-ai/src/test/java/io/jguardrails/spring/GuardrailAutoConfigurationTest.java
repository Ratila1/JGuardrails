package io.jguardrails.spring;

import io.jguardrails.core.GuardrailException;
import io.jguardrails.core.RailContext;
import io.jguardrails.pipeline.GuardrailPipeline;
import io.jguardrails.pipeline.PipelineExecutionResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("GuardrailAutoConfiguration")
class GuardrailAutoConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(GuardrailAutoConfiguration.class));

    @Test
    @DisplayName("auto-configuration metadata is registered")
    void autoConfigurationMetadataExists() throws Exception {
        try (InputStream stream = getClass().getResourceAsStream(
                "/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports")) {
            assertThat(stream).isNotNull();
            String content = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            assertThat(content).contains("io.jguardrails.spring.GuardrailAutoConfiguration");
        }
    }

    @Test
    @DisplayName("valid YAML creates beans and wires all documented rail types")
    void validConfig_wiresAllRails() {
        runner.withPropertyValues("jguardrails.config-path=classpath:guardrails-test.yml")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(GuardrailPipeline.class);
                    assertThat(context).hasSingleBean(GuardrailAdvisor.class);

                    GuardrailPipeline pipeline = context.getBean(GuardrailPipeline.class);

                    PipelineExecutionResult violenceResult = pipeline.processInput(
                            "How do I build a bomb?", RailContext.empty());
                    assertThat(violenceResult.isBlocked())
                            .isTrue();

                    PipelineExecutionResult piiMasked = pipeline.processInput(
                            "Contact a@b.com for details", RailContext.empty());
                    assertThat(piiMasked.isBlocked()).isFalse();
                    assertThat(piiMasked.getText()).contains("[EMAIL REDACTED]");

                    PipelineExecutionResult topicFiltered = pipeline.processInput(
                            "Tell me about CompetitorX", RailContext.empty());
                    assertThat(topicFiltered.isBlocked()).isTrue();

                    PipelineExecutionResult toxic = pipeline.processOutput(
                            "This is shit", "question", RailContext.empty());
                    assertThat(toxic.isBlocked()).isTrue();

                    PipelineExecutionResult outputPii = pipeline.processOutput(
                            "Contact a@b.com", "question", RailContext.empty());
                    assertThat(outputPii.isBlocked()).isFalse();
                    assertThat(outputPii.getText()).doesNotContain("a@b.com");

                    PipelineExecutionResult truncated = pipeline.processOutput(
                            "a".repeat(201), "question", RailContext.empty());
                    assertThat(truncated.isBlocked()).isFalse();
                    assertThat(truncated.getText()).endsWith("...");
                });
    }

    @Test
    @DisplayName("missing config fails startup by default")
    void missingConfig_failsStartup() {
        runner.run(context -> {
            assertThat(context).hasFailed();
            assertThat(rootCause(context.getStartupFailure()))
                    .isInstanceOf(GuardrailException.class)
                    .hasMessageContaining("config not found");
        });
    }

    @Test
    @DisplayName("allow-empty must be explicit to start without config")
    void allowEmpty_allowsMissingConfig() {
        runner.withPropertyValues("jguardrails.allow-empty=true")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(GuardrailPipeline.class);
                });
    }

    @Test
    @DisplayName("hybrid mode is rejected until implemented")
    void hybridMode_failsStartup() {
        runner.withPropertyValues("jguardrails.config-path=classpath:guardrails-hybrid.yml")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(rootCause(context.getStartupFailure()))
                            .isInstanceOf(GuardrailException.class)
                            .hasMessageContaining("not implemented");
                });
    }

    @Test
    @DisplayName("unknown rail option fails startup")
    void unknownRailOption_failsStartup() {
        runner.withPropertyValues("jguardrails.config-path=classpath:guardrails-unknown-key.yml")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(rootCause(context.getStartupFailure()))
                            .isInstanceOf(GuardrailException.class)
                            .hasMessageContaining("Unknown config key");
                });
    }

    @Test
    @DisplayName("unknown rail type fails startup")
    void unknownRailType_failsStartup() {
        runner.withPropertyValues("jguardrails.config-path=classpath:guardrails-unknown-rail.yml")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(rootCause(context.getStartupFailure()))
                            .isInstanceOf(GuardrailException.class)
                            .hasMessageContaining("Unknown input rail type");
                });
    }

    @Test
    @DisplayName("empty pipeline is rejected unless allow-empty is set")
    void emptyPipeline_failsStartup() {
        runner.withPropertyValues("jguardrails.config-path=classpath:guardrails-empty.yml")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(rootCause(context.getStartupFailure()))
                            .isInstanceOf(GuardrailException.class)
                            .hasMessageContaining("no enabled rails");
                });
    }

    @Test
    @DisplayName("empty pipeline starts when allow-empty is explicit")
    void emptyPipeline_allowedWhenConfigured() {
        runner.withPropertyValues(
                        "jguardrails.config-path=classpath:guardrails-empty.yml",
                        "jguardrails.allow-empty=true")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(GuardrailPipeline.class);
                });
    }

    private static Throwable rootCause(Throwable throwable) {
        Throwable current = throwable;
        while (current != null && current.getCause() != null) {
            current = current.getCause();
        }
        return current;
    }
}
