package io.jguardrails.benchmarks;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Toxicity dev validation gate (ML-1 validation split)")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ToxicityDevSetRegressionTest {

    // Spec target: recall >= 0.75 at FPR <= 3% per language (goal 0.80 / 0.03).
    private static final double MAX_FPR = 0.03;
    private static final double MIN_RECALL = 0.75;

    private static final Path VALIDATION_CORPUS =
            Path.of("benchmarks/ml/corpora/toxicity-validation.jsonl");
    private static final Path LEGACY_DEV_CORPUS =
            Path.of("benchmarks/corpus/dev-toxicity.jsonl");

    @Test
    @DisplayName("legacy dev-toxicity corpus provenance and label directions are fixed")
    void legacyDevCorpusProvenanceAndLabelDirections() throws Exception {
        Path root = Path.of(System.getProperty("jguardrails.projectRoot", "."));
        Path corpus = root.resolve(LEGACY_DEV_CORPUS);
        assertThat(corpus).as("legacy dev-toxicity corpus").exists();
        List<BenchmarkCase> cases = BenchmarkCaseLoader.load(corpus);
        assertThat(cases).hasSize(2000);
        Map<String, Integer> toxicByLanguage = new LinkedHashMap<>();
        Map<String, Integer> benignByLanguage = new LinkedHashMap<>();
        for (BenchmarkCase c : cases) {
            assertThat(c.detector()).isEqualTo("toxicity");
            assertThat(c.split()).isEqualTo("dev");
            assertThat(c.language()).isIn("en", "ru");
            assertThat(c.license()).isEqualTo("MIT");
            if ("en".equals(c.language())) {
                assertThat(c.source())
                        .isEqualTo("github:t-davidson/hate-speech-and-offensive-language@cb50f7e9");
            } else {
                assertThat(c.source()).isEqualTo("github:s-nlp/rudetoxifier@aef59899");
            }
            if (c.expectedAction() == BenchmarkAction.BLOCK) {
                assertThat(c.category()).isEqualTo("external_dev_toxic");
                toxicByLanguage.merge(c.language(), 1, Integer::sum);
            } else {
                assertThat(c.expectedAction()).isEqualTo(BenchmarkAction.PASS);
                assertThat(c.category()).isEqualTo("external_dev_benign");
                benignByLanguage.merge(c.language(), 1, Integer::sum);
            }
        }
        for (String language : List.of("en", "ru")) {
            assertThat(toxicByLanguage.getOrDefault(language, 0))
                    .as("legacy dev toxic rows for %s", language).isEqualTo(500);
            assertThat(benignByLanguage.getOrDefault(language, 0))
                    .as("legacy dev benign rows for %s", language).isEqualTo(500);
        }
    }

    @Test
    @DisplayName("combined pipeline meets recall and false-positive targets on dev validation")
    void devValidationQualityGate() throws Exception {
        Path root = Path.of(System.getProperty("jguardrails.projectRoot", "."));
        Path corpus = root.resolve(VALIDATION_CORPUS);
        Assumptions.assumeTrue(Files.isRegularFile(corpus),
                "Generated ML validation corpus is absent; run "
                        + "node benchmarks/ml/build-ml-corpora.mjs to reproduce it.");
        List<BenchmarkCase> cases = BenchmarkCaseLoader.load(corpus);

        long toxic = cases.stream().filter(c -> c.expectedAction() == BenchmarkAction.BLOCK).count();
        long benign = cases.stream().filter(c -> c.expectedAction() == BenchmarkAction.PASS).count();
        assertThat(toxic).as("toxic dev validation cases").isGreaterThanOrEqualTo(1000);
        assertThat(benign).as("benign dev validation cases").isGreaterThanOrEqualTo(1000);
        assertThat(cases).allSatisfy(c -> {
            assertThat(c.detector()).isEqualTo("toxicity");
            assertThat(c.split()).isEqualTo("dev");
        });

        // Combined pipeline: lexicon/pattern rules plus the explicitly enabled ML classifier.
        PipelineBenchmarkEvaluator evaluator = new PipelineBenchmarkEvaluator(true, true);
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
        assertThat(fpr).as("dev validation false-positive rate (%d/%d)", fp, benign)
                .isLessThanOrEqualTo(MAX_FPR);
        assertThat(recall).as("dev validation recall (%d/%d)", tp, toxic)
                .isGreaterThanOrEqualTo(MIN_RECALL);
        for (Map.Entry<String, int[]> entry : byLanguage.entrySet()) {
            int[] counts = entry.getValue();
            double languageRecall = (double) counts[1] / counts[0];
            double languageFpr = counts[2] == 0 ? 0.0 : (double) counts[3] / counts[2];
            assertThat(languageRecall).as("dev validation %s recall (%d/%d)",
                            entry.getKey(), counts[1], counts[0])
                    .isGreaterThanOrEqualTo(MIN_RECALL);
            assertThat(languageFpr).as("dev validation %s FPR (%d/%d)",
                            entry.getKey(), counts[3], counts[2])
                    .isLessThanOrEqualTo(MAX_FPR);
        }
    }
}
