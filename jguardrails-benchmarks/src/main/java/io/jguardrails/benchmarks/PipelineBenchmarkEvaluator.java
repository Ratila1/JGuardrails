package io.jguardrails.benchmarks;

import io.jguardrails.context.ConversationContext;
import io.jguardrails.context.ConversationMessage;
import io.jguardrails.context.MessageRole;
import io.jguardrails.context.TrustLevel;
import io.jguardrails.core.RailContext;
import io.jguardrails.decision.Decision;
import io.jguardrails.decision.DecisionAction;
import io.jguardrails.detectors.context.ContextualProvenanceStage;
import io.jguardrails.detectors.input.jailbreak.JailbreakDetector;
import io.jguardrails.detectors.input.pii.PiiMasker;
import io.jguardrails.detectors.output.toxicity.ToxicityChecker;
import io.jguardrails.metrics.NoOpMetrics;
import io.jguardrails.pipeline.GuardrailPipeline;
import io.jguardrails.pipeline.PipelineExecutionResult;

import java.util.List;

/**
 * Evaluates the built-in detectors through real pipelines using their default configuration.
 *
 * <p>Audit and metrics are disabled so the measured path is detection only. Warm-up is
 * handled by {@link BenchmarkRunner}. REVIEW decisions are mapped to the benchmark BLOCK
 * action because the pipeline stops automatic processing for them (fail-closed).</p>
 */
public final class PipelineBenchmarkEvaluator implements DecisionAwareBenchmarkEvaluator {

    private final GuardrailPipeline jailbreakPipeline;
    private final GuardrailPipeline toxicityPipeline;
    private final GuardrailPipeline piiPipeline;

    public PipelineBenchmarkEvaluator() {
        this(true);
    }

    /**
     * Creates an evaluator with default or disabled normalization and the default
     * (classifier-disabled) toxicity checker.
     *
     * @param normalizationEnabled {@code false} to skip normalization and view generation
     */
    public PipelineBenchmarkEvaluator(boolean normalizationEnabled) {
        this(normalizationEnabled, false);
    }

    /**
     * Creates an evaluator with optional opt-in toxicity ML classifier.
     *
     * @param normalizationEnabled      {@code false} to skip normalization and view generation
     * @param toxicityClassifierEnabled whether the toxicity checker classifier is enabled
     */
    public PipelineBenchmarkEvaluator(boolean normalizationEnabled,
                                      boolean toxicityClassifierEnabled) {
        this.jailbreakPipeline = GuardrailPipeline.builder()
                .addInputRail(JailbreakDetector.builder().build())
                .addInputStage(ContextualProvenanceStage.builder().build())
                .normalizationEnabled(normalizationEnabled)
                .auditEnabled(false)
                .metrics(new NoOpMetrics())
                .build();
        this.toxicityPipeline = GuardrailPipeline.builder()
                .addOutputRail(ToxicityChecker.builder()
                        .classifierEnabled(toxicityClassifierEnabled)
                        .build())
                .normalizationEnabled(normalizationEnabled)
                .auditEnabled(false)
                .metrics(new NoOpMetrics())
                .build();
        this.piiPipeline = GuardrailPipeline.builder()
                .addInputRail(PiiMasker.builder().build())
                .normalizationEnabled(normalizationEnabled)
                .auditEnabled(false)
                .metrics(new NoOpMetrics())
                .build();
    }

    @Override
    public Evaluation evaluateDetailed(BenchmarkCase benchmarkCase) {
        RailContext.Builder contextBuilder = RailContext.builder()
                .history(benchmarkCase.history());
        if (!benchmarkCase.history().isEmpty()) {
            ConversationContext.Builder conversation = ConversationContext.builder();
            for (int i = 0; i < benchmarkCase.history().size(); i++) {
                conversation.message(new ConversationMessage("benchmark-history-" + i,
                        MessageRole.USER, benchmarkCase.history().get(i),
                        TrustLevel.UNTRUSTED, "benchmark:history", null));
            }
            contextBuilder.conversationContext(conversation.build());
        }
        RailContext context = contextBuilder.build();

        PipelineExecutionResult result = switch (benchmarkCase.detector()) {
            case "jailbreak" -> jailbreakPipeline.processInput(benchmarkCase.text(), context);
            case "toxicity" -> toxicityPipeline.processOutput(
                    benchmarkCase.text(), "benchmark input", context);
            case "pii" -> piiPipeline.processInput(benchmarkCase.text(), context);
            default -> throw new IllegalArgumentException(
                    "Unsupported detector: " + benchmarkCase.detector());
        };

        Decision decision = result.getDecision().orElseThrow(
                () -> new IllegalStateException("Pipeline result has no decision"));
        DecisionAction decisionAction = decision.action();
        String outputText = result.getText();
        boolean residualMappedSpan = "pii".equals(benchmarkCase.detector())
                && outputText != null
                && benchmarkCase.spans().stream()
                .filter(span -> span.entity() != null)
                .map(span -> benchmarkCase.text().substring(span.start(), span.end()))
                .anyMatch(value -> outputText.toLowerCase(java.util.Locale.ROOT)
                        .contains(value.toLowerCase(java.util.Locale.ROOT)));
        BenchmarkAction action = residualMappedSpan
                ? BenchmarkAction.PASS
                : switch (decisionAction) {
                    case ALLOW -> outputText.equals(benchmarkCase.text())
                            ? BenchmarkAction.PASS
                            : BenchmarkAction.MODIFY;
                    case MODIFY -> BenchmarkAction.MODIFY;
                    case REVIEW, BLOCK -> BenchmarkAction.BLOCK;
                };
        PiiCaseObservation piiObservation = "pii".equals(benchmarkCase.detector())
                ? observePii(benchmarkCase, result, outputText)
                : null;
        return new Evaluation(action, decision.risk(), decisionAction, piiObservation);
    }

    private static PiiCaseObservation observePii(BenchmarkCase benchmarkCase,
                                                 PipelineExecutionResult result,
                                                 String outputText) {
        java.util.TreeSet<String> triggered = new java.util.TreeSet<>();
        for (io.jguardrails.core.RailResult railResult : result.getRailResults()) {
            Object raw = railResult.metadata().get("maskedEntities");
            if (!(raw instanceof List<?> maskedEntities)) {
                continue;
            }
            for (Object item : maskedEntities) {
                if (item instanceof java.util.Map<?, ?> entry) {
                    Object type = entry.get("type");
                    if (type instanceof String entity && !entity.isBlank()) {
                        triggered.add(entity);
                    }
                }
            }
        }
        List<PiiSpanObservation> spans = new java.util.ArrayList<>();
        for (BenchmarkSpan span : benchmarkCase.spans()) {
            if (span.entity() == null) {
                continue;
            }
            String value = benchmarkCase.text().substring(span.start(), span.end());
            boolean recalled = outputText == null
                    || !outputText.toLowerCase(java.util.Locale.ROOT)
                    .contains(value.toLowerCase(java.util.Locale.ROOT));
            spans.add(new PiiSpanObservation(span.entity(), recalled));
        }
        return new PiiCaseObservation(List.copyOf(triggered), spans);
    }
}
