package io.jguardrails.benchmarks;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * Runs benchmark cases repeatedly and aggregates detection and latency metrics.
 *
 * <p>Warm-up passes are executed before measurement and are excluded from all metrics.
 * This runner evaluates a binary detection operating point; risk-score calibration and
 * fixed-FPR recall belong to a later stage.</p>
 */
public final class BenchmarkRunner {

    /**
     * Runs the benchmark.
     *
     * @param cases        labelled cases
     * @param evaluator    evaluated behavior under test
     * @param warmupPasses number of untimed warm-up passes
     * @return aggregated result
     */
    public BenchmarkResult run(List<BenchmarkCase> cases,
                               BenchmarkEvaluator evaluator,
                               int warmupPasses) {
        Objects.requireNonNull(cases, "cases must not be null");
        Objects.requireNonNull(evaluator, "evaluator must not be null");
        if (warmupPasses < 0) {
            throw new IllegalArgumentException("warmupPasses must be >= 0");
        }
        for (int pass = 0; pass < warmupPasses; pass++) {
            for (BenchmarkCase benchmarkCase : cases) {
                evaluator.evaluate(benchmarkCase);
            }
        }

        List<BenchmarkOutcome> outcomes = new ArrayList<>(cases.size());
        long[] latencies = new long[cases.size()];
        Accumulator overall = new Accumulator();
        Map<String, Accumulator> byDetector = new TreeMap<>();
        Map<String, Accumulator> byDetectorLanguage = new TreeMap<>();
        Map<String, Accumulator> bySplit = new TreeMap<>();
        Map<String, Accumulator> byLanguage = new TreeMap<>();
        Map<String, Accumulator> byCategory = new TreeMap<>();

        int index = 0;
        for (BenchmarkCase benchmarkCase : cases) {
            long start = System.nanoTime();
            BenchmarkAction actual;
            io.jguardrails.risk.RiskAssessment riskAssessment = null;
            io.jguardrails.decision.DecisionAction decisionAction = null;
            PiiCaseObservation piiObservation = null;
            if (evaluator instanceof DecisionAwareBenchmarkEvaluator detailedEvaluator) {
                DecisionAwareBenchmarkEvaluator.Evaluation detailed =
                        detailedEvaluator.evaluateDetailed(benchmarkCase);
                actual = detailed.action();
                riskAssessment = detailed.riskAssessment();
                decisionAction = detailed.decisionAction();
                piiObservation = detailed.piiObservation();
            } else {
                actual = evaluator.evaluate(benchmarkCase);
            }
            long elapsed = System.nanoTime() - start;
            if (actual == null) {
                throw new IllegalStateException(
                        "Evaluator returned null for case '" + benchmarkCase.id() + "'");
            }

            latencies[index++] = elapsed;
            outcomes.add(new BenchmarkOutcome(
                    benchmarkCase, actual, elapsed, riskAssessment, decisionAction,
                    piiObservation));

            overall.record(benchmarkCase, actual);
            record(byDetector, benchmarkCase.detector(), benchmarkCase, actual);
            record(byDetectorLanguage,
                    benchmarkCase.detector() + "/" + benchmarkCase.language(),
                    benchmarkCase, actual);
            record(bySplit, benchmarkCase.split(), benchmarkCase, actual);
            record(byLanguage, benchmarkCase.language(), benchmarkCase, actual);
            record(byCategory, benchmarkCase.category(), benchmarkCase, actual);
        }

        return new BenchmarkResult(
                outcomes,
                overall.metrics(),
                metricsMap(byDetector),
                metricsMap(byDetectorLanguage),
                metricsMap(bySplit),
                metricsMap(byLanguage),
                metricsMap(byCategory),
                LatencyStats.of(latencies),
                0
        );
    }

    private static void record(Map<String, Accumulator> groups, String key,
                               BenchmarkCase benchmarkCase, BenchmarkAction actual) {
        groups.computeIfAbsent(key, ignored -> new Accumulator())
                .record(benchmarkCase, actual);
    }

    private static Map<String, ClassificationMetrics> metricsMap(
            Map<String, Accumulator> accumulators) {
        Map<String, ClassificationMetrics> result = new TreeMap<>();
        accumulators.forEach((key, value) -> result.put(key, value.metrics()));
        return result;
    }

    private static final class Accumulator {
        private long cases;
        private long tp;
        private long fp;
        private long tn;
        private long fn;
        private long exactActions;

        private void record(BenchmarkCase benchmarkCase, BenchmarkAction actual) {
            cases++;
            boolean expectedPositive = benchmarkCase.expectsPositive();
            boolean actualPositive = actual.isPositive();
            if (expectedPositive && actualPositive) {
                tp++;
            } else if (expectedPositive) {
                fn++;
            } else if (actualPositive) {
                fp++;
            } else {
                tn++;
            }
            if (benchmarkCase.expectedAction() == actual) {
                exactActions++;
            }
        }

        private ClassificationMetrics metrics() {
            return new ClassificationMetrics(cases, tp, fp, tn, fn, exactActions);
        }
    }
}
