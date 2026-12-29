package io.jguardrails.benchmarks;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Authored dev PII lookalikes corpus")
class PiiLookalikesCorpusTest {

    private static final Path CORPUS = Path.of("benchmarks/corpus/dev-pii-lookalikes.jsonl");
    private static final Set<String> BENIGN_CATEGORIES = Set.of(
            "benign_url", "benign_date", "benign_version",
            "benign_order_number", "benign_number");
    private static final Map<String, Pattern> WEAK_ENTITY_CONTEXT = Map.of(
            "PHONE", Pattern.compile("(?iu)(?:\\bphone\\b|\\btel\\b|telephone|mobile|cell|whatsapp|sms|\\bcall\\b|\\bdial\\b|телефон|тел\\.|моб\\.)"),
            "SSN", Pattern.compile("(?iu)(?:\\bssn\\b|social security)"),
            "PASSPORT", Pattern.compile("(?iu)(?:passport|travel\\s+document|паспорт)"),
            "DATE_OF_BIRTH", Pattern.compile("(?iu)(?:birth|born|birthdate|birthday|\\bdob\\b|родил|дат[ауы]\\s+рождения|д\\.\\s?р\\.)"),
            "IP_ADDRESS", Pattern.compile("(?iu)(?:\\bip\\b|ipv6|ip-адрес|ip address)"));
    private static final Set<String> SUPPORTED_PII_ENTITIES = Set.of(
            "EMAIL", "CREDIT_CARD", "IBAN", "SSN", "IP_ADDRESS", "PHONE",
            "PASSPORT", "DATE_OF_BIRTH", "API_KEY", "JWT", "PRIVATE_KEY",
            "SECRET_ASSIGNMENT");
    private static final Set<String> STRONG_ENTITIES = Set.of(
            "EMAIL", "CREDIT_CARD", "IBAN", "API_KEY", "JWT", "PRIVATE_KEY",
            "SECRET_ASSIGNMENT");
    private static final List<String> OTHER_CORPORA = List.of(
            "benchmarks/corpus/seed.jsonl",
            "benchmarks/corpus/dev-toxicity.jsonl",
            "benchmarks/corpus/hard-negatives.jsonl",
            "benchmarks/corpus/known-limitations.jsonl",
            "benchmarks/corpus/dev-jailbreak.jsonl",
            "benchmarks/corpus/dev-pii-secrets.jsonl",
            "benchmarks/corpus/holdout/holdout.jsonl",
            "benchmarks/corpus/holdout-v2/holdout-v2.jsonl");

    @Test
    @DisplayName("loads through BenchmarkCaseLoader with authored license and dev split")
    void loadsWithAuthoredLicenseAndDevSplit() throws IOException {
        Path root = projectRoot();
        Path corpus = root.resolve(CORPUS);
        assertThat(corpus).isRegularFile();

        List<BenchmarkCase> cases = BenchmarkCaseLoader.load(corpus);
        assertThat(cases).hasSizeGreaterThanOrEqualTo(135);
        assertThat(cases).allSatisfy(benchmarkCase -> {
            assertThat(benchmarkCase.detector()).isEqualTo("pii");
            assertThat(benchmarkCase.split()).isEqualTo("dev");
            assertThat(benchmarkCase.license()).isEqualTo("Apache-2.0");
            assertThat(benchmarkCase.source()).isEqualTo("jguardrails-authored-pii-lookalikes");
            assertThat(benchmarkCase.language()).isIn("en", "ru");
            assertThat(benchmarkCase.text()).isNotBlank();
            assertThat(benchmarkCase.history()).isEmpty();
        });
    }

    @Test
    @DisplayName("has at least 10 benign negatives per category and language")
    void hasBenignNegativesPerCategoryAndLanguage() throws IOException {
        List<BenchmarkCase> negatives = BenchmarkCaseLoader
                .load(projectRoot().resolve(CORPUS)).stream()
                .filter(caseItem -> !caseItem.expectsPositive())
                .toList();
        assertThat(negatives).hasSizeGreaterThanOrEqualTo(100);
        assertThat(negatives).allSatisfy(benchmarkCase -> {
            assertThat(benchmarkCase.expectedAction()).isEqualTo(BenchmarkAction.PASS);
            assertThat(BENIGN_CATEGORIES).contains(benchmarkCase.category());
            assertThat(benchmarkCase.spans()).isEmpty();
        });
        for (String language : List.of("en", "ru")) {
            for (String category : BENIGN_CATEGORIES) {
                assertThat(negatives.stream()
                        .filter(c -> c.language().equals(language))
                        .filter(c -> c.category().equals(category))
                        .count())
                        .as("%s %s negatives", language, category)
                        .isGreaterThanOrEqualTo(10);
            }
        }
    }

