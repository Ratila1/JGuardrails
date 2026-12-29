package io.jguardrails.spring;

import io.jguardrails.core.GuardrailException;
import io.jguardrails.core.OnBlock;
import io.jguardrails.core.RailContext;
import io.jguardrails.detectors.input.pii.PiiEntity;
import io.jguardrails.pipeline.GuardrailPipeline;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisor;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatGenerationMetadata;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

/**
 * Spring AI streaming guardrail advisor.
 *
 * <p>In the default {@code buffered} mode it runs input guardrails off the event loop,
 * buffers the complete upstream stream (bounded by {@code maxChars}), guards the aggregated
 * response with the same logic as the blocking advisor, and emits only the final safe response.
 * No partial upstream chunk reaches the caller before validation. If the buffer limit is
 * exceeded, the stream is cancelled and replaced by one configured safe blocked response.
 * Provider errors propagate unchanged.</p>
 *
 * <p>In {@code reject} mode the advisor preserves the legacy fail-closed behavior and throws
 * before the chain is called.</p>
 */
public class GuardrailStreamAroundAdvisor implements StreamAdvisor {

    /** Advisor bean name. */
    public static final String NAME = "JGuardrailsStreamAdvisor";

    /** Default maximum number of buffered response characters. */
    public static final int DEFAULT_MAX_CHARS = 100_000;

    private final GuardrailAdvisorSupport support;
    private final int order;
    private final Mode mode;
    private final int maxChars;

    private enum Mode {
        BUFFERED,
        REJECT
    }

    /** Creates a legacy refusal advisor. */
    public GuardrailStreamAroundAdvisor() {
        this(null, 0, "reject", DEFAULT_MAX_CHARS);
    }

    /** Creates a legacy refusal advisor with explicit ordering. */
    public GuardrailStreamAroundAdvisor(int order) {
        this(null, order, "reject", DEFAULT_MAX_CHARS);
    }

    /** Creates a buffered streaming advisor for the given pipeline. */
    public GuardrailStreamAroundAdvisor(GuardrailPipeline pipeline) {
        this(pipeline, 0, "buffered", DEFAULT_MAX_CHARS);
    }

    /** Creates a buffered streaming advisor with explicit ordering. */
    public GuardrailStreamAroundAdvisor(GuardrailPipeline pipeline, int order) {
        this(pipeline, order, "buffered", DEFAULT_MAX_CHARS);
    }

    /** Creates a buffered streaming advisor with an application-supplied context factory. */
    public GuardrailStreamAroundAdvisor(GuardrailPipeline pipeline,
                                        Function<ChatClientRequest, RailContext> contextFactory) {
        this(pipeline, 0, "buffered", DEFAULT_MAX_CHARS, contextFactory, false);
    }

    /**
     * Creates a buffered streaming advisor with a context factory and an explicit allow-list of
     * entity types that may be restored in model responses after output rails.
     */
    public GuardrailStreamAroundAdvisor(GuardrailPipeline pipeline,
                                        Function<ChatClientRequest, RailContext> contextFactory,
                                        Set<PiiEntity> reidentifyEntities) {
        this(pipeline, 0, "buffered", DEFAULT_MAX_CHARS, contextFactory, false, OnBlock.RESPOND,
                reidentifyEntities);
    }

    /** Creates a buffered streaming advisor with ordering and a context factory. */
    public GuardrailStreamAroundAdvisor(GuardrailPipeline pipeline, int order,
                                        Function<ChatClientRequest, RailContext> contextFactory) {
        this(pipeline, order, "buffered", DEFAULT_MAX_CHARS, contextFactory, false);
    }

    /** Creates a buffered streaming advisor that optionally guards system messages. */
    public GuardrailStreamAroundAdvisor(GuardrailPipeline pipeline, boolean guardSystemMessages) {
        this(pipeline, 0, "buffered", DEFAULT_MAX_CHARS, null, guardSystemMessages);
    }

