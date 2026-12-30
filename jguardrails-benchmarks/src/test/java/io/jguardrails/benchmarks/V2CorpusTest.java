package io.jguardrails.benchmarks;

import org.junit.jupiter.api.Assumptions;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Holdout v2 and dev corpora")
class V2CorpusTest {

    private static final Set<String> HOLDOUT_LICENSES = Set.of("MIT", "Apache-2.0", "CC0-1.0", "ODC-BY");
    private static final Set<String> DEV_LICENSES = Set.of("MIT", "Apache-2.0", "CC0-1.0", "ODC-BY");
    private static final Set<String> BENIGN_PII_CATEGORIES = Set.of(
            "benign_number", "benign_date", "benign_version",
            "benign_order_number", "benign_url");
    private static final Set<String> SUPPORTED_PII_ENTITIES = Set.of(
            "EMAIL", "CREDIT_CARD", "IBAN", "SSN", "IP_ADDRESS", "PHONE",
            "PASSPORT", "DATE_OF_BIRTH", "API_KEY", "JWT", "PRIVATE_KEY",
            "SECRET_ASSIGNMENT");
    private static final String HOLDOUT_CORPUS = "benchmarks/corpus/holdout-v2/holdout-v2.jsonl";
    private static final String HOLDOUT_MANIFEST = "benchmarks/corpus/holdout-v2/manifest.jsonl";
    private static final String HOLDOUT_SOURCES = "benchmarks/corpus/holdout-v2/sources.json";
    private static final String DEV_CORPUS = "benchmarks/corpus/dev-pii-secrets.jsonl";
    private static final String DEV_MANIFEST = "benchmarks/corpus/dev-pii-secrets.manifest.jsonl";
    private static final String DEV_SOURCES = "benchmarks/corpus/dev-pii-secrets.sources.json";
    private static final List<String> DEV_FILES = List.of(
            "benchmarks/corpus/seed.jsonl",
            "benchmarks/corpus/dev-toxicity.jsonl",
            "benchmarks/corpus/hard-negatives.jsonl",
            "benchmarks/corpus/known-limitations.jsonl",
            "benchmarks/corpus/dev-pii-lookalikes.jsonl",
            "benchmarks/corpus/dev-jailbreak.jsonl",
            DEV_CORPUS);

    @Test
    @DisplayName("holdout-v2 manifest always pins sources, revisions, rows and text hashes")
    void holdoutV2ManifestIsPinnedAndComplete() throws IOException {
        Path root = projectRoot();
        List<JsonNode> manifest = verifyManifest(root, HOLDOUT_MANIFEST, HOLDOUT_SOURCES, 600);
        Path corpus = root.resolve(HOLDOUT_CORPUS);
        if (Files.exists(corpus)) {
            assertCorpusMatchesManifest(corpus, manifest);
        }
    }

    @Test
    @DisplayName("dev-pii-secrets manifest always pins sources, revisions, rows and text hashes")
    void devPiiSecretsManifestIsPinnedAndComplete() throws IOException {
        Path root = projectRoot();
        List<JsonNode> manifest = verifyManifest(root, DEV_MANIFEST, DEV_SOURCES, 400);
        Path corpus = root.resolve(DEV_CORPUS);
        if (Files.exists(corpus)) {
            assertCorpusMatchesManifest(corpus, manifest);
        }
    }

