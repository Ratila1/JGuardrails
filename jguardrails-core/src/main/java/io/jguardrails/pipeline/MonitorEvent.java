package io.jguardrails.pipeline;

import io.jguardrails.decision.DecisionAction;
import io.jguardrails.signal.Signal;

import java.util.List;
import java.util.Objects;

/**
 * A non-enforced observation produced by a rail or stage configured in
 * {@link io.jguardrails.core.RailMode#MONITOR} mode.
 *
 * <p>Monitor events carry the signals and the action that enforcement would have proposed,
 * without modifying or stopping the request. They are exposed on
 * {@link PipelineExecutionResult#getMonitorEvents()} and summarised in
 * {@link PipelineExecutionResult#getWarnings()}.</p>
 *
 * @param phase           {@code input} or {@code output}
 * @param stepName        rail or stage name
 * @param signalCategory  detector signal category
 * @param proposedAction  action enforcement would have proposed
 * @param reason          human-readable reason, or {@code null}
 * @param signals         immutable signals observed in monitor mode
 */
public record MonitorEvent(
        String phase,
        String stepName,
        String signalCategory,
        DecisionAction proposedAction,
        String reason,
        List<Signal> signals
) {

    public MonitorEvent {
        Objects.requireNonNull(phase, "phase must not be null");
        Objects.requireNonNull(stepName, "stepName must not be null");
        Objects.requireNonNull(signalCategory, "signalCategory must not be null");
        Objects.requireNonNull(proposedAction, "proposedAction must not be null");
        signals = signals == null ? List.of() : List.copyOf(signals);
    }

    /** @return explicit warning text for inclusion in logs, responses or audit */
    public String warning() {
        String suffix = reason == null || reason.isBlank() ? "" : " (" + reason + ")";
        return "Monitor mode: rail '" + stepName + "' in " + phase
                + " phase would have proposed " + proposedAction + suffix
                + "; request was not blocked or modified.";
    }
}
