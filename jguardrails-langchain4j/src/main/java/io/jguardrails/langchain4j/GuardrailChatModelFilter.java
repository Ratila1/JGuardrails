package io.jguardrails.langchain4j;

import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import io.jguardrails.core.OnBlock;
import io.jguardrails.core.RailContext;
import io.jguardrails.detectors.input.pii.PiiEntity;
import io.jguardrails.pipeline.GuardrailPipeline;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

/**
 * A LangChain4j 1.x {@link ChatModel} wrapper that applies guardrail rails to all
 * {@code chat(...)} calls.
 *
 * <p>Messages from the last {@link dev.langchain4j.data.message.UserMessage} onward are the
 * current turn and are guarded in full: any BLOCK/REVIEW stops the call with a safe response,
 * MODIFY rewrites the affected parts. Earlier messages are history: BLOCK/REVIEW replaces only
 * the offending text or tool result with {@code [removed by guardrails]} and blocked historical
 * tool-call arguments become {@code {}}. History is never deleted and tool-call/tool-result ids
 * and pairs are preserved, so an old blocked message cannot break later turns. Historical
 * multimodal user messages are inspected using only actual text content, applying both combined
 * and per-part checks. System messages are skipped by default; enable
 * {@code guardSystemMessages} when the system prompt embeds untrusted text (RAG, user profile).
 * If there is no user message, all messages are treated as the current turn. All response text
 * and output tool-call arguments are guarded before being returned.</p>
 *
 * <p>The same message preparation and output guarding logic is shared with
 * {@link GuardrailStreamingChatModelFilter} through package-private
 * {@link GuardrailChatSupport}.</p>
 */
public class GuardrailChatModelFilter implements ChatModel {

    private static final Logger log = LoggerFactory.getLogger(GuardrailChatModelFilter.class);

    private final ChatModel delegate;
    private final GuardrailChatSupport support;

    /** Wraps a base {@link ChatModel} with guardrail protection. */
    public GuardrailChatModelFilter(ChatModel delegate, GuardrailPipeline pipeline) {
        this(delegate, pipeline, null, false, OnBlock.RESPOND);
    }

    /** Wraps a model with an application-supplied context factory. */
    public GuardrailChatModelFilter(ChatModel delegate, GuardrailPipeline pipeline,
                                    Function<List<ChatMessage>, RailContext> contextFactory) {
        this(delegate, pipeline, contextFactory, false, OnBlock.RESPOND);
    }

    /** Wraps a model with an option to guard system messages and prompt content. */
    public GuardrailChatModelFilter(ChatModel delegate, GuardrailPipeline pipeline,
                                    boolean guardSystemMessages) {
        this(delegate, pipeline, null, guardSystemMessages, OnBlock.RESPOND);
    }

    /** Wraps a model with the given on-block behaviour. */
    public GuardrailChatModelFilter(ChatModel delegate, GuardrailPipeline pipeline,
                                    OnBlock onBlock) {
        this(delegate, pipeline, null, false, onBlock);
    }

    /** Wraps a model with a context factory and system-message guarding option. */
    public GuardrailChatModelFilter(ChatModel delegate, GuardrailPipeline pipeline,
                                    Function<List<ChatMessage>, RailContext> contextFactory,
                                    boolean guardSystemMessages) {
        this(delegate, pipeline, contextFactory, guardSystemMessages, OnBlock.RESPOND);
    }

    /**
     * Wraps a model with a context factory and an explicit allow-list of entity types that may
     * be restored in responses after output rails.
     */
    public GuardrailChatModelFilter(ChatModel delegate, GuardrailPipeline pipeline,
                                    Function<List<ChatMessage>, RailContext> contextFactory,
                                    Set<PiiEntity> reidentifyEntities) {
        this(delegate, pipeline, contextFactory, false, OnBlock.RESPOND, reidentifyEntities);
    }

    /** Wraps a model with context factory, system-message guard and on-block options. */
    public GuardrailChatModelFilter(ChatModel delegate, GuardrailPipeline pipeline,
                                    Function<List<ChatMessage>, RailContext> contextFactory,
                                    boolean guardSystemMessages, OnBlock onBlock) {
        this(delegate, pipeline, contextFactory, guardSystemMessages, onBlock, Set.of());
    }

    /**
     * Wraps a model with context factory, system-message guard, on-block and
     * re-identification allow-list options.
     */
    public GuardrailChatModelFilter(ChatModel delegate, GuardrailPipeline pipeline,
                                    Function<List<ChatMessage>, RailContext> contextFactory,
                                    boolean guardSystemMessages, OnBlock onBlock,
                                    Set<PiiEntity> reidentifyEntities) {
        this.delegate = Objects.requireNonNull(delegate, "delegate must not be null");
        this.support = new GuardrailChatSupport(
                pipeline, contextFactory, guardSystemMessages, onBlock, reidentifyEntities);
    }

    @Override
    public ChatResponse chat(ChatRequest chatRequest) {
        GuardrailChatSupport.PreparedRequest prepared = support.prepare(chatRequest);
        if (prepared.stopped()) {
            log.info("GuardrailChatModelFilter: input message stopped — returning safe response");
            return prepared.stoppedResponse();
        }
        ChatResponse llmResponse = delegate.chat(prepared.request());
        GuardrailChatSupport.OutputGuard output = support.guardOutput(
                llmResponse, prepared.originalUserInput(), prepared.context());
        if (output.stopped()) {
            log.info("GuardrailChatModelFilter: output stopped — returning safe response");
        }
        return output.response();
    }
}
