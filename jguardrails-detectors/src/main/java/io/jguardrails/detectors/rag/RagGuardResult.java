package io.jguardrails.detectors.rag;

import io.jguardrails.context.ContextDocument;
import io.jguardrails.signal.Signal;

import java.util.List;
import java.util.Objects;

/**
 * Result of sanitizing retrieved documents before inserting them into model context.
 *
 * @param acceptedDocuments documents safe to insert (PII sanitized, provenance forced untrusted)
 * @param rejectedDocuments documents excluded because input guardrails stopped/reviewed them
 * @param signals           signals collected while scanning all documents
 */
public record RagGuardResult(
        List<ContextDocument> acceptedDocuments,
        List<RagRejection> rejectedDocuments,
        List<Signal> signals
) {

    public RagGuardResult {
        acceptedDocuments = acceptedDocuments == null ? List.of() : List.copyOf(acceptedDocuments);
        rejectedDocuments = rejectedDocuments == null ? List.of() : List.copyOf(rejectedDocuments);
        signals = signals == null ? List.of() : List.copyOf(signals);
    }

    /** @return {@code true} when all retrieved documents were accepted */
    public boolean allAccepted() {
        return rejectedDocuments.isEmpty();
    }

    /**
     * One excluded retrieved document.
     *
     * @param document original retrieved document
     * @param reason   safe explanation (no raw text guarantee depends on pipeline decision)
     * @param signals  signals produced while scanning this document
     */
    public record RagRejection(ContextDocument document, String reason, List<Signal> signals) {
        public RagRejection {
            Objects.requireNonNull(document, "document must not be null");
            reason = reason == null ? "" : reason;
            signals = signals == null ? List.of() : List.copyOf(signals);
        }
    }
}
