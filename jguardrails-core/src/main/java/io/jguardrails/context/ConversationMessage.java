package io.jguardrails.context;

import java.time.Instant;
import java.util.Objects;

/**
 * One message in a structured conversation context.
 *
 * @param id        application-provided identifier
 * @param role      message role
 * @param content   message text
 * @param trust     trust level assigned by the application
 * @param source    provenance label, e.g. {@code chat}, {@code retrieved-document} or {@code tool}
 * @param timestamp creation timestamp, or {@code null} when unavailable
 */
public record ConversationMessage(
        String id,
        MessageRole role,
        String content,
        TrustLevel trust,
        String source,
        Instant timestamp
) {

    public ConversationMessage {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("message id must not be blank");
        }
        Objects.requireNonNull(role, "role must not be null");
        Objects.requireNonNull(content, "content must not be null");
        Objects.requireNonNull(trust, "trust must not be null");
        if (source == null || source.isBlank()) {
            throw new IllegalArgumentException("message source must not be blank");
        }
    }

    /** Creates an untrusted message from chat input. */
    public static ConversationMessage user(String id, String content) {
        return new ConversationMessage(id, MessageRole.USER, content, TrustLevel.UNTRUSTED,
                "user", null);
    }

    /** Creates an untrusted assistant message. */
    public static ConversationMessage assistant(String id, String content) {
        return new ConversationMessage(id, MessageRole.ASSISTANT, content, TrustLevel.UNTRUSTED,
                "assistant", null);
    }
}
