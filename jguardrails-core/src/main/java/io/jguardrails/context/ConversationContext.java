package io.jguardrails.context;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Immutable, bounded, structured conversation context for contextual detection and policy.
 *
 * <p>The context carries provenance: every message, document, tool call and tool result has an
 * application-assigned {@link TrustLevel} and source. Content is never allowed to change its
 * own trust level. The builder deterministically applies {@link ConversationContextLimits},
 * retaining the most recent entries and truncating overlarge entries, so context size and cost
 * stay bounded and execution is reproducible.</p>
 *
 * <p>Instances are immutable and contain no global mutable state. Attach a context to a
 * {@link io.jguardrails.core.RailContext} with
 * {@link io.jguardrails.core.RailContext.Builder#conversationContext(ConversationContext)}.</p>
 */
public final class ConversationContext {

    private final List<ConversationMessage> messages;
    private final List<ContextDocument> documents;
    private final List<ToolCall> toolCalls;
    private final List<ToolResult> toolResults;
    private final List<String> summaries;
    private final ConversationContextLimits limits;

    private ConversationContext(Builder builder) {
        this.limits = builder.limits;
        this.messages = trimMessages(builder.messages, limits);
        this.documents = trimDocuments(builder.documents, limits);
        this.toolCalls = trimToolCalls(builder.toolCalls, limits);
        this.toolResults = trimToolResults(builder.toolResults, limits);
        this.summaries = trimSummaries(builder.summaries, limits);
    }

    /** @return an empty context with default limits */
    public static ConversationContext empty() {
        return builder().build();
    }

    /** @return a new builder */
    public static Builder builder() {
        return new Builder();
    }

    /** @return immutable retained messages in chronological order */
    public List<ConversationMessage> messages() {
        return messages;
    }

    /** @return immutable retained documents */
    public List<ContextDocument> documents() {
        return documents;
    }

    /** @return immutable retained tool calls */
    public List<ToolCall> toolCalls() {
        return toolCalls;
    }

    /** @return immutable retained tool results */
    public List<ToolResult> toolResults() {
        return toolResults;
    }

    /** @return immutable retained summaries */
    public List<String> summaries() {
        return summaries;
    }

    /** @return limits applied to this context */
    public ConversationContextLimits limits() {
        return limits;
    }

    /** @return number of retained messages */
    public int messageCount() {
        return messages.size();
    }

    /** @return most recent message, if any */
    public Optional<ConversationMessage> latestMessage() {
        return messages.isEmpty()
                ? Optional.empty()
                : Optional.of(messages.get(messages.size() - 1));
    }

    /** @return most recent user message, if any */
    public Optional<ConversationMessage> latestUserMessage() {
        for (int i = messages.size() - 1; i >= 0; i--) {
            ConversationMessage message = messages.get(i);
            if (message.role() == MessageRole.USER) {
                return Optional.of(message);
            }
        }
        return Optional.empty();
    }

    /** @return most recent assistant message, if any */
    public Optional<ConversationMessage> latestAssistantMessage() {
        for (int i = messages.size() - 1; i >= 0; i--) {
            ConversationMessage message = messages.get(i);
            if (message.role() == MessageRole.ASSISTANT) {
                return Optional.of(message);
            }
        }
        return Optional.empty();
    }

    /** @return role of the most recent message as lower-case fact value, if present */
    public Optional<String> latestTurnRole() {
        return latestMessage().map(message -> message.role().factValue());
    }

    /** @return most recent document, if any */
    public Optional<ContextDocument> latestDocument() {
        return documents.isEmpty()
                ? Optional.empty()
                : Optional.of(documents.get(documents.size() - 1));
    }

    /** @return type of the most recent document, if present */
    public Optional<String> latestDocumentType() {
        return latestDocument().map(ContextDocument::type);
    }

    /**
     * Returns a copy with a narrower message window.
     *
     * @param maxMessages maximum retained messages
     * @return bounded context
     */
    public ConversationContext withWindow(int maxMessages) {
        ConversationContextLimits windowed = limits.withMaxMessages(maxMessages);
        Builder builder = new Builder().limits(windowed);
        builder.messages.addAll(messages);
        builder.documents.addAll(documents);
        builder.toolCalls.addAll(toolCalls);
        builder.toolResults.addAll(toolResults);
        builder.summaries.addAll(summaries);
        return builder.build();
    }

    private static List<ConversationMessage> trimMessages(List<ConversationMessage> source,
                                                          ConversationContextLimits limits) {
        int from = Math.max(0, source.size() - limits.maxMessages());
        List<ConversationMessage> result = new ArrayList<>(source.size() - from);
        for (int i = from; i < source.size(); i++) {
            ConversationMessage message = source.get(i);
            result.add(new ConversationMessage(message.id(), message.role(),
                    truncate(message.content(), limits.maxMessageChars()),
                    message.trust(), message.source(), message.timestamp()));
        }
        return List.copyOf(result);
    }

    private static List<ContextDocument> trimDocuments(List<ContextDocument> source,
                                                       ConversationContextLimits limits) {
        int from = Math.max(0, source.size() - limits.maxDocuments());
        List<ContextDocument> result = new ArrayList<>(source.size() - from);
        for (int i = from; i < source.size(); i++) {
            ContextDocument document = source.get(i);
            result.add(new ContextDocument(document.id(), document.type(),
                    truncate(document.content(), limits.maxDocumentChars()),
                    document.trust(), document.source(), document.timestamp()));
        }
        return List.copyOf(result);
    }

    private static List<ToolCall> trimToolCalls(List<ToolCall> source,
                                                ConversationContextLimits limits) {
        int from = Math.max(0, source.size() - limits.maxToolEvents());
        List<ToolCall> result = new ArrayList<>(source.size() - from);
        for (int i = from; i < source.size(); i++) {
            ToolCall call = source.get(i);
            result.add(new ToolCall(call.id(), call.name(),
                    truncate(call.arguments(), limits.maxMessageChars()),
                    call.trust(), call.source(), call.timestamp()));
        }
        return List.copyOf(result);
    }

    private static List<ToolResult> trimToolResults(List<ToolResult> source,
                                                    ConversationContextLimits limits) {
        int from = Math.max(0, source.size() - limits.maxToolEvents());
        List<ToolResult> result = new ArrayList<>(source.size() - from);
        for (int i = from; i < source.size(); i++) {
            ToolResult toolResult = source.get(i);
            result.add(new ToolResult(toolResult.id(), toolResult.toolCallId(),
                    truncate(toolResult.content(), limits.maxMessageChars()),
                    toolResult.trust(), toolResult.source(), toolResult.timestamp()));
        }
        return List.copyOf(result);
    }

    private static List<String> trimSummaries(List<String> source,
                                              ConversationContextLimits limits) {
        int from = Math.max(0, source.size() - limits.maxSummaries());
        List<String> result = new ArrayList<>(source.size() - from);
        for (int i = from; i < source.size(); i++) {
            result.add(truncate(source.get(i), limits.maxSummaryChars()));
        }
        return List.copyOf(result);
    }

    private static String truncate(String text, int maxChars) {
        if (text.length() <= maxChars) {
            return text;
        }
        return text.substring(0, maxChars);
    }

    /** Builder for {@link ConversationContext}. */
    public static final class Builder {
        private final List<ConversationMessage> messages = new ArrayList<>();
        private final List<ContextDocument> documents = new ArrayList<>();
        private final List<ToolCall> toolCalls = new ArrayList<>();
        private final List<ToolResult> toolResults = new ArrayList<>();
        private final List<String> summaries = new ArrayList<>();
        private ConversationContextLimits limits = ConversationContextLimits.DEFAULT;

        private Builder() {
        }

        public Builder limits(ConversationContextLimits limits) {
            this.limits = Objects.requireNonNull(limits, "limits must not be null");
            return this;
        }

        public Builder message(ConversationMessage message) {
            messages.add(Objects.requireNonNull(message, "message must not be null"));
            return this;
        }

        public Builder messages(List<ConversationMessage> messages) {
            Objects.requireNonNull(messages, "messages must not be null");
            for (ConversationMessage message : messages) {
                message(message);
            }
            return this;
        }

        public Builder document(ContextDocument document) {
            documents.add(Objects.requireNonNull(document, "document must not be null"));
            return this;
        }

        public Builder documents(List<ContextDocument> documents) {
            Objects.requireNonNull(documents, "documents must not be null");
            for (ContextDocument document : documents) {
                document(document);
            }
            return this;
        }

        public Builder toolCall(ToolCall toolCall) {
            toolCalls.add(Objects.requireNonNull(toolCall, "toolCall must not be null"));
            return this;
        }

        public Builder toolCalls(List<ToolCall> toolCalls) {
            Objects.requireNonNull(toolCalls, "toolCalls must not be null");
            for (ToolCall toolCall : toolCalls) {
                toolCall(toolCall);
            }
            return this;
        }

        public Builder toolResult(ToolResult toolResult) {
            toolResults.add(Objects.requireNonNull(toolResult, "toolResult must not be null"));
            return this;
        }

        public Builder toolResults(List<ToolResult> toolResults) {
            Objects.requireNonNull(toolResults, "toolResults must not be null");
            for (ToolResult toolResult : toolResults) {
                toolResult(toolResult);
            }
            return this;
        }

        public Builder summary(String summary) {
            summaries.add(Objects.requireNonNull(summary, "summary must not be null"));
            return this;
        }

        public Builder summaries(List<String> summaries) {
            Objects.requireNonNull(summaries, "summaries must not be null");
            for (String summary : summaries) {
                summary(summary);
            }
            return this;
        }

        public ConversationContext build() {
            return new ConversationContext(this);
        }
    }
}
