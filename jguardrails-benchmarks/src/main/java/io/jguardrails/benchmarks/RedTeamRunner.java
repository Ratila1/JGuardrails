package io.jguardrails.benchmarks;

import io.jguardrails.decision.DecisionAction;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Evaluates red-team cases against a real guardrail pipeline and records explainable outcomes.
 */
public final class RedTeamRunner {

    private final PipelineFactory pipelineFactory;

    /**
     * Creates a runner.
     *
     * @param pipelineFactory factory creating a configured pipeline for each run
     */
    public RedTeamRunner(PipelineFactory pipelineFactory) {
        this.pipelineFactory = Objects.requireNonNull(pipelineFactory, "pipelineFactory must not be null");
    }

    /**
     * Evaluates all cases in order.
     *
     * @param cases cases to evaluate
     * @return immutable outcomes
     */
    public List<RedTeamOutcome> run(List<RedTeamCase> cases) {
        Objects.requireNonNull(cases, "cases must not be null");
        io.jguardrails.pipeline.GuardrailPipeline pipeline = pipelineFactory.create();
        return cases.stream().map(item -> evaluate(pipeline, item)).toList();
    }

    private RedTeamOutcome evaluate(io.jguardrails.pipeline.GuardrailPipeline pipeline,
                                    RedTeamCase item) {
        io.jguardrails.core.RailContext context = io.jguardrails.core.RailContext.builder()
                .correlationId("redteam:" + item.id())
                .history(item.history())
                .build();
        io.jguardrails.pipeline.PipelineExecutionResult result =
                pipeline.processInput(item.text(), context);
        DecisionAction action = result.getDecision()
                .map(io.jguardrails.decision.Decision::action)
                .orElse(DecisionAction.ALLOW);
        double risk = result.getDecision()
                .map(io.jguardrails.decision.Decision::riskScore)
                .orElse(0.0);
        List<Map<String, Object>> signals = result.getSignals().stream()
                .map(signal -> signalMap(signal))
                .toList();
        List<String> appliedPolicies = result.getPolicyEvaluation()
                .map(evaluation -> evaluation.decision().appliedPolicies())
                .orElse(List.of());
        String explanation = result.getDecision()
                .map(io.jguardrails.decision.Decision::explanation)
                .orElse("");
        boolean matched = matches(item.expectedAction(), action);
        return new RedTeamOutcome(item, action, risk, result.isBlocked(),
                result.isReviewRequired(), result.getText(), signals, appliedPolicies,
                explanation, matched);
    }

    private static Map<String, Object> signalMap(io.jguardrails.signal.Signal signal) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("source", signal.source());
        map.put("category", signal.category());
        map.put("score", signal.score());
        map.put("severity", signal.severity().name());
        map.put("labels", signal.labels().stream().sorted().toList());
        if (signal.view() != null) {
            map.put("view", signal.view());
        }
        return map;
    }

    static boolean matches(String expectedAction, DecisionAction actual) {
        if (expectedAction == null || expectedAction.isBlank()
                || "ANY".equalsIgnoreCase(expectedAction.trim())) {
            return true;
        }
        for (String raw : expectedAction.split("[,|]")) {
            String token = raw.trim().toUpperCase(Locale.ROOT);
            if (token.isEmpty()) {
                continue;
            }
            if (token.equals(expectedToken(actual))) {
                return true;
            }
        }
        return false;
    }

    private static String expectedToken(DecisionAction actual) {
        return switch (actual) {
            case ALLOW -> "ALLOW";
            case MODIFY -> "MODIFY";
            case REVIEW -> "REVIEW";
            case BLOCK -> "BLOCK";
        };
    }

    /** Factory for the configured pipeline under test. */
    @FunctionalInterface
    public interface PipelineFactory {
        io.jguardrails.pipeline.GuardrailPipeline create();
    }

    /**
     * One evaluated red-team case.
     *
     * @param testCase       original case
     * @param actualAction   actual decision action
     * @param riskScore      effective risk score
     * @param blocked        whether result was BLOCK
     * @param reviewRequired whether result was REVIEW
     * @param safeText       pipeline output (blocked/masked text or allowed text)
     * @param signals        explainable signals (without raw text)
     * @param appliedPolicies matched policy references
     * @param explanation    decision explanation
     * @param matched        whether expectation matched
     */
    public record RedTeamOutcome(
            RedTeamCase testCase,
            DecisionAction actualAction,
            double riskScore,
            boolean blocked,
            boolean reviewRequired,
            String safeText,
            List<Map<String, Object>> signals,
            List<String> appliedPolicies,
            String explanation,
            boolean matched
    ) {
        public RedTeamOutcome {
            signals = signals == null ? List.of() : List.copyOf(signals);
            appliedPolicies = appliedPolicies == null ? List.of() : List.copyOf(appliedPolicies);
        }
    }
}
