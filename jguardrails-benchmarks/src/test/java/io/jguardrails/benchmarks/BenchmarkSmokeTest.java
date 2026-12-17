package io.jguardrails.benchmarks;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * CI smoke check: the seed corpus must still produce the committed baseline classification counts.
 *
 * <p>Latency and environment data in the baseline are informational and are not compared.</p>
 */
@DisplayName("Seed benchmark baseline")
class BenchmarkSmokeTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Test
    @DisplayName("seed corpus still matches the committed baseline")
    void seedCorpusMatchesBaseline() throws IOException {
        Path root = Path.of(System.getProperty("jguardrails.projectRoot", "."));
        Path corpus = root.resolve("benchmarks/corpus/seed.jsonl");
        Path baselinePath = root.resolve("benchmarks/baseline.json");

        assertThat(Files.exists(corpus))
                .as("Seed corpus must exist: %s", corpus)
                .isTrue();
        assertThat(Files.exists(baselinePath))
                .as("Baseline must exist: %s. Run ./gradlew :jguardrails-benchmarks:updateBaseline",
                        baselinePath)
                .isTrue();

        List<BenchmarkCase> cases = BenchmarkCaseLoader.load(corpus);
        assertThat(cases).hasSizeGreaterThan(50);
        assertThat(cases).extracting(BenchmarkCase::split).contains("dev", "test");
        assertThat(cases).extracting(BenchmarkCase::detector)
                .contains("jailbreak", "toxicity", "pii");

        String corpusHash = BenchmarkCaseLoader.sha256(corpus);
        BenchmarkResult result = new BenchmarkRunner()
                .run(cases, new PipelineBenchmarkEvaluator(), 0);
        JsonNode baseline = JSON.readTree(Files.readString(baselinePath, StandardCharsets.UTF_8));

        assertThat(corpusHash)
                .as("Corpus changed. Regenerate the baseline intentionally with "
                        + "./gradlew :jguardrails-benchmarks:updateBaseline")
                .isEqualTo(baseline.get("corpusSha256").asString());
        assertThat(baseline.get("llmCalls").asInt()).isZero();

        assertMetrics("overall", baseline.get("overall"), result.overall());
        assertGroup("detector", baseline.get("byDetector"), result.byDetector());
        assertGroup("split", baseline.get("bySplit"), result.bySplit());
        assertGroup("language", baseline.get("byLanguage"), result.byLanguage());
        assertGroup("category", baseline.get("byCategory"), result.byCategory());
    }

    private static void assertGroup(String name, JsonNode baseline,
                                    Map<String, ClassificationMetrics> actual) {
        assertThat(actual)
                .as("Group set changed for %s. Regenerate baseline intentionally.", name)
                .hasSize(baseline.size());
        for (Map.Entry<String, ClassificationMetrics> entry : actual.entrySet()) {
            JsonNode expected = baseline.get(entry.getKey());
            assertThat(expected)
                    .as("Missing %s group '%s' in baseline", name, entry.getKey())
                    .isNotNull();
            assertMetrics(name + "/" + entry.getKey(), expected, entry.getValue());
        }
    }

    private static void assertMetrics(String group, JsonNode expected,
                                      ClassificationMetrics actual) {
        String message = "Classification metrics changed for " + group
                + ". If intentional, run ./gradlew :jguardrails-benchmarks:updateBaseline";
        assertThat(actual.cases()).as(message + " (cases)").isEqualTo(expected.get("cases").asLong());
        assertThat(actual.tp()).as(message + " (tp)").isEqualTo(expected.get("tp").asLong());
        assertThat(actual.fp()).as(message + " (fp)").isEqualTo(expected.get("fp").asLong());
        assertThat(actual.tn()).as(message + " (tn)").isEqualTo(expected.get("tn").asLong());
        assertThat(actual.fn()).as(message + " (fn)").isEqualTo(expected.get("fn").asLong());
        assertThat(actual.exactActions()).as(message + " (exactActions)")
                .isEqualTo(expected.get("exactActions").asLong());
    }
}
