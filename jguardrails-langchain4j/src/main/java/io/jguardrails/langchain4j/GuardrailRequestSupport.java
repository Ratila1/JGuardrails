package io.jguardrails.langchain4j;

import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.Content;
import dev.langchain4j.data.message.TextContent;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.guardrail.GuardrailRequestParams;
import dev.langchain4j.guardrail.OutputGuardrailRequest;
import dev.langchain4j.invocation.InvocationContext;
import dev.langchain4j.memory.ChatMemory;
import dev.langchain4j.model.chat.request.ChatRequest;
import io.jguardrails.context.ConversationContext;
import io.jguardrails.context.ConversationMessage;
import io.jguardrails.context.MessageRole;
import io.jguardrails.context.TrustLevel;
import io.jguardrails.core.RailContext;
import io.jguardrails.pipeline.PipelineExecutionResult;

import java.util.ArrayList;
import java.util.List;

/**
 * Shared request and context helpers for the native LangChain4j guardrail wrappers.
 */
final class GuardrailRequestSupport {

    private GuardrailRequestSupport() {
    }

    static String userMessageText(UserMessage userMessage) {
        if (userMessage == null) {
            return "";
        }
        if (userMessage.hasSingleText()) {
            String text = userMessage.singleText();
            return text == null ? "" : text;
        }
        List<Content> contents = userMessage.contents();
        if (contents == null || contents.isEmpty()) {
            return "";
        }
        List<String> parts = new ArrayList<>();
        for (Content content : contents) {
            if (content instanceof TextContent textContent) {
                String text = textContent.text();
                parts.add(text == null ? "" : text);
            }
        }
        return String.join("\n", parts);
    }

    static int textContentCount(UserMessage userMessage) {
        if (userMessage == null) {
            return 0;
        }
        if (userMessage.hasSingleText()) {
            return 1;
        }
        List<Content> contents = userMessage.contents();
        if (contents == null || contents.isEmpty()) {
            return 0;
        }
        int count = 0;
        for (Content content : contents) {
            if (content instanceof TextContent) {
                count++;
            }
        }
        return count;
    }

    static String originalUserInput(OutputGuardrailRequest request) {
        GuardrailRequestParams params = request.requestParams();
        if (params != null) {
            InvocationContext invocation = params.invocationContext();
            if (invocation != null) {
                String original = userMessageText(invocation.originalUserMessage());
                if (!original.isEmpty()) {
                    return original;
                }
            }
        }
        ChatRequest chatRequest = request.chatRequest();
        if (chatRequest != null) {
            String fromRequest = lastUserMessageText(chatRequest.messages());
            if (!fromRequest.isEmpty()) {
                return fromRequest;
            }
        }
        if (params != null) {
            ChatMemory memory = params.chatMemory();
            if (memory != null) {
                String fromMemory = lastUserMessageText(memory.messages());
                if (!fromMemory.isEmpty()) {
                    return fromMemory;
                }
            }
        }
        return "";
    }

    private static String lastUserMessageText(List<ChatMessage> messages) {
        if (messages == null) {
            return "";
        }
        for (int i = messages.size() - 1; i >= 0; i--) {
            if (messages.get(i) instanceof UserMessage userMessage) {
                return userMessageText(userMessage);
            }
        }
        return "";
    }

    static String stopMessage(PipelineExecutionResult result) {
        String text = result.getText();
        if (text != null && !text.isBlank()) {
            return text;
        }
        return result.isReviewRequired()
                ? "Request requires review"
                : "Request blocked by guardrails";
    }

    static RailContext defaultContext(String source, MessageRole role, String content) {
        ConversationMessage message = new ConversationMessage(
                source + "-message", role, content == null ? "" : content,
                TrustLevel.UNTRUSTED, source, null);
        ConversationContext conversation = ConversationContext.builder()
                .message(message)
                .build();
        return RailContext.builder().conversationContext(conversation).build();
    }
}
