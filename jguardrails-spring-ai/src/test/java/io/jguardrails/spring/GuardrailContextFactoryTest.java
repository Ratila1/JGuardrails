package io.jguardrails.spring;

import io.jguardrails.core.GuardrailException;
import io.jguardrails.core.RailContext;
import io.jguardrails.policy.PolicyFacts;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("GuardrailContextFactory")
class GuardrailContextFactoryTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(GuardrailAutoConfiguration.class));

    @Test
    @DisplayName("reversible PII masking without GuardrailContextFactory fails startup clearly")
    void reversiblePiiMaskerWithoutContextFactoryFailsStartup() {
        runner.withPropertyValues(
                        "jguardrails.config-path=classpath:guardrails-reversible-pii.yml")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(rootCause(context.getStartupFailure()))
                            .isInstanceOf(GuardrailException.class)
                            .hasMessageContaining("ReversiblePiiMasker")
                            .hasMessageContaining("GuardrailContextFactory")
                            .hasMessageContaining("sessionId")
                            .hasMessageContaining("userId")
                            .hasMessageContaining("tenant");
                });
    }

    @Test
    @DisplayName("helper copies sessionId, userId and tenant into context and policy facts")
    void helperBuildsContextWithApplicationIdentifiers() {
        RailContext context = GuardrailContextFactory.createContext(
                "session-1", "user-1", "tenant-acme");

        assertThat(context.getSessionId()).contains("session-1");
        assertThat(context.getUserId()).contains("user-1");
        assertThat(PolicyFacts.fromContext(context).tenant()).contains("tenant-acme");
    }

    @Test
    @DisplayName("GuardrailContextFactory bean supplies context to guards and reversible PII rail masks")
    void contextFactoryBeanIsUsedByAdvisorAndReversiblePiiMasker() {
        AtomicReference<RailContext> suppliedContext = new AtomicReference<>();
        runner.withPropertyValues(
                        "jguardrails.config-path=classpath:guardrails-reversible-pii.yml")
                .withBean(GuardrailContextFactory.class, () -> request -> {
                    RailContext context = GuardrailContextFactory.createContext(
                            "session-42", "user-7", "tenant-acme");
                    suppliedContext.set(context);
                    return context;
                })
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(GuardrailContextFactory.class);

                    GuardrailAdvisor advisor = context.getBean(GuardrailAdvisor.class);
                    ChatClientRequest request = ChatClientRequest.builder()
                            .prompt(Prompt.builder().messages(new UserMessage(
                                    "Contact alice@example.com for details")).build())
                            .build();
                    AtomicReference<ChatClientRequest> forwarded = new AtomicReference<>();
                    CallAdvisorChain chain = mock(CallAdvisorChain.class);
                    when(chain.nextCall(any(ChatClientRequest.class))).thenAnswer(invocation -> {
                        forwarded.set(invocation.getArgument(0));
                        return ChatClientResponse.builder()
                                .chatResponse(new ChatResponse(List.of(
                                        new Generation(new AssistantMessage("ok")))))
                                .context(Map.of())
                                .build();
                    });

                    ChatClientResponse response = advisor.adviseCall(request, chain);

                    assertThat(response.chatResponse().getResult().getOutput().getText())
                            .isEqualTo("ok");
                    UserMessage sent = (UserMessage) forwarded.get().prompt()
                            .getInstructions().get(0);
                    assertThat(sent.getText())
                            .contains("<EMAIL_1>")
                            .doesNotContain("alice@example.com");
                    assertThat(suppliedContext.get()).isNotNull();
                    assertThat(suppliedContext.get().getSessionId()).contains("session-42");
                    assertThat(suppliedContext.get().getUserId()).contains("user-7");
                    assertThat(PolicyFacts.fromContext(suppliedContext.get()).tenant())
                            .contains("tenant-acme");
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
