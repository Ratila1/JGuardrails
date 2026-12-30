package io.jguardrails.spring;

import io.jguardrails.core.OnBlock;
import io.jguardrails.core.RailContext;
import io.jguardrails.detectors.input.pii.PiiEntity;
import io.jguardrails.pipeline.GuardrailPipeline;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;

import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

/**
 * Spring AI {@link CallAdvisor} that applies guardrail rails to blocking ChatClient calls.
 *
 * <p>Messages from the last user message onward are the current turn and are guarded in full:
 * modified parts are written back to the request and any BLOCK/REVIEW stops the model call.
 * Earlier messages are history: BLOCK/REVIEW replaces only the offending text or tool response
 * with {@code [removed by guardrails]} and blocked historical tool-call arguments become
 * {@code {}}. History is never deleted and tool-call/tool-result ids and pairs are preserved,
 * so an old blocked message cannot break later turns. System messages are skipped by default;
 * enable {@code guardSystemMessages} when the system prompt embeds untrusted text (RAG,
 * user profile). If there is no user message, all messages are treated as the current turn.
 * All response generations and their tool-call arguments are guarded after the model returns.</p>
 *
 * <p>Streaming calls use {@link GuardrailStreamAroundAdvisor}: by default it buffers chunks,
 * guards the aggregated response, and emits one safe response.</p>
 *
 * <p>Spring AI 1.x/2.x API: this class implements {@code CallAdvisor} and uses
 * {@code ChatClientRequest}/{@code ChatClientResponse}.</p>
 */
public class GuardrailAdvisor implements CallAdvisor {

    private static final int DEFAULT_ORDER = 0;

    private final GuardrailAdvisorSupport support;
    private final int order;

    /** Creates a guardrail advisor with the given pipeline. */
    public GuardrailAdvisor(GuardrailPipeline pipeline) {
        this(pipeline, DEFAULT_ORDER, null, false);
    }

    /** Creates a guardrail advisor with explicit ordering. */
    public GuardrailAdvisor(GuardrailPipeline pipeline, int order) {
        this(pipeline, order, null, false);
    }

    /** Creates an advisor with an application-supplied context factory. */
    public GuardrailAdvisor(GuardrailPipeline pipeline,
                            Function<ChatClientRequest, RailContext> contextFactory) {
        this(pipeline, DEFAULT_ORDER, contextFactory, false);
    }

    /**
     * Creates an advisor with a context factory and an explicit allow-list of entity types
     * that may be restored in model responses after output rails.
     */
    public GuardrailAdvisor(GuardrailPipeline pipeline,
                            Function<ChatClientRequest, RailContext> contextFactory,
                            Set<PiiEntity> reidentifyEntities) {
        this(pipeline, DEFAULT_ORDER, contextFactory, false, OnBlock.RESPOND,
                reidentifyEntities);
    }

    /** Creates an advisor with explicit ordering and a context factory. */
    public GuardrailAdvisor(GuardrailPipeline pipeline, int order,
                            Function<ChatClientRequest, RailContext> contextFactory) {
        this(pipeline, order, contextFactory, false);
    }

    /** Creates an advisor that optionally guards system messages and prompt content. */
    public GuardrailAdvisor(GuardrailPipeline pipeline, boolean guardSystemMessages) {
        this(pipeline, DEFAULT_ORDER, null, guardSystemMessages, OnBlock.RESPOND);
    }

    /** Creates an advisor with the given on-block behaviour. */
    public GuardrailAdvisor(GuardrailPipeline pipeline, OnBlock onBlock) {
        this(pipeline, DEFAULT_ORDER, null, false, onBlock);
    }

    /** Creates an advisor with system-message guarding and on-block behaviour. */
    public GuardrailAdvisor(GuardrailPipeline pipeline, boolean guardSystemMessages,
                            OnBlock onBlock) {
        this(pipeline, DEFAULT_ORDER, null, guardSystemMessages, onBlock);
    }

    /** Creates an advisor with explicit ordering and system-message guarding option. */
    public GuardrailAdvisor(GuardrailPipeline pipeline, int order,
                            boolean guardSystemMessages) {
        this(pipeline, order, null, guardSystemMessages);
    }

    /** Creates an advisor with a context factory and system-message guarding option. */
    public GuardrailAdvisor(GuardrailPipeline pipeline,
                            Function<ChatClientRequest, RailContext> contextFactory,
                            boolean guardSystemMessages) {
        this(pipeline, DEFAULT_ORDER, contextFactory, guardSystemMessages, OnBlock.RESPOND);
    }

    /** Creates an advisor with a context factory, system-message guard and on-block option. */
    public GuardrailAdvisor(GuardrailPipeline pipeline,
                            Function<ChatClientRequest, RailContext> contextFactory,
                            boolean guardSystemMessages, OnBlock onBlock) {
        this(pipeline, DEFAULT_ORDER, contextFactory, guardSystemMessages, onBlock);
    }

    /** Creates an advisor with explicit ordering, context factory and system-message option. */
    public GuardrailAdvisor(GuardrailPipeline pipeline, int order,
                            Function<ChatClientRequest, RailContext> contextFactory,
                            boolean guardSystemMessages) {
        this(pipeline, order, contextFactory, guardSystemMessages, OnBlock.RESPOND);
    }

    /** Creates an advisor with ordering, context factory, system-message and on-block options. */
    public GuardrailAdvisor(GuardrailPipeline pipeline, int order,
                            Function<ChatClientRequest, RailContext> contextFactory,
                            boolean guardSystemMessages, OnBlock onBlock) {
        this(pipeline, order, contextFactory, guardSystemMessages, onBlock, Set.of());
    }

    /**
     * Creates an advisor with ordering, context factory, system-message, on-block and
     * re-identification allow-list options.
     */
    public GuardrailAdvisor(GuardrailPipeline pipeline, int order,
                            Function<ChatClientRequest, RailContext> contextFactory,
                            boolean guardSystemMessages, OnBlock onBlock,
                            Set<PiiEntity> reidentifyEntities) {
        this.support = new GuardrailAdvisorSupport(
                pipeline, contextFactory, guardSystemMessages, onBlock, reidentifyEntities);
        this.order = order;
    }

    @Override
    public String getName() {
        return "JGuardrailsAdvisor";
    }

    @Override
    public int getOrder() {
        return order;
    }

    Function<ChatClientRequest, RailContext> contextFactory() {
        return support.contextFactory();
    }

    boolean guardSystemMessages() {
        return support.guardSystemMessages();
    }

    OnBlock onBlock() {
        return support.onBlock();
    }

    Set<PiiEntity> reidentifyEntities() {
        return support.reidentifyEntities();
    }

    @Override
    public ChatClientResponse adviseCall(ChatClientRequest request, CallAdvisorChain chain) {
        Objects.requireNonNull(request, "request must not be null");
        Objects.requireNonNull(chain, "chain must not be null");
        GuardrailAdvisorSupport.GuardedRequest guarded = support.guardRequest(request);
        if (guarded.stopped()) {
            return guarded.blockedResponse();
        }
        ChatClientResponse response = chain.nextCall(guarded.request());
        return support.guardResponse(response, guarded.originalUserText(), guarded.context());
    }
}
