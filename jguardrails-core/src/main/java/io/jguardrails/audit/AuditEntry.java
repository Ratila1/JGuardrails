package io.jguardrails.audit;

import java.time.Instant;
import java.util.Objects;

/**
 * An immutable audit record produced when a rail blocks, modifies, reviews or fails.
 *
 * <p>Contains event metadata (correlation id, session id, rail, reason, optional risk score and
 * decision action) and optionally original/result text only when explicitly enabled. Raw text is
 * {@code null} by default.</p>
 */
public final class AuditEntry {

    /** Type of guardrail event. */
    public enum Type {
        BLOCKED,
        MODIFIED,
        REVIEW,
        ERROR,
        MONITORED
    }

    private final Instant timestamp;
    private final String originalText;
    private final String resultText;
    private final String railName;
    private final String reason;
    private final Type type;
    private final String correlationId;
    private final String sessionId;
    private final Double riskScore;
    private final String decisionAction;

    private AuditEntry(Instant timestamp, String originalText, String resultText,
                       String railName, String reason, Type type, String correlationId,
                       String sessionId, Double riskScore, String decisionAction) {
        this.timestamp = Objects.requireNonNull(timestamp);
        this.originalText = originalText;
        this.resultText = resultText;
        this.railName = Objects.requireNonNull(railName);
        this.reason = reason;
        this.type = Objects.requireNonNull(type);
        this.correlationId = correlationId;
        this.sessionId = sessionId;
        this.riskScore = riskScore;
        this.decisionAction = decisionAction;
    }

    public static AuditEntry blocked(String originalText, String railName, String reason) {
        return blocked(originalText, railName, reason, null, null, null, null);
    }

    public static AuditEntry blocked(String originalText, String railName, String reason,
                                     String correlationId, String sessionId,
                                     Double riskScore, String decisionAction) {
        return new AuditEntry(Instant.now(), originalText, null, railName, reason,
                Type.BLOCKED, correlationId, sessionId, riskScore, decisionAction);
    }

    public static AuditEntry modified(String originalText, String resultText, String railName,
                                      String reason) {
        return modified(originalText, resultText, railName, reason, null, null);
    }

    public static AuditEntry modified(String originalText, String resultText, String railName,
                                      String reason, String correlationId, String sessionId) {
        return modified(originalText, resultText, railName, reason, correlationId, sessionId,
                null, null);
    }

    public static AuditEntry modified(String originalText, String resultText, String railName,
                                      String reason, String correlationId, String sessionId,
                                      Double riskScore, String decisionAction) {
        return new AuditEntry(Instant.now(), originalText, resultText, railName, reason,
                Type.MODIFIED, correlationId, sessionId, riskScore, decisionAction);
    }

    public static AuditEntry review(String originalText, String railName, String reason) {
        return review(originalText, railName, reason, null, null, null, null);
    }

    public static AuditEntry review(String originalText, String railName, String reason,
                                    String correlationId, String sessionId,
                                    Double riskScore, String decisionAction) {
        return new AuditEntry(Instant.now(), originalText, null, railName, reason,
                Type.REVIEW, correlationId, sessionId, riskScore, decisionAction);
    }

    public static AuditEntry error(String originalText, String railName, String reason) {
        return error(originalText, railName, reason, null, null);
    }

    public static AuditEntry error(String originalText, String railName, String reason,
                                   String correlationId, String sessionId) {
        return error(originalText, railName, reason, correlationId, sessionId, null, null);
    }

    public static AuditEntry error(String originalText, String railName, String reason,
                                   String correlationId, String sessionId,
                                   Double riskScore, String decisionAction) {
        return new AuditEntry(Instant.now(), originalText, null, railName, reason,
                Type.ERROR, correlationId, sessionId, riskScore, decisionAction);
    }

    public static AuditEntry monitored(String originalText, String railName, String reason,
                                       String correlationId, String sessionId,
                                       String proposedAction) {
        return new AuditEntry(Instant.now(), originalText, null, railName, reason,
                Type.MONITORED, correlationId, sessionId, null, proposedAction);
    }

    public Instant getTimestamp() { return timestamp; }
    public String getOriginalText() { return originalText; }
    public String getResultText() { return resultText; }
    public String getRailName() { return railName; }
    public String getReason() { return reason; }
    public Type getType() { return type; }
    public String getCorrelationId() { return correlationId; }
    public String getSessionId() { return sessionId; }
    public Double getRiskScore() { return riskScore; }
    public String getDecisionAction() { return decisionAction; }

    @Override
    public String toString() {
        return String.format(
                "AuditEntry{type=%s, rail='%s', reason='%s', correlationId=%s, sessionId=%s, "
                        + "riskScore=%s, action=%s, timestamp=%s}",
                type, railName, reason, correlationId, sessionId, riskScore,
                decisionAction, timestamp);
    }
}
