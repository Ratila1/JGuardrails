package io.jguardrails.context;

import java.time.Instant;
import java.util.Objects;

/**
 * Result returned by a tool invocation.
 *
 * @param id          application-provided identifier
 * @param toolCallId  identifier of the originating {@link ToolCall}
 * @param content     result text
 * @param trust       trust level assigned by the application
 * @param source      provenance label
 * @param timestamp   completion timestamp, or {@code null}
 */
public record ToolResult(
        String id,
        String toolCallId,
        String content,
        TrustLevel trust,
        String source,
        Instant timestamp
) {

    public ToolResult {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("tool result id must not be blank");
        }
        if (toolCallId == null || toolCallId.isBlank()) {
            throw new IllegalArgumentException("toolCallId must not be blank");
        }
        Objects.requireNonNull(content, "content must not be null");
        Objects.requireNonNull(trust, "trust must not be null");
        if (source == null || source.isBlank()) {
            throw new IllegalArgumentException("tool result source must not be blank");
        }
    }
}
