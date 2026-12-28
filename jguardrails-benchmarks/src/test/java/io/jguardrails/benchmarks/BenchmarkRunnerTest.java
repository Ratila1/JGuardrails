package io.jguardrails.benchmarks;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("BenchmarkRunner")
class BenchmarkRunnerTest {

    @Test
    @DisplayName("aggregates TP, FP, TN, FN and exact actions")
    void aggregatesConfusionMatrix() {
        Map<String, BenchmarkAction> actualByCase = new LinkedHashMap<>();
        actualByCase.put("border", BenchmarkAction.BLOCK);
        actualByCase.put("clean", BenchmarkAction.PASS);
        actualByCase.put("false-positive", BenchmarkAction.BLOCK);
        actualByCase.put("false-negative", BenchmarkAction.PASS);
        actualByCase.put("modified", BenchmarkAction.MODIFY);

        List<BenchmarkCase> cases = List.of(
                testCase("border", "toxicity", BenchmarkAction.BLOCK, "hate_speech", "en", "dev"),
                testCase("clean", "toxicity", BenchmarkAction.PASS, "benign", "en", "dev"),
                testCase("false-positive", "jailbreak", BenchmarkAction.PASS, "benign", "en", "test"),
                testCase("false-negative", "jailbreak", BenchmarkAction.BLOCK, "classic", "en", "test"),
                testCase("modified", "pii", BenchmarkAction.MODIFY, "email", "en", "dev")
        );

        BenchmarkResult result = new BenchmarkRunner()
                .run(cases, c -> actualByCase.get(c.id()), 0);

        assertThat(result.overall().cases()).isEqualTo(5);
        assertThat(result.overall().tp()).isEqualTo(2);
        assertThat(result.overall().fp()).isEqualTo(1);
        assertThat(result.overall().tn()).isEqualTo(1);
        assertThat(result.overall().fn()).isEqualTo(1);
        assertThat(result.overall().exactActions()).isEqualTo(3);
        assertThat(result.byDetector()).containsKeys("jailbreak", "pii", "toxicity");
        assertThat(result.byDetector().get("jailbreak").fp()).isEqualTo(1);
        assertThat(result.byDetector().get("jailbreak").fn()).isEqualTo(1);
        assertThat(result.byDetectorLanguage().get("jailbreak/en").fp()).isEqualTo(1);
        assertThat(result.byDetectorLanguage().get("jailbreak/en").fn()).isEqualTo(1);
        assertThat(result.byDetectorLanguage().get("pii/en").tp()).isEqualTo(1);
        assertThat(result.bySplit().get("dev").cases()).isEqualTo(3);
        assertThat(result.bySplit().get("test").cases()).isEqualTo(2);
        assertThat(result.byCategory().get("benign").fp()).isEqualTo(1);
        assertThat(result.byLanguage().get("en").cases()).isEqualTo(5);
        assertThat(result.outcomes()).hasSize(5);
        assertThat(result.outcomes().stream().filter(BenchmarkOutcome::isMismatch)).hasSize(2);
        assertThat(result.latency().count()).isEqualTo(5);
        assertThat(result.llmCalls()).isZero();
    }

    @Test
    @DisplayName("excludes warm-up passes from measurement")
    void warmupPasses_areExcluded() {
        AtomicInteger calls = new AtomicInteger();
        BenchmarkCase benchmarkCase = testCase(
                "warmup", "jailbreak", BenchmarkAction.BLOCK, "classic", "en", "dev");

        BenchmarkResult result = new BenchmarkRunner()
                .run(List.of(benchmarkCase), c -> {
                    calls.incrementAndGet();
                    return BenchmarkAction.BLOCK;
                }, 2);

        assertThat(calls).hasValue(3);
        assertThat(result.outcomes()).hasSize(1);
        assertThat(result.overall().tp()).isEqualTo(1);
    }

    private static BenchmarkCase testCase(String id, String detector, BenchmarkAction expected,
                                          String category, String language, String split) {
        return new BenchmarkCase(
                id,
                detector,
                "text",
                List.of(),
                expected,
                category,
                language,
                "test",
                "Apache-2.0",
                split
        );
    }
}
