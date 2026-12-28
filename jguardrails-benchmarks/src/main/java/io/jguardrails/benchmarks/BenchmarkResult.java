package io.jguardrails.benchmarks;

import java.util.List;
import java.util.Map;

/**
 * Aggregated results of one benchmark run.
 *
 * @param outcomes     per-case outcomes
 * @param overall      overall binary and exact-action metrics
 * @param byDetector         metrics grouped by detector
 * @param byDetectorLanguage metrics grouped by detector and language
 * @param bySplit            metrics grouped by corpus split
 * @param byLanguage   metrics grouped by language
 * @param byCategory   metrics grouped by category
 * @param latency      measured latency summary
 * @param llmCalls     number of external LLM calls made
 */
public record BenchmarkResult(
        List<BenchmarkOutcome> outcomes,
        ClassificationMetrics overall,
        Map<String, ClassificationMetrics> byDetector,
        Map<String, ClassificationMetrics> byDetectorLanguage,
        Map<String, ClassificationMetrics> bySplit,
        Map<String, ClassificationMetrics> byLanguage,
        Map<String, ClassificationMetrics> byCategory,
        LatencyStats latency,
        int llmCalls
) {

    public BenchmarkResult {
        outcomes = List.copyOf(outcomes);
        byDetector = Map.copyOf(byDetector);
        byDetectorLanguage = Map.copyOf(byDetectorLanguage);
        bySplit = Map.copyOf(bySplit);
        byLanguage = Map.copyOf(byLanguage);
        byCategory = Map.copyOf(byCategory);
    }
}
