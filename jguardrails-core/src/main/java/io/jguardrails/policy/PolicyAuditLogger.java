package io.jguardrails.policy;

/** Sink for policy bundle load/update audit events. */
@FunctionalInterface
public interface PolicyAuditLogger {

    /**
     * Records a policy audit event.
     *
     * @param event audit event
     */
    void log(PolicyAuditEvent event);

    /** @return logger that discards events */
    static PolicyAuditLogger noop() {
        return event -> {
        };
    }
}