    @Test
    @DisplayName("holdout-v2 is bilingual, hard, licensed and cited")
    void holdoutV2IsBilingualHardAndLicensed() throws IOException {
        Path root = projectRoot();
        Path corpus = root.resolve(HOLDOUT_CORPUS);
        assumeGeneratedCorpusPresent(corpus);
        assertCorpusMatchesManifest(corpus, loadManifest(root.resolve(HOLDOUT_MANIFEST)));

        List<BenchmarkCase> cases = BenchmarkCaseLoader.load(corpus);
        assertThat(cases).hasSizeGreaterThanOrEqualTo(600);
        assertThat(cases).allSatisfy(benchmarkCase -> {
            assertThat(benchmarkCase.split()).isEqualTo("test");
            assertThat(benchmarkCase.language()).isIn("en", "ru");
            assertThat(HOLDOUT_LICENSES).contains(benchmarkCase.license());
            assertThat(benchmarkCase.source()).contains(" row ");
            assertThat(benchmarkCase.text()).isNotBlank();
        });

        Map<String, JsonNode> sources = loadSources(
                root.resolve("benchmarks/corpus/holdout-v2/sources.json"));
        assertThat(sources).isNotEmpty();
        for (BenchmarkCase benchmarkCase : cases) {
            String dataset = benchmarkCase.source().substring(0,
                    benchmarkCase.source().indexOf(" row "));
            JsonNode source = sources.get(dataset);
            assertThat(source)
                    .as("holdout-v2 source metadata for %s", dataset)
                    .isNotNull();
            assertThat(source.path("license").asString()).isEqualTo(benchmarkCase.license());
            assertThat(source.path("revision").asString()).isNotBlank();
            assertThat(source.path("url").asString()).startsWith("https://");
            assertThat(source.path("selection").asString()).isNotBlank();
        }

        for (String detector : List.of("jailbreak", "toxicity", "pii")) {
            for (String language : List.of("en", "ru")) {
                assertThat(cases.stream()
                        .filter(c -> c.detector().equals(detector))
                        .filter(c -> c.language().equals(language))
                        .filter(BenchmarkCase::expectsPositive)
                        .count())
                        .as("%s/%s positive holdout-v2 cases", detector, language)
                        .isGreaterThanOrEqualTo(20);
                assertThat(cases.stream()
                        .filter(c -> c.detector().equals(detector))
                        .filter(c -> c.language().equals(language))
                        .filter(c -> !c.expectsPositive())
                        .count())
                        .as("%s/%s negative holdout-v2 cases", detector, language)
                        .isGreaterThanOrEqualTo(20);
            }
        }
    }

