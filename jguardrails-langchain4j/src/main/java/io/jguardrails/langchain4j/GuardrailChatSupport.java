package io.jguardrails.langchain4j;

import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.AudioContent;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.Content;
import dev.langchain4j.data.message.ImageContent;
import dev.langchain4j.data.message.PdfFileContent;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.TextContent;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.data.message.VideoContent;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.chat.response.ChatResponseMetadata;
import dev.langchain4j.model.output.FinishReason;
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

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

/**
 * Shared message/turn guard logic for blocking and buffered-streaming LangChain4j filters.
 */
final class GuardrailChatSupport {

    static final String REMOVED_HISTORY_MESSAGE = "[removed by guardrails]";
    private static final String EMPTY_TOOL_ARGUMENTS = "{}";

    private final GuardrailPipeline pipeline;
    private final Function<List<ChatMessage>, RailContext> contextFactory;
    private final boolean guardSystemMessages;
    private final OnBlock onBlock;
    private final JsonArgumentsGuard jsonArgumentsGuard;
    private final ReversiblePiiAdapterSupport piiReidentifier;

    GuardrailChatSupport(GuardrailPipeline pipeline,
                         Function<List<ChatMessage>, RailContext> contextFactory,
                         boolean guardSystemMessages) {
        this(pipeline, contextFactory, guardSystemMessages, OnBlock.RESPOND);
    }

    GuardrailChatSupport(GuardrailPipeline pipeline,
                         Function<List<ChatMessage>, RailContext> contextFactory,
                         boolean guardSystemMessages,
                         OnBlock onBlock) {
        this(pipeline, contextFactory, guardSystemMessages, onBlock, Set.of());
    }

