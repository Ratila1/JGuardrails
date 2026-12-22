package io.jguardrails.context;

/**
 * Size limits enforced by {@link ConversationContext} (and reused by the LLM judge).
 *
 * @param maxMessages      maximum number of retained messages
 * @param maxMessageChars  maximum characters retained per message
 * @param maxDocuments     maximum number of retained documents
 * @param maxDocumentChars maximum characters retained per document
 * @param maxToolEvents    maximum number of retained tool calls and tool results each
 * @param maxSummaries     maximum number of retained summaries
 * @param maxSummaryChars  maximum characters retained per summary
 */
public record ConversationContextLimits(
        int maxMessages,
        int maxMessageChars,
        int maxDocuments,
        int maxDocumentChars,
        int maxToolEvents,
        int maxSummaries,
        int maxSummaryChars
) {

    /** Default limits: bounded enough for production chat context. */
    public static final ConversationContextLimits DEFAULT =
            new ConversationContextLimits(100, 4000, 32, 8000, 64, 8, 2000);

    public ConversationContextLimits {
        if (maxMessages < 1 || maxMessageChars < 1 || maxDocuments < 1
                || maxDocumentChars < 1 || maxToolEvents < 1 || maxSummaries < 1
                || maxSummaryChars < 1) {
            throw new IllegalArgumentException("all context limits must be >= 1");
        }
    }

    /** @return default limits */
    public static ConversationContextLimits defaults() {
        return DEFAULT;
    }

    /**
     * Creates limits with a smaller message window while keeping other bounds.
     *
     * @param maxMessages maximum retained messages
     * @return adjusted limits
     */
    public ConversationContextLimits withMaxMessages(int maxMessages) {
        return new ConversationContextLimits(maxMessages, maxMessageChars, maxDocuments,
                maxDocumentChars, maxToolEvents, maxSummaries, maxSummaryChars);
    }
}
