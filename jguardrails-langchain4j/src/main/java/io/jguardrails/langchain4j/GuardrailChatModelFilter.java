package io.jguardrails.langchain4j;

import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.data.message.UserMessage;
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
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/**
 * A LangChain4j 1.x {@link ChatModel} wrapper that applies guardrail rails to all
 * {@code chat(...)} calls.
 *
 * <p>Every message type is guarded before delegation: system messages, user messages,
 * assistant text, assistant tool-call arguments and tool execution results. Any BLOCK/REVIEW
 * stops the call with a safe response; MODIFY rewrites the affected messages. All response
 * text and output tool-call arguments are guarded before being returned.</p>
 *
 * <p>By default a structured {@link ConversationContext} is derived from the messages so
 * context-aware stages and policy facts see roles and provenance. An application-supplied
 * context factory can attach trusted {@code PolicyFacts}, tenant/channel data and correlation
 * ids.</p>
 */
public class GuardrailChatModelFilter implements ChatModel {

    private static final Logger log = LoggerFactory.getLogger(GuardrailChatModelFilter.class);

    private final ChatModel delegate;
    private final GuardrailPipeline pipeline;
    private final Function<List<ChatMessage>, RailContext> contextFactory;

    /**
     * Wraps a base {@link ChatModel} with guardrail protection.
     *
     * @param delegate the underlying LLM to delegate to
     * @param pipeline the guardrail pipeline to apply
     */
    public GuardrailChatModelFilter(ChatModel delegate, GuardrailPipeline pipeline) {
        this(delegate, pipeline, null);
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
        this.delegate = Objects.requireNonNull(delegate, "delegate must not be null");
        this.pipeline = Objects.requireNonNull(pipeline, "pipeline must not be null");
        this.contextFactory = contextFactory;
    }

    @Override
    public ChatResponse chat(ChatRequest chatRequest) {
        Objects.requireNonNull(chatRequest, "chatRequest must not be null");
        List<ChatMessage> messages = chatRequest.messages();
        String originalUserInput = extractUserInput(messages);
        RailContext context = buildContext(messages);

        List<ChatMessage> processedMessages = new ArrayList<>(messages.size());
        boolean messagesModified = false;
        for (int i = 0; i < messages.size(); i++) {
            GuardedMessage guarded = guardMessage(messages.get(i), context, i);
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

    private GuardedMessage guardMessage(ChatMessage message, RailContext context, int index) {
        if (message instanceof SystemMessage system) {
            InputGuard outcome = guardInput(system.text() == null ? "" : system.text(),
                    context, "langchain4j-system-" + index);
            if (outcome.stopped()) {
                return new GuardedMessage(message, true, outcome.text());
            }
            return outcome.modified()
                    ? new GuardedMessage(SystemMessage.from(outcome.text()), true, null)
                    : new GuardedMessage(message, false, null);
        }
        if (message instanceof UserMessage user) {
            String originalText = userText(user);
            InputGuard outcome = guardInput(originalText, context,
                    "langchain4j-user-" + index);
            if (outcome.stopped()) {
                return new GuardedMessage(message, true, outcome.text());
            }
            if (!outcome.modified()) {
                return new GuardedMessage(message, false, null);
            }
            if (!user.hasSingleText()) {
                // Cannot rebuild multimodal content safely after modification: fail closed.
                return new GuardedMessage(message, true, outcome.text());
            }
            return new GuardedMessage(UserMessage.from(outcome.text()), true, null);
        }
        if (message instanceof AiMessage assistant) {
            String originalText = assistant.text() == null ? "" : assistant.text();
            InputGuard textOutcome = guardInput(originalText, context,
                    "langchain4j-assistant-" + index);
            if (textOutcome.stopped()) {
                return new GuardedMessage(message, true, textOutcome.text());
            }
            boolean changed = textOutcome.modified();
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
                    return new GuardedMessage(message, true, callOutcome.text());
                }
                if (callOutcome.modified()) {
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
            AiMessage replacement = assistant.text() == null && !textOutcome.modified()
                    ? aiMessage(null, updatedCalls)
                    : aiMessage(textOutcome.text(), updatedCalls);
            return new GuardedMessage(replacement, true, null);
        }
        if (message instanceof ToolExecutionResultMessage toolResult) {
            String originalText = toolResult.text() == null ? "" : toolResult.text();
            InputGuard outcome = guardInput(originalText, context,
                    "langchain4j-tool-result-" + index);
            if (outcome.stopped()) {
                return new GuardedMessage(message, true, outcome.text());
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
            return new GuardedMessage(message, true, outcome.text());
        }
        if (outcome.modified()) {
            // Unknown message type cannot be reconstructed safely: fail closed.
            return new GuardedMessage(message, true, outcome.text());
        }
        return new GuardedMessage(message, false, null);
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

    private String extractUserInput(List<ChatMessage> messages) {
        for (int i = messages.size() - 1; i >= 0; i--) {
            ChatMessage message = messages.get(i);
            if (message instanceof UserMessage userMessage) {
                return userText(userMessage);
            }
        }
        return "";
    }

    private static String userText(UserMessage userMessage) {
        if (userMessage.hasSingleText()) {
            return userMessage.singleText();
        }
        return userMessage.contents() == null ? "" : userMessage.contents().toString();
    }

    private record InputGuard(String text, boolean stopped, boolean modified) {
    }

    private record GuardedMessage(ChatMessage message, boolean modified, String stoppedText) {
        boolean stopped() {
            return stoppedText != null;
        }
    }
}
