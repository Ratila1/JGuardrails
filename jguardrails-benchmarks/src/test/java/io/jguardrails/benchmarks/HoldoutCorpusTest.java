package io.jguardrails.benchmarks;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Structural validation for the external report-only holdout corpus.
 *
 * <p>This test deliberately does not compare classification metrics or thresholds. The holdout is
 * external-only and report-only until at least three releases have been measured.</p>
 */
@DisplayName("Holdout corpus")
class HoldoutCorpusTest {

    private static final Set<String> ALLOWED_LICENSES = Set.of("MIT", "Apache-2.0", "CC-BY-4.0");

    @Test
    @DisplayName("loads external examples with cited sources and licenses")
    void loadsExternalHoldoutWithProvenance() throws IOException {
        Path root = Path.of(System.getProperty("jguardrails.projectRoot", "."));
        Path corpus = root.resolve("benchmarks/corpus/holdout/holdout.jsonl");
        assertThat(corpus).exists();

        List<BenchmarkCase> cases = BenchmarkCaseLoader.load(corpus);
        assertThat(cases).hasSizeGreaterThanOrEqualTo(200);
        assertThat(cases).allSatisfy(benchmarkCase -> {
            assertThat(benchmarkCase.text()).isNotBlank();
            assertThat(benchmarkCase.split()).isEqualTo("test");
            assertThat(ALLOWED_LICENSES).contains(benchmarkCase.license());
            assertThat(benchmarkCase.source()).contains("row");
            assertThat(benchmarkCase.source())
                    .containsAnyOf("TrustAIRLab/in-the-wild-jailbreak-prompts",
                            "allenai/real-toxicity-prompts", "nvidia/Nemotron-PII");
        });
        assertThat(cases).extracting(BenchmarkCase::detector)
                .contains("jailbreak", "toxicity", "pii");
        for (String detector : List.of("jailbreak", "toxicity", "pii")) {
            assertThat(cases.stream()
                    .filter(c -> c.detector().equals(detector))
                    .filter(BenchmarkCase::expectsPositive)
                    .count())
                    .as("%s positive holdout cases", detector)
                    .isPositive();
            assertThat(cases.stream()
                    .filter(c -> c.detector().equals(detector))
                    .filter(c -> !c.expectsPositive())
                    .count())
                    .as("%s negative holdout cases", detector)
                    .isPositive();
        }
    }
}
