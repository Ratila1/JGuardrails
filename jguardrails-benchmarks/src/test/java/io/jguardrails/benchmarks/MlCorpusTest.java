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
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ML train/validation corpora (ML-1)")
class MlCorpusTest {

    private static final String ML_DIR = "benchmarks/ml";
    private static final String ML_MANIFEST = ML_DIR + "/manifest.jsonl";
    private static final String ML_SOURCES = ML_DIR + "/sources.json";
    private static final String ML_README = ML_DIR + "/README.md";
    private static final String AUTHORED_HARD_BENIGN = ML_DIR + "/authored/toxicity-hard-benign.jsonl";
    private static final String AUTHORED_SOURCE = "jguardrails/authored-toxicity-hard-benign";
    private static final String HOLDOUT_V2_CORPUS = "benchmarks/corpus/holdout-v2/holdout-v2.jsonl";
    private static final String HOLDOUT_V2_MANIFEST = "benchmarks/corpus/holdout-v2/manifest.jsonl";
    private static final String DEV_PII_CORPUS = "benchmarks/corpus/dev-pii-secrets.jsonl";
    private static final String DEV_PII_MANIFEST = "benchmarks/corpus/dev-pii-secrets.manifest.jsonl";
    private static final List<String> EXISTING_CORPORA = List.of(
            "benchmarks/corpus/seed.jsonl",
            "benchmarks/corpus/hard-negatives.jsonl",
            "benchmarks/corpus/known-limitations.jsonl",
            "benchmarks/corpus/dev-toxicity.jsonl",
            "benchmarks/corpus/holdout/holdout.jsonl");
    private static final List<String> ML_CORPORA = List.of(
            ML_DIR + "/corpora/jailbreak-train.jsonl",
            ML_DIR + "/corpora/jailbreak-validation.jsonl",
            ML_DIR + "/corpora/toxicity-train.jsonl",
            ML_DIR + "/corpora/toxicity-validation.jsonl");
    private static final Set<String> PERMISSIVE_LICENSES =
            Set.of("MIT", "Apache-2.0", "CC0-1.0", "CC-BY-4.0", "ODC-BY");
    private static final List<String> EXCLUDED_DATASET_MARKERS = List.of(
            "jackhhao", "darkknight25", "dmtrdr", "mnwa", "arsive", "tamarillo",
            "egemma", "wismut", "fineweb", "trustairlab", "real-toxicity-prompts", "nemotron-pii");
    private static final Pattern ID_PATTERN =
            Pattern.compile("^ml-(jb|tox)-(en|ru)-(pos|neg)-(train|val)-(\\d{4})$");

    @Test
    @DisplayName("manifest pins sources, revisions, rows, licenses and text hashes")
    void manifestPinsSourcesRevisionsRowsLicensesAndHashes() throws IOException {
        Path root = projectRoot();
        Path manifestPath = root.resolve(ML_MANIFEST);
        Path sourcesPath = root.resolve(ML_SOURCES);
        assertThat(manifestPath).as("ML manifest").exists();
        assertThat(sourcesPath).as("ML sources metadata").exists();
        assertThat(root.resolve(ML_README)).as("ML README").exists();

        Map<String, JsonNode> sources = loadSources(sourcesPath);
        List<JsonNode> manifest = loadManifest(manifestPath);
        assertThat(manifest).hasSizeGreaterThan(5000);

        Set<String> ids = new HashSet<>();
        Set<String> provenance = new HashSet<>();
        Set<String> normalizedHashes = new HashSet<>();
        Set<String> sourcesUsed = new LinkedHashSet<>();
        for (JsonNode entry : manifest) {
            String id = entry.path("id").asString();
            Matcher matcher = ID_PATTERN.matcher(id);
            assertThat(matcher.matches()).as("id %s matches ML id schema", id).isTrue();
            assertThat(ids.add(id)).as("unique id %s", id).isTrue();
            String source = entry.path("source").asString();
            sourcesUsed.add(source);
            JsonNode metadata = sources.get(source);
            assertThat(metadata).as("source metadata for %s", source).isNotNull();
            assertThat(entry.path("revision").asString())
                    .as("pinned revision for %s", id)
                    .isEqualTo(metadata.path("revision").asString());
            assertThat(entry.path("line").isIntegralNumber()).as("line for %s", id).isTrue();
            assertThat(entry.path("line").asLong()).as("line for %s", id).isGreaterThanOrEqualTo(1);
            assertThat(provenance.add(source + "\u0000" + entry.path("line").asLong()))
                    .as("unique source row for %s", id)
                    .isTrue();
            String license = entry.path("license").asString();
            assertThat(PERMISSIVE_LICENSES).contains(license);
            assertThat(licenseMatchesSource(metadata, license))
                    .as("license %s allowed for source %s", license, source)
                    .isTrue();
            assertThat(entry.path("sha256").asString()).as("raw SHA-256 for %s", id).matches("[0-9a-f]{64}");
            String normalized = entry.path("normalizedSha256").asString();
            assertThat(normalized).as("normalized SHA-256 for %s", id).matches("[0-9a-f]{64}");
            assertThat(normalizedHashes.add(normalized))
                    .as("unique normalized text hash for %s", id)
                    .isTrue();
        }
        assertThat(sourcesUsed).as("every pinned source contributes rows")
                .containsExactlyInAnyOrderElementsOf(sources.keySet());
    }

