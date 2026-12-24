package io.jguardrails.benchmarks;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("LengthLatencyProbe")
class LengthLatencyProbeTest {

    @Test
    @DisplayName("builds exact-size payloads for 100, 2 000 and 32 000 characters")
    void payloadsHaveExactRequestedLengths() {
        for (String detector : LengthLatencyProbe.DETECTORS) {
            for (int chars : LengthLatencyProbe.SIZES) {
                assertThat(LengthLatencyProbe.payload(detector, chars))
                        .hasSize(chars);
            }
        }
    }

    @Test
    @DisplayName("measures p50/p95/p99 per detector and requested length after warm-up")
    void measuresPerDetectorAndLength() {
        int[] calls = {0};
        Map<String, LatencyStats> stats = LengthLatencyProbe.measure(c -> {
            calls[0]++;
            return BenchmarkAction.PASS;
        }, 1, 3);

        assertThat(stats).hasSize(LengthLatencyProbe.DETECTORS.size() * LengthLatencyProbe.SIZES.length);
        assertThat(stats).containsKeys("jailbreak/100", "jailbreak/2000", "jailbreak/32000",
                "toxicity/100", "toxicity/2000", "toxicity/32000",
                "pii/100", "pii/2000", "pii/32000");
        stats.values().forEach(value -> {
            assertThat(value.count()).isEqualTo(3);
            assertThat(value.p50Ms()).isGreaterThanOrEqualTo(0);
            assertThat(value.p95Ms()).isGreaterThanOrEqualTo(value.p50Ms());
            assertThat(value.p99Ms()).isGreaterThanOrEqualTo(value.p95Ms());
        });
        assertThat(calls[0]).isEqualTo(3 * 3 * (1 + 3));
    }

    @Test
    @DisplayName("report includes detector/language metrics and latency by text length")
    void reportIncludesCrossTabAndLengthLatency() {
        BenchmarkCase testCase = new BenchmarkCase(
                "c1", "jailbreak", "text", java.util.List.of(), BenchmarkAction.BLOCK,
                "classic", "ru", "test", "Apache-2.0", "test");
        BenchmarkResult result = new BenchmarkRunner().run(
                java.util.List.of(testCase), c -> BenchmarkAction.BLOCK, 0);
        LatencyStats latency = new LatencyStats(5, 1.0, 1.0, 2.0, 3.0, 4.0);
        BenchmarkReport report = new BenchmarkReport(
                "hash", "1.0", result, Map.of("jailbreak/100", latency));

        assertThat(report.toMap()).containsKeys("byDetectorLanguage", "latencyByLength");
        assertThat(report.toJson()).contains("\"byDetectorLanguage\"").contains("\"jailbreak/ru\"")
                .contains("\"latencyByLength\"").contains("\"jailbreak/100\"");
        assertThat(report.toMarkdown()).contains("## By detector and language")
                .contains("| jailbreak/ru |")
                .contains("## Latency by text length")
                .contains("| jailbreak | 100 | 5 |")
                .contains("The corpus is small and is not statistically representative")
                .doesNotContain("The seed corpus is small");
    }
}