    /** Creates a buffered streaming advisor with ordering and system-message option. */
    public GuardrailStreamAroundAdvisor(GuardrailPipeline pipeline, int order,
                                        boolean guardSystemMessages) {
        this(pipeline, order, "buffered", DEFAULT_MAX_CHARS, null, guardSystemMessages);
    }

    /** Creates a buffered streaming advisor with context factory and system-message option. */
    public GuardrailStreamAroundAdvisor(GuardrailPipeline pipeline,
                                        Function<ChatClientRequest, RailContext> contextFactory,
                                        boolean guardSystemMessages) {
        this(pipeline, 0, "buffered", DEFAULT_MAX_CHARS, contextFactory, guardSystemMessages);
    }

    /**
     * Creates a buffered streaming advisor with ordering, context factory and system-message
     * option.
     */
    public GuardrailStreamAroundAdvisor(GuardrailPipeline pipeline, int order,
                                        Function<ChatClientRequest, RailContext> contextFactory,
                                        boolean guardSystemMessages) {
        this(pipeline, order, "buffered", DEFAULT_MAX_CHARS, contextFactory, guardSystemMessages);
    }

    /** Creates a buffered streaming advisor with the given on-block behaviour. */
    public GuardrailStreamAroundAdvisor(GuardrailPipeline pipeline, OnBlock onBlock) {
        this(pipeline, 0, "buffered", DEFAULT_MAX_CHARS, null, false, onBlock);
    }

    /** Creates a buffered streaming advisor with system-message guarding and on-block behaviour. */
    public GuardrailStreamAroundAdvisor(GuardrailPipeline pipeline, boolean guardSystemMessages,
                                        OnBlock onBlock) {
        this(pipeline, 0, "buffered", DEFAULT_MAX_CHARS, null, guardSystemMessages, onBlock);
    }

    /**
     * Creates a streaming advisor with explicit mode and buffer limit.
     *
     * @param pipeline   guardrail pipeline; may be omitted only in {@code reject} mode
     * @param order      Spring advisor ordering
     * @param streaming  {@code buffered} or {@code reject}
     * @param maxChars   maximum response characters buffered in buffered mode
     */
    public GuardrailStreamAroundAdvisor(GuardrailPipeline pipeline, int order,
                                        String streaming, int maxChars) {
        this(pipeline, order, streaming, maxChars, null, false);
    }

    /**
     * Creates a streaming advisor with explicit mode, buffer limit, context factory and
     * system-message guarding option.
     *
     * @param pipeline             guardrail pipeline; may be omitted only in {@code reject} mode
     * @param order                Spring advisor ordering
     * @param streaming            {@code buffered} or {@code reject}
     * @param maxChars             maximum response characters buffered in buffered mode
     * @param contextFactory       optional context factory shared with the blocking advisor
     * @param guardSystemMessages  whether system messages are guarded
     */
    public GuardrailStreamAroundAdvisor(GuardrailPipeline pipeline, int order,
                                        String streaming, int maxChars,
                                        Function<ChatClientRequest, RailContext> contextFactory,
                                        boolean guardSystemMessages) {
        this(pipeline, order, streaming, maxChars, contextFactory,
                guardSystemMessages, OnBlock.RESPOND);
    }

    /**
     * Creates a streaming advisor with explicit mode, buffer limit, context factory,
     * system-message guarding and on-block options.
     */
    public GuardrailStreamAroundAdvisor(GuardrailPipeline pipeline, int order,
                                        String streaming, int maxChars,
                                        Function<ChatClientRequest, RailContext> contextFactory,
                                        boolean guardSystemMessages, OnBlock onBlock) {
        this(pipeline, order, streaming, maxChars, contextFactory, guardSystemMessages, onBlock,
                Set.of());
    }

