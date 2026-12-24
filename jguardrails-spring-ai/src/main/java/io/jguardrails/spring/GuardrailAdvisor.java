package io.jguardrails.spring;

import io.jguardrails.context.ConversationContext;
import io.jguardrails.context.ConversationMessage;
import io.jguardrails.context.MessageRole;
import io.jguardrails.context.TrustLevel;
import io.jguardrails.core.RailContext;
import io.jguardrails.pipeline.GuardrailPipeline;
import io.jguardrails.pipeline.PipelineExecutionResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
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
 * user profile). If there is no user message, all messages are treated as the current turn.</p>
 * <p>All response generations and their tool-call arguments are guarded after the model returns.</p>
 *
 * <p>Streaming calls are explicitly refused by {@link GuardrailStreamAroundAdvisor}, which is
 * registered next to this advisor by {@link GuardrailAutoConfiguration} for auto-configured
 * {@code ChatClient.Builder}s.</p>
 *
 * <p>Spring AI 1.0+ API: this class implements {@code CallAdvisor} and uses
 * {@code ChatClientRequest}/{@code ChatClientResponse}.</p>
 */
public class GuardrailAdvisor implements CallAdvisor {

    private static final Logger log = LoggerFactory.getLogger(GuardrailAdvisor.class);
    private static final int DEFAULT_ORDER = 0;
    private static final String REMOVED_HISTORY_MESSAGE = "[removed by guardrails]";
    private static final String EMPTY_TOOL_ARGUMENTS = "{}";

    private final GuardrailPipeline pipeline;
    private final int order;
    private final Function<ChatClientRequest, RailContext> contextFactory;
    private final boolean guardSystemMessages;

    /**
     * Creates a guardrail advisor with the given pipeline.
     *
     * @param pipeline the configured guardrail pipeline
     */
    public GuardrailAdvisor(GuardrailPipeline pipeline) {
        this(pipeline, DEFAULT_ORDER, null, false);
    }

    /**
     * Creates a guardrail advisor with explicit ordering.
     *
     * @param pipeline the configured guardrail pipeline
     * @param order    Spring advisor chain ordering (lower = earlier)
     */
    public GuardrailAdvisor(GuardrailPipeline pipeline, int order) {
        this(pipeline, order, null, false);
    }

    /**
     * Creates an advisor with an application-supplied context factory.
     *
     * <p>Use this hook to attach trusted {@link io.jguardrails.policy.PolicyFacts}, correlation
     * ids, session ids or an application-owned {@link ConversationContext}. The factory is
     * called once per blocking request.</p>
     *
     * @param pipeline       guardrail pipeline
     * @param contextFactory context factory
     */
    public GuardrailAdvisor(GuardrailPipeline pipeline,
                            Function<ChatClientRequest, RailContext> contextFactory) {
        this(pipeline, DEFAULT_ORDER, contextFactory, false);
    }

    /**
     * Creates an advisor with explicit ordering and an application-supplied context factory.
     *
     * @param pipeline       guardrail pipeline
     * @param order          Spring advisor ordering
     * @param contextFactory context factory
     */
    public GuardrailAdvisor(GuardrailPipeline pipeline, int order,
                            Function<ChatClientRequest, RailContext> contextFactory) {
        this(pipeline, order, contextFactory, false);
    }

    /**
     * Creates an advisor that optionally guards system messages and prompt content.
     *
     * @param pipeline             guardrail pipeline
     * @param guardSystemMessages  whether system messages and prompt content are guarded
     */
    public GuardrailAdvisor(GuardrailPipeline pipeline, boolean guardSystemMessages) {
        this(pipeline, DEFAULT_ORDER, null, guardSystemMessages);
    }

    /**
     * Creates an advisor with explicit ordering and system-message guarding option.
     *
     * @param pipeline             guardrail pipeline
     * @param order                Spring advisor ordering
     * @param guardSystemMessages  whether system messages and prompt content are guarded
     */
    public GuardrailAdvisor(GuardrailPipeline pipeline, int order,
                            boolean guardSystemMessages) {
        this(pipeline, order, null, guardSystemMessages);
    }

