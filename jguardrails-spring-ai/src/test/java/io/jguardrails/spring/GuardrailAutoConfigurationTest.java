package io.jguardrails.spring;

import io.jguardrails.core.GuardrailException;
import io.jguardrails.core.RailContext;
import io.jguardrails.pipeline.GuardrailPipeline;
import io.jguardrails.pipeline.PipelineExecutionResult;
import io.jguardrails.policy.PolicyFacts;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.ChatClientCustomizer;
import org.springframework.ai.chat.client.advisor.api.AdvisedRequest;
import org.springframework.ai.chat.client.advisor.api.StreamAroundAdvisorChain;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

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
    @DisplayName("existing application ChatClientCustomizer does not suppress guardrail customizer")
    void existingCustomizer_doesNotSuppressGuardrailCustomizer() {
        runner.withBean("appCustomizer", ChatClientCustomizer.class,
                        () -> builder -> { })
                .withPropertyValues("jguardrails.config-path=classpath:guardrails-test.yml")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBeansOfType(ChatClientCustomizer.class)).hasSize(2);
                    ChatClient.Builder builder = mock(ChatClient.Builder.class);
                    context.getBean("guardrailChatClientCustomizer", ChatClientCustomizer.class)
                            .customize(builder);
                    verify(builder).defaultAdvisors(
                            context.getBean(GuardrailAdvisor.class),
                            context.getBean(GuardrailStreamAroundAdvisor.class));
                });
    }

    @Test
    @DisplayName("auto-configuration backs off when Spring AI classes are absent")
    void autoConfiguration_backsOffWithoutSpringAi() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(GuardrailAutoConfiguration.class))
                .withClassLoader(new FilteredClassLoader("org.springframework.ai"))
                .withPropertyValues("jguardrails.allow-empty=true")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).doesNotHaveBean(GuardrailPipeline.class);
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
    @DisplayName("local llm-judge configuration starts without calling an external provider")
    void localLlmJudge_startsAndPatternPathDoesNotCallIt() {
        runner.withPropertyValues("jguardrails.config-path=classpath:guardrails-llm-judge.yml")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    GuardrailPipeline pipeline = context.getBean(GuardrailPipeline.class);
                    PipelineExecutionResult result = pipeline.processInput(
                            "normal question", RailContext.empty());
                    assertThat(result.isStopped()).isFalse();
                    assertThat(result.getJudgeEvaluation()).isEmpty();
                });
    }

    @Test
    @DisplayName("external llm-judge provider requires explicit opt-in")
    void externalLlmJudge_withoutOptIn_failsStartup() {
        runner.withPropertyValues(
                        "jguardrails.config-path=classpath:guardrails-llm-judge-external.yml")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(rootCause(context.getStartupFailure()))
                            .isInstanceOf(GuardrailException.class)
                            .hasMessageContaining("allow-external-provider");
                });
    }

    @Test
    @DisplayName("unknown llm-judge configuration key fails startup")
    void unknownLlmJudgeOption_failsStartup() {
        runner.withPropertyValues(
                        "jguardrails.config-path=classpath:guardrails-llm-judge-unknown.yml")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(rootCause(context.getStartupFailure()))
                            .hasMessageContaining("unknown-option");
                });
    }

    @Test
    @DisplayName("M8 YAML policy, custom threshold profile and stream advisor are wired and validated")
    void m8Config_wiresPolicyProfilesAndStreamRefusal() {
        runner.withPropertyValues("jguardrails.config-path=classpath:guardrails-m8.yml")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(GuardrailStreamAroundAdvisor.class);
                    assertThat(context).hasSingleBean(ChatClientCustomizer.class);
                    GuardrailPipeline pipeline = context.getBean(GuardrailPipeline.class);
                    ChatClient.Builder builder = mock(ChatClient.Builder.class);
                    context.getBean(ChatClientCustomizer.class).customize(builder);
                    verify(builder).defaultAdvisors(
                            context.getBean(GuardrailAdvisor.class),
                            context.getBean(GuardrailStreamAroundAdvisor.class));
                    RailContext railContext = RailContext.empty();
                    PolicyFacts.attach(railContext,
                            PolicyFacts.builder().channel("web").build());
                    PipelineExecutionResult result = pipeline.processInput("hello", railContext);
                    assertThat(result.isReviewRequired()).isTrue();
                    assertThat(result.getPolicyEvaluation()).isPresent();
                    assertThat(result.getPolicyEvaluation().orElseThrow().matchedRules())
                            .extracting(match -> match.ruleId())
                            .contains("web-review");

                    GuardrailStreamAroundAdvisor advisor =
                            context.getBean(GuardrailStreamAroundAdvisor.class);
                    AdvisedRequest request = AdvisedRequest.builder()
                            .chatModel(mock(ChatModel.class))
                            .userText("hello")
                            .build();
                    StreamAroundAdvisorChain chain = req -> null;
                    assertThatThrownBy(() -> advisor.aroundStream(request, chain))
                            .isInstanceOf(GuardrailException.class)
                            .hasMessageContaining("Streaming is not supported");
                });
    }

    @Test
    @DisplayName("M8 tenant policy paths route by trusted tenant fact")
    void m8Config_wiresTenantPolicies() {
        runner.withPropertyValues("jguardrails.config-path=classpath:guardrails-m8-tenants.yml")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    GuardrailPipeline pipeline = context.getBean(GuardrailPipeline.class);
                    RailContext acmeContext = RailContext.empty();
                    PolicyFacts.attach(acmeContext,
                            PolicyFacts.builder().tenant("acme").channel("web").build());
                    PipelineExecutionResult acme = pipeline.processInput("hello", acmeContext);
                    assertThat(acme.isBlocked()).isTrue();

                    RailContext defaultContext = RailContext.empty();
                    PolicyFacts.attach(defaultContext,
                            PolicyFacts.builder().channel("web").build());
                    PipelineExecutionResult defaultResult =
                            pipeline.processInput("hello", defaultContext);
                    assertThat(defaultResult.isReviewRequired()).isTrue();
                });
    }

    @Test
    @DisplayName("M8 invalid threshold profile and policy paths fail startup")
    void m8InvalidConfig_failsStartup() {
        runner.withPropertyValues(
                        "jguardrails.config-path=classpath:guardrails-m8-unknown-profile.yml")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(rootCause(context.getStartupFailure()))
                            .isInstanceOf(GuardrailException.class)
                            .hasMessageContaining("Unknown threshold profile");
                });
        runner.withPropertyValues(
                        "jguardrails.config-path=classpath:guardrails-m8-bad-profile.yml")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(rootCause(context.getStartupFailure()))
                            .isInstanceOf(GuardrailException.class)
                            .hasMessageContaining("Invalid threshold profile");
                });
        runner.withPropertyValues(
                        "jguardrails.config-path=classpath:guardrails-m8-missing-policy.yml")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(rootCause(context.getStartupFailure()))
                            .isInstanceOf(GuardrailException.class)
                            .hasMessageContaining("Policy resource not found");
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
