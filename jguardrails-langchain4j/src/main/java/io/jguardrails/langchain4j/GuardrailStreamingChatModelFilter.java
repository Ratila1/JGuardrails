package io.jguardrails.langchain4j;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.model.StreamingResponseHandler;
import dev.langchain4j.model.chat.StreamingChatLanguageModel;
import io.jguardrails.core.GuardrailException;
import io.jguardrails.pipeline.GuardrailPipeline;

import java.util.List;
import java.util.Objects;

/**
 * Explicit streaming guardrail refusal for LangChain4j (M8).
 *
 * <p>A streaming token sequence can only be output-guarded after buffering, which removes the
 * streaming property. This wrapper fails closed before the delegate model is called so streaming
 * cannot silently bypass {@link GuardrailChatModelFilter}.</p>
 */
public class GuardrailStreamingChatModelFilter implements StreamingChatLanguageModel {

    private final StreamingChatLanguageModel delegate;
    private final GuardrailPipeline pipeline;

    /**
     * Creates a refusing streaming wrapper.
     *
     * @param delegate underlying streaming model (never invoked)
     * @param pipeline configured guardrail pipeline
     */
    public GuardrailStreamingChatModelFilter(StreamingChatLanguageModel delegate,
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
    public StreamingChatLanguageModel delegate() {
        return delegate;
    }

    /** @return configured guardrail pipeline */
    public GuardrailPipeline pipeline() {
        return pipeline;
    }

    @Override
    public void generate(List<ChatMessage> messages,
                         StreamingResponseHandler<AiMessage> handler) {
        throw new GuardrailException(
                "Streaming is not supported while guardrails are active; "
                        + "use GuardrailChatModelFilter.generate(...) instead");
    }

    private static final class RefusingDelegate implements StreamingChatLanguageModel {
        @Override
        public void generate(List<ChatMessage> messages,
                             StreamingResponseHandler<AiMessage> handler) {
            throw new GuardrailException("Streaming delegate must not be invoked");
        }
    }
}