    /**
     * Creates an advisor with a context factory and system-message guarding option.
     *
     * @param pipeline             guardrail pipeline
     * @param contextFactory       context factory
     * @param guardSystemMessages  whether system messages and prompt content are guarded
     */
    public GuardrailAdvisor(GuardrailPipeline pipeline,
                            Function<ChatClientRequest, RailContext> contextFactory,
                            boolean guardSystemMessages) {
        this(pipeline, DEFAULT_ORDER, contextFactory, guardSystemMessages);
    }

    /**
     * Creates an advisor with explicit ordering, context factory and system-message option.
     *
     * @param pipeline             guardrail pipeline
     * @param order                Spring advisor ordering
     * @param contextFactory       context factory
     * @param guardSystemMessages  whether system messages and prompt content are guarded
     */
    public GuardrailAdvisor(GuardrailPipeline pipeline, int order,
                            Function<ChatClientRequest, RailContext> contextFactory,
                            boolean guardSystemMessages) {
        this.pipeline = Objects.requireNonNull(pipeline, "pipeline must not be null");
        this.order = order;
        this.contextFactory = contextFactory;
        this.guardSystemMessages = guardSystemMessages;
    }

    @Override
    public String getName() {
        return "JGuardrailsAdvisor";
    }

    @Override
    public int getOrder() {
        return order;
    }

    @Override
    public ChatClientResponse adviseCall(ChatClientRequest request, CallAdvisorChain chain) {
        Objects.requireNonNull(request, "request must not be null");
        Objects.requireNonNull(chain, "chain must not be null");
        RailContext context = buildContext(request);
        Prompt prompt = request.prompt();
        List<Message> messages = prompt.getInstructions();
        String originalUserText = lastUserText(messages);

        int lastUserIndex = lastUserIndex(messages);
        List<Message> processedMessages = new ArrayList<>(messages.size());
        boolean requestChanged = false;
        for (int i = 0; i < messages.size(); i++) {
            Message message = messages.get(i);
            if (message instanceof SystemMessage && !guardSystemMessages) {
                processedMessages.add(message);
                continue;
            }
            boolean history = lastUserIndex >= 0 && i < lastUserIndex;
            ProcessedMessage processed = guardMessage(message, context, i, history);
            if (processed.stopped()) {
                return stopInput(request, processed.stoppedText(), "message");
            }
            if (processed.modified()) {
                requestChanged = true;
            }
            processedMessages.add(processed.message());
        }

        ChatClientRequest guardedRequest = request;
        if (requestChanged) {
            Prompt.Builder promptBuilder = Prompt.builder().messages(processedMessages);
            if (prompt.getOptions() != null) {
                promptBuilder.chatOptions(prompt.getOptions());
            }
            guardedRequest = request.mutate().prompt(promptBuilder.build()).build();
        }

        ChatClientResponse response = chain.nextCall(guardedRequest);
        return guardResponse(response, originalUserText, context);
    }

    private static int lastUserIndex(List<Message> messages) {
        for (int i = messages.size() - 1; i >= 0; i--) {
            if (messages.get(i).getMessageType() == MessageType.USER) {
                return i;
            }
        }
        return -1;
    }

    private static String lastUserText(List<Message> messages) {
        int lastUserIndex = lastUserIndex(messages);
        return lastUserIndex < 0 ? "" : messageText(messages.get(lastUserIndex));
    }

