package io.jguardrails.benchmarks;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Latency percentiles over measured benchmark cases.
 *
 * @param count  number of measurements
 * @param meanMs mean latency in milliseconds
 * @param p50Ms  median latency
 * @param p95Ms  95th percentile
 * @param p99Ms  99th percentile
 * @param maxMs  maximum latency
 */
public record LatencyStats(
        int count,
        double meanMs,
        double p50Ms,
        double p95Ms,
        double p99Ms,
        double maxMs
) {

    /**
     * Computes nearest-rank percentiles.
     *
     * @param latenciesNanos measured durations
     * @return latency summary
     */
    public static LatencyStats of(long[] latenciesNanos) {
        if (latenciesNanos.length == 0) {
            return new LatencyStats(0, 0, 0, 0, 0, 0);
        }
        long[] sorted = Arrays.copyOf(latenciesNanos, latenciesNanos.length);
        Arrays.sort(sorted);
        long sum = 0;
        for (long value : sorted) {
            sum += value;
        }
        return new LatencyStats(
                sorted.length,
                round(toMillis(sum / (double) sorted.length)),
                round(toMillis(percentile(sorted, 50))),
                round(toMillis(percentile(sorted, 95))),
                round(toMillis(percentile(sorted, 99))),
                round(toMillis(sorted[sorted.length - 1]))
        );
    }

    /** @return a stable JSON-friendly map */
    public Map<String, Object> toMap() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("count", count);
        result.put("meanMs", meanMs);
        result.put("p50Ms", p50Ms);
        result.put("p95Ms", p95Ms);
        result.put("p99Ms", p99Ms);
        result.put("maxMs", maxMs);
        return result;
    }

    private static long percentile(long[] sorted, int percentile) {
        int rank = (int) Math.ceil(percentile / 100.0 * sorted.length);
        int index = Math.max(0, Math.min(sorted.length - 1, rank - 1));
        return sorted[index];
    }

    private static double toMillis(double nanos) {
        return nanos / 1_000_000.0;
    }

    private static double round(double value) {
        return Math.round(value * 1_000.0) / 1_000.0;
    }
}
