package io.jguardrails.audit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Locale;

/**
 * SLF4J-backed audit logger.
 *
 * <p>By default BLOCKED and REVIEW events are logged at WARN, MODIFIED events at INFO and ERROR
 * events at ERROR. The minimum event level can be configured with
 * {@link #DefaultAuditLogger(String)}; events below the threshold are suppressed. For example,
 * a minimum level of {@code WARN} logs blocks, reviews and rail errors but suppresses
 * modifications, while {@code INFO} logs all four event types.</p>
 */
public class DefaultAuditLogger implements AuditLogger {

    private static final Logger log = LoggerFactory.getLogger("io.jguardrails.audit");

    private enum Severity {
        TRACE, DEBUG, INFO, WARN, ERROR
    }

    private final Severity minimumLevel;

    /**
     * Creates a logger that emits all audit events (minimum level {@code INFO}).
     */
    public DefaultAuditLogger() {
        this("INFO");
    }

    /**
     * Creates a logger with the given minimum event level.
     *
     * @param minimumLevel one of TRACE, DEBUG, INFO, WARN, ERROR (case-insensitive)
     * @throws IllegalArgumentException if the level is not recognised
     */
    public DefaultAuditLogger(String minimumLevel) {
        if (minimumLevel == null || minimumLevel.isBlank()) {
            throw new IllegalArgumentException("Audit minimum level must not be blank");
        }
        try {
            this.minimumLevel = Severity.valueOf(minimumLevel.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(
                    "Unknown audit level '" + minimumLevel
                    + "'. Supported values: TRACE, DEBUG, INFO, WARN, ERROR.", e);
        }
    }

    @Override
    public void log(AuditEntry entry) {
        switch (entry.getType()) {
            case BLOCKED -> emit(Severity.WARN, "BLOCKED", entry);
            case MODIFIED -> emit(Severity.INFO, "MODIFIED", entry);
            case REVIEW -> emit(Severity.WARN, "REVIEW", entry);
            case ERROR -> emit(Severity.ERROR, "ERROR", entry);
            case MONITORED -> emit(Severity.INFO, "MONITORED", entry);
        }
    }

    private void emit(Severity eventLevel, String label, AuditEntry entry) {
        if (eventLevel.ordinal() < minimumLevel.ordinal()) {
            return;
        }
        String context = "correlationId=" + entry.getCorrelationId()
                + " sessionId=" + entry.getSessionId()
                + " action=" + entry.getDecisionAction()
                + " riskScore=" + entry.getRiskScore();
        switch (eventLevel) {
            case TRACE -> log.trace("[GUARDRAIL AUDIT] {} by rail='{}' reason='{}' {} at {}",
                    label, entry.getRailName(), entry.getReason(), context, entry.getTimestamp());
            case DEBUG -> log.debug("[GUARDRAIL AUDIT] {} by rail='{}' reason='{}' {} at {}",
                    label, entry.getRailName(), entry.getReason(), context, entry.getTimestamp());
            case INFO -> log.info("[GUARDRAIL AUDIT] {} by rail='{}' reason='{}' {} at {}",
                    label, entry.getRailName(), entry.getReason(), context, entry.getTimestamp());
            case WARN -> log.warn("[GUARDRAIL AUDIT] {} by rail='{}' reason='{}' {} at {}",
                    label, entry.getRailName(), entry.getReason(), context, entry.getTimestamp());
            case ERROR -> log.error("[GUARDRAIL AUDIT] {} by rail='{}' reason='{}' {} at {}",
                    label, entry.getRailName(), entry.getReason(), context, entry.getTimestamp());
        }
    }
}
