package io.jguardrails.benchmarks;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Recomputes every committed benchmark report from the current detectors/code and compares the
 * deterministic report sections. Latency, timestamps and provenance metadata are excluded because
 * they are environment- or run-dependent; classification counts, ratios, risk calibration, PII
 * diagnostics and mismatches must match exactly. A detector or rule change that changes any
 * report number therefore fails this test until the report and docs are regenerated.
 */
@DisplayName("Report reproduction")
class ReportReproductionTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final Map<String, String> CORPUS_BY_REPORT = corpusMap();
    private static final List<String> DETERMINISTIC_SECTIONS = List.of(
            "overall",
            "byDetector",
            "byDetectorLanguage",
            "bySplit",
            "byLanguage",
            "byCategory",
            "piiDiagnostics",
            "riskCalibration",
            "mismatches");

    @TestFactory
    @DisplayName("committed report numbers reproduce from the current code")
    Stream<DynamicTest> committedReportNumbersReproduceDuringTest() {
        return CORPUS_BY_REPORT.entrySet().stream().map(entry ->
                DynamicTest.dynamicTest(entry.getKey(), () -> {
                    Path corpus = root().resolve(entry.getValue());
                    Assumptions.assumeTrue(Files.isRegularFile(corpus),
                            "Generated corpus " + entry.getValue()
                                    + " is absent; run node benchmarks/corpus/build-v2-corpora.mjs"
                                    + " before reproducing generated-corpus reports.");
                    JsonNode expected = JSON.readTree(Files.readString(
                            root().resolve("benchmarks/" + entry.getKey() + ".json"),
                            StandardCharsets.UTF_8));
                    List<BenchmarkCase> cases = BenchmarkCaseLoader.load(corpus);
                    BenchmarkResult result = new BenchmarkRunner().run(
                            cases, new PipelineBenchmarkEvaluator(true), 0);
                    BenchmarkReport actualReport = new BenchmarkReport(
                            expected.path("corpusSha256").asString(),
                            expected.path("libraryVersion").asString(),
                            result, Map.of(),
                            ReportProvenance.capture(expected.path("commit").asString(),
                                    "2026-01-01T00:00:00Z"));
                    JsonNode actual = JSON.readTree(
                            JSON.writeValueAsString(actualReport.toMap()));
                    for (String section : DETERMINISTIC_SECTIONS) {
                        assertThat(actual.get(section))
                                .as("deterministic report section '%s' for %s (regenerate reports"
                                        + " and update README/QUALITY when detector behavior changes)",
                                        section, entry.getKey())
                                .isEqualTo(expected.get(section));
                    }
                }));
    }

    private static Map<String, String> corpusMap() {
        Map<String, String> map = new LinkedHashMap<>();
        map.put("baseline", "benchmarks/corpus/seed.jsonl");
        map.put("holdout-report", "benchmarks/corpus/holdout/holdout.jsonl");
        map.put("holdout-v2-report", "benchmarks/corpus/holdout-v2/holdout-v2.jsonl");
        map.put("dev-pii-report", "benchmarks/corpus/dev-pii-secrets.jsonl");
        map.put("dev-pii-lookalikes-report", "benchmarks/corpus/dev-pii-lookalikes.jsonl");
        map.put("dev-toxicity-report", "benchmarks/corpus/dev-toxicity.jsonl");
        map.put("dev-jailbreak-report", "benchmarks/corpus/dev-jailbreak.jsonl");
        return map;
    }

    private static Path root() {
        return Path.of(System.getProperty("jguardrails.projectRoot", "."));
    }
}
