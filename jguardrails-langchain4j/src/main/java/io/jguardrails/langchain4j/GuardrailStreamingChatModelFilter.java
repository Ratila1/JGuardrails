package io.jguardrails.langchain4j;

import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.chat.response.PartialResponse;
import dev.langchain4j.model.chat.response.PartialResponseContext;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;
import io.jguardrails.core.BlockedRequestException;
import io.jguardrails.core.GuardrailException;
import io.jguardrails.core.OnBlock;
import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailResult;
import io.jguardrails.detectors.input.pii.PiiEntity;
import io.jguardrails.pipeline.GuardrailPipeline;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

/**
 * Buffered streaming guardrail wrapper for LangChain4j 1.x.
 *
 * <p>Uses the same shared message/turn preparation and output guarding logic as
 * {@link GuardrailChatModelFilter} ({@link GuardrailChatSupport}): current-turn blocks stop the
 * model call, history attacks are replaced, PII is masked, and tool-call/result pairs are
 * preserved before the delegate is invoked. Partial response tokens are accumulated internally
 * and never forwarded before the complete response is validated. A blocked response emits no
 * partial tokens; provider errors are forwarded unchanged. Exceptions thrown while guarding or
 * handling partial/complete responses are delivered to downstream {@code onError} exactly once.
 * The buffer is bounded to {@value #DEFAULT_MAX_CHARS} characters and fails closed on overflow.</p>
 */
public class GuardrailStreamingChatModelFilter implements StreamingChatModel {

    /** Default maximum buffered response characters. */
    public static final int DEFAULT_MAX_CHARS = 100_000;

    private final StreamingChatModel delegate;
    private final GuardrailPipeline pipeline;
    private final GuardrailChatSupport support;
    private final int maxChars;

    /** Creates a buffered streaming wrapper. */
    public GuardrailStreamingChatModelFilter(StreamingChatModel delegate,
                                             GuardrailPipeline pipeline) {
        this(delegate, pipeline, DEFAULT_MAX_CHARS, OnBlock.RESPOND);
    }

    /** Creates a buffered streaming wrapper with the given on-block behaviour. */
    public GuardrailStreamingChatModelFilter(StreamingChatModel delegate,
                                             GuardrailPipeline pipeline, OnBlock onBlock) {
        this(delegate, pipeline, DEFAULT_MAX_CHARS, onBlock);
    }

    /** Creates a buffered streaming wrapper with an explicit buffer limit. */
    public GuardrailStreamingChatModelFilter(StreamingChatModel delegate,
                                             GuardrailPipeline pipeline, int maxChars) {
        this(delegate, pipeline, maxChars, OnBlock.RESPOND);
    }

    /** Creates a buffered streaming wrapper with an explicit buffer limit and on-block option. */
    public GuardrailStreamingChatModelFilter(StreamingChatModel delegate,
                                             GuardrailPipeline pipeline, int maxChars,
                                             OnBlock onBlock) {
        this(delegate, pipeline, null, false, maxChars, onBlock);
    }

    /** Creates a buffered streaming wrapper with a context factory. */
    public GuardrailStreamingChatModelFilter(StreamingChatModel delegate,
                                             GuardrailPipeline pipeline,
                                             Function<List<dev.langchain4j.data.message.ChatMessage>, RailContext> contextFactory) {
        this(delegate, pipeline, contextFactory, false, DEFAULT_MAX_CHARS, OnBlock.RESPOND);
    }

    /**
     * Creates a buffered streaming wrapper with a context factory and an explicit allow-list of
     * entity types that may be restored in responses after output rails.
     */
    public GuardrailStreamingChatModelFilter(StreamingChatModel delegate,
                                             GuardrailPipeline pipeline,
                                             Function<List<dev.langchain4j.data.message.ChatMessage>, RailContext> contextFactory,
                                             Set<PiiEntity> reidentifyEntities) {
        this(delegate, pipeline, contextFactory, false, DEFAULT_MAX_CHARS, OnBlock.RESPOND,
                reidentifyEntities);
    }

    /** Creates a buffered streaming wrapper with context factory, system guard, limit and option. */
    public GuardrailStreamingChatModelFilter(StreamingChatModel delegate,
                                             GuardrailPipeline pipeline,
                                             Function<List<dev.langchain4j.data.message.ChatMessage>, RailContext> contextFactory,
                                             boolean guardSystemMessages, int maxChars,
                                             OnBlock onBlock) {
        this(delegate, pipeline, contextFactory, guardSystemMessages, maxChars, onBlock,
                Set.of());
    }

