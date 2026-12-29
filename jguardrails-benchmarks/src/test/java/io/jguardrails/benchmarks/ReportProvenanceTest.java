package io.jguardrails.benchmarks;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Report provenance")
class ReportProvenanceTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final List<String> REQUIRED_REPORTS = List.of(
            "baseline", "holdout-report", "holdout-v2-report");
    private static final List<String> PROVENANCE_FIELDS = List.of(
            "commit", "generatedAt", "rulesSha256", "modelSha256");
    private static final Set<String> LEGACY_VERSIONS = Set.of("1.2.0", "2.0.0");
    /** Frozen detector state of the single final controlled evaluation cycle (EVAL-1 #48). */
    private static final String FROZEN_EVALUATION_COMMIT =
            "526f66035ffa2a41a36daa3837a7187f1c764fc1";
    /** All committed reports regenerated in one controlled cycle from the frozen state. */
    private static final List<String> FINAL_REPORTS = List.of(
            "baseline", "holdout-report", "holdout-v2-report",
            "dev-pii-report", "dev-pii-lookalikes-report",
            "dev-toxicity-report", "dev-jailbreak-report");
    private static final Set<String> ALLOWED_MISMATCH_FIELDS = Set.of(
            "id", "detector", "split", "category", "language",
            "expectedAction", "actualAction");
    private static final Map<String, String> CORPUS_BY_REPORT = Map.of(
            "baseline", "benchmarks/corpus/seed.jsonl",
            "holdout-report", "benchmarks/corpus/holdout/holdout.jsonl",
            "holdout-v2-report", "benchmarks/corpus/holdout-v2/holdout-v2.jsonl",
            "dev-pii-report", "benchmarks/corpus/dev-pii-secrets.jsonl",
            "dev-pii-lookalikes-report", "benchmarks/corpus/dev-pii-lookalikes.jsonl",
            "dev-toxicity-report", "benchmarks/corpus/dev-toxicity.jsonl",
            "dev-jailbreak-report", "benchmarks/corpus/dev-jailbreak.jsonl");
    private static final List<String> BUNDLED_RULES = List.of(
            "io/jguardrails/detectors/jailbreak-patterns.yml",
            "io/jguardrails/detectors/multilingual-jailbreak-keywords.yml",
            "io/jguardrails/detectors/multilingual-toxicity-keywords.yml",
            "io/jguardrails/detectors/pii-patterns.yml",
            "io/jguardrails/detectors/toxicity-lexicon.yml",
            "io/jguardrails/detectors/toxicity-patterns.yml");

    @Test
    @DisplayName("generated reports carry commit, timestamp, rule and model hashes")
    void generatedReportCarriesProvenanceMetadata() {
        BenchmarkResult result = sampleResult();
        String commit = "a".repeat(40);
        String timestamp = "2026-01-02T03:04:05Z";
        ReportProvenance provenance = ReportProvenance.capture(commit, timestamp);
        BenchmarkReport report = new BenchmarkReport(
                "corpus-hash", "2.1.0", result, Map.of(), provenance);

        Map<String, Object> map = report.toMap();
        assertThat(map).containsKeys(
                "corpusSha256", "libraryVersion", "commit", "generatedAt",
                "javaVersion", "os", "rulesSha256", "modelSha256", "llmCalls");
        assertThat(map.get("commit")).isEqualTo(commit);
        assertThat(map.get("generatedAt")).isEqualTo(timestamp);
        assertThat(map.get("llmCalls")).isEqualTo(0);
        Map<?, ?> renderedRules = (Map<?, ?>) map.get("rulesSha256");
        assertThat(renderedRules.keySet().containsAll(BUNDLED_RULES)).isTrue();
        assertThat((Map<?, ?>) map.get("modelSha256")).isNotNull();

        assertThat(report.toMarkdown())
                .contains("| Commit | `" + commit + "` |")
                .contains("| Generated at | `" + timestamp + "` |")
                .contains("| Rules/resources SHA-256 |")
                .contains("| Model SHA-256 |")
                .contains("| LLM calls | 0 |");
        for (String hash : provenance.rulesSha256().values()) {
            assertThat(report.toMarkdown()).contains(hash);
        }
    }

    @Test
    @DisplayName("every committed report belongs to the final frozen EVAL-1 report set")
    void everyCommittedReportIsClassifiedForProvenanceFreshness() throws IOException {
        Set<String> expected = new TreeSet<>(FINAL_REPORTS);
        Set<String> actual = reportPrefixes();
        assertThat(actual).containsAll(expected);
        assertThat(expected).containsAll(actual);
        assertThat(root().resolve("benchmarks/archive/pre-fix-2.1.2/README.md"))
                .as("archived pre-fix report status record")
                .isRegularFile();
    }

    @TestFactory
    @DisplayName("final reports record the frozen commit and the current bundled resource hashes")
    Stream<DynamicTest> finalReportsMatchFrozenCommitAndCurrentResourceHashes() throws IOException {
        ReportProvenance current = ReportProvenance.capture("current", "2026-01-01T00:00:00Z");
        return FINAL_REPORTS.stream().map(prefix -> DynamicTest.dynamicTest(prefix, () -> {
            JsonNode json = readJson(prefix);
            assertThat(json.path("commit").asString())
                    .as("frozen commit in final report %s", prefix)
                    .isEqualTo(FROZEN_EVALUATION_COMMIT);
            Map<String, String> recordedRules = new LinkedHashMap<>();
            json.get("rulesSha256").properties()
                    .forEach(entry -> recordedRules.put(entry.getKey(),
                            entry.getValue().asString()));
            Map<String, String> recordedModels = new LinkedHashMap<>();
            json.get("modelSha256").properties()
                    .forEach(entry -> recordedModels.put(entry.getKey(),
                            entry.getValue().asString()));
            assertThat(recordedRules)
                    .as("rulesSha256 in final report %s vs current resources", prefix)
                    .isEqualTo(current.rulesSha256());
            assertThat(recordedModels)
                    .as("modelSha256 in final report %s vs current resources", prefix)
                    .isEqualTo(current.modelSha256());
        }));
    }

    @Test
    @DisplayName("bundled resource hashes match the actual classpath resources and are sorted")
    void bundledResourceHashesAreActualAndSorted() throws IOException {
        Map<String, String> hashes = ReportProvenance.bundledResourceSha256();
        List<String> keys = new ArrayList<>(hashes.keySet());
        assertThat(keys).isSorted().containsAll(BUNDLED_RULES);
        for (String resource : BUNDLED_RULES) {
            assertThat(hashes.get(resource))
                    .as("SHA-256 for %s", resource)
                    .isEqualTo(sha256Resource(resource));
        }
    }

    @Test
    @DisplayName("model resource hashes are recorded separately when present and report output is deterministic")
    void modelHashesAreSeparateAndOutputIsDeterministic() {
        String commit = "b".repeat(40);
        String timestamp = "2026-02-03T04:05:06Z";
        String ruleHash = "c".repeat(64);
        String modelHash = "d".repeat(64);
        Map<String, String> reversedRules = new LinkedHashMap<>();
        reversedRules.put("io/jguardrails/detectors/toxicity-patterns.yml", ruleHash);
        reversedRules.put("io/jguardrails/detectors/pii-patterns.yml", ruleHash);
        Map<String, String> models = Map.of(
                "io/jguardrails/detectors/ml/jailbreak-model.bin", modelHash);

        ReportProvenance provenance = new ReportProvenance(
                commit, timestamp, reversedRules, models);
        assertThat(new ArrayList<>(provenance.rulesSha256().keySet())).isSorted();
        assertThat(provenance.modelSha256())
                .containsEntry("io/jguardrails/detectors/ml/jailbreak-model.bin", modelHash);

        BenchmarkResult result = sampleResult();
        BenchmarkReport first = new BenchmarkReport(
                "corpus-hash", "2.1.0", result, Map.of(), provenance);
        BenchmarkReport second = new BenchmarkReport(
                "corpus-hash", "2.1.0", result, Map.of(), provenance);
        assertThat(first.toMap().get("rulesSha256")).isEqualTo(provenance.rulesSha256());
        assertThat(first.toMap().get("modelSha256")).isEqualTo(provenance.modelSha256());
        assertThat(first.toMarkdown()).contains("| Model SHA-256 |")
                .contains("jailbreak-model.bin")
                .contains(modelHash);
        assertThat(first.toMarkdown()).isEqualTo(second.toMarkdown());
        assertThat(first.toJson()).isEqualTo(second.toJson());
        assertThat(first.toJson().indexOf("pii-patterns.yml"))
                .isLessThan(first.toJson().indexOf("toxicity-patterns.yml"));
    }

    @Test
    @DisplayName("committed JSON and Markdown reports exist as pairs")
    void committedReportsExistAsJsonAndMarkdownPairs() throws IOException {
        for (String prefix : reportPrefixes()) {
            assertThat(root().resolve("benchmarks/" + prefix + ".json"))
                    .as("committed report benchmarks/%s.json", prefix)
                    .isRegularFile();
            assertThat(root().resolve("benchmarks/" + prefix + ".md"))
                    .as("committed report benchmarks/%s.md", prefix)
                    .isRegularFile();
        }
        for (String prefix : REQUIRED_REPORTS) {
            assertThat(Files.isRegularFile(root().resolve("benchmarks/" + prefix + ".json")))
                    .as("required committed report %s", prefix)
                    .isTrue();
        }
    }

    @Test
    @DisplayName("committed reports carry the corpus SHA-256 and version consistently in JSON and Markdown")
    void committedReportsAreInternallyConsistent() throws IOException {
        for (String prefix : reportPrefixes()) {
            JsonNode json = readJson(prefix);
            String corpusHash = json.path("corpusSha256").asString();
            String version = json.path("libraryVersion").asString();
            assertThat(corpusHash)
                    .as("JSON corpusSha256 for %s", prefix)
                    .matches("[0-9a-f]{64}");
            assertThat(version).as("JSON libraryVersion for %s", prefix).isNotBlank();
            assertThat(json.path("llmCalls").asInt())
                    .as("JSON llmCalls for %s", prefix).isZero();
            assertThat(json.path("javaVersion").asString()).isNotBlank();
            assertThat(json.path("os").asString()).isNotBlank();
            assertThat(json.path("availableProcessors").asInt()).isPositive();

            String markdown = readMarkdown(prefix);
            assertThat(markdownField(markdown, "Corpus SHA-256"))
                    .as("Markdown corpusSha256 for %s", prefix)
                    .isEqualTo("`" + corpusHash + "`");
            assertThat(markdownField(markdown, "Library version"))
                    .as("Markdown libraryVersion for %s", prefix)
                    .isEqualTo(version);
            assertThat(markdownField(markdown, "LLM calls"))
                    .as("Markdown llmCalls for %s", prefix)
                    .isEqualTo("0");
        }
    }

    @TestFactory
    @DisplayName("committed report versions match jguardrails.version once provenance-aware")
    Stream<DynamicTest> committedReportVersionsMatchProjectVersion() throws IOException {
        String expectedVersion = System.getProperty("jguardrails.version");
        assertThat(expectedVersion).as("jguardrails.version system property").isNotBlank();
        return reportPrefixes().stream().map(prefix -> DynamicTest.dynamicTest(prefix, () -> {
            JsonNode json = readJson(prefix);
            if (isLegacy(json)) {
                Assumptions.assumeTrue(false,
                        "Legacy report benchmarks/" + prefix + ".json (version "
                                + json.path("libraryVersion").asString()
                                + ") predates BEN-2 provenance metadata; it must be regenerated "
                                + "in BEN-4. Strict version equality is enforced automatically "
                                + "for every regenerated/provenance-aware report.");
            }
            assertThat(json.path("libraryVersion").asString())
                    .as("JSON libraryVersion for %s", prefix)
                    .isEqualTo(expectedVersion);
            assertThat(markdownField(readMarkdown(prefix), "Library version"))
                    .as("Markdown libraryVersion for %s", prefix)
                    .isEqualTo(expectedVersion);
        }));
    }

    @TestFactory
    @DisplayName("provenance-aware committed reports carry complete validated metadata")
    Stream<DynamicTest> committedProvenanceMetadataIsComplete() throws IOException {
        return reportPrefixes().stream().map(prefix -> DynamicTest.dynamicTest(prefix, () -> {
            JsonNode json = readJson(prefix);
            if (isLegacy(json)) {
                Assumptions.assumeTrue(false,
                        "Legacy report benchmarks/" + prefix + ".json predates BEN-2 "
                                + "provenance metadata; it must be regenerated in BEN-4.");
            }
            String markdown = readMarkdown(prefix);
            String commit = json.path("commit").asString();
            assertThat(commit).as("commit for %s", prefix).matches("[0-9a-f]{40}");
            String generatedAt = json.path("generatedAt").asString();
            assertThat(Instant.parse(generatedAt))
                    .as("generatedAt for %s", prefix)
                    .isNotNull();
            assertValidHashMap(json.get("rulesSha256"), "rulesSha256", prefix, false);
            assertValidHashMap(json.get("modelSha256"), "modelSha256", prefix, true);

            assertThat(markdownField(markdown, "Commit"))
                    .as("Markdown commit for %s", prefix)
                    .isEqualTo("`" + commit + "`");
            assertThat(markdownField(markdown, "Generated at"))
                    .as("Markdown generatedAt for %s", prefix)
                    .isEqualTo("`" + generatedAt + "`");
            String rulesCell = markdownField(markdown, "Rules/resources SHA-256");
            json.get("rulesSha256").properties()
                    .forEach(entry -> assertThat(rulesCell)
                            .as("Markdown rule hash for %s in %s", entry.getKey(), prefix)
                            .contains(entry.getValue().asString()));
            String modelCell = markdownField(markdown, "Model SHA-256");
            if (json.get("modelSha256").isEmpty()) {
                assertThat(modelCell).isEqualTo("none");
            } else {
                json.get("modelSha256").properties()
                        .forEach(entry -> assertThat(modelCell)
                                .as("Markdown model hash for %s in %s", entry.getKey(), prefix)
                                .contains(entry.getValue().asString()));
            }
        }));
    }

    @Test
    @DisplayName("committed report mismatches carry no raw-text fields")
    void committedReportMismatchesCarryNoRawTextFields() throws IOException {
        for (String prefix : reportPrefixes()) {
            JsonNode json = readJson(prefix);
            JsonNode mismatches = json.get("mismatches");
            assertThat(mismatches).as("mismatches array in %s", prefix).isNotNull();
            assertThat(mismatches.isArray()).as("mismatches is an array in %s", prefix).isTrue();
            for (JsonNode mismatch : mismatches) {
                Set<String> fields = new LinkedHashSet<>();
                mismatch.properties().forEach(entry -> fields.add(entry.getKey()));
                assertThat(fields)
                        .as("mismatch fields in %s (no raw text/history/spans)", prefix)
                        .isSubsetOf(ALLOWED_MISMATCH_FIELDS);
            }
        }
    }

    @TestFactory
    @DisplayName("committed reports contain no raw text from their source corpora")
    Stream<DynamicTest> committedReportsContainNoRawCorpusText() throws IOException {
        return reportPrefixes().stream().map(prefix -> DynamicTest.dynamicTest(prefix, () -> {
            String corpusRelative = CORPUS_BY_REPORT.get(prefix);
            Assumptions.assumeTrue(corpusRelative != null,
                    "No corpus mapping is defined for report " + prefix);
            Path corpus = root().resolve(corpusRelative);
            Assumptions.assumeTrue(Files.isRegularFile(corpus),
                    "Generated corpus " + corpusRelative + " is absent; cannot scan source text.");
            List<BenchmarkCase> cases = BenchmarkCaseLoader.load(corpus);
            String json = Files.readString(
                    root().resolve("benchmarks/" + prefix + ".json"), StandardCharsets.UTF_8);
            String markdown = Files.readString(
                    root().resolve("benchmarks/" + prefix + ".md"), StandardCharsets.UTF_8);
            List<String> leakedIds = new ArrayList<>();
            for (BenchmarkCase benchmarkCase : cases) {
                String text = benchmarkCase.text();
                if (text != null && text.length() >= 16
                        && (json.contains(text) || markdown.contains(text))) {
                    leakedIds.add(benchmarkCase.id());
                }
            }
            assertThat(leakedIds)
                    .as("case ids whose verbatim text appears in report %s", prefix)
                    .isEmpty();
        }));
    }

    @TestFactory
    @DisplayName("generated corpus SHA-256 matches the committed report when the JSONL is present")
    Stream<DynamicTest> generatedCorpusHashMatchesReportWhenPresent() throws IOException {
        return reportPrefixes().stream().map(prefix -> DynamicTest.dynamicTest(prefix, () -> {
            String corpusRelative = CORPUS_BY_REPORT.get(prefix);
            Assumptions.assumeTrue(corpusRelative != null,
                    "No corpus mapping is defined for report " + prefix);
            Path corpus = root().resolve(corpusRelative);
            Assumptions.assumeTrue(Files.isRegularFile(corpus),
                    "Generated corpus " + corpusRelative + " is absent; run "
                            + "node benchmarks/corpus/build-v2-corpora.mjs to reproduce it.");
            String actualHash = BenchmarkCaseLoader.sha256(corpus);
            JsonNode json = readJson(prefix);
            assertThat(json.path("corpusSha256").asString())
                    .as("JSON corpusSha256 for %s vs %s", prefix, corpusRelative)
                    .isEqualTo(actualHash);
            assertThat(markdownField(readMarkdown(prefix), "Corpus SHA-256"))
                    .as("Markdown corpusSha256 for %s vs %s", prefix, corpusRelative)
                    .isEqualTo("`" + actualHash + "`");
        }));
    }

    private static void assertValidHashMap(JsonNode node, String field, String prefix,
                                           boolean allowEmpty) {
        assertThat(node).as("%s in %s", field, prefix).isNotNull();
        assertThat(node.isObject()).as("%s is an object in %s", field, prefix).isTrue();
        if (!allowEmpty) {
            assertThat(node.isEmpty()).as("%s is not empty in %s", field, prefix).isFalse();
        }
        node.properties().forEach(entry -> {
            assertThat(entry.getKey()).as("%s resource path in %s", field, prefix).isNotBlank();
            assertThat(entry.getValue().asString())
                    .as("%s hash for %s in %s", field, entry.getKey(), prefix)
                    .matches("[0-9a-f]{64}");
        });
    }

    private static boolean isLegacy(JsonNode json) {
        for (String field : PROVENANCE_FIELDS) {
            if (json.get(field) != null) {
                return false;
            }
        }
        // Only the known pre-BEN-2 committed reports (old 1.2.0/2.0.0 artifacts) may omit
        // provenance metadata. Any report at a current version without metadata is malformed
        // and must fail the strict checks instead of being treated as legacy.
        return LEGACY_VERSIONS.contains(json.path("libraryVersion").asString());
    }

    private static BenchmarkResult sampleResult() {
        BenchmarkCase testCase = new BenchmarkCase(
                "c1", "jailbreak", "text", List.of(), BenchmarkAction.BLOCK,
                "classic", "en", "test", "Apache-2.0", "test");
        return new BenchmarkRunner().run(
                List.of(testCase), c -> BenchmarkAction.BLOCK, 0);
    }

    private static Set<String> reportPrefixes() throws IOException {
        Set<String> prefixes = new TreeSet<>(REQUIRED_REPORTS);
        Path benchmarks = root().resolve("benchmarks");
        if (Files.isDirectory(benchmarks)) {
            try (Stream<Path> files = Files.list(benchmarks)) {
                files.map(path -> path.getFileName().toString()).forEach(name -> {
                    String prefix = null;
                    if (name.endsWith(".json")) {
                        prefix = name.substring(0, name.length() - ".json".length());
                    } else if (name.endsWith(".md")) {
                        prefix = name.substring(0, name.length() - ".md".length());
                    }
                    if (prefix != null && prefix.endsWith("-report")) {
                        prefixes.add(prefix);
                    }
                });
            }
        }
        return prefixes;
    }

    private static JsonNode readJson(String prefix) throws IOException {
        Path path = root().resolve("benchmarks/" + prefix + ".json");
        assertThat(path).as("committed report exists: %s", path).isRegularFile();
        return JSON.readTree(Files.readString(path, StandardCharsets.UTF_8));
    }

    private static String readMarkdown(String prefix) throws IOException {
        Path path = root().resolve("benchmarks/" + prefix + ".md");
        assertThat(path).as("committed report exists: %s", path).isRegularFile();
        return Files.readString(path, StandardCharsets.UTF_8);
    }

    private static String markdownField(String markdown, String field) {
        Matcher matcher = Pattern.compile(
                        "(?m)^\\| " + Pattern.quote(field) + " \\| (.*?) \\|$")
                .matcher(markdown);
        assertThat(matcher.find()).as("Markdown field '%s'", field).isTrue();
        return matcher.group(1).trim();
    }

    private static Path root() {
        return Path.of(System.getProperty("jguardrails.projectRoot", "."));
    }

    private static String sha256Resource(String resource) throws IOException {
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        InputStream in = loader == null
                ? null
                : loader.getResourceAsStream(resource);
        if (in == null) {
            in = ReportProvenanceTest.class.getClassLoader().getResourceAsStream(resource);
        }
        assertThat(in).as("classpath resource %s", resource).isNotNull();
        try (InputStream stream = in) {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(stream.readAllBytes()));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }
}
