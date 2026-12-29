package io.jguardrails.benchmarks;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("External toxicity development set gate (dev-only)")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ToxicityDevSetRegressionTest {

    private static final double MAX_FPR = 0.02;
    private static final double MIN_RECALL = 0.70;

    @Test
    @DisplayName("dev set size, recall and false-positive rate stay within targets")
    void devSetQualityGate() throws Exception {
        Path root = Path.of(System.getProperty("jguardrails.projectRoot", "."));
        Path corpus = root.resolve("benchmarks/corpus/dev-toxicity.jsonl");
        List<BenchmarkCase> cases = BenchmarkCaseLoader.load(corpus);

        long toxic = cases.stream().filter(c -> c.expectedAction() == BenchmarkAction.BLOCK).count();
        long benign = cases.stream().filter(c -> c.expectedAction() == BenchmarkAction.PASS).count();
        assertThat(toxic).as("toxic dev cases").isGreaterThanOrEqualTo(500);
        assertThat(benign).as("benign dev cases").isGreaterThanOrEqualTo(1000);
        assertThat(cases).allSatisfy(c -> {
            assertThat(c.detector()).isEqualTo("toxicity");
            assertThat(c.split()).isEqualTo("dev");
        });

        PipelineBenchmarkEvaluator evaluator = new PipelineBenchmarkEvaluator();
        Map<String, int[]> byLanguage = new LinkedHashMap<>();
        int tp = 0;
        int fp = 0;
        for (BenchmarkCase c : cases) {
            BenchmarkAction actual = evaluator.evaluateDetailed(c).action();
            boolean positive = actual != BenchmarkAction.PASS;
            boolean expectedPositive = c.expectedAction() == BenchmarkAction.BLOCK;
            int[] counts = byLanguage.computeIfAbsent(c.language(), k -> new int[4]);
            if (expectedPositive) {
                counts[0]++;
                if (positive) {
                    tp++;
                    counts[1]++;
                }
            } else {
                counts[2]++;
                if (positive) {
                    fp++;
                    counts[3]++;
                }
            }
        }

        double recall = (double) tp / toxic;
        double fpr = (double) fp / benign;
        assertThat(fpr).as("dev false-positive rate (%d/%d)", fp, benign).isLessThanOrEqualTo(MAX_FPR);
        assertThat(recall).as("dev recall (%d/%d)", tp, toxic).isGreaterThanOrEqualTo(MIN_RECALL);
        for (Map.Entry<String, int[]> entry : byLanguage.entrySet()) {
            int[] counts = entry.getValue();
            double languageFpr = counts[2] == 0 ? 0.0 : (double) counts[3] / counts[2];
            assertThat(languageFpr).as("dev %s FPR", entry.getKey()).isLessThanOrEqualTo(MAX_FPR);
        }
    }
}
