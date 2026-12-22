package io.jguardrails.context;

import java.time.Instant;
import java.util.Objects;

/**
 * A tool invocation recorded in the conversation context.
 *
 * @param id        application-provided identifier
 * @param name      tool name
 * @param arguments serialized arguments
 * @param trust     trust level of the calling context
 * @param source    provenance label
 * @param timestamp invocation timestamp, or {@code null}
 */
public record ToolCall(
        String id,
        String name,
        String arguments,
        TrustLevel trust,
        String source,
        Instant timestamp
) {

    public ToolCall {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("tool call id must not be blank");
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("tool call name must not be blank");
        }
        Objects.requireNonNull(arguments, "arguments must not be null");
        Objects.requireNonNull(trust, "trust must not be null");
        if (source == null || source.isBlank()) {
            throw new IllegalArgumentException("tool call source must not be blank");
        }
    }
}