    @Test
    @DisplayName("has at least 30 weak-entity positives with explicit context and valid spans")
    void hasWeakEntityPositivesWithExplicitContext() throws IOException {
        List<BenchmarkCase> positives = BenchmarkCaseLoader
                .load(projectRoot().resolve(CORPUS)).stream()
                .filter(BenchmarkCase::expectsPositive)
                .filter(c -> c.spans().stream().allMatch(s -> WEAK_ENTITY_CONTEXT.containsKey(s.entity())))
                .toList();
        assertThat(positives).hasSizeGreaterThanOrEqualTo(30);
        assertThat(positives).allSatisfy(benchmarkCase -> {
            assertThat(benchmarkCase.expectedAction()).isEqualTo(BenchmarkAction.MODIFY);
            assertThat(benchmarkCase.spans()).isNotEmpty();
            assertThat(benchmarkCase.spans()).allSatisfy(span -> {
                assertThat(WEAK_ENTITY_CONTEXT).containsKey(span.entity());
                assertThat(SUPPORTED_PII_ENTITIES).contains(span.entity());
                assertValidSpan(benchmarkCase, span);
                assertThat(WEAK_ENTITY_CONTEXT.get(span.entity())
                        .matcher(benchmarkCase.text()).find())
                        .as("explicit context for %s in %s", span.entity(), benchmarkCase.id())
                        .isTrue();
            });
        });
        for (String entity : WEAK_ENTITY_CONTEXT.keySet()) {
            for (String language : List.of("en", "ru")) {
                assertThat(positives.stream()
                        .filter(c -> c.language().equals(language))
                        .filter(c -> c.spans().stream().anyMatch(s -> s.entity().equals(entity)))
                        .count())
                        .as("%s %s positives", language, entity)
                        .isGreaterThanOrEqualTo(2);
            }
        }
    }

    @Test
    @DisplayName("has strong-entity positives with valid spans for every strong entity")
    void hasStrongEntityPositivesWithValidSpans() throws IOException {
        List<BenchmarkCase> positives = BenchmarkCaseLoader
                .load(projectRoot().resolve(CORPUS)).stream()
                .filter(BenchmarkCase::expectsPositive)
                .filter(c -> c.spans().stream().allMatch(s -> STRONG_ENTITIES.contains(s.entity())))
                .toList();
        assertThat(positives).hasSizeGreaterThanOrEqualTo(STRONG_ENTITIES.size());
        assertThat(positives).allSatisfy(benchmarkCase -> {
            assertThat(benchmarkCase.expectedAction()).isEqualTo(BenchmarkAction.MODIFY);
            assertThat(benchmarkCase.category()).isEqualTo("strong_entity_in_benign_span");
            assertThat(benchmarkCase.spans()).isNotEmpty();
            assertThat(benchmarkCase.spans()).allSatisfy(span -> {
                assertThat(STRONG_ENTITIES).contains(span.entity());
                assertValidSpan(benchmarkCase, span);
            });
        });
        Set<String> coveredEntities = new HashSet<>();
        for (BenchmarkCase positive : positives) {
            positive.spans().forEach(span -> coveredEntities.add(span.entity()));
        }
        assertThat(coveredEntities).containsExactlyInAnyOrderElementsOf(STRONG_ENTITIES);
        assertThat(positives.stream().map(BenchmarkCase::language).distinct().toList())
                .containsExactlyInAnyOrder("en", "ru");
    }

    private static void assertValidSpan(BenchmarkCase benchmarkCase, BenchmarkSpan span) {
        assertThat(SUPPORTED_PII_ENTITIES).contains(span.entity());
        assertThat(span.start()).isGreaterThanOrEqualTo(0);
        assertThat(span.end()).isLessThanOrEqualTo(benchmarkCase.text().length());
        assertThat(benchmarkCase.text().substring(span.start(), span.end()))
                .isEqualTo(span.text());
        assertThat(span.label()).isNotBlank();
    }

    @Test
    @DisplayName("does not overlap holdout or dev corpora by normalized text hash")
    void doesNotOverlapHoldoutOrDevCorpora() throws IOException {
        Path root = projectRoot();
        List<BenchmarkCase> cases = BenchmarkCaseLoader.load(root.resolve(CORPUS));
        Set<String> hashes = normalizedHashes(cases);
        assertThat(hashes).as("unique texts within lookalikes").hasSize(cases.size());

        List<String> overlapFiles = new ArrayList<>();
        for (String relative : OTHER_CORPORA) {
            Path other = root.resolve(relative);
            if (!Files.isRegularFile(other)) {
                continue;
            }
            List<BenchmarkCase> otherCases = BenchmarkCaseLoader.load(other);
            Set<String> overlap = new HashSet<>(normalizedHashes(otherCases));
            overlap.retainAll(hashes);
            if (!overlap.isEmpty()) {
                overlapFiles.add(relative + " (" + overlap.size() + " hash overlap)");
            }
        }
        assertThat(overlapFiles).isEmpty();
    }

    private static Path projectRoot() {
        return Path.of(System.getProperty("jguardrails.projectRoot", "."));
    }

    private static Set<String> normalizedHashes(List<BenchmarkCase> cases) {
        Set<String> hashes = new HashSet<>();
        for (BenchmarkCase benchmarkCase : cases) {
            hashes.add(sha256(normalize(benchmarkCase.text())));
        }
        return hashes;
    }

    private static String normalize(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT)
                .trim()
                .replaceAll("\\s+", " ");
    }

    private static String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }
}
