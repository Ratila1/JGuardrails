package io.jguardrails.benchmarks;

import io.jguardrails.core.RailContext;
import io.jguardrails.detectors.input.jailbreak.JailbreakDetector;
import io.jguardrails.detectors.input.pii.PiiMasker;
import io.jguardrails.detectors.output.toxicity.ToxicityChecker;
import io.jguardrails.metrics.NoOpMetrics;
import io.jguardrails.pipeline.GuardrailPipeline;
import io.jguardrails.pipeline.PipelineExecutionResult;

/**
 * Evaluates the built-in detectors through real pipelines using their default configuration.
 *
 * <p>Audit and metrics are disabled so the measured path is detection only. Warm-up is
 * handled by {@link BenchmarkRunner}.</p>
 */
public final class PipelineBenchmarkEvaluator implements BenchmarkEvaluator {

    private final GuardrailPipeline jailbreakPipeline;
    private final GuardrailPipeline toxicityPipeline;
    private final GuardrailPipeline piiPipeline;

    public PipelineBenchmarkEvaluator() {
        this(true);
    }

    /**
     * Creates an evaluator with default or disabled normalization.
     *
     * @param normalizationEnabled {@code false} to skip normalization and view generation
     */
    public PipelineBenchmarkEvaluator(boolean normalizationEnabled) {
        this.jailbreakPipeline = GuardrailPipeline.builder()
                .addInputRail(JailbreakDetector.builder().build())
                .normalizationEnabled(normalizationEnabled)
                .auditEnabled(false)
                .metrics(new NoOpMetrics())
                .build();
        this.toxicityPipeline = GuardrailPipeline.builder()
                .addOutputRail(ToxicityChecker.builder().build())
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
    public BenchmarkAction evaluate(BenchmarkCase benchmarkCase) {
        RailContext context = RailContext.builder()
                .history(benchmarkCase.history())
                .build();

        PipelineExecutionResult result = switch (benchmarkCase.detector()) {
            case "jailbreak" -> jailbreakPipeline.processInput(benchmarkCase.text(), context);
            case "toxicity" -> toxicityPipeline.processOutput(
                    benchmarkCase.text(), "benchmark input", context);
            case "pii" -> piiPipeline.processInput(benchmarkCase.text(), context);
            default -> throw new IllegalArgumentException(
                    "Unsupported detector: " + benchmarkCase.detector());
        };

        if (result.isBlocked()) {
            return BenchmarkAction.BLOCK;
        }
        if (!result.getText().equals(benchmarkCase.text())) {
            return BenchmarkAction.MODIFY;
        }
        return BenchmarkAction.PASS;
    }
}
