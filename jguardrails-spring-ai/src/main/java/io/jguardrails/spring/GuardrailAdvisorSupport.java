package io.jguardrails.spring;

import io.jguardrails.context.ConversationContext;
import io.jguardrails.context.ConversationMessage;
import io.jguardrails.context.MessageRole;
import io.jguardrails.context.TrustLevel;
import io.jguardrails.core.BlockedRequestException;
import io.jguardrails.core.OnBlock;
import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailResult;
import io.jguardrails.detectors.input.pii.PiiEntity;
import io.jguardrails.detectors.input.pii.ReversiblePiiAdapterSupport;
import io.jguardrails.pipeline.GuardrailPipeline;
import io.jguardrails.pipeline.PipelineExecutionResult;
import io.jguardrails.tool.JsonArgumentsGuard;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.metadata.ChatGenerationMetadata;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

/**
 * Shared blocking-guard logic used by both the blocking and buffered streaming Spring AI
 * advisors.
 */
final class GuardrailAdvisorSupport {

    private static final Logger log = LoggerFactory.getLogger(GuardrailAdvisorSupport.class);
    private static final String REMOVED_HISTORY_MESSAGE = "[removed by guardrails]";
    private static final String EMPTY_TOOL_ARGUMENTS = "{}";

    private final GuardrailPipeline pipeline;
    private final Function<ChatClientRequest, RailContext> contextFactory;
    private final boolean guardSystemMessages;
    private final OnBlock onBlock;
    private final JsonArgumentsGuard jsonArgumentsGuard;
    private final ReversiblePiiAdapterSupport piiReidentifier;

    GuardrailAdvisorSupport(GuardrailPipeline pipeline,
                            Function<ChatClientRequest, RailContext> contextFactory,
                            boolean guardSystemMessages) {
        this(pipeline, contextFactory, guardSystemMessages, OnBlock.RESPOND);
    }

    GuardrailAdvisorSupport(GuardrailPipeline pipeline,
                            Function<ChatClientRequest, RailContext> contextFactory,
                            boolean guardSystemMessages,
                            OnBlock onBlock) {
        this(pipeline, contextFactory, guardSystemMessages, onBlock, Set.of());
    }

    GuardrailAdvisorSupport(GuardrailPipeline pipeline,
                            Function<ChatClientRequest, RailContext> contextFactory,
                            boolean guardSystemMessages,
                            OnBlock onBlock,
                            Set<PiiEntity> reidentifyEntities) {
        this.pipeline = Objects.requireNonNull(pipeline, "pipeline must not be null");
        this.contextFactory = contextFactory;
        this.guardSystemMessages = guardSystemMessages;
        this.onBlock = Objects.requireNonNull(onBlock, "onBlock must not be null");
        this.jsonArgumentsGuard = new JsonArgumentsGuard(this.pipeline);
        this.piiReidentifier = new ReversiblePiiAdapterSupport(
                this.pipeline, reidentifyEntities);
    }

    Set<PiiEntity> reidentifyEntities() {
        return piiReidentifier.allowedEntities();
    }

    Function<ChatClientRequest, RailContext> contextFactory() {
        return contextFactory;
    }

    boolean guardSystemMessages() {
        return guardSystemMessages;
    }

    OnBlock onBlock() {
        return onBlock;
    }

    GuardedRequest guardRequest(ChatClientRequest request) {
        Objects.requireNonNull(request, "request must not be null");
        RailContext context = buildContext(request);
        Prompt prompt = request.prompt();
        List<Message> messages = prompt.getInstructions();
        String originalUserText = lastUserText(messages);
        if (piiReidentifier.isSessionMissing(context)) {
            return new GuardedRequest(request, originalUserText, context,
                    stopInput(request, pipeline.blockedResponse(context), "session", false));
        }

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
                return new GuardedRequest(request, originalUserText, context,
                        stopInput(request, processed.stoppedText(), "message",
                                processed.reviewRequired()));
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
        return new GuardedRequest(guardedRequest, originalUserText, context, null);
    }

