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
import org.springframework.ai.chat.client.advisor.api.AdvisedRequest;
import org.springframework.ai.chat.client.advisor.api.AdvisedResponse;
import org.springframework.ai.chat.client.advisor.api.CallAroundAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAroundAdvisorChain;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/**
 * Spring AI {@link CallAroundAdvisor} that applies guardrail rails to blocking ChatClient calls.
 *
 * <p>All request content is guarded before the model call: system text, every chat message
 * (system/user/assistant/tool responses), assistant tool-call arguments and the current user
 * text. Modified parts are written back to the request; any BLOCK/REVIEW stops the call.
 * All response generations and their tool-call arguments are guarded after the model returns.</p>
 *
 * <p>Streaming calls are explicitly refused by {@link GuardrailStreamAroundAdvisor}, which is
 * registered next to this advisor by {@link GuardrailAutoConfiguration} for auto-configured
 * {@code ChatClient.Builder}s.</p>
 */
public class GuardrailAdvisor implements CallAroundAdvisor {

    private static final Logger log = LoggerFactory.getLogger(GuardrailAdvisor.class);
    private static final int DEFAULT_ORDER = 0;

    private final GuardrailPipeline pipeline;
    private final int order;
    private final Function<AdvisedRequest, RailContext> contextFactory;

    /**
     * Creates a guardrail advisor with the given pipeline.
     *
     * @param pipeline the configured guardrail pipeline
     */
    public GuardrailAdvisor(GuardrailPipeline pipeline) {
        this(pipeline, DEFAULT_ORDER, null);
    }

    /**
     * Creates a guardrail advisor with explicit ordering.
     *
     * @param pipeline the configured guardrail pipeline
     * @param order    Spring advisor chain ordering (lower = earlier)
     */
    public GuardrailAdvisor(GuardrailPipeline pipeline, int order) {
        this(pipeline, order, null);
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
                            Function<AdvisedRequest, RailContext> contextFactory) {
        this(pipeline, DEFAULT_ORDER, contextFactory);
    }

