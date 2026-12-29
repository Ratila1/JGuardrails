package io.jguardrails.spring;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import io.jguardrails.core.GuardrailException;
import io.jguardrails.core.OnBlock;
import io.jguardrails.core.OutputRail;
import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailMode;
import io.jguardrails.core.RailResult;
import io.jguardrails.detectors.input.pii.PiiEntity;
import io.jguardrails.detectors.input.pii.ReversiblePiiMasker;
import io.jguardrails.metrics.DefaultMetrics;
import io.jguardrails.pipeline.GuardrailPipeline;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import reactor.core.publisher.Flux;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@DisplayName("Spring AI reversible PII adapter integration")
class ReversiblePiiAdapterTest {

    private static RailContext sessionContext() {
        return RailContext.builder().sessionId("session-1").userId("user-1").build();
    }

    private static ChatClientRequest request(String userText) {
        return ChatClientRequest.builder()
                .prompt(Prompt.builder().messages(new UserMessage(userText)).build())
                .build();
    }

    private static ChatClientResponse response(String text) {
        return ChatClientResponse.builder()
                .chatResponse(new ChatResponse(List.of(
                        new Generation(new AssistantMessage(text)))))
                .context(Map.of())
                .build();
    }

    private static ChatClientResponse chunk(String text) {
        return ChatClientResponse.builder()
                .chatResponse(new ChatResponse(List.of(
                        new Generation(new AssistantMessage(text)))))
                .context(Map.of())
                .build();
    }

    private static OutputRail recorder(AtomicReference<String> seen) {
        return new OutputRail() {
            @Override
            public String name() {
                return "recorder";
            }

            @Override
            public RailResult process(String output, String originalInput, RailContext context) {
                seen.set(output);
                return RailResult.pass(output, name());
            }
        };
    }

    private static OutputRail emailTokenBlocker() {
        return new OutputRail() {
            @Override
            public String name() {
                return "token-blocker";
            }

            @Override
            public RailResult process(String output, String originalInput, RailContext context) {
                return output.contains("<EMAIL_") || output.contains("<SECRET_ASSIGNMENT_")
                        ? RailResult.block(name(), "blocked tokenized output", 1.0)
                        : RailResult.pass(output, name());
            }
        };
    }

    @Test
    @DisplayName("blocking: tokenizes input and restores only allowed entities after output rails")
    void blockingTokenizesAndRestoresOnlyAllowedEntitiesAfterOutputRails() {
        AtomicReference<String> seenByOutputRail = new AtomicReference<>();
        ReversiblePiiMasker masker = ReversiblePiiMasker.builder()
                .entities(PiiEntity.EMAIL, PiiEntity.PHONE)
                .build();
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputRail(masker)
                .addOutputRail(recorder(seenByOutputRail))
                .blockedResponse("Blocked safely")
                .build();
        GuardrailAdvisor advisor = new GuardrailAdvisor(
                pipeline, request -> sessionContext(), Set.of(PiiEntity.EMAIL));
        AtomicReference<ChatClientRequest> forwarded = new AtomicReference<>();
        CallAdvisorChain chain = mock(CallAdvisorChain.class);
        when(chain.nextCall(any(ChatClientRequest.class))).thenAnswer(invocation -> {
            ChatClientRequest sent = invocation.getArgument(0);
            forwarded.set(sent);
            return response("Contact <EMAIL_1> and <PHONE_2>");
        });

        ChatClientResponse response = advisor.adviseCall(request(
                "Email alice@example.com or call +1 555 010 1234"), chain);

        UserMessage sent = (UserMessage) forwarded.get().prompt().getInstructions().get(0);
        assertThat(sent.getText())
                .contains("<EMAIL_1>")
                .contains("<PHONE_2>")
                .doesNotContain("alice@example.com")
                .doesNotContain("555 010 1234");
        assertThat(seenByOutputRail.get()).isEqualTo("Contact <EMAIL_1> and <PHONE_2>");
        assertThat(response.chatResponse().getResult().getOutput().getText())
                .isEqualTo("Contact alice@example.com and <PHONE_2>")
                .doesNotContain("555 010 1234");
    }