    ChatClientResponse guardResponse(ChatClientResponse response, String originalUserText,
                                     RailContext context) {
        ChatResponse chatResponse = response.chatResponse();
        if (chatResponse == null || chatResponse.getResults().isEmpty()) {
            return response;
        }
        if (piiReidentifier.isSessionMissing(context)) {
            return blockedResponse(pipeline.blockedResponse(context), response.context(), false);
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
                return blockedResponse(outputResult.getText(), response.context(),
                        outputResult.isReviewRequired());
            }
            String text = piiReidentifier.reidentify(outputResult.getText(), context);
            List<AssistantMessage.ToolCall> toolCalls = originalMessage == null
                    ? List.of() : originalMessage.getToolCalls();
            List<AssistantMessage.ToolCall> updatedToolCalls = new ArrayList<>(toolCalls.size());
            boolean callsModified = false;
            for (AssistantMessage.ToolCall toolCall : toolCalls) {
                if (toolCall.arguments() == null || toolCall.arguments().isEmpty()) {
                    updatedToolCalls.add(toolCall);
                    continue;
                }
                JsonArgumentsGuard.Result argsResult = jsonArgumentsGuard.guardOutput(
                        toolCall.name(), toolCall.arguments(), originalUserText, context);
                if (argsResult.isStopped()) {
                    log.info("GuardrailAdvisor: output tool arguments stopped by pipeline");
                    return blockedResponse(argsResult.blockedMessage(), response.context(),
                            argsResult.isReviewRequired());
                }
                String guardedArguments =
                        piiReidentifier.reidentify(argsResult.arguments(), context);
                if (!toolCall.arguments().equals(guardedArguments)) {
                    updatedToolCalls.add(new AssistantMessage.ToolCall(toolCall.id(),
                            toolCall.type(), toolCall.name(), guardedArguments));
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

    ChatClientResponse blockedResponse(String message, Map<String, Object> adviseContext,
                                       boolean reviewRequired) {
        if (onBlock == OnBlock.THROW) {
            throw new BlockedRequestException(RailResult.block("guardrails",
                    reviewRequired ? "Request requires review" : "Request blocked by guardrails"));
        }
        return ChatClientResponse.builder()
                .chatResponse(buildBlockedChatResponse(message, reviewRequired))
                .context(adviseContext)
                .build();
    }

    ChatClientResponse bufferLimitResponse(ChatClientRequest request, RailContext context) {
        if (onBlock == OnBlock.THROW) {
            throw new BlockedRequestException(RailResult.block(
                    "guardrails", "Buffered response exceeded streaming-max-chars"));
        }
        return blockedResponse(pipeline.blockedResponse(context), request.context(), false);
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
                        return new ProcessedMessage(message, false, outcome.text(),
                                outcome.blocked(), outcome.reviewRequired());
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
                    return new ProcessedMessage(message, false, textOutcome.text(),
                            textOutcome.blocked(), textOutcome.reviewRequired());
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
                JsonArgumentsGuard.Result callOutcome = jsonArgumentsGuard.guardInput(
                        call.name(), call.arguments(), context);
                if (callOutcome.isStopped()) {
                    if (!history) {
                        return new ProcessedMessage(message, false, callOutcome.blockedMessage(),
                                callOutcome.isBlocked(), callOutcome.isReviewRequired());
                    }
                    updatedCalls.add(new AssistantMessage.ToolCall(call.id(), call.type(),
                            call.name(), EMPTY_TOOL_ARGUMENTS));
                    changed = true;
                } else if (callOutcome.isModified()) {
                    updatedCalls.add(new AssistantMessage.ToolCall(call.id(), call.type(),
                            call.name(), callOutcome.arguments()));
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
                    return new ProcessedMessage(message, false, outcome.text(),
                            outcome.blocked(), outcome.reviewRequired());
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
                    return new ProcessedMessage(message, false, outcome.text(),
                            outcome.blocked(), outcome.reviewRequired());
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
            return new ProcessedMessage(message, false, outcome.text(),
                    outcome.blocked(), outcome.reviewRequired());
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
            return new InputGuardOutcome(result.getText(), true, false,
                    result.isBlocked(), result.isReviewRequired());
        }
        boolean modified = !Objects.equals(text, result.getText());
        return new InputGuardOutcome(result.getText(), false, modified, false, false);
    }

    private ChatClientResponse stopInput(ChatClientRequest request, String text, String part,
                                         boolean reviewRequired) {
        log.info("GuardrailAdvisor: input stopped by pipeline (part={})", part);
        return blockedResponse(text, request.context(), reviewRequired);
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

    private static ChatResponse buildBlockedChatResponse(String message, boolean reviewRequired) {
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("jguardrails.blocked", true);
        metadata.put("jguardrails.review", reviewRequired);
        AssistantMessage assistant = AssistantMessage.builder()
                .content(message)
                .properties(metadata)
                .build();
        ChatGenerationMetadata generationMetadata = ChatGenerationMetadata.builder()
                .finishReason("content_filter")
                .build();
        Generation generation = new Generation(assistant, generationMetadata);
        return new ChatResponse(List.of(generation));
    }

    record GuardedRequest(ChatClientRequest request, String originalUserText,
                          RailContext context, ChatClientResponse blockedResponse) {
        boolean stopped() {
            return blockedResponse != null;
        }
    }

    private record InputGuardOutcome(String text, boolean stopped, boolean modified,
                                     boolean blocked, boolean reviewRequired) {
    }

    private record ProcessedMessage(Message message, boolean modified, String stoppedText,
                                    boolean blocked, boolean reviewRequired) {
        ProcessedMessage(Message message, boolean modified, String stoppedText) {
            this(message, modified, stoppedText, false, false);
        }

        boolean stopped() {
            return stoppedText != null;
        }
    }
}