    private ChatClientResponse guardResponse(ChatClientResponse response, String originalUserText,
                                             RailContext context) {
        ChatResponse chatResponse = response.chatResponse();
        if (chatResponse == null || chatResponse.getResults().isEmpty()) {
            return response;
        }
        List<Generation> updatedResults = new ArrayList<>(chatResponse.getResults().size());
        boolean modified = false;
        for (Generation generation : chatResponse.getResults()) {
            AssistantMessage originalMessage = generation.getOutput();
            String llmOutput = originalMessage == null || originalMessage.getText() == null
                    ? "" : originalMessage.getText();
            PipelineExecutionResult outputResult =
                    pipeline.processOutput(llmOutput, originalUserText, context);
            if (outputResult.isStopped()) {
                log.info("GuardrailAdvisor: output stopped by pipeline (blocked={}, review={})",
                        outputResult.isBlocked(), outputResult.isReviewRequired());
                return blockedResponse(outputResult.getText(), response.context());
            }
            String text = outputResult.getText();
            List<AssistantMessage.ToolCall> toolCalls = originalMessage == null
                    ? List.of() : originalMessage.getToolCalls();
            List<AssistantMessage.ToolCall> updatedToolCalls = new ArrayList<>(toolCalls.size());
            boolean callsModified = false;
            for (AssistantMessage.ToolCall toolCall : toolCalls) {
                if (toolCall.arguments() == null || toolCall.arguments().isEmpty()) {
                    updatedToolCalls.add(toolCall);
                    continue;
                }
                PipelineExecutionResult argsResult =
                        pipeline.processOutput(toolCall.arguments(), originalUserText, context);
                if (argsResult.isStopped()) {
                    log.info("GuardrailAdvisor: output tool arguments stopped by pipeline");
                    return blockedResponse(argsResult.getText(), response.context());
                }
                if (!toolCall.arguments().equals(argsResult.getText())) {
                    updatedToolCalls.add(new AssistantMessage.ToolCall(toolCall.id(),
                            toolCall.type(), toolCall.name(), argsResult.getText()));
                    callsModified = true;
                } else {
                    updatedToolCalls.add(toolCall);
                }
            }
            if (!llmOutput.equals(text) || callsModified) {
                AssistantMessage.Builder messageBuilder = AssistantMessage.builder()
                        .content(text)
                        .properties(originalMessage == null ? Map.of() : originalMessage.getMetadata())
                        .toolCalls(callsModified ? updatedToolCalls
                                : (originalMessage == null ? List.of() : originalMessage.getToolCalls()));
                if (originalMessage != null && originalMessage.getMedia() != null) {
                    messageBuilder.media(originalMessage.getMedia());
                }
                AssistantMessage modifiedMessage = messageBuilder.build();
                updatedResults.add(new Generation(modifiedMessage, generation.getMetadata()));
                modified = true;
            } else {
                updatedResults.add(generation);
            }
        }
        if (!modified) {
            return response;
        }
        ChatResponse updatedResponse = new ChatResponse(updatedResults, chatResponse.getMetadata());
        return ChatClientResponse.builder()
                .chatResponse(updatedResponse)
                .context(response.context())
                .build();
    }