    GuardrailChatSupport(GuardrailPipeline pipeline,
                         Function<List<ChatMessage>, RailContext> contextFactory,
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

    OnBlock onBlock() {
        return onBlock;
    }

    PreparedRequest prepare(ChatRequest chatRequest) {
        Objects.requireNonNull(chatRequest, "chatRequest must not be null");
        List<ChatMessage> messages = chatRequest.messages();
        String originalUserInput = extractUserInput(messages);
        RailContext context = buildContext(messages);
        if (piiReidentifier.isSessionMissing(context)) {
            if (onBlock == OnBlock.THROW) {
                throw new BlockedRequestException(RailResult.block(
                        "guardrails", "Request blocked by guardrails"));
            }
            return new PreparedRequest(chatRequest, originalUserInput, context,
                    safeResponse(pipeline.blockedResponse(context)));
        }

        int lastUserIndex = lastUserIndex(messages);
        List<ChatMessage> processedMessages = new ArrayList<>(messages.size());
        boolean messagesModified = false;
        for (int i = 0; i < messages.size(); i++) {
            ChatMessage message = messages.get(i);
            if (message instanceof SystemMessage && !guardSystemMessages) {
                processedMessages.add(message);
                continue;
            }
            boolean history = lastUserIndex >= 0 && i < lastUserIndex;
            GuardedMessage guarded = guardMessage(message, context, i, history);
            if (guarded.stoppedText() != null) {
                if (onBlock == OnBlock.THROW) {
                    throw new BlockedRequestException(RailResult.block(
                            "guardrails", "Request blocked by guardrails"));
                }
                return new PreparedRequest(chatRequest, originalUserInput, context,
                        safeResponse(guarded.stoppedText()));
            }
            if (guarded.modified()) {
                messagesModified = true;
            }
            processedMessages.add(guarded.message());
        }

        ChatRequest effectiveRequest = messagesModified
                ? chatRequest.toBuilder().messages(List.copyOf(processedMessages)).build()
                : chatRequest;
        return new PreparedRequest(effectiveRequest, originalUserInput, context, null);
    }

    OutputGuard guardOutput(ChatResponse llmResponse, String originalUserInput,
                            RailContext context) {
        AiMessage originalOutput = llmResponse.aiMessage();
        String llmOutput = originalOutput == null || originalOutput.text() == null
                ? "" : originalOutput.text();
        if (piiReidentifier.isSessionMissing(context)) {
            return stoppedOutput(llmResponse, pipeline.blockedResponse(context), false);
        }
        PipelineExecutionResult outputResult =
                pipeline.processOutput(llmOutput, originalUserInput, context);
        if (outputResult.isStopped()) {
            return stoppedOutput(llmResponse, outputResult.getText(),
                    outputResult.isReviewRequired());
        }
        String guardedOutputText = piiReidentifier.reidentify(outputResult.getText(), context);

        List<ToolExecutionRequest> originalCalls =
                originalOutput == null || originalOutput.toolExecutionRequests() == null
                        ? List.of() : originalOutput.toolExecutionRequests();
        List<ToolExecutionRequest> updatedCalls = new ArrayList<>(originalCalls.size());
        boolean callsModified = false;
        for (ToolExecutionRequest call : originalCalls) {
            if (call.arguments() == null || call.arguments().isEmpty()) {
                updatedCalls.add(call);
                continue;
            }
            JsonArgumentsGuard.Result argsResult = jsonArgumentsGuard.guardOutput(
                    call.name(), call.arguments(), originalUserInput, context);
            if (argsResult.isStopped()) {
                return stoppedOutput(llmResponse, argsResult.blockedMessage(),
                        argsResult.isReviewRequired());
            }
            String guardedArguments = piiReidentifier.reidentify(
                    argsResult.arguments(), context);
            if (!call.arguments().equals(guardedArguments)) {
                updatedCalls.add(ToolExecutionRequest.builder()
                        .id(call.id())
                        .name(call.name())
                        .arguments(guardedArguments)
                        .build());
                callsModified = true;
            } else {
                updatedCalls.add(call);
            }
        }

        if (!llmOutput.equals(guardedOutputText) || callsModified) {
            return new OutputGuard(llmResponse.toBuilder()
                    .aiMessage(aiMessage(guardedOutputText,
                            callsModified ? updatedCalls : originalCalls))
                    .build(), false);
        }
        return new OutputGuard(llmResponse, false);
    }

    static ChatResponse safeResponse(String text) {
        return ChatResponse.builder()
                .aiMessage(AiMessage.from(text))
                .finishReason(FinishReason.CONTENT_FILTER)
                .build();
    }

    private OutputGuard stoppedOutput(ChatResponse response, String text,
                                      boolean reviewRequired) {
        if (onBlock == OnBlock.THROW) {
            throw new BlockedRequestException(RailResult.block("guardrails",
                    reviewRequired ? "Request requires review" : "Request blocked by guardrails"));
        }
        ChatResponseMetadata metadata = response.metadata() == null
                ? ChatResponseMetadata.builder()
                        .finishReason(FinishReason.CONTENT_FILTER).build()
                : response.metadata().toBuilder()
                        .finishReason(FinishReason.CONTENT_FILTER).build();
        return new OutputGuard(response.toBuilder()
                .aiMessage(AiMessage.from(text))
                .metadata(metadata)
                .build(), true);
    }

    static AiMessage aiMessage(String text, List<ToolExecutionRequest> calls) {
        if (calls == null || calls.isEmpty()) {
            return AiMessage.from(text == null ? "" : text);
        }
        if (text == null) {
            return new AiMessage(calls);
        }
        return new AiMessage(text, calls);
    }

    private GuardedMessage guardMessage(ChatMessage message, RailContext context, int index,
                                        boolean history) {
        if (message instanceof SystemMessage system) {
            InputGuard outcome = guardInput(system.text() == null ? "" : system.text(),
                    context, "langchain4j-system-" + index);
            if (outcome.stopped()) {
                if (!history) {
                    return new GuardedMessage(message, false, outcome.text());
                }
                return new GuardedMessage(SystemMessage.from(REMOVED_HISTORY_MESSAGE),
                        true, null);
            }
            return outcome.modified()
                    ? new GuardedMessage(SystemMessage.from(outcome.text()), true, null)
                    : new GuardedMessage(message, false, null);
        }
        if (message instanceof UserMessage user) {
            String source = "langchain4j-user-" + index;
            if (!user.hasSingleText()) {
                if (!history) {
                    InputGuard outcome = inspectMultimodalText(textParts(user), context, source);
                    if (outcome.stopped() || outcome.modified()) {
                        // Cannot safely rewrite current-turn multimodal content.
                        return new GuardedMessage(message, false, outcome.text());
                    }
                    return new GuardedMessage(message, false, null);
                }
                return guardHistoricalMultimodalUserMessage(user, context, source);
            }
            String originalText = user.singleText();
            InputGuard outcome = guardInput(originalText, context, source);
            if (outcome.stopped()) {
                if (!history) {
                    return new GuardedMessage(message, false, outcome.text());
                }
                return new GuardedMessage(UserMessage.from(REMOVED_HISTORY_MESSAGE),
                        true, null);
            }
            if (!outcome.modified()) {
                return new GuardedMessage(message, false, null);
            }
            return new GuardedMessage(UserMessage.from(outcome.text()), true, null);
        }
        if (message instanceof AiMessage assistant) {
            String originalText = assistant.text() == null ? "" : assistant.text();
            InputGuard textOutcome = guardInput(originalText, context,
                    "langchain4j-assistant-" + index);
            String guardedText = textOutcome.text();
            boolean textChanged;
            if (textOutcome.stopped()) {
                if (!history) {
                    return new GuardedMessage(message, false, textOutcome.text());
                }
                guardedText = REMOVED_HISTORY_MESSAGE;
                textChanged = true;
            } else {
                textChanged = textOutcome.modified();
            }
            boolean changed = textChanged;
            List<ToolExecutionRequest> originalCalls = assistant.toolExecutionRequests();
            List<ToolExecutionRequest> updatedCalls = new ArrayList<>(originalCalls.size());
            for (ToolExecutionRequest call : originalCalls) {
                if (call.arguments() == null || call.arguments().isEmpty()) {
                    updatedCalls.add(call);
                    continue;
                }
                JsonArgumentsGuard.Result callOutcome = jsonArgumentsGuard.guardInput(
                        call.name(), call.arguments(), context);
                if (callOutcome.isStopped()) {
                    if (!history) {
                        return new GuardedMessage(message, false, callOutcome.blockedMessage());
                    }
                    updatedCalls.add(ToolExecutionRequest.builder()
                            .id(call.id())
                            .name(call.name())
                            .arguments(EMPTY_TOOL_ARGUMENTS)
                            .build());
                    changed = true;
                } else if (callOutcome.isModified()) {
                    updatedCalls.add(ToolExecutionRequest.builder()
                            .id(call.id())
                            .name(call.name())
                            .arguments(callOutcome.arguments())
                            .build());
                    changed = true;
                } else {
                    updatedCalls.add(call);
                }
            }
            if (!changed) {
                return new GuardedMessage(message, false, null);
            }
            AiMessage replacement = assistant.text() == null && !textChanged
                    ? aiMessage(null, updatedCalls)
                    : aiMessage(guardedText, updatedCalls);
            return new GuardedMessage(replacement, true, null);
        }
        if (message instanceof ToolExecutionResultMessage toolResult) {
            String originalText = toolResult.text() == null ? "" : toolResult.text();
            InputGuard outcome = guardInput(originalText, context,
                    "langchain4j-tool-result-" + index);
            if (outcome.stopped()) {
                if (!history) {
                    return new GuardedMessage(message, false, outcome.text());
                }
                return new GuardedMessage(new ToolExecutionResultMessage(
                        toolResult.id(), toolResult.toolName(), REMOVED_HISTORY_MESSAGE),
                        true, null);
            }
            if (!outcome.modified()) {
                return new GuardedMessage(message, false, null);
            }
            return new GuardedMessage(new ToolExecutionResultMessage(toolResult.id(),
                    toolResult.toolName(), outcome.text()), true, null);
        }
        String text = message.toString();
        InputGuard outcome = guardInput(text == null ? "" : text, context,
                "langchain4j-message-" + index);
        if (outcome.stopped()) {
            return new GuardedMessage(message, false, outcome.text());
        }
        if (outcome.modified()) {
            // Unknown message type cannot be reconstructed safely: fail closed.
            return new GuardedMessage(message, false, outcome.text());
        }
        return new GuardedMessage(message, false, null);
    }

    private GuardedMessage guardHistoricalMultimodalUserMessage(UserMessage user,
                                                                RailContext context,
                                                                String source) {
        List<Content> contents = user.contents();
        if (contents == null || contents.isEmpty()) {
            return new GuardedMessage(UserMessage.from(REMOVED_HISTORY_MESSAGE), true, null);
        }
        for (Content content : contents) {
            if (!(content instanceof TextContent) && !isOpaqueMedia(content)) {
                // Never forward an unknown content type that cannot be inspected safely.
                return new GuardedMessage(UserMessage.from(REMOVED_HISTORY_MESSAGE), true, null);
            }
        }

        List<String> textParts = textParts(user);
        if (textParts.isEmpty()) {
            return new GuardedMessage(user, false, null);
        }

        List<String> sanitizedParts = new ArrayList<>(textParts.size());
        boolean anyPartStopped = false;
        boolean anyPartModified = false;
        for (int partIndex = 0; partIndex < textParts.size(); partIndex++) {
            String originalPart = textParts.get(partIndex);
            InputGuard part = guardInput(originalPart, context,
                    source + "-part-" + partIndex);
            if (part.stopped()) {
                sanitizedParts.add(REMOVED_HISTORY_MESSAGE);
                anyPartStopped = true;
            } else if (part.modified()) {
                sanitizedParts.add(part.text());
                anyPartModified = true;
            } else {
                sanitizedParts.add(originalPart);
            }
        }

        CombinedGuard combined = inspectCombinedViews(textParts, context, source + "-combined");
        boolean blocked = anyPartStopped || combined.stopped();
        boolean modified = anyPartModified || combined.modified();
        if (!blocked && !modified) {
            return new GuardedMessage(user, false, null);
        }

        CombinedGuard residual =
                inspectCombinedViews(sanitizedParts, context, source + "-sanitized");
        if (residual.stopped() || residual.modified()) {
            // The signal was split across parts or could not be localized to individual parts.
            // Replace every historical text part; never forward any potentially unsafe fragment.
            sanitizedParts.replaceAll(ignored -> REMOVED_HISTORY_MESSAGE);
        }

        List<Content> sanitizedContents = new ArrayList<>(contents.size());
        int textIndex = 0;
        for (Content content : contents) {
            if (content instanceof TextContent textContent) {
                String originalText = textContent.text() == null ? "" : textContent.text();
                String sanitizedText = sanitizedParts.get(textIndex++);
                sanitizedContents.add(Objects.equals(originalText, sanitizedText)
                        ? content
                        : TextContent.from(sanitizedText));
            } else {
                // Known media payloads are opaque, non-text content and contain no debug text.
                sanitizedContents.add(content);
            }
        }

        try {
            UserMessage rebuilt = user.toBuilder().contents(sanitizedContents).build();
            return new GuardedMessage(rebuilt, true, null);
        } catch (RuntimeException e) {
            // Never forward the original historical multimodal message if it cannot be rebuilt.
            return new GuardedMessage(UserMessage.from(REMOVED_HISTORY_MESSAGE), true, null);
        }
    }

    private InputGuard inspectMultimodalText(List<String> textParts, RailContext context,
                                             String source) {
        boolean modified = false;
        String modifiedText = null;
        List<String> views = combinedTextViews(textParts);
        for (int viewIndex = 0; viewIndex < views.size(); viewIndex++) {
            InputGuard outcome = guardInput(views.get(viewIndex), context,
                    source + "-combined-" + viewIndex);
            if (outcome.stopped()) {
                return outcome;
            }
            if (outcome.modified()) {
                modified = true;
                if (modifiedText == null) {
                    modifiedText = outcome.text();
                }
            }
        }
        for (int partIndex = 0; partIndex < textParts.size(); partIndex++) {
            InputGuard outcome = guardInput(textParts.get(partIndex), context,
                    source + "-part-" + partIndex);
            if (outcome.stopped()) {
                return outcome;
            }
            if (outcome.modified()) {
                modified = true;
                if (modifiedText == null) {
                    modifiedText = outcome.text();
                }
            }
        }
        return modified
                ? new InputGuard(modifiedText, false, true)
                : new InputGuard(userText(textParts), false, false);
    }

    private CombinedGuard inspectCombinedViews(List<String> textParts, RailContext context,
                                               String source) {
        boolean stopped = false;
        boolean modified = false;
        List<String> views = combinedTextViews(textParts);
        for (int viewIndex = 0; viewIndex < views.size(); viewIndex++) {
            InputGuard outcome = guardInput(views.get(viewIndex), context,
                    source + "-view-" + viewIndex);
            stopped |= outcome.stopped();
            modified |= outcome.modified();
        }
        return new CombinedGuard(stopped, modified);
    }

    private static List<String> combinedTextViews(List<String> textParts) {
        if (textParts.isEmpty()) {
            return List.of();
        }
        LinkedHashSet<String> views = new LinkedHashSet<>();
        views.add(String.join("\n", textParts));
        views.add(String.join(" ", textParts));
        views.add(String.join("", textParts));
        return List.copyOf(views);
    }

    private static boolean isOpaqueMedia(Content content) {
        return content instanceof ImageContent
                || content instanceof AudioContent
                || content instanceof VideoContent
                || content instanceof PdfFileContent;
    }

    private InputGuard guardInput(String text, RailContext context, String source) {
        PipelineExecutionResult result = pipeline.processInput(text, context);
        if (result.isStopped()) {
            return new InputGuard(result.getText(), true, false);
        }
        boolean modified = !Objects.equals(text, result.getText());
        return new InputGuard(result.getText(), false, modified);
    }

    private RailContext buildContext(List<ChatMessage> messages) {
        if (contextFactory != null) {
            RailContext supplied = contextFactory.apply(messages);
            return Objects.requireNonNull(supplied, "contextFactory returned null");
        }
        ConversationContext.Builder conversation = ConversationContext.builder();
        for (int i = 0; i < messages.size(); i++) {
            ChatMessage message = messages.get(i);
            MessageRole role;
            String content;
            TrustLevel trust;
            if (message instanceof SystemMessage system) {
                role = MessageRole.SYSTEM;
                content = system.text() == null ? "" : system.text();
                trust = TrustLevel.TRUSTED;
            } else if (message instanceof UserMessage user) {
                role = MessageRole.USER;
                content = userText(user);
                trust = TrustLevel.UNTRUSTED;
            } else if (message instanceof AiMessage assistant) {
                role = MessageRole.ASSISTANT;
                content = assistant.text() == null ? "" : assistant.text();
                trust = TrustLevel.UNTRUSTED;
                List<ToolExecutionRequest> requests = assistant.toolExecutionRequests();
                for (int t = 0; t < requests.size(); t++) {
                    ToolExecutionRequest request = requests.get(t);
                    String id = request.id() == null || request.id().isBlank()
                            ? "langchain4j-tool-" + i + "-" + t : request.id();
                    conversation.toolCall(new io.jguardrails.context.ToolCall(
                            id, request.name(), request.arguments() == null
                            ? "" : request.arguments(), TrustLevel.UNTRUSTED,
                            "langchain4j:assistant", null));
                }
            } else if (message instanceof ToolExecutionResultMessage toolResult) {
                role = MessageRole.TOOL;
                content = toolResult.text() == null ? "" : toolResult.text();
                trust = TrustLevel.UNTRUSTED;
            } else {
                role = MessageRole.TOOL;
                content = message.toString();
                trust = TrustLevel.UNTRUSTED;
            }
            conversation.message(new ConversationMessage("langchain4j-msg-" + i, role, content,
                    trust, "langchain4j:" + role.factValue(), null));
        }
        return RailContext.builder().conversationContext(conversation.build()).build();
    }

    private static int lastUserIndex(List<ChatMessage> messages) {
        for (int i = messages.size() - 1; i >= 0; i--) {
            if (messages.get(i) instanceof UserMessage) {
                return i;
            }
        }
        return -1;
    }

    private static String extractUserInput(List<ChatMessage> messages) {
        int lastUserIndex = lastUserIndex(messages);
        return lastUserIndex < 0 ? "" : userText((UserMessage) messages.get(lastUserIndex));
    }

    private static String userText(UserMessage userMessage) {
        return userText(textParts(userMessage));
    }

    private static String userText(List<String> textParts) {
        return String.join("\n", textParts);
    }

    private static List<String> textParts(UserMessage userMessage) {
        if (userMessage.hasSingleText()) {
            String text = userMessage.singleText();
            return List.of(text == null ? "" : text);
        }
        List<Content> contents = userMessage.contents();
        if (contents == null || contents.isEmpty()) {
            return List.of();
        }
        List<String> parts = new ArrayList<>();
        for (Content content : contents) {
            if (content instanceof TextContent textContent) {
                String text = textContent.text();
                parts.add(text == null ? "" : text);
            }
        }
        return List.copyOf(parts);
    }

    record PreparedRequest(ChatRequest request, String originalUserInput,
                           RailContext context, ChatResponse stoppedResponse) {
        boolean stopped() {
            return stoppedResponse != null;
        }
    }

    record OutputGuard(ChatResponse response, boolean stopped) {
    }

    private record CombinedGuard(boolean stopped, boolean modified) {
    }

    private record InputGuard(String text, boolean stopped, boolean modified) {
    }

    private record GuardedMessage(ChatMessage message, boolean modified, String stoppedText) {
        boolean stopped() {
            return stoppedText != null;
        }
    }
}