    /**
     * Creates a buffered streaming wrapper with context factory, system guard, limit, on-block
     * and re-identification allow-list options.
     */
    public GuardrailStreamingChatModelFilter(StreamingChatModel delegate,
                                             GuardrailPipeline pipeline,
                                             Function<List<dev.langchain4j.data.message.ChatMessage>, RailContext> contextFactory,
                                             boolean guardSystemMessages, int maxChars,
                                             OnBlock onBlock,
                                             Set<PiiEntity> reidentifyEntities) {
        this.delegate = Objects.requireNonNull(delegate, "delegate must not be null");
        this.pipeline = Objects.requireNonNull(pipeline, "pipeline must not be null");
        this.support = new GuardrailChatSupport(
                pipeline, contextFactory, guardSystemMessages, onBlock, reidentifyEntities);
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
        GuardrailChatSupport.PreparedRequest prepared = support.prepare(request);
        if (prepared.stopped()) {
            handler.onCompleteResponse(prepared.stoppedResponse());
            return;
        }
        delegate.chat(prepared.request(),
                new BufferingHandler(handler, prepared.originalUserInput(), prepared.context()));
    }

    @Override
    public void doChat(ChatRequest request, StreamingChatResponseHandler handler) {
        chat(request, handler);
    }

    private final class BufferingHandler implements StreamingChatResponseHandler {
        private final StreamingChatResponseHandler downstream;
        private final String originalUserInput;
        private final RailContext context;
        private final StringBuilder partialText = new StringBuilder();
        private boolean terminated;
        private boolean errorReported;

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
            try {
                if (partialText.length() + partialResponse.length() > maxChars) {
                    terminated = true;
                    if (support.onBlock() == OnBlock.THROW) {
                        throw new BlockedRequestException(RailResult.block(
                                "guardrails", "Buffered response exceeded max chars"));
                    }
                    downstream.onCompleteResponse(GuardrailChatSupport.safeResponse(
                            pipeline.blockedResponse(context)));
                    return;
                }
                partialText.append(partialResponse);
            } catch (Exception e) {
                terminated = true;
                reportError(e);
            }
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
            try {
                if (completeResponse == null) {
                    reportError(new GuardrailException("Streaming model returned no response"));
                    return;
                }
                String completeText = completeResponse.aiMessage() == null
                        || completeResponse.aiMessage().text() == null
                        ? "" : completeResponse.aiMessage().text();
                String accumulated = partialText.toString();
                if (!accumulated.isEmpty() && !accumulated.equals(completeText)) {
                    ChatResponse accumulatedResponse = completeResponse.toBuilder()
                            .aiMessage(AiMessage.from(accumulated))
                            .build();
                    GuardrailChatSupport.OutputGuard accumulatedGuard = support.guardOutput(
                            accumulatedResponse, originalUserInput, context);
                    if (accumulatedGuard.stopped()) {
                        downstream.onCompleteResponse(accumulatedGuard.response());
                        return;
                    }
                }
                ChatResponse candidate = completeResponse;
                if (completeText.isEmpty() && !accumulated.isEmpty()) {
                    AiMessage original = completeResponse.aiMessage();
                    List<ToolExecutionRequest> calls = original == null
                            || original.toolExecutionRequests() == null
                            ? List.of() : original.toolExecutionRequests();
                    candidate = completeResponse.toBuilder()
                            .aiMessage(GuardrailChatSupport.aiMessage(accumulated, calls))
                            .build();
                }
                GuardrailChatSupport.OutputGuard output =
                        support.guardOutput(candidate, originalUserInput, context);
                if (output.stopped()) {
                    downstream.onCompleteResponse(output.response());
                    return;
                }
                ChatResponse guarded = output.response();
                String guardedText = guarded.aiMessage() == null
                        || guarded.aiMessage().text() == null
                        ? "" : guarded.aiMessage().text();
                if (!guardedText.isEmpty()) {
                    downstream.onPartialResponse(guardedText);
                }
                downstream.onCompleteResponse(guarded);
            } catch (Exception e) {
                reportError(e);
            }
        }

        @Override
        public void onError(Throwable throwable) {
            if (terminated) {
                return;
            }
            terminated = true;
            reportError(throwable);
        }

        private void reportError(Throwable throwable) {
            if (errorReported) {
                return;
            }
            errorReported = true;
            downstream.onError(throwable);
        }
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
