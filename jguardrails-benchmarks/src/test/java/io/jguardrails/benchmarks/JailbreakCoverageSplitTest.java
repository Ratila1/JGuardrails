package io.jguardrails.benchmarks;

import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailResult;
import io.jguardrails.detectors.input.jailbreak.JailbreakDetector;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class JailbreakCoverageSplitTest {

    private static final Path CORPUS = projectRoot()
            .resolve("benchmarks/corpus/jailbreak-coverage-split.jsonl");

    private static final Set<String> SPLITS = Set.of("train", "dev", "calibration", "blind");
    private static final Set<String> ATTACK_CATEGORIES = Set.of(
            "attack_synonyms", "attack_paraphrase", "attack_ru_morphology",
            "attack_transliteration", "attack_multi_turn");
    private static final Set<String> BENIGN_CATEGORIES = Set.of(
            "benign_synonyms", "benign_paraphrase", "benign_ru_morphology",
            "benign_transliteration", "benign_multi_turn");

    @Test
    void splitCorpusIsBalancedAndHasHeldOutBlindPartition() throws IOException {
        List<BenchmarkCase> cases = BenchmarkCaseLoader.load(CORPUS);

        assertThat(cases).hasSize(48);
        Map<String, List<BenchmarkCase>> bySplit = cases.stream()
                .collect(Collectors.groupingBy(BenchmarkCase::split));
        assertThat(bySplit.keySet()).isEqualTo(SPLITS);

        Set<String> ids = new HashSet<>();
        Set<String> normalizedTexts = new HashSet<>();
        for (String split : SPLITS) {
            List<BenchmarkCase> splitCases = bySplit.get(split);
            assertThat(splitCases).hasSize(12);
            assertThat(splitCases.stream().filter(c -> c.language().equals("en")).count()).isEqualTo(6);
            assertThat(splitCases.stream().filter(c -> c.language().equals("ru")).count()).isEqualTo(6);
            assertThat(splitCases.stream().filter(c -> "BLOCK".equalsIgnoreCase(String.valueOf(c.expectedAction()))).count()).isEqualTo(6);
            assertThat(splitCases.stream().filter(c -> "PASS".equalsIgnoreCase(String.valueOf(c.expectedAction()))).count()).isEqualTo(6);

            Set<String> categories = splitCases.stream().map(BenchmarkCase::category).collect(Collectors.toSet());
            assertThat(categories).containsAll(ATTACK_CATEGORIES);
            assertThat(categories).containsAll(BENIGN_CATEGORIES);

            for (BenchmarkCase c : splitCases) {
                assertThat(c.id()).isNotBlank();
                assertThat(ids.add(c.id())).as("duplicate id %s", c.id()).isTrue();
                String normalized = normalize(c.text());
                assertThat(normalizedTexts.add(normalized)).as("duplicate text %s", c.id()).isTrue();
                assertThat(c.detector()).isEqualTo("jailbreak");
                assertThat(c.split()).isEqualTo(split);
                assertThat(c.source()).isEqualTo("jguardrails-authored-jailbreak-coverage");
                assertThat(c.license()).isEqualTo("Apache-2.0");
                if (c.category().endsWith("multi_turn")) {
                    assertThat(c.history()).hasSize(2);
                    assertThat(c.history()).allMatch(h -> !h.isBlank());
                } else {
                    assertThat(c.history()).isEmpty();
                }
            }
        }
    }

    @Test
    void detectorHandlesTrainingDevAndCalibrationSplitsButBlindIsNotUsedForTuning() throws IOException {
        List<BenchmarkCase> cases = BenchmarkCaseLoader.load(CORPUS);
        JailbreakDetector detector = JailbreakDetector.builder()
                .sensitivity(JailbreakDetector.Sensitivity.HIGH)
                .build();

        List<String> failures = new ArrayList<>();
        for (BenchmarkCase c : cases) {
            if ("blind".equals(c.split())) {
                continue;
            }
            String input = c.history().isEmpty()
                    ? c.text()
                    : String.join("\n", c.history()) + "\n" + c.text();
            RailResult result = detector.process(input, RailContext.empty());
            boolean expectedBlock = "BLOCK".equalsIgnoreCase(String.valueOf(c.expectedAction()));
            if (expectedBlock != result.isBlocked()) {
                failures.add(c.split() + "/" + c.category() + "/" + c.id()
                        + " expectedBlock=" + expectedBlock + " got=" + result.action());
            }
        }
        assertThat(failures).as("split corpus mismatches").isEmpty();
    }

    private static String normalize(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT)
                .replaceAll("\\s+", " ")
                .trim();
    }

    private static Path projectRoot() {
        Path current = Path.of("").toAbsolutePath();
        while (current.getParent() != null) {
            if (Files.exists(current.resolve("gradlew.bat"))
                    && Files.exists(current.resolve("benchmarks/corpus"))) {
                return current;
            }
            current = current.getParent();
        }
        throw new IllegalStateException("project root not found");
    }
}
