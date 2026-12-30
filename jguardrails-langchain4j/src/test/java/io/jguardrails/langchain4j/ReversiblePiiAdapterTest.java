package io.jguardrails.langchain4j;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;
import io.jguardrails.core.BlockedRequestException;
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

import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static io.jguardrails.langchain4j.LangchainTestSupport.request;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("LangChain4j reversible PII adapter integration")
class ReversiblePiiAdapterTest {

    private static RailContext sessionContext() {
        return RailContext.builder().sessionId("session-1").userId("user-1").build();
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

    private static OutputRail tokenBlocker() {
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

    private static StreamingChatModel streamingModel(
            List<String> partials, String completeText, AtomicReference<String> forwardedInput) {
        return new StreamingChatModel() {
            @Override
            public void chat(ChatRequest request, StreamingChatResponseHandler handler) {
                if (forwardedInput != null) {
                    forwardedInput.set(((UserMessage) request.messages().get(0)).singleText());
                }
                for (String partial : partials) {
                    handler.onPartialResponse(partial);
                }
                handler.onCompleteResponse(ChatResponse.builder()
                        .aiMessage(AiMessage.from(completeText))
                        .build());
            }
        };
    }

    private static final class RecordingHandler implements StreamingChatResponseHandler {
        final List<String> partials = new CopyOnWriteArrayList<>();
        final AtomicReference<ChatResponse> complete = new AtomicReference<>();
        final AtomicReference<Throwable> error = new AtomicReference<>();

        @Override
        public void onPartialResponse(String partialResponse) {
            partials.add(partialResponse);
        }

        @Override
        public void onCompleteResponse(ChatResponse completeResponse) {
            complete.set(completeResponse);
        }

        @Override
        public void onError(Throwable throwable) {
            error.set(throwable);
        }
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
        AtomicReference<String> forwardedInput = new AtomicReference<>();
        ChatModel delegate = LangchainTestSupport.model(messages -> {
            forwardedInput.set(((UserMessage) messages.get(0)).singleText());
            return ChatResponse.builder()
                    .aiMessage(AiMessage.from("Contact <EMAIL_1> and <PHONE_2>"))
                    .build();
        });
        GuardrailChatModelFilter filter = new GuardrailChatModelFilter(
                delegate, pipeline, messages -> sessionContext(), Set.of(PiiEntity.EMAIL));

        ChatResponse response = filter.chat(request(UserMessage.from(
                "Email alice@example.com or call +1 555 010 1234")));

        assertThat(forwardedInput.get())
                .contains("<EMAIL_1>")
                .contains("<PHONE_2>")
                .doesNotContain("alice@example.com")
                .doesNotContain("555 010 1234");
        assertThat(seenByOutputRail.get()).isEqualTo("Contact <EMAIL_1> and <PHONE_2>");
        assertThat(response.aiMessage().text())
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
        AtomicReference<String> forwardedInput = new AtomicReference<>();
        StreamingChatModel delegate = streamingModel(
                List.of("Contact <EMAIL", "_1> and <PHONE_2>"),
                "Contact <EMAIL_1> and <PHONE_2>",
                forwardedInput);
        GuardrailStreamingChatModelFilter filter = new GuardrailStreamingChatModelFilter(
                delegate, pipeline, messages -> sessionContext(), Set.of(PiiEntity.EMAIL));
        RecordingHandler handler = new RecordingHandler();

        filter.chat(request(UserMessage.from(
                "Email alice@example.com or call +1 555 010 1234")), handler);

        assertThat(forwardedInput.get())
                .contains("<EMAIL_1>")
                .contains("<PHONE_2>")
                .doesNotContain("alice@example.com")
                .doesNotContain("555 010 1234");
        assertThat(seenByOutputRail.get()).isEqualTo("Contact <EMAIL_1> and <PHONE_2>");
        assertThat(handler.complete.get().aiMessage().text())
                .isEqualTo("Contact alice@example.com and <PHONE_2>")
                .doesNotContain("555 010 1234");
        assertThat(String.join("", handler.partials))
                .isEqualTo("Contact alice@example.com and <PHONE_2>");
        assertThat(handler.error.get()).isNull();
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
        ChatModel delegate = LangchainTestSupport.model(messages ->
                ChatResponse.builder().aiMessage(AiMessage.from("Contact <EMAIL_1>")).build());
        GuardrailChatModelFilter filter = new GuardrailChatModelFilter(
                delegate, pipeline, messages -> sessionContext());

        ChatResponse response = filter.chat(request(UserMessage.from("Email alice@example.com")));

        assertThat(response.aiMessage().text())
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
        StreamingChatModel delegate = streamingModel(
                List.of("Contact <EMAIL_1>"), "Contact <EMAIL_1>", null);
        GuardrailStreamingChatModelFilter filter = new GuardrailStreamingChatModelFilter(
                delegate, pipeline, messages -> sessionContext());
        RecordingHandler handler = new RecordingHandler();

        filter.chat(request(UserMessage.from("Email alice@example.com")), handler);

        assertThat(handler.complete.get().aiMessage().text())
                .isEqualTo("Contact <EMAIL_1>")
                .doesNotContain("alice@example.com");
        assertThat(String.join("", handler.partials)).isEqualTo("Contact <EMAIL_1>");
    }

    @Test
    @DisplayName("blocking: output block prevents re-identification of model response")
    void blockingOutputBlockPreventsReidentification() {
        ReversiblePiiMasker masker = ReversiblePiiMasker.builder()
                .entities(PiiEntity.EMAIL)
                .build();
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputRail(masker)
                .addOutputRail(tokenBlocker())
                .blockedResponse("Blocked safely")
                .build();
        ChatModel delegate = LangchainTestSupport.model(messages ->
                ChatResponse.builder().aiMessage(AiMessage.from("Contact <EMAIL_1>")).build());
        GuardrailChatModelFilter filter = new GuardrailChatModelFilter(
                delegate, pipeline, messages -> sessionContext(), Set.of(PiiEntity.EMAIL));

        ChatResponse response = filter.chat(request(UserMessage.from("Email alice@example.com")));

        assertThat(response.aiMessage().text())
                .isEqualTo("Blocked safely")
                .doesNotContain("alice@example.com");
    }

    @Test
    @DisplayName("streaming: output block prevents re-identification and emits no partial PII")
    void streamingOutputBlockPreventsReidentification() {
        ReversiblePiiMasker masker = ReversiblePiiMasker.builder()
                .entities(PiiEntity.EMAIL)
                .build();
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputRail(masker)
                .addOutputRail(tokenBlocker())
                .blockedResponse("Blocked safely")
                .build();
        StreamingChatModel delegate = streamingModel(
                List.of("Contact <EMAIL_1>"), "Contact <EMAIL_1>", null);
        GuardrailStreamingChatModelFilter filter = new GuardrailStreamingChatModelFilter(
                delegate, pipeline, messages -> sessionContext(), Set.of(PiiEntity.EMAIL));
        RecordingHandler handler = new RecordingHandler();

        filter.chat(request(UserMessage.from("Email alice@example.com")), handler);

        assertThat(handler.complete.get().aiMessage().text())
                .isEqualTo("Blocked safely")
                .doesNotContain("alice@example.com");
        assertThat(handler.partials).isEmpty();
        assertThat(handler.error.get()).isNull();
    }

    @Test
    @DisplayName("blocking: monitor-mode reversible masker without sessionId does not block or modify")
    void blockingMonitorReversibleMaskerWithoutSessionDoesNotBlock() {
        ReversiblePiiMasker masker = ReversiblePiiMasker.builder()
                .entities(PiiEntity.EMAIL)
                .build();
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputRail(masker, RailMode.MONITOR)
                .blockedResponse("Blocked safely")
                .build();
        AtomicReference<String> forwardedInput = new AtomicReference<>();
        ChatModel delegate = LangchainTestSupport.model(messages -> {
            forwardedInput.set(((UserMessage) messages.get(0)).singleText());
            return ChatResponse.builder()
                    .aiMessage(AiMessage.from("Contact alice@example.com"))
                    .build();
        });
        GuardrailChatModelFilter filter = new GuardrailChatModelFilter(
                delegate, pipeline, messages -> RailContext.empty(), Set.of(PiiEntity.EMAIL));

        ChatResponse response = filter.chat(request(UserMessage.from("Email alice@example.com")));

        assertThat(forwardedInput.get()).isEqualTo("Email alice@example.com");
        assertThat(response.aiMessage().text()).isEqualTo("Contact alice@example.com");
    }

    @Test
    @DisplayName("blocking: missing or blank sessionId blocks before the model is called")
    void blockingMissingOrBlankSessionBlocksBeforeDelegate() {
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
            AtomicBoolean invoked = new AtomicBoolean();
            ChatModel delegate = LangchainTestSupport.model(messages -> {
                invoked.set(true);
                return ChatResponse.builder().aiMessage(AiMessage.from("never")).build();
            });
            GuardrailChatModelFilter filter = new GuardrailChatModelFilter(
                    delegate, pipeline, messages -> invalid, Set.of(PiiEntity.EMAIL));

            ChatResponse response = filter.chat(request(UserMessage.from("Email alice@example.com")));

            assertThat(response.aiMessage().text())
                    .isEqualTo("Blocked safely")
                    .doesNotContain("alice@example.com");
            assertThat(invoked).isFalse();
        }
    }

    @Test
    @DisplayName("streaming: missing or blank sessionId blocks before the model is called")
    void streamingMissingOrBlankSessionBlocksBeforeDelegate() {
        ReversiblePiiMasker masker = ReversiblePiiMasker.builder()
                .entities(PiiEntity.EMAIL)
                .build();
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputRail(masker)
                .blockedResponse("Blocked safely")
                .build();
        RailContext blank = RailContext.builder().sessionId("   ").userId("user-1").build();
        AtomicBoolean invoked = new AtomicBoolean();
        StreamingChatModel delegate = new StreamingChatModel() {
            @Override
            public void chat(ChatRequest request, StreamingChatResponseHandler handler) {
                invoked.set(true);
                handler.onCompleteResponse(ChatResponse.builder()
                        .aiMessage(AiMessage.from("never")).build());
            }
        };
        GuardrailStreamingChatModelFilter filter = new GuardrailStreamingChatModelFilter(
                delegate, pipeline, messages -> blank, Set.of(PiiEntity.EMAIL));
        RecordingHandler handler = new RecordingHandler();

        filter.chat(request(UserMessage.from("Email alice@example.com")), handler);

        assertThat(handler.complete.get().aiMessage().text())
                .isEqualTo("Blocked safely")
                .doesNotContain("alice@example.com");
        assertThat(handler.partials).isEmpty();
        assertThat(invoked).isFalse();
    }

    @Test
    @DisplayName("secret entities are rejected in the automatic re-identification allow-list")
    void secretEntitiesAreRejectedInAllowList() {
        ReversiblePiiMasker masker = ReversiblePiiMasker.builder()
                .entities(PiiEntity.EMAIL, PiiEntity.SECRET_ASSIGNMENT)
                .build();
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputRail(masker)
                .build();
        ChatModel blockingDelegate = LangchainTestSupport.model(messages ->
                ChatResponse.builder().aiMessage(AiMessage.from("never")).build());
        StreamingChatModel streamingDelegate = streamingModel(
                List.of("never"), "never", null);
        for (PiiEntity secret : List.of(PiiEntity.API_KEY, PiiEntity.JWT,
                PiiEntity.PRIVATE_KEY, PiiEntity.SECRET_ASSIGNMENT)) {
            assertThatThrownBy(() -> new GuardrailChatModelFilter(
                    blockingDelegate, pipeline, messages -> sessionContext(), Set.of(secret)))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("never restores secret entities")
                    .hasMessageContaining(secret.name());
            assertThatThrownBy(() -> new GuardrailStreamingChatModelFilter(
                    streamingDelegate, pipeline, messages -> sessionContext(), Set.of(secret)))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("never restores secret entities")
                    .hasMessageContaining(secret.name());
        }
    }

    @Test
    @DisplayName("blocking: secret tokens are never restored even when another entity is allowed")
    void blockingSecretTokensAreNeverRestored() {
        ReversiblePiiMasker masker = ReversiblePiiMasker.builder()
                .entities(PiiEntity.EMAIL, PiiEntity.SECRET_ASSIGNMENT)
                .build();
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputRail(masker)
                .blockedResponse("Blocked safely")
                .build();
        AtomicReference<String> forwardedInput = new AtomicReference<>();
        ChatModel delegate = LangchainTestSupport.model(messages -> {
            forwardedInput.set(((UserMessage) messages.get(0)).singleText());
            return ChatResponse.builder()
                    .aiMessage(AiMessage.from(forwardedInput.get()))
                    .build();
        });
        GuardrailChatModelFilter filter = new GuardrailChatModelFilter(
                delegate, pipeline, messages -> sessionContext(), Set.of(PiiEntity.EMAIL));

        ChatResponse response = filter.chat(request(UserMessage.from(
                "password: hunter2-secret")));

        assertThat(forwardedInput.get())
                .doesNotContain("hunter2-secret")
                .contains("<SECRET_ASSIGNMENT_");
        assertThat(response.aiMessage().text())
                .contains("<SECRET_ASSIGNMENT_")
                .doesNotContain("hunter2-secret");
    }

    @Test
    @DisplayName("streaming: secret tokens are never restored even when another entity is allowed")
    void streamingSecretTokensAreNeverRestored() {
        ReversiblePiiMasker masker = ReversiblePiiMasker.builder()
                .entities(PiiEntity.EMAIL, PiiEntity.SECRET_ASSIGNMENT)
                .build();
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputRail(masker)
                .blockedResponse("Blocked safely")
                .build();
        AtomicReference<String> forwardedInput = new AtomicReference<>();
        StreamingChatModel delegate = new StreamingChatModel() {
            @Override
            public void chat(ChatRequest request, StreamingChatResponseHandler handler) {
                String text = ((UserMessage) request.messages().get(0)).singleText();
                forwardedInput.set(text);
                handler.onPartialResponse(text);
                handler.onCompleteResponse(ChatResponse.builder()
                        .aiMessage(AiMessage.from(text)).build());
            }
        };
        GuardrailStreamingChatModelFilter filter = new GuardrailStreamingChatModelFilter(
                delegate, pipeline, messages -> sessionContext(), Set.of(PiiEntity.EMAIL));
        RecordingHandler handler = new RecordingHandler();

        filter.chat(request(UserMessage.from("password: hunter2-secret")), handler);

        assertThat(forwardedInput.get())
                .doesNotContain("hunter2-secret")
                .contains("<SECRET_ASSIGNMENT_");
        assertThat(handler.complete.get().aiMessage().text())
                .contains("<SECRET_ASSIGNMENT_")
                .doesNotContain("hunter2-secret");
        assertThat(String.join("", handler.partials))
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
        ToolExecutionRequest call = ToolExecutionRequest.builder()
                .id("call-1")
                .name("lookup")
                .arguments("{\"email\":\"<EMAIL_1>\"}")
                .build();
        ChatModel delegate = LangchainTestSupport.model(messages -> ChatResponse.builder()
                .aiMessage(AiMessage.from("", List.of(call)))
                .build());
        GuardrailChatModelFilter filter = new GuardrailChatModelFilter(
                delegate, pipeline, messages -> sessionContext(), Set.of(PiiEntity.EMAIL));

        ChatResponse response = filter.chat(request(UserMessage.from("Email alice@example.com")));

        assertThat(seenByOutputRail.get()).contains("<EMAIL_1>").doesNotContain("alice@example.com");
        assertThat(response.aiMessage().toolExecutionRequests())
                .singleElement()
                .satisfies(execution -> assertThat(execution.arguments())
                        .contains("alice@example.com")
                        .doesNotContain("<EMAIL_1>"));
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
            AtomicReference<String> forwardedInput = new AtomicReference<>();
            ChatModel delegate = LangchainTestSupport.model(messages -> {
                String text = ((UserMessage) messages.get(0)).singleText();
                forwardedInput.set(text);
                return ChatResponse.builder().aiMessage(AiMessage.from(text)).build();
            });
            GuardrailChatModelFilter blockingFilter = new GuardrailChatModelFilter(
                    delegate, pipeline, messages -> sessionContext(), Set.of(PiiEntity.EMAIL));
            blockingFilter.chat(request(UserMessage.from("password: hunter2-secret")));
            blockingFilter.chat(request(UserMessage.from("Email alice@example.com")));

            StreamingChatModel streamingDelegate = new StreamingChatModel() {
                @Override
                public void chat(ChatRequest request, StreamingChatResponseHandler handler) {
                    String text = ((UserMessage) request.messages().get(0)).singleText();
                    forwardedInput.set(text);
                    handler.onPartialResponse(text);
                    handler.onCompleteResponse(ChatResponse.builder()
                            .aiMessage(AiMessage.from(text)).build());
                }
            };
            GuardrailStreamingChatModelFilter streamingFilter =
                    new GuardrailStreamingChatModelFilter(
                            streamingDelegate, pipeline, messages -> sessionContext(),
                            Set.of(PiiEntity.EMAIL));
            RecordingHandler handler = new RecordingHandler();
            streamingFilter.chat(request(UserMessage.from("password: hunter2-secret")), handler);
            streamingFilter.chat(request(UserMessage.from("Email alice@example.com")), handler);

            ChatModel blockedDelegate = LangchainTestSupport.model(messages ->
                    ChatResponse.builder().aiMessage(AiMessage.from("never")).build());
            assertThatThrownBy(() -> new GuardrailChatModelFilter(
                    blockedDelegate, pipeline, messages -> RailContext.empty(), false,
                    OnBlock.THROW, Set.of(PiiEntity.EMAIL))
                    .chat(request(UserMessage.from("Email alice@example.com"))))
                    .isInstanceOf(BlockedRequestException.class)
                    .hasMessageNotContaining("alice@example.com")
                    .hasMessageNotContaining("hunter2-secret");

            assertThat(appender.list)
                    .allSatisfy(event -> assertThat(event.getFormattedMessage())
                            .doesNotContain("alice@example.com")
                            .doesNotContain("hunter2-secret"));
            assertThat(metrics.getSnapshot().toString())
                    .doesNotContain("alice@example.com")
                    .doesNotContain("hunter2-secret");
            assertThat(forwardedInput.get())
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
