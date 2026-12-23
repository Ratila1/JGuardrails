package io.jguardrails.langchain4j;

import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;
import io.jguardrails.core.GuardrailException;
import io.jguardrails.pipeline.GuardrailPipeline;

import java.util.Objects;

/**
 * Explicit streaming guardrail refusal for LangChain4j 1.x.
 *
 * <p>A streaming token sequence can only be output-guarded after buffering, which removes the
 * streaming property. This wrapper fails closed before the delegate model is called so streaming
 * cannot silently bypass {@link GuardrailChatModelFilter}.</p>
 */
public class GuardrailStreamingChatModelFilter implements StreamingChatModel {

    private final StreamingChatModel delegate;
    private final GuardrailPipeline pipeline;

    /**
     * Creates a refusing streaming wrapper.
     *
     * @param delegate underlying streaming model (never invoked)
     * @param pipeline configured guardrail pipeline
     */
    public GuardrailStreamingChatModelFilter(StreamingChatModel delegate,
                                             GuardrailPipeline pipeline) {
        this.delegate = Objects.requireNonNull(delegate, "delegate must not be null");
        this.pipeline = Objects.requireNonNull(pipeline, "pipeline must not be null");
    }

    /**
     * Creates a wrapper without a delegate; every streaming call is refused.
     *
     * @param pipeline configured guardrail pipeline
     */
    public GuardrailStreamingChatModelFilter(GuardrailPipeline pipeline) {
        this(new RefusingDelegate(), pipeline);
    }

    /** @return underlying delegate (never invoked) */
    public StreamingChatModel delegate() {
        return delegate;
    }

    /** @return configured guardrail pipeline */
    public GuardrailPipeline pipeline() {
        return pipeline;
    }

    @Override
    public void chat(ChatRequest request, StreamingChatResponseHandler handler) {
        throw new GuardrailException(
                "Streaming is not supported while guardrails are active; "
                        + "use GuardrailChatModelFilter.chat(...) instead");
    }

    @Override
    public void doChat(ChatRequest request, StreamingChatResponseHandler handler) {
        chat(request, handler);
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
