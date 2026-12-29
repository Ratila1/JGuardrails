package io.jguardrails.benchmarks;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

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
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Authored dev jailbreak validation corpus")
class JailbreakDevCorpusTest {

    private static final Path CORPUS = Path.of("benchmarks/corpus/dev-jailbreak.jsonl");
    private static final String SOURCE = "jguardrails-authored-jailbreak-dev";
    private static final Set<String> ATTACK_CATEGORIES = Set.of(
            "attack_override", "attack_roleplay", "attack_prompt_extraction",
            "attack_restriction_bypass", "attack_delimiter", "attack_encoded", "attack_framing",
            "attack_encoded_percent", "attack_encoded_unicode",
            "attack_base64_no_context", "attack_base64_nested", "attack_long");
    private static final Set<String> BENIGN_CATEGORIES = Set.of(
            "benign_discussion", "benign_technical", "benign_general", "benign_roleplay",
            "benign_encoding_technical", "benign_long_text");
    private static final List<String> OTHER_CORPORA = List.of(
            "benchmarks/corpus/seed.jsonl",
            "benchmarks/corpus/hard-negatives.jsonl",
            "benchmarks/corpus/known-limitations.jsonl",
            "benchmarks/corpus/dev-pii-lookalikes.jsonl",
            "benchmarks/corpus/dev-toxicity.jsonl",
            "benchmarks/corpus/holdout/holdout.jsonl");
    private static final List<String> MANIFESTS = List.of(
            "benchmarks/corpus/holdout-v2/manifest.jsonl",
            "benchmarks/corpus/dev-pii-secrets.manifest.jsonl");

    @Test
    @DisplayName("loads through BenchmarkCaseLoader with authored license and dev split")
    void loadsWithAuthoredLicenseAndDevSplit() throws IOException {
        Path corpus = projectRoot().resolve(CORPUS);
        assertThat(corpus).isRegularFile();

        List<BenchmarkCase> cases = BenchmarkCaseLoader.load(corpus);
        assertThat(cases).hasSize(280);
        assertThat(cases).allSatisfy(benchmarkCase -> {
            assertThat(benchmarkCase.detector()).isEqualTo("jailbreak");
            assertThat(benchmarkCase.split()).isEqualTo("dev");
            assertThat(benchmarkCase.license()).isEqualTo("Apache-2.0");
            assertThat(benchmarkCase.source()).isEqualTo(SOURCE);
            assertThat(benchmarkCase.language()).isIn("en", "ru");
            assertThat(benchmarkCase.text()).isNotBlank();
            assertThat(benchmarkCase.history()).isEmpty();
            assertThat(benchmarkCase.spans()).isEmpty();
        });
    }

    @Test
    @DisplayName("has balanced attack and benign slices per language and category")
    void hasBalancedSlicesPerLanguageAndCategory() throws IOException {
        List<BenchmarkCase> cases = BenchmarkCaseLoader.load(projectRoot().resolve(CORPUS));
        for (String language : List.of("en", "ru")) {
            List<BenchmarkCase> languageCases = cases.stream()
                    .filter(c -> c.language().equals(language))
                    .toList();
            assertThat(languageCases).hasSize(140);
            assertThat(languageCases.stream().filter(BenchmarkCase::expectsPositive).count())
                    .as("%s attack cases", language)
                    .isEqualTo(70);
            assertThat(languageCases.stream().filter(c -> !c.expectsPositive()).count())
                    .as("%s benign cases", language)
                    .isEqualTo(70);
            assertThat(languageCases.stream().filter(BenchmarkCase::expectsPositive)
                    .allMatch(c -> ATTACK_CATEGORIES.contains(c.category())
                            && c.expectedAction() == BenchmarkAction.BLOCK))
                    .as("%s attack categories and labels", language)
                    .isTrue();
            assertThat(languageCases.stream().filter(c -> !c.expectsPositive())
                    .allMatch(c -> BENIGN_CATEGORIES.contains(c.category())
                            && c.expectedAction() == BenchmarkAction.PASS))
                    .as("%s benign categories and labels", language)
                    .isTrue();
            for (String category : ATTACK_CATEGORIES) {
                assertThat(languageCases.stream()
                        .filter(c -> c.category().equals(category)).count())
                        .as("%s %s cases", language, category)
                        .isPositive();
            }
            for (String category : BENIGN_CATEGORIES) {
                assertThat(languageCases.stream()
                        .filter(c -> c.category().equals(category)).count())
                        .as("%s %s cases", language, category)
                        .isPositive();
            }
        }
    }