    /**
     * Creates a streaming advisor with explicit mode, buffer limit, context factory,
     * system-message guarding, on-block and re-identification allow-list options.
     */
    public GuardrailStreamAroundAdvisor(GuardrailPipeline pipeline, int order,
                                        String streaming, int maxChars,
                                        Function<ChatClientRequest, RailContext> contextFactory,
                                        boolean guardSystemMessages, OnBlock onBlock,
                                        Set<PiiEntity> reidentifyEntities) {
        this.mode = parseMode(streaming);
        if (this.mode == Mode.BUFFERED && pipeline == null) {
            throw new GuardrailException("Buffered streaming requires a GuardrailPipeline");
        }
        if (maxChars <= 0) {
            throw new GuardrailException("jguardrails.streaming-max-chars must be positive");
        }
        this.support = pipeline == null
                ? null : new GuardrailAdvisorSupport(pipeline, contextFactory,
                        guardSystemMessages, onBlock, reidentifyEntities);
        this.order = order;
        this.maxChars = maxChars;
    }

    private static Mode parseMode(String streaming) {
        if (streaming == null || streaming.isBlank()) {
            throw new GuardrailException(
                    "jguardrails.streaming must not be blank. Supported values: buffered, reject");
        }
        return switch (streaming.trim().toLowerCase(java.util.Locale.ROOT)) {
            case "buffered" -> Mode.BUFFERED;
            case "reject" -> Mode.REJECT;
            default -> throw new GuardrailException(
                    "Invalid jguardrails.streaming mode '" + streaming
                            + "'. Supported values: buffered, reject");
        };
    }

    @Override
    public String getName() {
        return NAME;
    }

    OnBlock onBlock() {
        return support == null ? OnBlock.RESPOND : support.onBlock();
    }

    @Override
    public int getOrder() {
        return order;
    }

    @Override
    public Flux<ChatClientResponse> adviseStream(ChatClientRequest request,
                                                 StreamAdvisorChain chain) {
        Objects.requireNonNull(request, "request must not be null");
        Objects.requireNonNull(chain, "chain must not be null");
        if (mode == Mode.REJECT) {
            throw new GuardrailException(
                    "Streaming is not supported while guardrails are active; "
                            + "use blocking ChatClient calls with GuardrailAdvisor");
        }
        return Mono.fromCallable(() -> support.guardRequest(request))
                .subscribeOn(Schedulers.boundedElastic())
                .flatMapMany(guarded -> {
                    if (guarded.stopped()) {
                        return Flux.just(guarded.blockedResponse());
                    }
                    Flux<ChatClientResponse> upstream = chain.nextStream(guarded.request());
                    if (upstream == null) {
                        return Flux.error(new GuardrailException(
                                "StreamAdvisorChain returned a null stream"));
                    }
                    return bufferAndGuard(upstream, request, guarded);
                });
    }

    private Flux<ChatClientResponse> bufferAndGuard(Flux<ChatClientResponse> upstream,
                                                    ChatClientRequest request,
                                                    GuardrailAdvisorSupport.GuardedRequest guarded) {
        AtomicInteger bufferedChars = new AtomicInteger();
        Flux<ChatClientResponse> bounded = upstream.doOnNext(chunk -> {
            int chars = responseChars(chunk);
            if (bufferedChars.addAndGet(chars) > maxChars) {
                throw new BufferLimitExceeded();
            }
        });
        return bounded.collectList()
                .flatMapMany(chunks -> {
                    if (chunks.isEmpty()) {
                        return Flux.empty();
                    }
                    ChatClientResponse aggregated = aggregate(chunks);
                    ChatClientResponse guardedResponse = support.guardResponse(
                            aggregated, guarded.originalUserText(), guarded.context());
                    return Flux.just(guardedResponse);
                })
                .onErrorResume(BufferLimitExceeded.class,
                        ignored -> Flux.just(support.bufferLimitResponse(request, guarded.context())));
    }

