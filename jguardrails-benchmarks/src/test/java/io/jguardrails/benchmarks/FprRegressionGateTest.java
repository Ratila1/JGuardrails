package io.jguardrails.benchmarks;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Hard-negative false-positive regression gate")
class FprRegressionGateTest {

    @Test
    @DisplayName("hard-negative corpus stays within configured false-positive thresholds")
    void hardNegativeFprGate() throws Exception {
        Path root = Path.of(System.getProperty("jguardrails.projectRoot", "."));
        Path corpus = root.resolve("benchmarks/corpus/hard-negatives.jsonl");
        Path thresholdsPath = root.resolve("benchmarks/thresholds.json");
        assertThat(corpus).exists();
        assertThat(thresholdsPath).exists();

        JsonMapper mapper = JsonMapper.builder().build();
        JsonNode thresholds = mapper.readTree(Files.readString(thresholdsPath, StandardCharsets.UTF_8));
        double overallMax = thresholds.get("overallMaxFpr").asDouble();
        double categoryMax = thresholds.get("byCategoryMaxFpr").asDouble();
        int minPerDetector = thresholds.get("minCasesPerDetector").asInt();
        int maxPerDetector = thresholds.get("maxCasesPerDetector").asInt();

        List<BenchmarkCase> cases = BenchmarkCaseLoader.load(corpus);
        Map<String, Integer> totalsByDetector = new LinkedHashMap<>();
        Map<String, Integer> fpByDetector = new LinkedHashMap<>();
        Map<String, Integer> totalsByCategory = new LinkedHashMap<>();
        Map<String, Integer> fpByCategory = new LinkedHashMap<>();
        List<String> falsePositives = new ArrayList<>();

        PipelineBenchmarkEvaluator evaluator = new PipelineBenchmarkEvaluator();
        for (BenchmarkCase c : cases) {
            assertThat(c.expectedAction()).isEqualTo(BenchmarkAction.PASS);
            totalsByDetector.merge(c.detector(), 1, Integer::sum);
            totalsByCategory.merge(c.detector() + "/" + c.category(), 1, Integer::sum);
            BenchmarkAction actual = evaluator.evaluateDetailed(c).action();
            if (actual != BenchmarkAction.PASS) {
                fpByDetector.merge(c.detector(), 1, Integer::sum);
                fpByCategory.merge(c.detector() + "/" + c.category(), 1, Integer::sum);
                falsePositives.add(c.id() + " [" + c.detector() + "/" + c.category() + "] "
                        + c.text() + " -> " + actual);
            }
        }

        for (String detector : BenchmarkCaseLoader.SUPPORTED_DETECTORS) {
            int total = totalsByDetector.getOrDefault(detector, 0);
            assertThat(total)
                    .as("hard-negative cases for detector %s", detector)
                    .isBetween(minPerDetector, maxPerDetector);
        }

        int totalCases = cases.size();
        int totalFp = falsePositives.size();
        double overallFpr = (double) totalFp / totalCases;
        StringBuilder report = new StringBuilder();
        report.append("Hard-negative FPR overall=").append(overallFpr)
                .append(" (").append(totalFp).append("/").append(totalCases).append(")\n");
        Map<String, Double> detectorBounds = new LinkedHashMap<>();
        thresholds.get("byDetectorMaxFpr").properties()
                .forEach(e -> detectorBounds.put(e.getKey(), e.getValue().asDouble()));
        for (var entry : totalsByDetector.entrySet()) {
            String detector = entry.getKey();
            double fpr = (double) fpByDetector.getOrDefault(detector, 0) / entry.getValue();
            report.append("  detector ").append(detector).append(" FPR=").append(fpr)
                    .append(" (").append(fpByDetector.getOrDefault(detector, 0))
                    .append("/").append(entry.getValue()).append(")\n");
            assertThat(fpr)
                    .as("%s false-positive rate; FPs: %s", detector, falsePositivesFor(falsePositives, detector))
                    .isLessThanOrEqualTo(detectorBounds.getOrDefault(detector, overallMax));
        }
        for (var entry : totalsByCategory.entrySet()) {
            int fp = fpByCategory.getOrDefault(entry.getKey(), 0);
            double fpr = (double) fp / entry.getValue();
            if (fpr > categoryMax) {
                report.append("  category FAIL ").append(entry.getKey()).append(" FPR=").append(fpr)
                        .append(" (").append(fp).append("/").append(entry.getValue()).append(")\n");
            }
        }
        assertThat(overallFpr).as("overall hard-negative FPR; %s", report)
                .isLessThanOrEqualTo(overallMax);

        List<String> categoryFailures = new ArrayList<>();
        for (var entry : totalsByCategory.entrySet()) {
            int fp = fpByCategory.getOrDefault(entry.getKey(), 0);
            double fpr = (double) fp / entry.getValue();
            if (fpr > categoryMax) {
                categoryFailures.add(entry.getKey() + " FPR=" + fpr + " (" + fp + "/" + entry.getValue() + ")");
            }
        }
        assertThat(categoryFailures)
                .as("per-category FPR threshold %s; false positives:\n%s", categoryMax,
                        String.join("\n", falsePositives))
                .isEmpty();
    }