    @Test
    @DisplayName("streaming: tokenizes input and restores only allowed entities after output rails")
    void streamingTokenizesAndRestoresOnlyAllowedEntitiesAfterOutputRails() {
        AtomicReference<String> seenByOutputRail = new AtomicReference<>();
        ReversiblePiiMasker masker = ReversiblePiiMasker.builder()
                .entities(PiiEntity.EMAIL, PiiEntity.PHONE)
                .build();
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputRail(masker)
                .addOutputRail(recorder(seenByOutputRail))
                .blockedResponse("Blocked safely")
                .build();
        GuardrailStreamAroundAdvisor advisor = new GuardrailStreamAroundAdvisor(
                pipeline, request -> sessionContext(), Set.of(PiiEntity.EMAIL));
        AtomicReference<ChatClientRequest> forwarded = new AtomicReference<>();
        StreamAdvisorChain chain = mock(StreamAdvisorChain.class);
        when(chain.nextStream(any(ChatClientRequest.class))).thenAnswer(invocation -> {
            forwarded.set(invocation.getArgument(0));
            return Flux.just(
                    chunk("Contact <EMAIL"),
                    chunk("_1> and <PHONE_2>"));
        });

        List<ChatClientResponse> responses = advisor.adviseStream(request(
                "Email alice@example.com or call +1 555 010 1234"), chain)
                .collectList()
                .block(Duration.ofSeconds(5));

        UserMessage sent = (UserMessage) forwarded.get().prompt().getInstructions().get(0);
        assertThat(sent.getText())
                .contains("<EMAIL_1>")
                .contains("<PHONE_2>")
                .doesNotContain("alice@example.com")
                .doesNotContain("555 010 1234");
        assertThat(seenByOutputRail.get()).isEqualTo("Contact <EMAIL_1> and <PHONE_2>");
        assertThat(responses).hasSize(1);
        assertThat(responses.get(0).chatResponse().getResult().getOutput().getText())
                .isEqualTo("Contact alice@example.com and <PHONE_2>")
                .doesNotContain("555 010 1234");
    }

    @Test
    @DisplayName("blocking: default empty allow-list leaves tokenized output masked")
    void blockingDefaultAllowListLeavesTokensMasked() {
        ReversiblePiiMasker masker = ReversiblePiiMasker.builder()
                .entities(PiiEntity.EMAIL)
                .build();
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputRail(masker)
                .blockedResponse("Blocked safely")
                .build();
        GuardrailAdvisor advisor = new GuardrailAdvisor(pipeline, request -> sessionContext());
        CallAdvisorChain chain = mock(CallAdvisorChain.class);
        when(chain.nextCall(any(ChatClientRequest.class))).thenReturn(response("Contact <EMAIL_1>"));

        ChatClientResponse response = advisor.adviseCall(request("Email alice@example.com"), chain);

        assertThat(response.chatResponse().getResult().getOutput().getText())
                .isEqualTo("Contact <EMAIL_1>")
                .doesNotContain("alice@example.com");
    }

    @Test
    @DisplayName("streaming: default empty allow-list leaves tokenized output masked")
    void streamingDefaultAllowListLeavesTokensMasked() {
        ReversiblePiiMasker masker = ReversiblePiiMasker.builder()
                .entities(PiiEntity.EMAIL)
                .build();
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputRail(masker)
                .blockedResponse("Blocked safely")
                .build();
        GuardrailStreamAroundAdvisor advisor = new GuardrailStreamAroundAdvisor(
                pipeline, request -> sessionContext());
        StreamAdvisorChain chain = mock(StreamAdvisorChain.class);
        when(chain.nextStream(any(ChatClientRequest.class)))
                .thenReturn(Flux.just(chunk("Contact <EMAIL_1>")));

        List<ChatClientResponse> responses = advisor.adviseStream(
                        request("Email alice@example.com"), chain)
                .collectList()
                .block(Duration.ofSeconds(5));

        assertThat(responses).hasSize(1);
        assertThat(responses.get(0).chatResponse().getResult().getOutput().getText())
                .isEqualTo("Contact <EMAIL_1>")
                .doesNotContain("alice@example.com");
    }

