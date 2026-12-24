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
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import io.jguardrails.context.ConversationContext;
import io.jguardrails.context.ConversationMessage;
import io.jguardrails.context.MessageRole;
import io.jguardrails.context.TrustLevel;
import io.jguardrails.core.RailContext;
import io.jguardrails.pipeline.GuardrailPipeline;
import io.jguardrails.pipeline.PipelineExecutionResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/**
 * A LangChain4j 1.x {@link ChatModel} wrapper that applies guardrail rails to all
 * {@code chat(...)} calls.
 *
 * <p>Messages from the last {@link UserMessage} onward are the current turn and are guarded in
 * full: any BLOCK/REVIEW stops the call with a safe response, MODIFY rewrites the affected
 * parts. Earlier messages are history: BLOCK/REVIEW replaces only the offending text or tool
 * result with {@code [removed by guardrails]} and blocked historical tool-call arguments become
 * {@code {}}. History is never deleted and tool-call/tool-result ids and pairs are preserved,
 * so an old blocked message cannot break later turns. Historical multimodal user messages are
 * inspected using only actual {@link TextContent} values, applying both combined and per-part
 * checks. Blocked text becomes the removal marker, modified text is rewritten, and safe
 * sibling/non-text media content is preserved. If a combined BLOCK or MODIFY cannot be localized
 * safely, all historical text parts are replaced with the removal marker and unknown content
 * types fail closed. System messages are skipped by default; enable
 * {@code guardSystemMessages} when the system prompt embeds untrusted text (RAG, user profile).
 * If there is no user message, all messages are treated as the current turn.
 * All response text and output tool-call arguments are guarded before being returned.</p>
 *
 * <p>By default a structured {@link ConversationContext} is derived from the messages so
 * context-aware stages and policy facts see roles and provenance. An application-supplied
 * context factory can attach trusted {@code PolicyFacts}, tenant/channel data and correlation
 * ids.</p>
 */
public class GuardrailChatModelFilter implements ChatModel {

    private static final Logger log = LoggerFactory.getLogger(GuardrailChatModelFilter.class);
    private static final String REMOVED_HISTORY_MESSAGE = "[removed by guardrails]";
    private static final String EMPTY_TOOL_ARGUMENTS = "{}";

    private final ChatModel delegate;
    private final GuardrailPipeline pipeline;
    private final Function<List<ChatMessage>, RailContext> contextFactory;
    private final boolean guardSystemMessages;

    /**
     * Wraps a base {@link ChatModel} with guardrail protection.
     *
     * @param delegate the underlying LLM to delegate to
     * @param pipeline the guardrail pipeline to apply
     */
    public GuardrailChatModelFilter(ChatModel delegate, GuardrailPipeline pipeline) {
        this(delegate, pipeline, null, false);
    }

    /**
     * Wraps a model with an application-supplied context factory.
     *
     * @param delegate       underlying model
     * @param pipeline       guardrail pipeline
     * @param contextFactory factory receiving the original message list
     */
    public GuardrailChatModelFilter(ChatModel delegate, GuardrailPipeline pipeline,
                                    Function<List<ChatMessage>, RailContext> contextFactory) {
        this(delegate, pipeline, contextFactory, false);
    }

    /**
     * Wraps a model with an option to guard system messages and prompt content.
     *
     * @param delegate             underlying model
     * @param pipeline             guardrail pipeline
     * @param guardSystemMessages  whether system messages and prompt content are guarded
     */
    public GuardrailChatModelFilter(ChatModel delegate, GuardrailPipeline pipeline,
                                    boolean guardSystemMessages) {
        this(delegate, pipeline, null, guardSystemMessages);
    }

    /**
     * Wraps a model with a context factory and system-message guarding option.
     *
     * @param delegate             underlying model
     * @param pipeline             guardrail pipeline
     * @param contextFactory       factory receiving the original message list
     * @param guardSystemMessages  whether system messages and prompt content are guarded
     */
    public GuardrailChatModelFilter(ChatModel delegate, GuardrailPipeline pipeline,
                                    Function<List<ChatMessage>, RailContext> contextFactory,
                                    boolean guardSystemMessages) {
        this.delegate = Objects.requireNonNull(delegate, "delegate must not be null");
        this.pipeline = Objects.requireNonNull(pipeline, "pipeline must not be null");
        this.contextFactory = contextFactory;
        this.guardSystemMessages = guardSystemMessages;
    }

    @Override
    public ChatResponse chat(ChatRequest chatRequest) {
        Objects.requireNonNull(chatRequest, "chatRequest must not be null");
        List<ChatMessage> messages = chatRequest.messages();
        String originalUserInput = extractUserInput(messages);
        RailContext context = buildContext(messages);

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
                log.info("GuardrailChatModelFilter: input message stopped — returning safe response");
                return safeResponse(guarded.stoppedText());
            }
            if (guarded.modified()) {
                messagesModified = true;
            }
            processedMessages.add(guarded.message());
        }

        ChatRequest effectiveRequest = messagesModified
                ? chatRequest.toBuilder().messages(List.copyOf(processedMessages)).build()
                : chatRequest;
        ChatResponse llmResponse = delegate.chat(effectiveRequest);

        AiMessage originalOutput = llmResponse.aiMessage();
        String llmOutput = originalOutput == null || originalOutput.text() == null
                ? "" : originalOutput.text();
        PipelineExecutionResult outputResult =
                pipeline.processOutput(llmOutput, originalUserInput, context);

        if (outputResult.isStopped()) {
            log.info("GuardrailChatModelFilter: output stopped — returning safe response");
            return llmResponse.toBuilder().aiMessage(AiMessage.from(outputResult.getText())).build();
        }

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
            PipelineExecutionResult argsResult =
                    pipeline.processOutput(call.arguments(), originalUserInput, context);
            if (argsResult.isStopped()) {
                log.info("GuardrailChatModelFilter: output tool arguments stopped");
                return llmResponse.toBuilder().aiMessage(AiMessage.from(argsResult.getText())).build();
            }
            if (!call.arguments().equals(argsResult.getText())) {
                updatedCalls.add(ToolExecutionRequest.builder()
                        .id(call.id())
                        .name(call.name())
                        .arguments(argsResult.getText())
                        .build());
                callsModified = true;
            } else {
                updatedCalls.add(call);
            }
        }

        if (!llmOutput.equals(outputResult.getText()) || callsModified) {
            return llmResponse.toBuilder()
                    .aiMessage(aiMessage(outputResult.getText(),
                            callsModified ? updatedCalls : originalCalls))
                    .build();
        }

        return llmResponse;
    }

    private static ChatResponse safeResponse(String text) {
        return ChatResponse.builder().aiMessage(AiMessage.from(text)).build();
    }

    private static AiMessage aiMessage(String text, List<ToolExecutionRequest> calls) {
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
                InputGuard callOutcome = guardInput(call.arguments(), context,
                        "langchain4j-tool-call-" + index);
                if (callOutcome.stopped()) {
                    if (!history) {
                        return new GuardedMessage(message, false, callOutcome.text());
                    }
                    updatedCalls.add(ToolExecutionRequest.builder()
                            .id(call.id())
                            .name(call.name())
                            .arguments(EMPTY_TOOL_ARGUMENTS)
                            .build());
                    changed = true;
                } else if (callOutcome.modified()) {
                    updatedCalls.add(ToolExecutionRequest.builder()
                            .id(call.id())
                            .name(call.name())
                            .arguments(callOutcome.text())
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

    private String extractUserInput(List<ChatMessage> messages) {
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
