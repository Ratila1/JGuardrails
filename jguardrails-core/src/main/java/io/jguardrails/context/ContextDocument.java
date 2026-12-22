package io.jguardrails.context;

import java.time.Instant;
import java.util.Objects;

/**
 * A document supplied as context (for example a retrieved document, attachment or quoted
 * example).
 *
 * @param id        application-provided identifier
 * @param type      document type used by policy fact {@code document.type}, e.g. {@code faq},
 *                  {@code contract} or {@code example}
 * @param content   document text
 * @param trust     trust level assigned by the application
 * @param source    provenance label
 * @param timestamp creation timestamp, or {@code null} when unavailable
 */
public record ContextDocument(
        String id,
        String type,
        String content,
        TrustLevel trust,
        String source,
        Instant timestamp
) {

    public ContextDocument {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("document id must not be blank");
        }
        if (type == null || type.isBlank()) {
            throw new IllegalArgumentException("document type must not be blank");
        }
        Objects.requireNonNull(content, "content must not be null");
        Objects.requireNonNull(trust, "trust must not be null");
        if (source == null || source.isBlank()) {
            throw new IllegalArgumentException("document source must not be blank");
        }
    }
}