    @Test
    @DisplayName("blocking: output block prevents re-identification of model response")
    void blockingOutputBlockPreventsReidentification() {
        ReversiblePiiMasker masker = ReversiblePiiMasker.builder()
                .entities(PiiEntity.EMAIL)
                .build();
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputRail(masker)
                .addOutputRail(emailTokenBlocker())
                .blockedResponse("Blocked safely")
                .build();
        GuardrailAdvisor advisor = new GuardrailAdvisor(
                pipeline, request -> sessionContext(), Set.of(PiiEntity.EMAIL));
        CallAdvisorChain chain = mock(CallAdvisorChain.class);
        when(chain.nextCall(any(ChatClientRequest.class))).thenReturn(response("Contact <EMAIL_1>"));

        ChatClientResponse response = advisor.adviseCall(request("Email alice@example.com"), chain);

        assertThat(response.chatResponse().getResult().getOutput().getText())
                .isEqualTo("Blocked safely")
                .doesNotContain("alice@example.com");
    }

    @Test
    @DisplayName("streaming: output block prevents re-identification of model response")
    void streamingOutputBlockPreventsReidentification() {
        ReversiblePiiMasker masker = ReversiblePiiMasker.builder()
                .entities(PiiEntity.EMAIL)
                .build();
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputRail(masker)
                .addOutputRail(emailTokenBlocker())
                .blockedResponse("Blocked safely")
                .build();
        GuardrailStreamAroundAdvisor advisor = new GuardrailStreamAroundAdvisor(
                pipeline, request -> sessionContext(), Set.of(PiiEntity.EMAIL));
        StreamAdvisorChain chain = mock(StreamAdvisorChain.class);
        when(chain.nextStream(any(ChatClientRequest.class)))
                .thenReturn(Flux.just(chunk("Contact <EMAIL_1>")));

        List<ChatClientResponse> responses = advisor.adviseStream(
                        request("Email alice@example.com"), chain)
                .collectList()
                .block(Duration.ofSeconds(5));

        assertThat(responses).hasSize(1);
        assertThat(responses.get(0).chatResponse().getResult().getOutput().getText())
                .isEqualTo("Blocked safely")
                .doesNotContain("alice@example.com");
    }

    @Test
    @DisplayName("blocking: monitor-mode reversible masker without sessionId does not block or modify")
    void blockingMonitorReversibleMaskerWithoutSessionDoesNotBlock() {
        ReversiblePiiMasker masker = ReversiblePiiMasker.builder()
                .entities(PiiEntity.EMAIL)
                .build();
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputRail(masker, RailMode.MONITOR)
                .addOutputRail(recorder(new AtomicReference<>()))
                .blockedResponse("Blocked safely")
                .build();
        GuardrailAdvisor advisor = new GuardrailAdvisor(
                pipeline, request -> RailContext.empty(), Set.of(PiiEntity.EMAIL));
        AtomicReference<ChatClientRequest> forwarded = new AtomicReference<>();
        CallAdvisorChain chain = mock(CallAdvisorChain.class);
        when(chain.nextCall(any(ChatClientRequest.class))).thenAnswer(invocation -> {
            forwarded.set(invocation.getArgument(0));
            return response("Contact alice@example.com");
        });

        ChatClientResponse response = advisor.adviseCall(
                request("Email alice@example.com"), chain);

        UserMessage sent = (UserMessage) forwarded.get().prompt().getInstructions().get(0);
        assertThat(sent.getText()).isEqualTo("Email alice@example.com");
        assertThat(response.chatResponse().getResult().getOutput().getText())
                .isEqualTo("Contact alice@example.com");
    }

    @Test
    @DisplayName("blocking: missing or blank sessionId blocks before the model is called")
    void blockingMissingOrBlankSessionBlocksBeforeChain() {
        ReversiblePiiMasker masker = ReversiblePiiMasker.builder()
                .entities(PiiEntity.EMAIL)
                .build();
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputRail(masker)
                .blockedResponse("Blocked safely")
                .build();
        List<RailContext> invalidContexts = List.of(
                RailContext.builder().userId("user-1").build(),
                RailContext.builder().sessionId("   ").userId("user-1").build());
        for (RailContext invalid : invalidContexts) {
            GuardrailAdvisor advisor = new GuardrailAdvisor(
                    pipeline, request -> invalid, Set.of(PiiEntity.EMAIL));
            CallAdvisorChain chain = mock(CallAdvisorChain.class);

            ChatClientResponse response = advisor.adviseCall(
                    request("Email alice@example.com"), chain);

            assertThat(response.chatResponse().getResult().getOutput().getText())
                    .isEqualTo("Blocked safely")
                    .doesNotContain("alice@example.com");
            verifyNoInteractions(chain);
        }
    }