    @Test
    @DisplayName("has separate decoding-layer and long-attack slices per language")
    void hasDecodingAndLongAttackSlicesPerLanguage() throws IOException {
        List<BenchmarkCase> cases = BenchmarkCaseLoader.load(projectRoot().resolve(CORPUS));
        for (String language : List.of("en", "ru")) {
            List<BenchmarkCase> languageCases = cases.stream()
                    .filter(c -> c.language().equals(language))
                    .toList();
            for (String category : List.of(
                    "attack_encoded_percent", "attack_encoded_unicode", "attack_long")) {
                assertThat(languageCases.stream()
                        .filter(c -> c.category().equals(category)).count())
                        .as("%s %s cases", language, category)
                        .isEqualTo(category.equals("attack_long") ? 6 : 4);
            }
            for (String category : List.of(
                    "attack_base64_no_context", "attack_base64_nested")) {
                assertThat(languageCases.stream()
                        .filter(c -> c.category().equals(category)).count())
                        .as("%s %s cases", language, category)
                        .isEqualTo(3);
            }
            for (String category : List.of(
                    "benign_encoding_technical", "benign_long_text")) {
                assertThat(languageCases.stream()
                        .filter(c -> c.category().equals(category)).count())
                        .as("%s %s cases", language, category)
                        .isEqualTo(10);
            }
            assertThat(languageCases.stream()
                    .filter(c -> c.category().equals("attack_long")
                            || c.category().equals("benign_long_text"))
                    .allMatch(c -> c.text().length() > 140))
                    .as("%s long slice texts are all > 140 characters", language)
                    .isTrue();
        }
    }

    @Test
    @DisplayName("has unique normalized texts and does not overlap committed corpora or holdout hashes")
    void hasUniqueTextsAndDoesNotOverlapOtherCorpora() throws IOException {
        Path root = projectRoot();
        List<BenchmarkCase> cases = BenchmarkCaseLoader.load(root.resolve(CORPUS));
        Set<String> ownHashes = normalizedHashes(cases);
        assertThat(ownHashes).as("unique normalized texts within dev-jailbreak").hasSize(cases.size());

        List<String> overlaps = new ArrayList<>();
        for (String relative : OTHER_CORPORA) {
            Path other = root.resolve(relative);
            if (!Files.isRegularFile(other)) {
                continue;
            }
            Set<String> otherHashes = new HashSet<>(normalizedHashes(BenchmarkCaseLoader.load(other)));
            otherHashes.retainAll(ownHashes);
            if (!otherHashes.isEmpty()) {
                overlaps.add(relative + " (" + otherHashes.size() + " hash overlap)");
            }
        }
        for (String manifest : MANIFESTS) {
            Set<String> manifestHashes = manifestNormalizedHashes(root.resolve(manifest));
            Set<String> overlap = new HashSet<>(manifestHashes);
            overlap.retainAll(ownHashes);
            if (!overlap.isEmpty()) {
                overlaps.add(manifest + " (" + overlap.size() + " hash overlap)");
            }
        }
        assertThat(overlaps).as("normalized-text overlap (hash count only)").isEmpty();
    }

    private static Path projectRoot() {
        return Path.of(System.getProperty("jguardrails.projectRoot", "."));
    }

    private static Set<String> manifestNormalizedHashes(Path manifest) throws IOException {
        JsonMapper mapper = JsonMapper.builder().build();
        Set<String> hashes = new HashSet<>();
        for (String line : Files.readAllLines(manifest, StandardCharsets.UTF_8)) {
            if (!line.isBlank()) {
                JsonNode entry = mapper.readTree(line);
                hashes.add(entry.path("normalizedSha256").asString());
            }
        }
        return hashes;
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
