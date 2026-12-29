package io.jguardrails.benchmarks;

import java.util.List;

/**
 * PII detection details for one evaluated case.
 *
 * <p>Only entity names and span outcomes are retained; raw text and masked values are never
 * stored here so reports cannot leak case content.</p>
 *
 * @param triggeredEntities distinct entity types reported by the PII detector, sorted
 * @param spans             expected mapped span outcomes; empty for negatives
 */
public record PiiCaseObservation(
        List<String> triggeredEntities,
        List<PiiSpanObservation> spans
) {

    public PiiCaseObservation {
        triggeredEntities = triggeredEntities == null ? List.of() : List.copyOf(triggeredEntities);
        spans = spans == null ? List.of() : List.copyOf(spans);
    }
}