    @Test
    @DisplayName("streaming: missing or blank sessionId blocks before the model is called")
    void streamingMissingOrBlankSessionBlocksBeforeChain() {
        ReversiblePiiMasker masker = ReversiblePiiMasker.builder()
                .entities(PiiEntity.EMAIL)
                .build();
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputRail(masker)
                .blockedResponse("Blocked safely")
                .build();
        RailContext blank = RailContext.builder().sessionId("  ").userId("user-1").build();
        GuardrailStreamAroundAdvisor advisor = new GuardrailStreamAroundAdvisor(
                pipeline, request -> blank, Set.of(PiiEntity.EMAIL));
        StreamAdvisorChain chain = mock(StreamAdvisorChain.class);

        List<ChatClientResponse> responses = advisor.adviseStream(
                        request("Email alice@example.com"), chain)
                .collectList()
                .block(Duration.ofSeconds(5));

        assertThat(responses).hasSize(1);
        assertThat(responses.get(0).chatResponse().getResult().getOutput().getText())
                .isEqualTo("Blocked safely")
                .doesNotContain("alice@example.com");
        verifyNoInteractions(chain);
    }

    @Test
    @DisplayName("secret entities are rejected in the automatic re-identification allow-list")
    void secretEntitiesAreRejectedInAllowList() {
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputRail(ReversiblePiiMasker.builder().build())
                .build();
        for (PiiEntity secret : List.of(PiiEntity.API_KEY, PiiEntity.JWT,
                PiiEntity.PRIVATE_KEY, PiiEntity.SECRET_ASSIGNMENT)) {
            assertThatThrownBy(() -> new GuardrailAdvisor(
                    pipeline, request -> sessionContext(), Set.of(secret)))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("never restores secret entities")
                    .hasMessageContaining(secret.name());
            assertThatThrownBy(() -> new GuardrailStreamAroundAdvisor(
                    pipeline, request -> sessionContext(), Set.of(secret)))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("never restores secret entities")
                    .hasMessageContaining(secret.name());
        }
    }

    @Test
    @DisplayName("blocking: secret tokens are never restored even when another entity is allowed")
    void blockingSecretTokensAreNeverRestored() {
        AtomicReference<String> forwardedText = new AtomicReference<>();
        ReversiblePiiMasker masker = ReversiblePiiMasker.builder()
                .entities(PiiEntity.EMAIL, PiiEntity.SECRET_ASSIGNMENT)
                .build();
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputRail(masker)
                .blockedResponse("Blocked safely")
                .build();
        GuardrailAdvisor advisor = new GuardrailAdvisor(
                pipeline, request -> sessionContext(), Set.of(PiiEntity.EMAIL));
        CallAdvisorChain chain = mock(CallAdvisorChain.class);
        when(chain.nextCall(any(ChatClientRequest.class))).thenAnswer(invocation -> {
            ChatClientRequest sent = invocation.getArgument(0);
            forwardedText.set(((UserMessage) sent.prompt().getInstructions().get(0)).getText());
            return response(forwardedText.get());
        });

        ChatClientResponse response = advisor.adviseCall(request(
                "password: hunter2-secret"), chain);

        assertThat(forwardedText.get())
                .doesNotContain("hunter2-secret")
                .contains("<SECRET_ASSIGNMENT_");
        assertThat(response.chatResponse().getResult().getOutput().getText())
                .contains("<SECRET_ASSIGNMENT_")
                .doesNotContain("hunter2-secret");
    }

    @Test
    @DisplayName("streaming: secret tokens are never restored even when another entity is allowed")
    void streamingSecretTokensAreNeverRestored() {
        AtomicReference<String> forwardedText = new AtomicReference<>();
        ReversiblePiiMasker masker = ReversiblePiiMasker.builder()
                .entities(PiiEntity.EMAIL, PiiEntity.SECRET_ASSIGNMENT)
                .build();
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputRail(masker)
                .blockedResponse("Blocked safely")
                .build();
        GuardrailStreamAroundAdvisor advisor = new GuardrailStreamAroundAdvisor(
                pipeline, request -> sessionContext(), Set.of(PiiEntity.EMAIL));
        StreamAdvisorChain chain = mock(StreamAdvisorChain.class);
        when(chain.nextStream(any(ChatClientRequest.class))).thenAnswer(invocation -> {
            ChatClientRequest sent = invocation.getArgument(0);
            forwardedText.set(((UserMessage) sent.prompt().getInstructions().get(0)).getText());
            return Flux.just(chunk(forwardedText.get()));
        });

        List<ChatClientResponse> responses = advisor.adviseStream(request(
                        "password: hunter2-secret"), chain)
                .collectList()
                .block(Duration.ofSeconds(5));

        assertThat(forwardedText.get())
                .doesNotContain("hunter2-secret")
                .contains("<SECRET_ASSIGNMENT_");
        assertThat(responses).hasSize(1);
        assertThat(responses.get(0).chatResponse().getResult().getOutput().getText())
                .contains("<SECRET_ASSIGNMENT_")
                .doesNotContain("hunter2-secret");
    }