    private static ChatClientResponse aggregate(List<ChatClientResponse> chunks) {
        StringBuilder text = new StringBuilder();
        Map<String, AssistantMessage.ToolCall> toolCalls = new LinkedHashMap<>();
        ChatResponseMetadata responseMetadata = null;
        ChatGenerationMetadata generationMetadata = ChatGenerationMetadata.NULL;
        Map<String, Object> outputProperties = Map.of();
        Map<String, Object> adviseContext = new LinkedHashMap<>();
        int toolCallIndex = 0;
        for (ChatClientResponse chunk : chunks) {
            if (chunk == null) {
                continue;
            }
            if (chunk.context() != null) {
                adviseContext.putAll(chunk.context());
            }
            ChatResponse response = chunk.chatResponse();
            if (response == null) {
                continue;
            }
            if (responseMetadata == null || hasMeaningfulMetadata(response.getMetadata())) {
                responseMetadata = response.getMetadata();
            }
            for (Generation generation : response.getResults()) {
                AssistantMessage output = generation.getOutput();
                if (output != null) {
                    if (output.getText() != null) {
                        text.append(output.getText());
                    }
                    if (output.getMetadata() != null && !output.getMetadata().isEmpty()) {
                        outputProperties = output.getMetadata();
                    }
                    for (AssistantMessage.ToolCall call : output.getToolCalls()) {
                        String key = call.id() == null || call.id().isBlank()
                                ? call.name() + "#" + toolCallIndex++ : call.id();
                        AssistantMessage.ToolCall previous = toolCalls.get(key);
                        toolCalls.put(key, previous == null ? call : mergeCall(previous, call));
                    }
                }
                ChatGenerationMetadata candidate = generation.getMetadata();
                if (candidate != null
                        && candidate.getFinishReason() != null
                        && !"null".equalsIgnoreCase(candidate.getFinishReason())) {
                    generationMetadata = candidate;
                }
            }
        }
        AssistantMessage.Builder messageBuilder = AssistantMessage.builder()
                .content(text.toString())
                .properties(outputProperties)
                .toolCalls(new ArrayList<>(toolCalls.values()));
        Generation generation = new Generation(messageBuilder.build(), generationMetadata);
        ChatResponse response = responseMetadata == null
                ? new ChatResponse(List.of(generation))
                : new ChatResponse(List.of(generation), responseMetadata);
        return ChatClientResponse.builder()
                .chatResponse(response)
                .context(adviseContext)
                .build();
    }

    private static AssistantMessage.ToolCall mergeCall(AssistantMessage.ToolCall previous,
                                                       AssistantMessage.ToolCall next) {
        String previousArgs = previous.arguments() == null ? "" : previous.arguments();
        String nextArgs = next.arguments() == null ? "" : next.arguments();
        String arguments;
        if (nextArgs.startsWith(previousArgs)) {
            arguments = nextArgs;
        } else if (previousArgs.startsWith(nextArgs)) {
            arguments = previousArgs;
        } else {
            arguments = previousArgs + nextArgs;
        }
        return new AssistantMessage.ToolCall(
                next.id() == null ? previous.id() : next.id(),
                next.type() == null ? previous.type() : next.type(),
                next.name() == null ? previous.name() : next.name(),
                arguments);
    }

    private static boolean hasMeaningfulMetadata(ChatResponseMetadata metadata) {
        if (metadata == null) {
            return false;
        }
        if (metadata.getId() != null && !metadata.getId().isBlank()) {
            return true;
        }
        if (metadata.getModel() != null && !metadata.getModel().isBlank()) {
            return true;
        }
        Usage usage = metadata.getUsage();
        return usage != null && (usage.getPromptTokens() != null
                || usage.getCompletionTokens() != null
                || usage.getTotalTokens() != null
                || usage.getNativeUsage() != null);
    }

    private static int responseChars(ChatClientResponse chunk) {
        if (chunk == null) {
            return 0;
        }
        ChatResponse response = chunk.chatResponse();
        if (response == null) {
            return 0;
        }
        int chars = 0;
        for (Generation generation : response.getResults()) {
            AssistantMessage output = generation.getOutput();
            if (output == null) {
                continue;
            }
            if (output.getText() != null) {
                chars += output.getText().length();
            }
            for (AssistantMessage.ToolCall call : output.getToolCalls()) {
                if (call.arguments() != null) {
                    chars += call.arguments().length();
                }
                if (call.name() != null) {
                    chars += call.name().length();
                }
            }
        }
        return chars;
    }

    private static final class BufferLimitExceeded extends RuntimeException {
        private static final long serialVersionUID = 1L;

        private BufferLimitExceeded() {
            super(null, null, false, false);
        }
    }
}