    private ProcessedMessage guardMessage(Message message, RailContext context, int index,
                                          boolean history) {
        if (message instanceof ToolResponseMessage toolResponse) {
            List<ToolResponseMessage.ToolResponse> updated =
                    new ArrayList<>(toolResponse.getResponses().size());
            boolean changed = false;
            for (ToolResponseMessage.ToolResponse response : toolResponse.getResponses()) {
                InputGuardOutcome outcome = guardInput(response.responseData(), context,
                        "spring-ai-tool-response-" + index);
                if (outcome.stopped()) {
                    if (!history) {
                        return new ProcessedMessage(message, false, outcome.text());
                    }
                    updated.add(new ToolResponseMessage.ToolResponse(response.id(),
                            response.name(), REMOVED_HISTORY_MESSAGE));
                    changed = true;
                } else if (outcome.modified()) {
                    updated.add(new ToolResponseMessage.ToolResponse(response.id(),
                            response.name(), outcome.text()));
                    changed = true;
                } else {
                    updated.add(response);
                }
            }
            return changed
                    ? new ProcessedMessage(ToolResponseMessage.builder()
                            .responses(updated)
                            .metadata(toolResponse.getMetadata())
                            .build(), true, null)
                    : new ProcessedMessage(message, false, null);
        }
        if (message instanceof AssistantMessage assistant) {
            String originalText = assistant.getText() == null ? "" : assistant.getText();
            InputGuardOutcome textOutcome = guardInput(originalText, context,
                    "spring-ai-assistant-" + index);
            String guardedText = textOutcome.text();
            boolean changed;
            if (textOutcome.stopped()) {
                if (!history) {
                    return new ProcessedMessage(message, false, textOutcome.text());
                }
                guardedText = REMOVED_HISTORY_MESSAGE;
                changed = true;
            } else {
                changed = textOutcome.modified();
            }
            List<AssistantMessage.ToolCall> updatedCalls =
                    new ArrayList<>(assistant.getToolCalls().size());
            for (AssistantMessage.ToolCall call : assistant.getToolCalls()) {
                if (call.arguments() == null || call.arguments().isEmpty()) {
                    updatedCalls.add(call);
                    continue;
                }
                InputGuardOutcome callOutcome = guardInput(call.arguments(), context,
                        "spring-ai-tool-call-" + index);
                if (callOutcome.stopped()) {
                    if (!history) {
                        return new ProcessedMessage(message, false, callOutcome.text());
                    }
                    updatedCalls.add(new AssistantMessage.ToolCall(call.id(), call.type(),
                            call.name(), EMPTY_TOOL_ARGUMENTS));
                    changed = true;
                } else if (callOutcome.modified()) {
                    updatedCalls.add(new AssistantMessage.ToolCall(call.id(), call.type(),
                            call.name(), callOutcome.text()));
                    changed = true;
                } else {
                    updatedCalls.add(call);
                }
            }
            if (!changed) {
                return new ProcessedMessage(message, false, null);
            }
            AssistantMessage.Builder builder = AssistantMessage.builder()
                    .content(guardedText)
                    .properties(assistant.getMetadata())
                    .toolCalls(updatedCalls);
            if (assistant.getMedia() != null) {
                builder.media(assistant.getMedia());
            }
            return new ProcessedMessage(builder.build(), true, null);
        }
        if (message instanceof SystemMessage system) {
            InputGuardOutcome outcome = guardInput(system.getText() == null ? "" : system.getText(),
                    context, "spring-ai-system-message-" + index);
            if (outcome.stopped()) {
                if (!history) {
                    return new ProcessedMessage(message, false, outcome.text());
                }
                return new ProcessedMessage(SystemMessage.builder()
                        .text(REMOVED_HISTORY_MESSAGE)
                        .metadata(system.getMetadata())
                        .build(), true, null);
            }
            return outcome.modified()
                    ? new ProcessedMessage(SystemMessage.builder()
                            .text(outcome.text())
                            .metadata(system.getMetadata())
                            .build(), true, null)
                    : new ProcessedMessage(message, false, null);
        }
        if (message instanceof UserMessage user) {
            String originalText = messageText(user);
            InputGuardOutcome outcome = guardInput(originalText, context,
                    "spring-ai-user-" + index);
            if (outcome.stopped()) {
                if (!history) {
                    return new ProcessedMessage(message, false, outcome.text());
                }
                UserMessage.Builder builder = UserMessage.builder()
                        .text(REMOVED_HISTORY_MESSAGE)
                        .metadata(user.getMetadata());
                if (user.getMedia() != null) {
                    builder.media(user.getMedia());
                }
                return new ProcessedMessage(builder.build(), true, null);
            }
            if (!outcome.modified()) {
                return new ProcessedMessage(message, false, null);
            }
            UserMessage.Builder builder = UserMessage.builder()
                    .text(outcome.text())
                    .metadata(user.getMetadata());
            if (user.getMedia() != null) {
                builder.media(user.getMedia());
            }
            return new ProcessedMessage(builder.build(), true, null);
        }
        String originalText = message.getText() == null ? "" : message.getText();
        InputGuardOutcome outcome = guardInput(originalText, context,
                "spring-ai-message-" + index);
        if (outcome.stopped()) {
            return new ProcessedMessage(message, false, outcome.text());
        }
        if (outcome.modified()) {
            // Unknown message type cannot be reconstructed safely: fail closed.
            return new ProcessedMessage(message, false, outcome.text());
        }
        return new ProcessedMessage(message, false, null);
    }