    @Test
    @DisplayName("hard-negative toxicity stays within thresholds with opt-in classifier enabled")
    void hardNegativeToxicityWithClassifierGate() throws Exception {
        Path root = Path.of(System.getProperty("jguardrails.projectRoot", "."));
        Path corpus = root.resolve("benchmarks/corpus/hard-negatives.jsonl");
        Path thresholdsPath = root.resolve("benchmarks/thresholds.json");
        JsonMapper mapper = JsonMapper.builder().build();
        JsonNode thresholds = mapper.readTree(Files.readString(thresholdsPath, StandardCharsets.UTF_8));
        double overallMax = thresholds.get("overallMaxFpr").asDouble();
        double categoryMax = thresholds.get("byCategoryMaxFpr").asDouble();
        double toxicityMax = thresholds.path("byDetectorMaxFpr").path("toxicity")
                .asDouble(overallMax);

        PipelineBenchmarkEvaluator evaluator = new PipelineBenchmarkEvaluator(true, true);
        int total = 0;
        int falsePositives = 0;
        Map<String, Integer> totalsByCategory = new LinkedHashMap<>();
        Map<String, Integer> fpByCategory = new LinkedHashMap<>();
        List<String> fpIds = new ArrayList<>();
        for (BenchmarkCase c : BenchmarkCaseLoader.load(corpus)) {
            if (!"toxicity".equals(c.detector())) {
                continue;
            }
            total++;
            totalsByCategory.merge(c.category(), 1, Integer::sum);
            BenchmarkAction actual = evaluator.evaluateDetailed(c).action();
            if (actual != BenchmarkAction.PASS) {
                falsePositives++;
                fpByCategory.merge(c.category(), 1, Integer::sum);
                fpIds.add(c.id() + " [" + c.category() + "] -> " + actual);
            }
        }
        assertThat(total).as("hard-negative toxicity cases").isPositive();
        double fpr = (double) falsePositives / total;
        assertThat(fpr).as("combined toxicity hard-negative FPR %d/%d; FPs: %s",
                        falsePositives, total, fpIds)
                .isLessThanOrEqualTo(toxicityMax);
        List<String> categoryFailures = new ArrayList<>();
        for (Map.Entry<String, Integer> entry : totalsByCategory.entrySet()) {
            int fp = fpByCategory.getOrDefault(entry.getKey(), 0);
            double categoryFpr = (double) fp / entry.getValue();
            if (categoryFpr > categoryMax) {
                categoryFailures.add(entry.getKey() + " FPR=" + categoryFpr
                        + " (" + fp + "/" + entry.getValue() + ")");
            }
        }
        assertThat(categoryFailures).as("combined toxicity per-category FPR threshold %s",
                categoryMax).isEmpty();
    }

    private static List<String> falsePositivesFor(List<String> all, String detector) {
        return all.stream().filter(line -> line.contains("[" + detector + "/")).toList();
    }
}
