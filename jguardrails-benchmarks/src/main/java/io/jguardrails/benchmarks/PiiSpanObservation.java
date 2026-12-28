package io.jguardrails.benchmarks;

/**
 * Outcome of one expected mapped PII span after masking, without retaining its text.
 *
 * @param entity   expected JGuardrails PII entity name
 * @param recalled {@code true} when the span value no longer appears in the output text
 */
public record PiiSpanObservation(String entity, boolean recalled) {

    public PiiSpanObservation {
        if (entity == null || entity.isBlank()) {
            throw new IllegalArgumentException("entity must not be blank");
        }
    }
}
