package io.jguardrails.pipeline;

import io.jguardrails.core.RailResult;
import io.jguardrails.decision.Decision;
import io.jguardrails.judge.JudgeEvaluation;
import io.jguardrails.normalize.DetectionView;
import io.jguardrails.normalize.DetectionViews;
import io.jguardrails.policy.PolicyEvaluation;
import io.jguardrails.signal.Severity;
import io.jguardrails.signal.Signal;
import io.jguardrails.signal.SignalCollector;
import io.jguardrails.stage.StageResult;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Builds immutable pipeline results and records view-generation metrics.
 */
final class ResultFactory {

    private final PipelineConfig config;

    ResultFactory(PipelineConfig config) {
        this.config = config;
    }

    void recordViewGeneration(DetectionViews views) {
        var metrics = config.getMetrics();
        for (DetectionView view : views.all()) {
            metrics.recordDetectionViewGenerated(view.id());
        }
        for (String limit : views.limitsReached()) {
            metrics.recordDetectionViewLimit(limit);
        }
        metrics.recordDetectionViewGeneration(views.generationTime().toNanos());
    }

    PipelineExecutionResult buildResult(
            PhaseSpec spec, String text, boolean blocked, RailResult blockingResult,
            List<RailResult> railResults, SignalCollector signals, DetectionViews views,
            Decision decision, PolicyEvaluation policyEvaluation, JudgeEvaluation judgeEvaluation,
            List<MonitorEvent> monitorEvents, Instant start) {
        return PipelineExecutionResult.builder()
                .text(text)
                .originalText(spec.originalText())
                .blocked(blocked)
                .blockingResult(blockingResult)
                .railResults(railResults)
                .signals(signals.signals())
                .detectionViews(views)
                .decision(decision)
                .policyEvaluation(policyEvaluation)
                .judgeEvaluation(judgeEvaluation != null && judgeEvaluation.escalated()
                        ? judgeEvaluation : null)
                .monitorEvents(monitorEvents == null ? List.of() : monitorEvents)
                .executionTime(Duration.between(start, Instant.now()))
                .build();
    }

    static String stopReason(StageResult stageResult, Decision decision) {
        if (stageResult.reason() != null && !stageResult.reason().isBlank()) {
            return stageResult.reason();
        }
        return decision.explanation();
    }

    static Signal errorSignal(PipelineStep step, Exception exception) {
        String reason = "Step execution failed: " + exception.getClass().getSimpleName();
        return Signal.builder(step.name(), "error")
                .score(1.0)
                .severity(Severity.CRITICAL)
                .label(Signal.HARD_DENY_LABEL)
                .view("original")
                .metadata(Signal.REASON_METADATA_KEY, reason)
                .build();
    }
}