    private InputGuardOutcome guardInput(String text, RailContext context, String source) {
        PipelineExecutionResult result = pipeline.processInput(text, context);
        if (result.isStopped()) {
            return new InputGuardOutcome(result.getText(), true, false);
        }
        boolean modified = !Objects.equals(text, result.getText());
        return new InputGuardOutcome(result.getText(), false, modified);
    }

    private ChatClientResponse stopInput(ChatClientRequest request, String text, String part) {
        log.info("GuardrailAdvisor: input stopped by pipeline (part={})", part);
        return blockedResponse(text, request.context());
    }

    private ChatClientResponse blockedResponse(String message,
                                               Map<String, Object> adviseContext) {
        return ChatClientResponse.builder()
                .chatResponse(buildBlockedChatResponse(message))
                .context(adviseContext)
                .build();
    }

    private RailContext buildContext(ChatClientRequest request) {
        if (contextFactory != null) {
            RailContext supplied = contextFactory.apply(request);
            return Objects.requireNonNull(supplied, "contextFactory returned null");
        }
        RailContext.Builder builder = RailContext.builder();
        builder.conversationContext(conversationFrom(request));
        return builder.build();
    }

    private ConversationContext conversationFrom(ChatClientRequest request) {
        ConversationContext.Builder messages = ConversationContext.builder();
        List<Message> requestMessages = request.prompt().getInstructions();
        for (int i = 0; i < requestMessages.size(); i++) {
            Message message = requestMessages.get(i);
            MessageRole role = switch (message.getMessageType()) {
                case SYSTEM -> MessageRole.SYSTEM;
                case USER -> MessageRole.USER;
                case ASSISTANT -> MessageRole.ASSISTANT;
                case TOOL -> MessageRole.TOOL;
            };
            String content = message instanceof ToolResponseMessage tool
                    ? toolResponsesText(tool) : messageText(message);
            messages.message(new ConversationMessage("spring-ai-msg-" + i, role, content,
                    role == MessageRole.SYSTEM ? TrustLevel.TRUSTED : TrustLevel.UNTRUSTED,
                    "spring-ai:" + role.factValue(), null));
            if (message instanceof AssistantMessage assistant) {
                for (int t = 0; t < assistant.getToolCalls().size(); t++) {
                    AssistantMessage.ToolCall call = assistant.getToolCalls().get(t);
                    String id = call.id() == null || call.id().isBlank()
                            ? "spring-ai-tool-" + i + "-" + t : call.id();
                    messages.toolCall(new io.jguardrails.context.ToolCall(id, call.name(),
                            call.arguments() == null ? "" : call.arguments(),
                            TrustLevel.UNTRUSTED, "spring-ai:assistant", null));
                }
            }
        }
        return messages.build();
    }

    private static String messageText(Message message) {
        if (message instanceof ToolResponseMessage tool) {
            return toolResponsesText(tool);
        }
        String text = message.getText();
        return text == null ? "" : text;
    }

    private static String toolResponsesText(ToolResponseMessage message) {
        StringBuilder out = new StringBuilder();
        for (ToolResponseMessage.ToolResponse response : message.getResponses()) {
            if (out.length() > 0) {
                out.append('\n');
            }
            out.append(response.responseData());
        }
        return out.toString();
    }

    private ChatResponse buildBlockedChatResponse(String message) {
        Generation generation = new Generation(new AssistantMessage(message));
        return new ChatResponse(List.of(generation));
    }

    private record InputGuardOutcome(String text, boolean stopped, boolean modified) {
    }

    private record ProcessedMessage(Message message, boolean modified, String stoppedText) {
        boolean stopped() {
            return stoppedText != null;
        }
    }
}
