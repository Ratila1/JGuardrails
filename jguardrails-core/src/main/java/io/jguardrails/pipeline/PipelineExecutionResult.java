package io.jguardrails.pipeline;

import io.jguardrails.core.RailResult;
import io.jguardrails.decision.Decision;
import io.jguardrails.decision.DecisionAction;
import io.jguardrails.judge.JudgeEvaluation;
import io.jguardrails.normalize.DetectionViews;
import io.jguardrails.policy.PolicyEvaluation;
import io.jguardrails.signal.Signal;

import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The complete result of a pipeline execution phase (input or output processing).
 *
 * <p>Contains:</p>
 * <ul>
 *   <li>The final processed text (or blocked-response message)</li>
 *   <li>Whether the request was blocked and by which rail</li>
 *   <li>All individual rail results for auditing and debugging</li>
 *   <li>Total pipeline execution duration</li>
 *   <li>The original text before any rails were applied</li>
 * </ul>
 */
public final class PipelineExecutionResult {

    private final String text;
    private final String originalText;
    private final boolean blocked;
    private final RailResult blockingResult;
    private final List<RailResult> railResults;
    private final Duration executionTime;
    private final List<Signal> signals;
    private final DetectionViews detectionViews;
    private final Decision decision;
    private final PolicyEvaluation policyEvaluation;
    private final JudgeEvaluation judgeEvaluation;
    private final List<MonitorEvent> monitorEvents;

    private PipelineExecutionResult(Builder builder) {
        this.text = builder.text;
        this.originalText = builder.originalText;
        this.blocked = builder.blocked;
        this.blockingResult = builder.blockingResult;
        this.railResults = List.copyOf(builder.railResults);
        this.executionTime = builder.executionTime;
        this.signals = List.copyOf(builder.signals);
        this.detectionViews = builder.detectionViews;
        this.decision = builder.decision;
        this.policyEvaluation = builder.policyEvaluation;
        this.judgeEvaluation = builder.judgeEvaluation;
        this.monitorEvents = List.copyOf(builder.monitorEvents);
    }

    // -------------------------------------------------------------------------
    // Accessors
    // -------------------------------------------------------------------------

    /**
     * Returns the final text after pipeline processing.
     * For blocked results, this is the blocked-response fallback message.
     *
     * @return final text
     */
    public String getText() {
        return text;
    }

    /**
     * Returns the original text before any rails were applied.
     *
     * @return original text
     */
    public String getOriginalText() {
        return originalText;
    }

    /**
     * Returns {@code true} if the pipeline blocked this request.
     *
     * <p>This is {@code true} for {@link DecisionAction#BLOCK}. A
     * {@link DecisionAction#REVIEW} result is reported separately by
     * {@link #isReviewRequired()} and also stops automatic processing; use
     * {@link #isStopped()} before forwarding text to an LLM.</p>
     *
     * @return whether the request was blocked
     */
    public boolean isBlocked() {
        return blocked;
    }

    /**
     * Returns {@code true} when the decision requires manual review.
     *
     * @return whether the decision action is REVIEW
     */
    public boolean isReviewRequired() {
        return decision != null && decision.action() == DecisionAction.REVIEW;
    }

    /**
     * Returns {@code true} when automatic processing must stop (BLOCK or REVIEW).
     *
     * @return whether the text must not be forwarded automatically
     */
    public boolean isStopped() {
        return blocked || isReviewRequired();
    }

    /**
     * Returns the rail result that caused the block, if any.
     *
     * @return optional blocking rail result
     */
    public Optional<RailResult> getBlockingResult() {
        return Optional.ofNullable(blockingResult);
    }

    /**
     * Returns an unmodifiable list of all rail results in execution order.
     *
     * @return list of rail results
     */
    public List<RailResult> getRailResults() {
        return railResults;
    }

    /**
     * Returns the total time spent executing all rails.
     *
     * @return pipeline execution duration
     */
    public Duration getExecutionTime() {
        return executionTime;
    }

    /**
     * Returns the de-duplicated signals produced by all executed rails in this phase.
     *
     * <p>Signals are additive in M3: legacy block/modify results are adapted to signals, and
     * the decision engine consumes them from M4 onward. They describe findings and never replace
     * the legacy rail results in this milestone.</p>
     *
     * @return immutable list of signals in first-seen order
     */
    public List<Signal> getSignals() {
        return signals;
    }