    /**
     * Creates an advisor with explicit ordering and an application-supplied context factory.
     *
     * @param pipeline       guardrail pipeline
     * @param order          Spring advisor ordering
     * @param contextFactory context factory
     */
    public GuardrailAdvisor(GuardrailPipeline pipeline, int order,
                            Function<AdvisedRequest, RailContext> contextFactory) {
        this.pipeline = Objects.requireNonNull(pipeline, "pipeline must not be null");
        this.order = order;
        this.contextFactory = contextFactory;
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
    public AdvisedResponse aroundCall(AdvisedRequest advisedRequest, CallAroundAdvisorChain chain) {
        RailContext context = buildContext(advisedRequest);
        String originalUserText = advisedRequest.userText();
        AdvisedRequest.Builder requestBuilder = AdvisedRequest.from(advisedRequest);
        boolean requestChanged = false;

        String systemText = advisedRequest.systemText();
        if (systemText != null && !systemText.isEmpty()) {
            InputGuardOutcome outcome = guardInput(systemText, context, "spring-ai-system");
            if (outcome.stopped()) {
                return stopInput(advisedRequest, outcome.text(), "system");
            }
            if (outcome.modified()) {
                requestBuilder.systemText(outcome.text());
                requestChanged = true;
            }
        }

        String representedUserText = null;
        List<Message> messages = advisedRequest.messages();
        List<Message> processedMessages = new ArrayList<>(messages.size());
        boolean messagesChanged = false;
        for (int i = 0; i < messages.size(); i++) {
            Message message = messages.get(i);
            ProcessedMessage processed = guardMessage(message, context, i);
            if (processed.stopped()) {
                return stopInput(advisedRequest, processed.stoppedText(), "message");
            }
            if (processed.modified()) {
                messagesChanged = true;
                if (message.getMessageType() == MessageType.USER
                        && originalUserText != null
                        && originalUserText.equals(messageText(message))) {
                    representedUserText = messageText(processed.message());
                }
            }
            processedMessages.add(processed.message());
        }
        if (messagesChanged) {
            requestBuilder.messages(processedMessages);
            requestChanged = true;
        }

        if (originalUserText != null && !originalUserText.isEmpty()) {
            if (representedUserText != null) {
                requestBuilder.userText(representedUserText);
                requestChanged = true;
            } else {
                InputGuardOutcome outcome =
                        guardInput(originalUserText, context, "spring-ai-user");
                if (outcome.stopped()) {
                    return stopInput(advisedRequest, outcome.text(), "user");
                }
                if (outcome.modified()) {
                    requestBuilder.userText(outcome.text());
                    requestChanged = true;
                }
            }
        }

        AdvisedRequest guardedRequest = requestChanged ? requestBuilder.build() : advisedRequest;
        AdvisedResponse response = chain.nextAroundCall(guardedRequest);
        return guardResponse(response, originalUserText, context);
    }

    private AdvisedResponse guardResponse(AdvisedResponse response, String originalUserText,
                                          RailContext context) {
        ChatResponse chatResponse = response.response();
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
                return blockedResponse(outputResult.getText(), response.adviseContext());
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
                    return blockedResponse(argsResult.getText(), response.adviseContext());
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
                AssistantMessage modifiedMessage = new AssistantMessage(
                        text,
                        originalMessage == null ? java.util.Map.of() : originalMessage.getMetadata(),
                        callsModified ? updatedToolCalls
                                : (originalMessage == null ? List.of() : originalMessage.getToolCalls()),
                        originalMessage == null ? List.of() : originalMessage.getMedia());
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
        return AdvisedResponse.builder()
                .response(updatedResponse)
                .adviseContext(response.adviseContext())
                .build();
    }

    private ProcessedMessage guardMessage(Message message, RailContext context, int index) {
        if (message instanceof ToolResponseMessage toolResponse) {
            List<ToolResponseMessage.ToolResponse> updated =
                    new ArrayList<>(toolResponse.getResponses().size());
            boolean changed = false;
            for (ToolResponseMessage.ToolResponse response : toolResponse.getResponses()) {
                InputGuardOutcome outcome = guardInput(response.responseData(), context,
                        "spring-ai-tool-response-" + index);
                if (outcome.stopped()) {
                    return new ProcessedMessage(message, true, outcome.text());
                }
                if (outcome.modified()) {
                    updated.add(new ToolResponseMessage.ToolResponse(response.id(),
                            response.name(), outcome.text()));
                    changed = true;
                } else {
                    updated.add(response);
                }
            }
            return changed
                    ? new ProcessedMessage(new ToolResponseMessage(updated,
                            toolResponse.getMetadata()), true, null)
                    : new ProcessedMessage(message, false, null);
        }
        if (message instanceof AssistantMessage assistant) {
            String originalText = assistant.getText() == null ? "" : assistant.getText();
            InputGuardOutcome textOutcome = guardInput(originalText, context,
                    "spring-ai-assistant-" + index);
            if (textOutcome.stopped()) {
                return new ProcessedMessage(message, true, textOutcome.text());
            }
            boolean changed = textOutcome.modified();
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
                    return new ProcessedMessage(message, true, callOutcome.text());
                }
                if (callOutcome.modified()) {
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
            return new ProcessedMessage(new AssistantMessage(textOutcome.text(),
                    assistant.getMetadata(), updatedCalls, assistant.getMedia()), true, null);
        }
        if (message instanceof SystemMessage system) {
            InputGuardOutcome outcome = guardInput(system.getText() == null ? "" : system.getText(),
                    context, "spring-ai-system-message-" + index);
            if (outcome.stopped()) {
                return new ProcessedMessage(message, true, outcome.text());
            }
            return outcome.modified()
                    ? new ProcessedMessage(new SystemMessage(outcome.text()), true, null)
                    : new ProcessedMessage(message, false, null);
        }
        if (message instanceof UserMessage user) {
            String originalText = messageText(user);
            InputGuardOutcome outcome = guardInput(originalText, context,
                    "spring-ai-user-" + index);
            if (outcome.stopped()) {
                return new ProcessedMessage(message, true, outcome.text());
            }
            if (!outcome.modified()) {
                return new ProcessedMessage(message, false, null);
            }
            return new ProcessedMessage(new UserMessage(outcome.text(), user.getMedia(),
                    user.getMetadata()), true, null);
        }
        String originalText = message.getText() == null ? "" : message.getText();
        InputGuardOutcome outcome = guardInput(originalText, context,
                "spring-ai-message-" + index);
        if (outcome.stopped()) {
            return new ProcessedMessage(message, true, outcome.text());
        }
        if (outcome.modified()) {
            // Unknown message type cannot be reconstructed safely: fail closed.
            return new ProcessedMessage(message, true, outcome.text());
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

    private AdvisedResponse stopInput(AdvisedRequest request, String text, String part) {
        log.info("GuardrailAdvisor: input stopped by pipeline (part={})", part);
        return blockedResponse(text, request.adviseContext());
    }

    private AdvisedResponse blockedResponse(String message,
                                            java.util.Map<String, Object> adviseContext) {
        return AdvisedResponse.builder()
                .response(buildBlockedChatResponse(message))
                .adviseContext(adviseContext)
                .build();
    }

    private RailContext buildContext(AdvisedRequest request) {
        if (contextFactory != null) {
            RailContext supplied = contextFactory.apply(request);
            return Objects.requireNonNull(supplied, "contextFactory returned null");
        }
        RailContext.Builder builder = RailContext.builder();
        if (request.chatModel() != null) {
            builder.attribute("spring.ai.model", request.chatModel().getClass().getSimpleName());
        }
        builder.conversationContext(conversationFrom(request));
        return builder.build();
    }

    private ConversationContext conversationFrom(AdvisedRequest request) {
        ConversationContext.Builder messages = ConversationContext.builder();
        boolean hasSystem = false;
        List<Message> requestMessages = request.messages();
        for (int i = 0; i < requestMessages.size(); i++) {
            Message message = requestMessages.get(i);
            MessageRole role = switch (message.getMessageType()) {
                case SYSTEM -> MessageRole.SYSTEM;
                case USER -> MessageRole.USER;
                case ASSISTANT -> MessageRole.ASSISTANT;
                case TOOL -> MessageRole.TOOL;
            };
            if (role == MessageRole.SYSTEM) {
                hasSystem = true;
            }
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
        String systemText = request.systemText();
        if (!hasSystem && systemText != null && !systemText.isBlank()) {
            messages.message(new ConversationMessage("spring-ai-system-text", MessageRole.SYSTEM,
                    systemText, TrustLevel.TRUSTED, "spring-ai:system", null));
        }
        String userText = request.userText();
        if (userText != null && !userText.isBlank()
                && requestMessages.stream().noneMatch(message ->
                message.getMessageType() == MessageType.USER
                        && userText.equals(messageText(message)))) {
            int id = requestMessages.size();
            messages.message(new ConversationMessage("spring-ai-user-" + id, MessageRole.USER,
                    userText, TrustLevel.UNTRUSTED, "spring-ai:user", null));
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