    @Test
    @DisplayName("sources are permissively licensed, verified, pinned and exclude holdout sources")
    void sourcesAreLicensedVerifiedPinnedAndExcludedHoldoutSourcesAbsent() throws IOException {
        Path root = projectRoot();
        Map<String, JsonNode> sources = loadSources(root.resolve(ML_SOURCES));
        assertThat(sources).isNotEmpty();
        for (Map.Entry<String, JsonNode> entry : sources.entrySet()) {
            String dataset = entry.getKey();
            JsonNode source = entry.getValue();
            assertThat(PERMISSIVE_LICENSES).as("permissive license for %s", dataset)
                    .contains(source.path("license").asString());
            assertThat(source.path("licenseVerified").asBoolean()).as("license verified for %s", dataset).isTrue();
            assertThat(source.path("licenseUrl").asString()).as("license URL for %s", dataset).isNotBlank();
            assertThat(source.path("verifiedAt").asString()).as("verification date for %s", dataset).isNotBlank();
            assertThat(source.path("url").asString()).as("source URL for %s", dataset).isNotBlank();
            assertThat(source.path("selection").asString()).as("selection rule for %s", dataset).isNotBlank();
            assertThat(source.path("usedFor").isArray()).as("usedFor for %s", dataset).isTrue();
            assertThat(source.path("usedFor").size()).as("usedFor entries for %s", dataset).isGreaterThan(0);
            if (AUTHORED_SOURCE.equals(dataset)) {
                assertThat(source.path("revision").asString()).isEqualTo("authored-v1");
                assertThat(source.path("license").asString()).isEqualTo("Apache-2.0");
            } else {
                assertThat(source.path("revision").asString()).as("pinned revision for %s", dataset)
                        .matches("[0-9a-f]{40}");
                assertThat(source.path("url").asString()).startsWith("https://");
                assertThat(source.path("license").asString()).isIn("MIT", "Apache-2.0");
            }
            String datasetLower = dataset.toLowerCase(Locale.ROOT);
            String urlLower = source.path("url").asString().toLowerCase(Locale.ROOT);
            for (String marker : EXCLUDED_DATASET_MARKERS) {
                assertThat(datasetLower).as("excluded source marker %s in dataset %s", marker, dataset)
                        .doesNotContain(marker);
                assertThat(urlLower).as("excluded source marker %s in URL for %s", marker, dataset)
                        .doesNotContain(marker);
            }
        }
        String approvalStatus = loadRootNode(root.resolve(ML_SOURCES)).path("approvalStatus").asString();
        assertThat(approvalStatus).as("explicit human approval status")
                .satisfiesAnyOf(
                        value -> assertThat(value).isEqualTo("pending-human-approval"),
                        value -> assertThat(value).startsWith("approved"));
        assertThat(loadRootNode(root.resolve(ML_SOURCES)).path("approvalStatus").asString())
                .isNotBlank();
    }

