package io.jguardrails.langchain4j;

import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.TextContent;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.chat.response.PartialResponse;
import dev.langchain4j.model.chat.response.PartialResponseContext;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;
import io.jguardrails.core.GuardrailException;
import io.jguardrails.core.RailContext;
import io.jguardrails.pipeline.GuardrailPipeline;
import io.jguardrails.pipeline.PipelineExecutionResult;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Buffered streaming guardrail wrapper for LangChain4j 1.x.
 *
 * <p>Partial response tokens are accumulated internally and never forwarded before the complete
 * response is validated. On completion the whole response and output tool-call arguments are
 * passed through the guardrail pipeline once; only the guarded response is emitted downstream
 * (as one guarded partial response followed by the complete response). A blocked response emits
 * no partial tokens. Provider errors are forwarded unchanged. The buffer is bounded to
 * {@value #DEFAULT_MAX_CHARS} characters; exceeding the limit fails closed with the configured
 * blocked response.</p>
 */
public class GuardrailStreamingChatModelFilter implements StreamingChatModel {

    /** Default maximum buffered response characters. */
    public static final int DEFAULT_MAX_CHARS = 100_000;

    private final StreamingChatModel delegate;
    private final GuardrailPipeline pipeline;
    private final int maxChars;

    /** Creates a buffered streaming wrapper. */
    public GuardrailStreamingChatModelFilter(StreamingChatModel delegate,
                                             GuardrailPipeline pipeline) {
        this(delegate, pipeline, DEFAULT_MAX_CHARS);
    }

    /** Creates a buffered streaming wrapper with an explicit buffer limit. */
    public GuardrailStreamingChatModelFilter(StreamingChatModel delegate,
                                             GuardrailPipeline pipeline, int maxChars) {
        this.delegate = Objects.requireNonNull(delegate, "delegate must not be null");
        this.pipeline = Objects.requireNonNull(pipeline, "pipeline must not be null");
        if (maxChars <= 0) {
            throw new IllegalArgumentException("maxChars must be positive");
        }
        this.maxChars = maxChars;
    }

    /** Creates a wrapper without a delegate; every streaming call fails on delegate invocation. */
    public GuardrailStreamingChatModelFilter(GuardrailPipeline pipeline) {
        this(new RefusingDelegate(), pipeline);
    }

    /** @return underlying delegate */
    public StreamingChatModel delegate() {
        return delegate;
    }

    /** @return configured guardrail pipeline */
    public GuardrailPipeline pipeline() {
        return pipeline;
    }

    @Override
    public void chat(ChatRequest request, StreamingChatResponseHandler handler) {
        Objects.requireNonNull(request, "request must not be null");
        Objects.requireNonNull(handler, "handler must not be null");
        RailContext context = RailContext.empty();
        LastUser lastUser = lastUser(request.messages());
        String originalUserInput = lastUser == null ? "" : userText(lastUser.message());
        ChatRequest guardedRequest = request;
        if (lastUser != null && !originalUserInput.isEmpty()) {
            PipelineExecutionResult inputResult =
                    pipeline.processInput(originalUserInput, context);
            if (inputResult.isStopped()) {
                handler.onCompleteResponse(safeResponse(inputResult.getText()));
                return;
            }
            if (!Objects.equals(originalUserInput, inputResult.getText())) {
                if (!lastUser.message().hasSingleText()) {
                    handler.onCompleteResponse(safeResponse(pipeline.blockedResponse(context)));
                    return;
                }
                List<ChatMessage> updated = new ArrayList<>(request.messages());
                UserMessage replacement = lastUser.message().toBuilder()
                        .contents(List.of(TextContent.from(inputResult.getText())))
                        .build();
                updated.set(lastUser.index(), replacement);
                guardedRequest = request.toBuilder().messages(List.copyOf(updated)).build();
            }
        }
        delegate.chat(guardedRequest,
                new BufferingHandler(handler, originalUserInput, context));
    }

    @Override
    public void doChat(ChatRequest request, StreamingChatResponseHandler handler) {
        chat(request, handler);
    }

    private static LastUser lastUser(List<ChatMessage> messages) {
        for (int i = messages.size() - 1; i >= 0; i--) {
            if (messages.get(i) instanceof UserMessage user) {
                return new LastUser(i, user);
            }
        }
        return null;
    }

    private static String userText(UserMessage user) {
        if (user.hasSingleText()) {
            return user.singleText() == null ? "" : user.singleText();
        }
        StringBuilder text = new StringBuilder();
        for (dev.langchain4j.data.message.Content content : user.contents()) {
            if (content instanceof TextContent textContent && textContent.text() != null) {
                if (text.length() > 0) {
                    text.append('\n');
                }
                text.append(textContent.text());
            }
        }
        return text.toString();
    }

    private static ChatResponse safeResponse(String text) {
        return ChatResponse.builder().aiMessage(AiMessage.from(text)).build();
    }

    private static AiMessage guardedMessage(String text, List<ToolExecutionRequest> calls) {
        if (calls == null || calls.isEmpty()) {
            return AiMessage.from(text == null ? "" : text);
        }
        if (text == null) {
            return new AiMessage(calls);
        }
        return new AiMessage(text, calls);
    }

    private final class BufferingHandler implements StreamingChatResponseHandler {
        private final StreamingChatResponseHandler downstream;
        private final String originalUserInput;
        private final RailContext context;
        private final StringBuilder partialText = new StringBuilder();
        private boolean terminated;

        private BufferingHandler(StreamingChatResponseHandler downstream,
                                 String originalUserInput, RailContext context) {
            this.downstream = downstream;
            this.originalUserInput = originalUserInput;
            this.context = context;
        }

        @Override
        public void onPartialResponse(String partialResponse) {
            if (terminated || partialResponse == null) {
                return;
            }
            if (partialText.length() + partialResponse.length() > maxChars) {
                terminated = true;
                downstream.onCompleteResponse(
                        safeResponse(pipeline.blockedResponse(context)));
                return;
            }
            partialText.append(partialResponse);
        }

        @Override
        public void onPartialResponse(PartialResponse partialResponse,
                                      PartialResponseContext partialResponseContext) {
            onPartialResponse(partialResponse == null ? null : partialResponse.text());
        }

        @Override
        public void onCompleteResponse(ChatResponse completeResponse) {
            if (terminated) {
                return;
            }
            terminated = true;
            if (completeResponse == null) {
                downstream.onError(new GuardrailException("Streaming model returned no response"));
                return;
            }
            String completeText = completeResponse.aiMessage() == null
                    || completeResponse.aiMessage().text() == null
                    ? "" : completeResponse.aiMessage().text();
            String accumulated = partialText.toString();
            if (!accumulated.isEmpty() && !accumulated.equals(completeText)) {
                PipelineExecutionResult accumulatedResult =
                        pipeline.processOutput(accumulated, originalUserInput, context);
                if (accumulatedResult.isStopped()) {
                    downstream.onCompleteResponse(blockedResponse(completeResponse,
                            accumulatedResult.getText()));
                    return;
                }
            }
            String candidate = completeText.isEmpty() ? accumulated : completeText;
            PipelineExecutionResult outputResult =
                    pipeline.processOutput(candidate, originalUserInput, context);
            if (outputResult.isStopped()) {
                downstream.onCompleteResponse(blockedResponse(completeResponse,
                        outputResult.getText()));
                return;
            }
            String guardedText = outputResult.getText();
            List<ToolExecutionRequest> originalCalls = completeResponse.aiMessage() == null
                    || completeResponse.aiMessage().toolExecutionRequests() == null
                    ? List.of() : completeResponse.aiMessage().toolExecutionRequests();
            List<ToolExecutionRequest> updatedCalls = new ArrayList<>(originalCalls.size());
            boolean callsModified = false;
            for (ToolExecutionRequest call : originalCalls) {
                if (call.arguments() == null || call.arguments().isEmpty()) {
                    updatedCalls.add(call);
                    continue;
                }
                PipelineExecutionResult argsResult =
                        pipeline.processOutput(call.arguments(), originalUserInput, context);
                if (argsResult.isStopped()) {
                    downstream.onCompleteResponse(blockedResponse(completeResponse,
                            argsResult.getText()));
                    return;
                }
                if (!call.arguments().equals(argsResult.getText())) {
                    updatedCalls.add(ToolExecutionRequest.builder()
                            .id(call.id())
                            .name(call.name())
                            .arguments(argsResult.getText())
                            .build());
                    callsModified = true;
                } else {
                    updatedCalls.add(call);
                }
            }
            ChatResponse guarded = completeResponse.toBuilder()
                    .aiMessage(guardedMessage(guardedText,
                            callsModified ? updatedCalls : originalCalls))
                    .build();
            if (guardedText != null && !guardedText.isEmpty()) {
                downstream.onPartialResponse(guardedText);
            }
            downstream.onCompleteResponse(guarded);
        }

        private ChatResponse blockedResponse(ChatResponse complete, String text) {
            return complete.toBuilder().aiMessage(AiMessage.from(text)).build();
        }

        @Override
        public void onError(Throwable throwable) {
            if (terminated) {
                return;
            }
            terminated = true;
            downstream.onError(throwable);
        }
    }

    private record LastUser(int index, UserMessage message) {
    }

    private static final class RefusingDelegate implements StreamingChatModel {
        @Override
        public void chat(ChatRequest request, StreamingChatResponseHandler handler) {
            throw new GuardrailException("Streaming delegate must not be invoked");
        }

        @Override
        public void doChat(ChatRequest request, StreamingChatResponseHandler handler) {
            throw new GuardrailException("Streaming delegate must not be invoked");
        }
    }
}