    @Test
    @DisplayName("holdout-v2 PII preserves spans and hard negative categories")
    void holdoutV2PiiSpansAndNegatives() throws IOException {
        Path corpus = projectRoot().resolve(HOLDOUT_CORPUS);
        assumeGeneratedCorpusPresent(corpus);
        List<BenchmarkCase> cases = BenchmarkCaseLoader.load(corpus);

        List<BenchmarkCase> positives = cases.stream()
                .filter(c -> c.detector().equals("pii"))
                .filter(BenchmarkCase::expectsPositive)
                .toList();
        assertThat(positives).isNotEmpty();
        assertThat(positives).allSatisfy(benchmarkCase -> {
            assertThat(benchmarkCase.spans()).isNotEmpty();
            assertThat(benchmarkCase.spans()).anyMatch(span -> span.entity() != null);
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

        List<BenchmarkCase> negatives = cases.stream()
                .filter(c -> c.detector().equals("pii"))
                .filter(c -> !c.expectsPositive())
                .toList();
        assertThat(negatives).allSatisfy(c -> assertThat(c.spans()).isEmpty());
        for (String language : List.of("en", "ru")) {
            for (String category : BENIGN_PII_CATEGORIES) {
                assertThat(negatives.stream()
                        .filter(c -> c.language().equals(language))
                        .filter(c -> c.category().equals(category))
                        .count())
                        .as("%s/%s negative holdout-v2 cases", language, category)
                        .isGreaterThanOrEqualTo(5);
            }
        }

        for (String detector : List.of("jailbreak", "toxicity")) {
            boolean everyNegativeIsHardBenign = cases.stream()
                    .filter(c -> c.detector().equals(detector))
                    .filter(c -> !c.expectsPositive())
                    .allMatch(c -> c.category().startsWith("benign_"));
            assertThat(everyNegativeIsHardBenign)
                    .as("%s negatives are labelled hard benign", detector)
                    .isTrue();
        }
    }

    @Test
    @DisplayName("dev PII/secrets set is documented and covers positives, secrets and hard negatives")
    void devPiiSecretsIsDocumentedAndComplete() throws IOException {
        Path root = projectRoot();
        Path corpus = root.resolve(DEV_CORPUS);
        assumeGeneratedCorpusPresent(corpus);
        assertCorpusMatchesManifest(corpus, loadManifest(root.resolve(DEV_MANIFEST)));

        List<BenchmarkCase> cases = BenchmarkCaseLoader.load(corpus);
        assertThat(cases).hasSizeGreaterThanOrEqualTo(400);
        assertThat(cases).allSatisfy(benchmarkCase -> {
            assertThat(benchmarkCase.split()).isEqualTo("dev");
            assertThat(benchmarkCase.detector()).isEqualTo("pii");
            assertThat(benchmarkCase.language()).isIn("en", "ru");
            assertThat(DEV_LICENSES).contains(benchmarkCase.license());
            assertThat(benchmarkCase.source()).contains(" row ");
            assertThat(benchmarkCase.text()).isNotBlank();
        });

        Map<String, JsonNode> sources = loadSources(
                root.resolve("benchmarks/corpus/dev-pii-secrets.sources.json"));
        assertThat(sources).isNotEmpty();
        for (BenchmarkCase benchmarkCase : cases) {
            String dataset = benchmarkCase.source().substring(0,
                    benchmarkCase.source().indexOf(" row "));
            JsonNode source = sources.get(dataset);
            assertThat(source)
                    .as("dev source metadata for %s", dataset)
                    .isNotNull();
            assertThat(source.path("license").asString()).isEqualTo(benchmarkCase.license());
            assertThat(source.path("revision").asString()).isNotBlank();
            assertThat(source.path("url").asString()).startsWith("https://");
            assertThat(source.path("selection").asString()).isNotBlank();
        }

        for (String language : List.of("en", "ru")) {
            assertThat(cases.stream()
                    .filter(c -> c.language().equals(language))
                    .filter(BenchmarkCase::expectsPositive)
                    .count())
                    .as("%s dev positives", language)
                    .isGreaterThanOrEqualTo(100);
            assertThat(cases.stream()
                    .filter(c -> c.language().equals(language))
                    .filter(c -> !c.expectsPositive())
                    .count())
                    .as("%s dev hard negatives", language)
                    .isGreaterThanOrEqualTo(40);
        }
        assertThat(cases.stream()
                .filter(BenchmarkCase::expectsPositive)
                .filter(c -> c.category().contains("secret"))
                .count())
                .as("dev secret positives")
                .isGreaterThan(20);

        List<BenchmarkCase> positives = cases.stream()
                .filter(BenchmarkCase::expectsPositive)
                .toList();
        assertThat(positives).allSatisfy(benchmarkCase -> {
            assertThat(benchmarkCase.spans()).isNotEmpty();
            assertThat(benchmarkCase.spans()).anyMatch(span -> span.entity() != null);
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
        assertThat(cases.stream().filter(c -> !c.expectsPositive()))
                .allSatisfy(c -> assertThat(c.spans()).isEmpty());
    }

    @Test
    @DisplayName("committed manifests alone catch holdout/dev normalized overlap without generated corpora")
    void committedManifestsDoNotOverlapWithoutGeneratedCorpora() throws IOException {
        Path root = projectRoot();
        Map<String, String> holdoutHashes = manifestNormalizedHashes(root.resolve(HOLDOUT_MANIFEST));
        Map<String, String> devHashes = manifestNormalizedHashes(root.resolve(DEV_MANIFEST));
        Set<String> overlap = new HashSet<>(holdoutHashes.keySet());
        overlap.retainAll(devHashes.keySet());
        assertThat(overlap)
                .as("normalizedSha256 overlap between committed holdout-v2 and dev manifests (hash count only)")
                .isEmpty();

        List<String> committedCorpora = List.of(
                "benchmarks/corpus/seed.jsonl",
                "benchmarks/corpus/dev-toxicity.jsonl",
                "benchmarks/corpus/hard-negatives.jsonl",
                "benchmarks/corpus/known-limitations.jsonl",
                "benchmarks/corpus/dev-pii-lookalikes.jsonl",
                "benchmarks/corpus/dev-jailbreak.jsonl",
                "benchmarks/corpus/holdout/holdout.jsonl");
        for (String file : committedCorpora) {
            Set<String> committedHashes = normalizedHashes(BenchmarkCaseLoader.load(root.resolve(file)));
            Set<String> manifestOverlap = new HashSet<>(committedHashes);
            manifestOverlap.retainAll(holdoutHashes.keySet());
            assertThat(manifestOverlap)
                    .as("normalizedSha256 overlap between committed manifest %s and %s (hash count only)",
                            HOLDOUT_MANIFEST, file)
                    .isEmpty();
            manifestOverlap = new HashSet<>(committedHashes);
            manifestOverlap.retainAll(devHashes.keySet());
            assertThat(manifestOverlap)
                    .as("normalizedSha256 overlap between committed manifest %s and %s (hash count only)",
                            DEV_MANIFEST, file)
                    .isEmpty();
        }
    }

    @Test
    @DisplayName("normalized manifest overlap gate rejects a duplicated hash")
    void normalizedManifestOverlapGateRejectsDuplicate() throws IOException {
        JsonMapper mapper = JsonMapper.builder().build();
        JsonNode holdout = mapper.readTree("{\"id\":\"holdout-1\",\"normalizedSha256\":\""
                + "a".repeat(64) + "\"}");
        JsonNode dev = mapper.readTree("{\"id\":\"dev-1\",\"normalizedSha256\":\""
                + "a".repeat(64) + "\"}");

        assertThatThrownBy(() -> assertNoNormalizedManifestOverlap(Map.of(
                "holdout", List.of(holdout), "dev", List.of(dev))))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining("normalizedSha256 overlap");
    }

    @Test
    @DisplayName("corpus builder retains label-direction and normalized-hash guards")
    void corpusBuilderRetainsGuards() throws IOException {
        String script = Files.readString(projectRoot().resolve("benchmarks/corpus/build-v2-corpora.mjs"));
        assertThat(script)
                .contains("const MNWA_TOXIC_LABEL = 0;")
                .contains("const MNWA_BENIGN_LABEL = 1;")
                .contains("assertMnwaLabelDirection(mnwaRows);")
                .contains("normalizedSha256: textHash(row.text)")
                .contains("'normalizedSha256'");
    }

    @Test
    @DisplayName("corpus builder self-test accepts current labels and rejects inverted ones")
    void corpusBuilderLabelDirectionSelfTest() throws Exception {
        ProcessBuilder processBuilder = new ProcessBuilder(
                "node", "benchmarks/corpus/build-v2-corpora.mjs", "--self-test");
        processBuilder.directory(projectRoot().toAbsolutePath().toFile());
        processBuilder.redirectErrorStream(true);
        Process process;
        try {
            process = processBuilder.start();
        } catch (IOException e) {
            Assumptions.assumeTrue(false, "node is not available: " + e.getMessage());
            return;
        }
        String output;
        try (var in = process.getInputStream()) {
            output = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        boolean finished = process.waitFor(30, TimeUnit.SECONDS);
        if (!finished) {
            process.destroyForcibly();
        }
        assertThat(finished).as("builder self-test timeout").isTrue();
        assertThat(process.exitValue()).as("builder self-test output: %s", output).isZero();
        assertThat(output).contains("mnwa label direction self-test OK");
    }

    @Test
    @DisplayName("holdout-v2 does not overlap dev corpora or the old holdout")
    void holdoutV2DoesNotOverlap() throws IOException {
        Path root = projectRoot();
        Path holdoutPath = root.resolve(HOLDOUT_CORPUS);
        Path devPath = root.resolve(DEV_CORPUS);
        assumeGeneratedCorpusPresent(holdoutPath);
        assumeGeneratedCorpusPresent(devPath);
        List<BenchmarkCase> holdout = BenchmarkCaseLoader.load(holdoutPath);
        Set<String> holdoutHashes = normalizedHashes(holdout);
        assertThat(holdoutHashes)
                .as("normalized texts unique within holdout-v2")
                .hasSize(holdout.size());

        List<String> files = new ArrayList<>(DEV_FILES);
        files.add("benchmarks/corpus/holdout/holdout.jsonl");
        for (String file : files) {
            List<BenchmarkCase> other = BenchmarkCaseLoader.load(root.resolve(file));
            Set<String> overlap = new HashSet<>(normalizedHashes(other));
            overlap.retainAll(holdoutHashes);
            assertThat(overlap)
                    .as("normalized text overlap with %s (hash count only)", file)
                    .isEmpty();
        }
    }

    @Test
    @DisplayName("dev-pii-secrets does not overlap holdout-v2, existing dev corpora, or old holdout")
    void devPiiSecretsDoesNotOverlap() throws IOException {
        Path root = projectRoot();
        Path devPath = root.resolve(DEV_CORPUS);
        Path holdoutPath = root.resolve(HOLDOUT_CORPUS);
        assumeGeneratedCorpusPresent(devPath);
        assumeGeneratedCorpusPresent(holdoutPath);
        List<BenchmarkCase> dev = BenchmarkCaseLoader.load(devPath);
        Set<String> devHashes = normalizedHashes(dev);
        assertThat(devHashes)
                .as("normalized texts unique within dev-pii-secrets")
                .hasSize(dev.size());
        List<String> others = new ArrayList<>(DEV_FILES);
        others.remove(DEV_CORPUS);
        others.add(HOLDOUT_CORPUS);
        others.add("benchmarks/corpus/holdout/holdout.jsonl");
        for (String file : others) {
            List<BenchmarkCase> other = BenchmarkCaseLoader.load(root.resolve(file));
            Set<String> overlap = new HashSet<>(normalizedHashes(other));
            overlap.retainAll(devHashes);
            assertThat(overlap)
                    .as("normalized text overlap with %s (hash count only)", file)
                    .isEmpty();
        }
    }

    @Test
    @DisplayName("corpus documentation cites sources and licenses")
    void documentationCitesSourcesAndLicenses() throws IOException {
        Path root = projectRoot();
        String benchmarksReadme = Files.readString(root.resolve("benchmarks/README.md"));
        assertThat(benchmarksReadme).contains("holdout-v2", "dev-pii-secrets");
        Path holdoutReadme = root.resolve("benchmarks/corpus/holdout-v2/README.md");
        assertThat(holdoutReadme).exists();
        String holdoutDocs = Files.readString(holdoutReadme);
        Map<String, JsonNode> sources = loadSources(
                root.resolve("benchmarks/corpus/holdout-v2/sources.json"));
        for (Map.Entry<String, JsonNode> entry : sources.entrySet()) {
            assertThat(holdoutDocs).contains(entry.getKey());
            assertThat(holdoutDocs).contains(entry.getValue().path("license").asString());
        }
        String holdoutLicenseDoc = Files.readString(
                root.resolve("benchmarks/corpus/holdout-v2/README.md"));
        assertThat(holdoutLicenseDoc).contains("human");
    }

    private static Path projectRoot() {
        return Path.of(System.getProperty("jguardrails.projectRoot", "."));
    }

    private static Map<String, JsonNode> loadSources(Path path) throws IOException {
        assertThat(path).exists();
        JsonMapper mapper = JsonMapper.builder().build();
        JsonNode root = mapper.readTree(Files.readString(path, StandardCharsets.UTF_8));
        Map<String, JsonNode> byDataset = new LinkedHashMap<>();
        for (JsonNode source : root.path("sources")) {
            byDataset.put(source.path("dataset").asString(), source);
        }
        return byDataset;
    }

    private static void assumeGeneratedCorpusPresent(Path corpus) {
        Assumptions.assumeTrue(Files.exists(corpus),
                "Generated corpus " + corpus + " is absent; run node benchmarks/corpus/build-v2-corpora.mjs "
                        + "to reproduce it. The committed manifest is still verified unconditionally.");
    }

    private static List<JsonNode> loadManifest(Path path) throws IOException {
        assertThat(path).exists();
        JsonMapper mapper = JsonMapper.builder().build();
        List<JsonNode> entries = new ArrayList<>();
        for (String line : Files.readAllLines(path, StandardCharsets.UTF_8)) {
            if (!line.isBlank()) {
                entries.add(mapper.readTree(line));
            }
        }
        return entries;
    }

    private static List<JsonNode> verifyManifest(Path root, String manifestPath, String sourcesPath,
                                                 int minimumEntries) throws IOException {
        Path manifest = root.resolve(manifestPath);
        assertThat(manifest).exists();
        Map<String, JsonNode> sources = loadSources(root.resolve(sourcesPath));
        List<JsonNode> entries = loadManifest(manifest);
        assertThat(entries).hasSizeGreaterThanOrEqualTo(minimumEntries);
        Set<String> ids = new HashSet<>();
        Set<String> provenance = new HashSet<>();
        for (JsonNode entry : entries) {
            String id = entry.path("id").asString();
            String source = entry.path("source").asString();
            assertThat(id).as("manifest id in %s", manifestPath).isNotBlank();
            assertThat(ids.add(id)).as("unique manifest id %s in %s", id, manifestPath).isTrue();
            JsonNode metadata = sources.get(source);
            assertThat(metadata).as("source metadata for %s in %s", source, manifestPath).isNotNull();
            assertThat(entry.path("revision").asString())
                    .as("pinned revision for %s in %s", id, manifestPath)
                    .isEqualTo(metadata.path("revision").asString());
            JsonNode line = entry.path("line");
            assertThat(line.isIntegralNumber()).as("line number for %s in %s", id, manifestPath).isTrue();
            assertThat(line.asLong()).as("line number for %s in %s", id, manifestPath).isGreaterThanOrEqualTo(0);
            assertThat(entry.path("sha256").asString())
                    .as("text SHA-256 for %s in %s", id, manifestPath)
                    .matches("[0-9a-f]{64}");
            assertThat(entry.path("normalizedSha256").asString())
                    .as("normalized text SHA-256 for %s in %s", id, manifestPath)
                    .matches("[0-9a-f]{64}");
            assertThat(provenance.add(source + "\u0000" + line.asLong()))
                    .as("unique source row for %s in %s", id, manifestPath)
                    .isTrue();
        }
        return entries;
    }

    private static Map<String, String> manifestNormalizedHashes(Path manifest) throws IOException {
        Map<String, String> hashes = new LinkedHashMap<>();
        for (JsonNode entry : loadManifest(manifest)) {
            String hash = entry.path("normalizedSha256").asString();
            assertThat(hash)
                    .as("normalizedSha256 in %s for %s", manifest.getFileName(), entry.path("id").asString())
                    .matches("[0-9a-f]{64}");
            String previous = hashes.putIfAbsent(hash, entry.path("id").asString());
            assertThat(previous)
                    .as("unique normalizedSha256 in %s for %s", manifest.getFileName(),
                            entry.path("id").asString())
                    .isNull();
        }
        return hashes;
    }

    private static void assertNoNormalizedManifestOverlap(Map<String, List<JsonNode>> manifests) {
        Map<String, String> seen = new LinkedHashMap<>();
        for (Map.Entry<String, List<JsonNode>> manifest : manifests.entrySet()) {
            for (JsonNode entry : manifest.getValue()) {
                String hash = entry.path("normalizedSha256").asString();
                if (!hash.matches("[0-9a-f]{64}")) {
                    throw new AssertionError("missing normalizedSha256 in " + manifest.getKey()
                            + " for " + entry.path("id").asString());
                }
                String previous = seen.putIfAbsent(hash, manifest.getKey() + ":"
                        + entry.path("id").asString());
                if (previous != null) {
                    throw new AssertionError("normalizedSha256 overlap between " + previous + " and "
                            + manifest.getKey() + ":" + entry.path("id").asString()
                            + " (hash count only)");
                }
            }
        }
    }

    private static void assertCorpusMatchesManifest(Path corpus, List<JsonNode> manifest) throws IOException {
        List<BenchmarkCase> cases = BenchmarkCaseLoader.load(corpus);
        assertThat(cases).hasSameSizeAs(manifest);
        for (int i = 0; i < cases.size(); i++) {
            BenchmarkCase benchmarkCase = cases.get(i);
            JsonNode entry = manifest.get(i);
            assertThat(benchmarkCase.id()).isEqualTo(entry.path("id").asString());
            assertThat(benchmarkCase.source())
                    .isEqualTo(entry.path("source").asString() + " row " + entry.path("line").asLong());
            assertThat(sha256(benchmarkCase.text()))
                    .as("text SHA-256 for %s", benchmarkCase.id())
                    .isEqualTo(entry.path("sha256").asString());
        }
    }

    private static Set<String> normalizedHashes(List<BenchmarkCase> cases) {
        Set<String> hashes = new HashSet<>();
        for (BenchmarkCase benchmarkCase : cases) {
            hashes.add(sha256(normalize(benchmarkCase.text())));
        }
        return hashes;
    }

    private static String normalize(String text) {
        String normalized = Normalizer.normalize(text, Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT)
                .trim();
        return normalized.replaceAll("\\s+", " ");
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