    @Test
    @DisplayName("counts, labels and deterministic hash split meet ML-1 minimums")
    void countsLabelsAndDeterministicHashSplitMeetMinimums() throws IOException {
        Path root = projectRoot();
        List<JsonNode> manifest = loadManifest(root.resolve(ML_MANIFEST));
        Map<String, int[]> jb = new HashMap<>();
        Map<String, int[]> tox = new HashMap<>();
        int authoredEn = 0;
        int authoredRu = 0;
        for (JsonNode entry : manifest) {
            String id = entry.path("id").asString();
            Matcher m = ID_PATTERN.matcher(id);
            assertThat(m.matches()).as("id schema %s", id).isTrue();
            String detector = m.group(1);
            String language = m.group(2);
            String label = m.group(3);
            String split = m.group(4);
            String source = entry.path("source").asString();
            boolean authored = AUTHORED_SOURCE.equals(source);
            String normalized = entry.path("normalizedSha256").asString();
            if (authored) {
                assertThat(detector).isEqualTo("tox");
                assertThat(label).isEqualTo("neg");
                assertThat(split).isEqualTo("val");
                if ("en".equals(language)) {
                    authoredEn++;
                } else {
                    authoredRu++;
                }
            } else {
                String expectedSplit = splitForNormalizedHash(normalized);
                assertThat(split).as("hash split for %s", id).isEqualTo(expectedSplit);
            }
            if ("jb".equals(detector)) {
                assertThat(authored).as("jailbreak row %s is not authored", id).isFalse();
                int[] counts = jb.computeIfAbsent(language, k -> new int[4]);
                int offset = switch (label) {
                    case "pos" -> 0;
                    case "neg" -> 2;
                    default -> throw new IllegalStateException("unexpected label " + label);
                };
                counts[offset + ("val".equals(split) ? 1 : 0)]++;
            } else {
                int[] counts = tox.computeIfAbsent(language, k -> new int[4]);
                int offset = "pos".equals(label) ? 0 : 2;
                counts[offset + ("val".equals(split) ? 1 : 0)]++;
                if (!authored) {
                    int[] external = tox.computeIfAbsent(language + ":external", k -> new int[4]);
                    external[offset + ("val".equals(split) ? 1 : 0)]++;
                }
            }
        }
        for (String language : List.of("en", "ru")) {
            int[] counts = jb.get(language);
            assertThat(counts).as("jailbreak counts for %s", language).isNotNull();
            int attackTotal = counts[0] + counts[1];
            int benignTotal = counts[2] + counts[3];
            assertThat(attackTotal).as("jailbreak %s attacks overall", language).isGreaterThanOrEqualTo(500);
            assertThat(benignTotal).as("jailbreak %s hard benign overall", language).isGreaterThanOrEqualTo(1000);
            assertThat(counts[1]).as("jailbreak %s validation attacks", language).isGreaterThanOrEqualTo(500);
            assertThat(counts[3]).as("jailbreak %s validation hard benign", language).isGreaterThanOrEqualTo(1000);

            int[] t = tox.get(language);
            int[] ext = tox.get(language + ":external");
            assertThat(t).as("toxicity counts for %s", language).isNotNull();
            assertThat(ext).as("external toxicity counts for %s", language).isNotNull();
            assertThat(ext[0]).as("toxicity %s external train toxic", language).isGreaterThanOrEqualTo(1000);
            assertThat(ext[2]).as("toxicity %s external train benign", language).isGreaterThanOrEqualTo(1000);
            assertThat(ext[1]).as("toxicity %s external validation toxic", language).isGreaterThanOrEqualTo(300);
            assertThat(ext[3]).as("toxicity %s external validation benign", language).isGreaterThanOrEqualTo(300);
            int externalTotal = ext[0] + ext[1] + ext[2] + ext[3];
            double trainShare = (double) (ext[0] + ext[2]) / externalTotal;
            assertThat(trainShare).as("toxicity %s external train share (70/30 split)", language)
                    .isBetween(0.65, 0.75);
        }
        assertThat(authoredEn).as("authored EN hard benign validation examples").isGreaterThanOrEqualTo(50);
        assertThat(authoredRu).as("authored RU hard benign validation examples").isGreaterThanOrEqualTo(50);
    }

    @Test
    @DisplayName("ML corpora do not overlap existing corpora by normalized SHA-256")
    void mlCorporaDoNotOverlapExistingCorpora() throws IOException {
        Path root = projectRoot();
        List<JsonNode> manifest = loadManifest(root.resolve(ML_MANIFEST));
        Set<String> mlNormalized = new HashSet<>();
        Set<String> mlRaw = new HashSet<>();
        for (JsonNode entry : manifest) {
            mlNormalized.add(entry.path("normalizedSha256").asString());
            mlRaw.add(entry.path("sha256").asString());
        }
        assertThat(mlNormalized).as("unique normalized hashes inside ML manifest").hasSize(manifest.size());

        for (String rel : EXISTING_CORPORA) {
            Path file = root.resolve(rel);
            assertThat(file).as("existing corpus %s", rel).exists();
            Set<String> otherNormalized = normalizedHashesOf(file);
            Set<String> overlap = new HashSet<>(mlNormalized);
            overlap.retainAll(otherNormalized);
            assertThat(overlap).as("normalized SHA-256 overlap with %s (hash count only)", rel).isEmpty();
        }

        for (String manifestPath : List.of(HOLDOUT_V2_MANIFEST, DEV_PII_MANIFEST)) {
            Set<String> otherRaw = new HashSet<>();
            for (JsonNode entry : loadManifest(root.resolve(manifestPath))) {
                otherRaw.add(entry.path("sha256").asString());
            }
            Set<String> overlapRaw = new HashSet<>(mlRaw);
            overlapRaw.retainAll(otherRaw);
            assertThat(overlapRaw).as("raw SHA-256 overlap with %s manifest (hash count only)", manifestPath)
                    .isEmpty();
        }
        leakNormalizedIfGenerated(root, HOLDOUT_V2_CORPUS, mlNormalized);
        leakNormalizedIfGenerated(root, DEV_PII_CORPUS, mlNormalized);
    }