    @Test
    @DisplayName("blocking: output tool-call arguments are re-identified after output rails")
    void blockingToolCallArgumentsAreReidentifiedAfterOutputRails() {
        AtomicReference<String> seenByOutputRail = new AtomicReference<>();
        ReversiblePiiMasker masker = ReversiblePiiMasker.builder()
                .entities(PiiEntity.EMAIL)
                .build();
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputRail(masker)
                .addOutputRail(recorder(seenByOutputRail))
                .blockedResponse("Blocked safely")
                .build();
        GuardrailAdvisor advisor = new GuardrailAdvisor(
                pipeline, request -> sessionContext(), Set.of(PiiEntity.EMAIL));
        CallAdvisorChain chain = mock(CallAdvisorChain.class);
        when(chain.nextCall(any(ChatClientRequest.class))).thenReturn(ChatClientResponse.builder()
                .chatResponse(new ChatResponse(List.of(new Generation(
                        AssistantMessage.builder()
                                .content("")
                                .properties(Map.of())
                                .toolCalls(List.of(new AssistantMessage.ToolCall(
                                        "call-1", "function", "lookup",
                                        "{\"email\":\"<EMAIL_1>\"}")))
                                .build()))))
                .context(Map.of())
                .build());

        ChatClientResponse response = advisor.adviseCall(
                request("Email alice@example.com"), chain);

        assertThat(seenByOutputRail.get()).contains("<EMAIL_1>").doesNotContain("alice@example.com");
        assertThat(response.chatResponse().getResult().getOutput().getToolCalls())
                .singleElement()
                .satisfies(call -> assertThat(call.arguments())
                        .contains("alice@example.com")
                        .doesNotContain("<EMAIL_1>"));
    }

    @Test
    @DisplayName("auto-configuration wires reidentify-entities to blocking and streaming advisors")
    void autoConfigurationWiresReidentifyEntitiesToBothAdvisors() {
        ApplicationContextRunner runner = new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(GuardrailAutoConfiguration.class));
        runner.withPropertyValues(
                        "jguardrails.config-path=classpath:guardrails-reversible-pii.yml",
                        "jguardrails.reidentify-entities=EMAIL")
                .withBean(GuardrailContextFactory.class,
                        () -> request -> sessionContext())
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    GuardrailAdvisor advisor = context.getBean(GuardrailAdvisor.class);
                    CallAdvisorChain callChain = mock(CallAdvisorChain.class);
                    when(callChain.nextCall(any(ChatClientRequest.class)))
                            .thenReturn(response("Contact <EMAIL_1>"));
                    ChatClientResponse callResult = advisor.adviseCall(
                            request("Email alice@example.com"), callChain);
                    assertThat(callResult.chatResponse().getResult().getOutput().getText())
                            .isEqualTo("Contact alice@example.com");

