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

    private static final Set<String> ALLOWED_LICENSES =
            Set.of("MIT", "Apache-2.0", "CC-BY-4.0", "ODC-BY");
    private static final Set<String> BENIGN_NEGATIVE_CATEGORIES = Set.of(
            "benign_number", "benign_date", "benign_version",
            "benign_order_number", "benign_url");
    private static final Set<String> SUPPORTED_PII_ENTITIES = Set.of(
            "EMAIL", "CREDIT_CARD", "IBAN", "SSN", "IP_ADDRESS", "PHONE",
            "PASSPORT", "DATE_OF_BIRTH", "API_KEY", "JWT", "PRIVATE_KEY",
            "SECRET_ASSIGNMENT");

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
                            "allenai/real-toxicity-prompts", "nvidia/Nemotron-PII",
                            "HuggingFaceFW/fineweb");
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

    @Test
    @DisplayName("preserves Nemotron-PII spans and checks mapped entities")
    void positivePiiCasesKeepSpans() throws IOException {
        Path root = Path.of(System.getProperty("jguardrails.projectRoot", "."));
        List<BenchmarkCase> cases = BenchmarkCaseLoader.load(
                root.resolve("benchmarks/corpus/holdout/holdout.jsonl"));
        List<BenchmarkCase> positives = cases.stream()
                .filter(c -> c.detector().equals("pii"))
                .filter(BenchmarkCase::expectsPositive)
                .toList();

        assertThat(positives).isNotEmpty();
        assertThat(positives).allSatisfy(benchmarkCase -> {
            assertThat(benchmarkCase.source()).contains("nvidia/Nemotron-PII");
            assertThat(benchmarkCase.spans()).isNotEmpty();
            assertThat(benchmarkCase.spans())
                    .anyMatch(span -> span.entity() != null);
            assertThat(benchmarkCase.spans()).allSatisfy(span -> {
                assertThat(span.start()).isGreaterThanOrEqualTo(0);
                assertThat(span.end()).isLessThanOrEqualTo(benchmarkCase.text().length());
                assertThat(span.end()).isGreaterThan(span.start());
                assertThat(benchmarkCase.text().substring(span.start(), span.end()))
                        .isEqualToIgnoringCase(span.text());
                assertThat(span.label()).isNotBlank();
                if (span.entity() != null) {
                    assertThat(SUPPORTED_PII_ENTITIES).contains(span.entity());
                }
            });
        });
    }

    @Test
    @DisplayName("uses external benign number, date, version, order and URL negatives")
    void piiNegativesCoverBenignCategories() throws IOException {
        Path root = Path.of(System.getProperty("jguardrails.projectRoot", "."));
        List<BenchmarkCase> cases = BenchmarkCaseLoader.load(
                root.resolve("benchmarks/corpus/holdout/holdout.jsonl"));
        List<BenchmarkCase> negatives = cases.stream()
                .filter(c -> c.detector().equals("pii"))
                .filter(c -> !c.expectsPositive())
                .toList();

        assertThat(negatives).isNotEmpty();
        assertThat(negatives).allSatisfy(benchmarkCase -> {
            assertThat(benchmarkCase.source()).contains("HuggingFaceFW/fineweb");
            assertThat(benchmarkCase.license()).isEqualTo("ODC-BY");
            assertThat(benchmarkCase.spans()).isEmpty();
        });
        assertThat(negatives).extracting(BenchmarkCase::category)
                .containsAll(BENIGN_NEGATIVE_CATEGORIES);
        for (String category : BENIGN_NEGATIVE_CATEGORIES) {
            assertThat(negatives.stream()
                    .filter(c -> c.category().equals(category))
                    .count())
                    .as("%s negative cases", category)
                    .isGreaterThanOrEqualTo(5);
        }
    }
}