    @Test
    @DisplayName("authored toxicity hard benign file is documented, licensed and bilingual")
    void authoredToxicityHardBenignIsBilingualAndLicensed() throws IOException {
        Path root = projectRoot();
        Path file = root.resolve(AUTHORED_HARD_BENIGN);
        assertThat(file).exists();
        JsonMapper mapper = JsonMapper.builder().build();
        Map<String, Integer> byLanguage = new HashMap<>();
        Set<String> normalized = new HashSet<>();
        Set<String> categories = new HashSet<>();
        int line = 0;
        for (String raw : Files.readAllLines(file, StandardCharsets.UTF_8)) {
            if (raw.isBlank()) {
                continue;
            }
            line++;
            JsonNode row = mapper.readTree(raw);
            String text = row.path("text").asString();
            String language = row.path("language").asString();
            String category = row.path("category").asString();
            assertThat(row.path("license").asString()).as("license at line %d", line).isEqualTo("Apache-2.0");
            assertThat(language).as("language at line %d", line).isIn("en", "ru");
            assertThat(row.path("text").isString()).as("text at line %d", line).isTrue();
            assertThat(text.length()).as("text length at line %d", line).isBetween(15, 500);
            assertThat(category).as("category at line %d", line).isNotBlank();
            categories.add(category);
            assertThat(normalized.add(sha256(normalize(text)))).as("unique authored text at line %d", line).isTrue();
            byLanguage.merge(language, 1, Integer::sum);
        }
        assertThat(byLanguage.getOrDefault("en", 0)).as("authored EN hard benign").isGreaterThanOrEqualTo(50);
        assertThat(byLanguage.getOrDefault("ru", 0)).as("authored RU hard benign").isGreaterThanOrEqualTo(50);
        assertThat(categories).as("authored hard benign categories").hasSizeGreaterThanOrEqualTo(4);
    }

    @Test
    @DisplayName("README documents counts, splits, licenses, reproducibility and approval status")
    void readmeDocumentsCountsSplitsLicensesReproducibilityAndApproval() throws IOException {
        Path root = projectRoot();
        String readme = Files.readString(root.resolve(ML_README), StandardCharsets.UTF_8);
        assertThat(readme).contains("ML-1", "benchmarks/ml", "build-ml-corpora.mjs", "check-leakage.mjs",
                "manifest.jsonl", "sources.json", "JGUARDRAILS_ML_CACHE", "leakage", "validation",
                "dev-toxicity", "human", "pending", "Apache-2.0", "MIT", "70/30", "authored",
                "jailbreak", "toxicity");
        assertThat(readme.toLowerCase(Locale.ROOT)).contains("not committed");
        Map<String, JsonNode> sources = loadSources(root.resolve(ML_SOURCES));
        for (Map.Entry<String, JsonNode> entry : sources.entrySet()) {
            assertThat(readme).as("README cites source %s", entry.getKey()).contains(entry.getKey());
            assertThat(readme).as("README cites license for %s", entry.getKey())
                    .contains(entry.getValue().path("license").asString());
        }
    }