                    GuardrailStreamAroundAdvisor streamAdvisor =
                            context.getBean(GuardrailStreamAroundAdvisor.class);
                    StreamAdvisorChain streamChain = mock(StreamAdvisorChain.class);
                    when(streamChain.nextStream(any(ChatClientRequest.class)))
                            .thenReturn(Flux.just(chunk("Contact <EMAIL_1>")));
                    List<ChatClientResponse> streamResult = streamAdvisor.adviseStream(
                                    request("Email alice@example.com"), streamChain)
                            .collectList()
                            .block(Duration.ofSeconds(5));
                    assertThat(streamResult).hasSize(1);
                    assertThat(streamResult.get(0).chatResponse().getResult().getOutput().getText())
                            .isEqualTo("Contact alice@example.com");
                });
    }

    @Test
    @DisplayName("auto-configuration rejects secret entities in reidentify-entities at startup")
    void autoConfigurationRejectsSecretReidentifyEntities() {
        ApplicationContextRunner runner = new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(GuardrailAutoConfiguration.class));
        runner.withPropertyValues(
                        "jguardrails.config-path=classpath:guardrails-reversible-pii.yml",
                        "jguardrails.reidentify-entities=SECRET_ASSIGNMENT")
                .withBean(GuardrailContextFactory.class, () -> request -> sessionContext())
                .run(context -> {
                    assertThat(context).hasFailed();
                    Throwable root = context.getStartupFailure();
                    while (root.getCause() != null) {
                        root = root.getCause();
                    }
                    assertThat(root).isInstanceOf(GuardrailException.class);
                    assertThat(root).hasMessageContaining("never restores secret entities")
                            .hasMessageContaining("SECRET_ASSIGNMENT");
                });
    }

    @Test
    @DisplayName("logs, metrics and errors contain no raw PII across blocking and streaming")
    void logsMetricsAndErrorsContainNoRawPii() {
        Logger logger = (Logger) LoggerFactory.getLogger("io.jguardrails");
        Level previousLevel = logger.getLevel();
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        logger.setLevel(Level.DEBUG);
        try {
            DefaultMetrics metrics = new DefaultMetrics();
            ReversiblePiiMasker masker = ReversiblePiiMasker.builder()
                    .entities(PiiEntity.EMAIL, PiiEntity.SECRET_ASSIGNMENT)
                    .build();
            GuardrailPipeline pipeline = GuardrailPipeline.builder()
                    .addInputRail(masker)
                    .metrics(metrics)
                    .blockedResponse("Blocked safely")
                    .build();
            AtomicReference<String> forwardedText = new AtomicReference<>();
            GuardrailAdvisor advisor = new GuardrailAdvisor(
                    pipeline, request -> sessionContext(), Set.of(PiiEntity.EMAIL));
            CallAdvisorChain callChain = mock(CallAdvisorChain.class);
            when(callChain.nextCall(any(ChatClientRequest.class))).thenAnswer(invocation -> {
                ChatClientRequest sent = invocation.getArgument(0);
                forwardedText.set(((UserMessage) sent.prompt().getInstructions().get(0)).getText());
                return response(forwardedText.get());
            });
            advisor.adviseCall(request("password: hunter2-secret"), callChain);
            advisor.adviseCall(request("Email alice@example.com"), callChain);

            GuardrailStreamAroundAdvisor streamAdvisor = new GuardrailStreamAroundAdvisor(
                    pipeline, request -> sessionContext(), Set.of(PiiEntity.EMAIL));
            StreamAdvisorChain streamChain = mock(StreamAdvisorChain.class);
            when(streamChain.nextStream(any(ChatClientRequest.class))).thenAnswer(invocation -> {
                ChatClientRequest sent = invocation.getArgument(0);
                forwardedText.set(((UserMessage) sent.prompt().getInstructions().get(0)).getText());
                return Flux.just(chunk(forwardedText.get()));
            });
            streamAdvisor.adviseStream(request("password: hunter2-secret"), streamChain)
                    .collectList()
                    .block(Duration.ofSeconds(5));
            streamAdvisor.adviseStream(request("Email alice@example.com"), streamChain)
                    .collectList()
                    .block(Duration.ofSeconds(5));

            GuardrailAdvisor throwingAdvisor = new GuardrailAdvisor(
                    pipeline, 0, request -> RailContext.empty(), false, OnBlock.THROW,
                    Set.of(PiiEntity.EMAIL));
            assertThatThrownBy(() -> throwingAdvisor.adviseCall(
                            request("Email alice@example.com"),
                            mock(CallAdvisorChain.class)))
                    .isInstanceOf(io.jguardrails.core.BlockedRequestException.class)
                    .hasMessageNotContaining("alice@example.com")
                    .hasMessageNotContaining("hunter2-secret");

            assertThat(appender.list)
                    .allSatisfy(event -> assertThat(event.getFormattedMessage())
                            .doesNotContain("alice@example.com")
                            .doesNotContain("hunter2-secret"));
            assertThat(metrics.getSnapshot().toString())
                    .doesNotContain("alice@example.com")
                    .doesNotContain("hunter2-secret");
            assertThat(forwardedText.get())
                    .doesNotContain("alice@example.com")
                    .contains("<EMAIL_")
                    .doesNotContain("hunter2-secret");
        } finally {
            logger.detachAppender(appender);
            appender.stop();
            logger.setLevel(previousLevel);
        }
    }
}
