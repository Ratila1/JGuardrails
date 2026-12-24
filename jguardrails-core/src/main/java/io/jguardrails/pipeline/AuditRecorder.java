package io.jguardrails.pipeline;

import io.jguardrails.audit.AuditEntry;
import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailMode;
import io.jguardrails.core.RailResult;
import io.jguardrails.decision.Decision;
import io.jguardrails.decision.DecisionAction;
import io.jguardrails.risk.RiskBuckets;
import io.jguardrails.signal.Signal;
import io.jguardrails.stage.StageResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Records audit events, monitor observations and decision/risk metrics for pipeline phases.
 */
final class AuditRecorder {

    private static final Logger log = LoggerFactory.getLogger(AuditRecorder.class);

    private final PipelineConfig config;

    AuditRecorder(PipelineConfig config) {
        this.config = config;
    }

    MonitorEvent recordMonitor(String phase, PipelineStep step, StageResult stepResult,
                               RailResult railResult, String originalText,
                               RailContext context) {
        DecisionAction proposed = proposedMonitorAction(stepResult, railResult);
        String reason = railResult != null && railResult.reason() != null
                ? railResult.reason()
                : stepResult.reason();
        MonitorEvent event = new MonitorEvent(phase, step.name(), step.signalCategory(),
                proposed, reason, stepResult.signals());
        config.getMetrics().recordMonitor(phase, step.name(), proposed.name());
        if (config.isAuditEnabled()) {
            config.getAuditLogger().log(AuditEntry.monitored(
                    auditText(originalText), step.name(), reason,
                    correlationId(context), sessionId(context), proposed.name()));
        }
        log.warn("{}", event.warning());
        return event;
    }

    void auditBlocked(String text, String railName, String reason,
                      RailContext context, Decision decision) {
        if (config.isAuditEnabled()) {
            config.getAuditLogger().log(AuditEntry.blocked(
                    auditText(text), railName, reason,
                    correlationId(context), sessionId(context),
                    decisionRisk(decision), decisionAction(decision)));
        }
    }

    void auditReview(String text, String stepName, String reason,
                     RailContext context, Decision decision) {
        if (config.isAuditEnabled()) {
            config.getAuditLogger().log(AuditEntry.review(
                    auditText(text), stepName, reason,
                    correlationId(context), sessionId(context),
                    decisionRisk(decision), decisionAction(decision)));
        }
    }

    void auditModified(String originalText, String resultText, String railName,
                       String reason, RailContext context, Decision decision) {
        if (config.isAuditEnabled()) {
            config.getAuditLogger().log(AuditEntry.modified(
                    auditText(originalText), auditText(resultText), railName, reason,
                    correlationId(context), sessionId(context),
                    decisionRisk(decision), decisionAction(decision)));
        }
    }

    void auditError(String text, String railName, Exception exception,
                    RailContext context, Decision decision) {
        if (config.isAuditEnabled()) {
            config.getAuditLogger().log(AuditEntry.error(
                    auditText(text),
                    railName,
                    "Rail execution failed: " + exception.getClass().getSimpleName(),
                    correlationId(context), sessionId(context),
                    decisionRisk(decision), decisionAction(decision)));
        }
    }

    void recordDecision(Decision decision) {
        var metrics = config.getMetrics();
        metrics.recordDecision(
                decision.action(),
                decision.profileName(),
                RiskBuckets.bucket(decision.riskScore()));
        metrics.recordRiskScore(decision.riskScore(), decision.profileName(), decision.action());
    }

    private static DecisionAction proposedMonitorAction(StageResult stepResult,
                                                        RailResult railResult) {
        if (railResult != null) {
            if (railResult.isBlocked()) {
                return DecisionAction.BLOCK;
            }
            if (railResult.isModified()) {
                return DecisionAction.MODIFY;
            }
            return DecisionAction.ALLOW;
        }
        if (stepResult.modifiedText() != null) {
            return DecisionAction.MODIFY;
        }
        if (stepResult.signals().stream().anyMatch(Signal::isHardDeny)) {
            return DecisionAction.BLOCK;
        }
        if (!stepResult.signals().isEmpty()) {
            return DecisionAction.REVIEW;
        }
        return DecisionAction.ALLOW;
    }

    private String correlationId(RailContext context) {
        return context.getCorrelationId().orElse(null);
    }

    private String sessionId(RailContext context) {
        return context.getSessionId().orElse(null);
    }

    private Double decisionRisk(Decision decision) {
        return decision == null ? null : decision.riskScore();
    }

    private String decisionAction(Decision decision) {
        return decision == null ? null : decision.action().name();
    }

    private String auditText(String text) {
        return config.isIncludeAuditText() ? text : null;
    }
}