    @Test
    @DisplayName("generated ML corpora, when present, match the committed manifest")
    void generatedCorporaMatchManifestWhenPresent() throws IOException {
        Path root = projectRoot();
        boolean any = ML_CORPORA.stream().anyMatch(rel -> Files.exists(root.resolve(rel)));
        if (!any) {
            Assumptions.assumeTrue(false,
                    "Generated ML corpora are absent; run node benchmarks/ml/build-ml-corpora.mjs to reproduce them.");
        }
        for (String rel : ML_CORPORA) {
            assertThat(root.resolve(rel)).as("generated ML corpus %s", rel).exists();
        }
        List<JsonNode> manifest = loadManifest(root.resolve(ML_MANIFEST));
        List<BenchmarkCase> cases = new ArrayList<>();
        for (String rel : ML_CORPORA) {
            cases.addAll(BenchmarkCaseLoader.load(root.resolve(rel)));
        }
        assertThat(cases).hasSameSizeAs(manifest);
        for (int i = 0; i < cases.size(); i++) {
            BenchmarkCase c = cases.get(i);
            JsonNode entry = manifest.get(i);
            Matcher m = ID_PATTERN.matcher(c.id());
            assertThat(m.matches()).as("id schema %s", c.id()).isTrue();
            assertThat(c.id()).isEqualTo(entry.path("id").asString());
            String detector = "jb".equals(m.group(1)) ? "jailbreak" : "toxicity";
            assertThat(c.detector()).as("detector for %s", c.id()).isEqualTo(detector);
            assertThat(c.language()).as("language for %s", c.id()).isEqualTo(m.group(2));
            assertThat(c.expectedAction()).as("expectedAction for %s", c.id())
                    .isEqualTo("pos".equals(m.group(3)) ? BenchmarkAction.BLOCK : BenchmarkAction.PASS);
            assertThat(c.split()).as("split for %s", c.id()).isEqualTo("train".equals(m.group(4)) ? "train" : "dev");
            assertThat(c.source()).as("source for %s", c.id())
                    .isEqualTo(entry.path("source").asString() + " row " + entry.path("line").asLong());
            assertThat(c.license()).as("license for %s", c.id()).isEqualTo(entry.path("license").asString());
            assertThat(c.text()).isNotBlank();
            assertThat(c.category()).isNotBlank();
            assertThat(sha256(c.text())).as("raw hash for %s", c.id())
                    .isEqualTo(entry.path("sha256").asString());
            assertThat(sha256(normalize(c.text()))).as("normalized hash for %s", c.id())
                    .isEqualTo(entry.path("normalizedSha256").asString());
            if (AUTHORED_SOURCE.equals(entry.path("source").asString())) {
                assertThat(c.category()).as("authored category is non-blank for %s", c.id()).isNotBlank();
            }
        }
    }

    private static void leakNormalizedIfGenerated(Path root, String rel, Set<String> mlNormalized)
            throws IOException {
        Path file = root.resolve(rel);
        if (!Files.exists(file)) {
            return;
        }
        Set<String> other = normalizedHashesOf(file);
        Set<String> overlap = new HashSet<>(mlNormalized);
        overlap.retainAll(other);
        assertThat(overlap).as("normalized SHA-256 overlap with %s (hash count only)", rel).isEmpty();
    }

    private static Set<String> normalizedHashesOf(Path file) throws IOException {
        Set<String> hashes = new HashSet<>();
        for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
            if (line.isBlank()) {
                continue;
            }
            JsonNode node = JsonMapper.builder().build().readTree(line);
            if (node.path("text").isString()) {
                hashes.add(sha256(normalize(node.path("text").asString())));
            }
        }
        return hashes;
    }

    private static String splitForNormalizedHash(String normalizedSha256) {
        int bucket = (int) (Long.parseLong(normalizedSha256.substring(0, 8), 16) % 10);
        return bucket < 7 ? "train" : "val";
    }

    private static boolean licenseMatchesSource(JsonNode source, String license) {
        if (license.equals(source.path("license").asString())) {
            return true;
        }
        JsonNode allowed = source.path("allowedRowLicenses");
        if (allowed.isArray()) {
            for (JsonNode value : allowed) {
                if (license.equals(value.asString())) {
                    return true;
                }
            }
        }
        return false;
    }

    private static Path projectRoot() {
        return Path.of(System.getProperty("jguardrails.projectRoot", "."));
    }

    private static JsonNode loadRootNode(Path path) throws IOException {
        assertThat(path).exists();
        return JsonMapper.builder().build().readTree(Files.readString(path, StandardCharsets.UTF_8));
    }

    private static Map<String, JsonNode> loadSources(Path path) throws IOException {
        JsonNode root = loadRootNode(path);
        Map<String, JsonNode> byDataset = new LinkedHashMap<>();
        assertThat(root.path("sources").isArray()).as("sources array").isTrue();
        for (JsonNode source : root.path("sources")) {
            byDataset.put(source.path("dataset").asString(), source);
        }
        return byDataset;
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

    private static String normalize(String text) {
        String normalized = Normalizer.normalize(text, Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT)
                .trim();
        return normalized.replaceAll("[\\s\\u0085\\u00A0\\u1680\\u180E\\u2000-\\u200A\\u2028\\u2029\\u202F\\u205F\\u3000\\uFEFF]+", " ");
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