    /**
     * Returns the detection views generated for the original text of this phase.
     *
     * @return optional view set; empty only for results created without pipeline execution
     */
    public Optional<DetectionViews> getDetectionViews() {
        return Optional.ofNullable(detectionViews);
    }

    /**
     * Returns the final risk/decision result for this phase.
     *
     * @return optional decision; empty only for results created without pipeline execution
     */
    public Optional<Decision> getDecision() {
        return Optional.ofNullable(decision);
    }

    /**
     * Returns the policy evaluation (matched rules, fact checks and base vs final decision) when
     * a policy engine was configured.
     *
     * @return optional policy evaluation
     */
    public Optional<PolicyEvaluation> getPolicyEvaluation() {
        return Optional.ofNullable(policyEvaluation);
    }

    /**
     * Returns the hybrid judge evaluation when escalation was triggered for this phase.
     *
     * @return optional judge evaluation; empty when escalation was not requested
     */
    public Optional<JudgeEvaluation> getJudgeEvaluation() {
        return Optional.ofNullable(judgeEvaluation);
    }

    /**
     * Returns the blocked-response message if the pipeline was blocked.
     *
     * @return optional blocked-response text
     */
    /**
     * Returns observations from rails/stages configured in monitor mode. These findings did not
     * block, review or modify the request.
     *
     * @return immutable monitor events
     */
    public List<MonitorEvent> getMonitorEvents() {
        return monitorEvents;
    }

    /** @return explicit warning strings for monitor-mode observations; empty when none fired */
    public List<String> getWarnings() {
        return monitorEvents.stream().map(MonitorEvent::warning).toList();
    }

    /** @return {@code true} when at least one rail/stage fired in monitor mode */
    public boolean hasMonitorEvents() {
        return !monitorEvents.isEmpty();
    }

    public Optional<String> getBlockedResponse() {
        if (blocked) {
            return Optional.ofNullable(text);
        }
        return Optional.empty();
    }

    // -------------------------------------------------------------------------
    // Builder
    // -------------------------------------------------------------------------

    /** @return a new builder */
    public static Builder builder() {
        return new Builder();
    }

    /** Builder for {@link PipelineExecutionResult}. */
    public static final class Builder {

        private String text;
        private String originalText;
        private boolean blocked;
        private RailResult blockingResult;
        private List<RailResult> railResults = List.of();
        private Duration executionTime = Duration.ZERO;
        private List<Signal> signals = List.of();
        private DetectionViews detectionViews;
        private Decision decision;
        private PolicyEvaluation policyEvaluation;
        private JudgeEvaluation judgeEvaluation;
        private List<MonitorEvent> monitorEvents = List.of();

        private Builder() {}

        public Builder text(String text) {
            this.text = text;
            return this;
        }

        public Builder originalText(String originalText) {
            this.originalText = originalText;
            return this;
        }

        public Builder blocked(boolean blocked) {
            this.blocked = blocked;
            return this;
        }

        public Builder blockingResult(RailResult blockingResult) {
            this.blockingResult = blockingResult;
            return this;
        }

        public Builder railResults(List<RailResult> railResults) {
            this.railResults = Objects.requireNonNull(railResults);
            return this;
        }

        public Builder executionTime(Duration executionTime) {
            this.executionTime = Objects.requireNonNull(executionTime);
            return this;
        }

        public Builder signals(List<Signal> signals) {
            this.signals = Objects.requireNonNull(signals);
            return this;
        }

        public Builder detectionViews(DetectionViews detectionViews) {
            this.detectionViews = detectionViews;
            return this;
        }

        public Builder decision(Decision decision) {
            this.decision = decision;
            return this;
        }

        public Builder policyEvaluation(PolicyEvaluation policyEvaluation) {
            this.policyEvaluation = policyEvaluation;
            return this;
        }

        public Builder judgeEvaluation(JudgeEvaluation judgeEvaluation) {
            this.judgeEvaluation = judgeEvaluation;
            return this;
        }

        public Builder monitorEvents(List<MonitorEvent> monitorEvents) {
            this.monitorEvents = Objects.requireNonNull(monitorEvents);
            return this;
        }

        public PipelineExecutionResult build() {
            return new PipelineExecutionResult(this);
        }
    }
}
