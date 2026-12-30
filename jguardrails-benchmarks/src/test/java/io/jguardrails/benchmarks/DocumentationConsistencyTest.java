package io.jguardrails.benchmarks;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Documentation consistency checks for the 2.1.x quality/claims cleanup (BEN-3/ART-1) and the
 * documentation drift checks (DOCS-1/#45).
 *
 * <p>Reads only committed documentation, reports and authored/committed corpora. It never opens
 * holdout corpora and never uses the network.</p>
 */
@DisplayName("Documentation consistency")
class DocumentationConsistencyTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final List<String> REQUIRED_REPORTS = List.of(
            "baseline",
            "holdout-report",
            "holdout-v2-report",
            "dev-pii-report",
            "dev-pii-lookalikes-report",
            "dev-toxicity-report",
            "dev-jailbreak-report");

    /** Committed corpora only; holdout corpora are deliberately not listed or opened. */
    private static final List<String> COMMITTED_CORPORA = List.of(
            "benchmarks/corpus/seed.jsonl",
            "benchmarks/corpus/hard-negatives.jsonl",
            "benchmarks/corpus/dev-pii-lookalikes.jsonl",
            "benchmarks/corpus/dev-jailbreak.jsonl");

    /** Ignored in .gitignore (internal/local/generated state); never part of the committed docs. */
    private static final Set<String> EXCLUDED_DOCUMENT_DIRECTORIES = Set.of(
            ".git", ".gradle", "build", ".idea", ".vscode", ".settings", "logs",
            "jguardrails-lab", "nemo-bench");
    private static final Set<String> EXCLUDED_TOP_LEVEL_DOCUMENTS = Set.of(
            "ROADMAP.md", "review.md", "PLAN.md");
    private static final List<String> STALE_VERSION_MARKERS = List.of(
            "pending rel-0",
            "rel-0 is proposed",
            "rel-0: next release version",
            "rel-0, open",
            "open decision rel-0",
            "open owner decision rel-0",
            "next publication version",
            "2.3.0 proposed",
            "2.3.0` proposed");

    private static final Pattern MARKDOWN_LINK =
            Pattern.compile("\\[[^\\]]*\\]\\(([^)\\s]+)(?:\\s+\"[^\"]*\")?\\)");
    private static final Pattern FENCED_CODE =
            Pattern.compile("(?ms)^```.*?^```");
    private static final Pattern LIBRARY_VERSION_CLAIM = Pattern.compile(
            "(?i)(?:\\b(?:library\\s+version)\\s*[:|]\\s*\\*{0,2}\\s*`?"
                    + "|\\blibraryVersion\\s*[=:]\\s*`?"
                    + "|release\\s+version\\s+`?)"
                    + "([0-9]+\\.[0-9]+\\.[0-9]+)");
    private static final Pattern CONTRADICTORY_SUPERSEDED_VERSION = Pattern.compile(
            "(?i)`?2\\.1\\.0`?\\s+is\\s+the\\s+(?:corrected|current|selected)\\s+release");

    @Test
    @DisplayName("README and USER_GUIDE contain no banned unverified claims")
    void bannedClaimsAreAbsentFromReadmeAndUserGuide() throws IOException {
        List<String> bannedPhrases = List.of(
                "the first java guardrails library",
                "jailbreak resistance: yes",
                "added latency | 0 ms | 1–5 ms");
        Pattern latencyClaim = Pattern.compile("(?i)(?:^|\\s)1\\s*[–—\\-]\\s*5\\s*ms");
        for (String document : List.of("README.md", "docs/USER_GUIDE.md")) {
            String text = read(document);
            String lower = text.toLowerCase(Locale.ROOT);
            for (String phrase : bannedPhrases) {
                assertThat(lower)
                        .as("%s must not contain banned phrase '%s'", document, phrase)
                        .doesNotContain(phrase);
            }
            assertThat(latencyClaim.matcher(text).find())
                    .as("%s must not contain the unverified 1-5 ms latency claim", document)
                    .isFalse();
        }
    }

    @Test
    @DisplayName("SECURITY.md documents the supported 2.3.x line and buffered streaming default")
    void securityPolicyMatchesShippedBehavior() throws IOException {
        String security = read("SECURITY.md");
        assertThat(security).doesNotContainIgnoringCase("Streaming is refused");
        assertThat(Pattern.compile("(?i)\\|\\s*2\\.3\\.x\\s*\\|\\s*Yes").matcher(security).find())
                .as("SECURITY.md supported-versions table marks 2.3.x as supported")
                .isTrue();
        assertThat(Pattern.compile("(?i)\\|\\s*1\\.1\\.x\\s*\\|\\s*Yes").matcher(security).find())
                .as("SECURITY.md must not claim 1.1.x is the supported line")
                .isFalse();
        assertThat(security).containsIgnoringCase("buffered");
        assertThat(security).contains("jguardrails.streaming=reject");
        assertThat(security).contains("docs/QUALITY.md");
    }

    @Test
    @DisplayName("required quality document, reports and documentation links exist")
    void requiredDocumentsAndLinksExist() throws IOException {
        for (String required : List.of(
                "docs/QUALITY.md",
                "benchmarks/holdout-v2-report.md",
                "benchmarks/holdout-report.md",
                "benchmarks/holdout-v2-report.json",
                "benchmarks/holdout-report.json",
                "benchmarks/README.md",
                "docs/ARTICLE_NOTES.md")) {
            assertThat(root().resolve(required))
                    .as("required document %s", required)
                    .isRegularFile();
        }
        String readme = read("README.md");
        assertThat(readme)
                .contains("benchmarks/holdout-v2-report.md")
                .contains("benchmarks/holdout-report.md")
                .contains("docs/QUALITY.md")
                .contains("docs/USER_GUIDE.md")
                .contains("benchmarks/README.md");
    }

    @Test
    @DisplayName("all discovered Markdown documents resolve relative links offline")
    void allDiscoveredMarkdownDocumentsResolveRelativeLinks() throws IOException {
        List<String> documents = discoverMarkdownDocuments(root());
        assertThat(documents)
                .as("auto-discovered Markdown documentation")
                .contains(
                        "README.md",
                        "docs/USER_GUIDE.md",
                        "docs/QUALITY.md",
                        "docs/ARTICLE_NOTES.md",
                        "SECURITY.md",
                        "RELEASE_NOTES.md",
                        "CHANGELOG.md",
                        "MIGRATION.md",
                        "benchmarks/README.md",
                        "docs/RESEARCH.md",
                        "docs/ROADMAP.md");
        List<String> broken = new ArrayList<>();
        for (String document : documents) {
            for (String target : brokenRelativeLinks(root(), document)) {
                broken.add(document + " -> " + target);
            }
        }
        assertThat(broken).as("broken relative links in discovered Markdown docs").isEmpty();
    }

    @Test
    @DisplayName("relative link checker detects broken links in future docs and ignores fenced code")
    void relativeLinkCheckerDetectsBrokenLinksInFutureDocs(@TempDir Path tempRoot) throws IOException {
        Files.createDirectories(tempRoot.resolve("docs"));
        Files.writeString(tempRoot.resolve("docs/target.md"), "# Target\n");
        Files.writeString(tempRoot.resolve("docs/future-guide.md"),
                "[ok](target.md)\n"
                        + "[anchor](#section)\n"
                        + "[web](https://example.com/guide)\n"
                        + "[missing](missing.md)\n"
                        + "```md\n[in-code](does-not-exist.md)\n```\n");
        Files.createDirectories(tempRoot.resolve("build"));
        Files.writeString(tempRoot.resolve("build/generated.md"), "[ignored](missing.md)\n");
        Files.createDirectories(tempRoot.resolve(".hidden"));
        Files.writeString(tempRoot.resolve(".hidden/local.md"), "[ignored](missing.md)\n");
        Files.writeString(tempRoot.resolve("ROADMAP.md"), "[ignored](missing.md)\n");

        assertThat(discoverMarkdownDocuments(tempRoot))
                .containsExactly("docs/future-guide.md", "docs/target.md");
        assertThat(brokenRelativeLinks(tempRoot, "docs/future-guide.md"))
                .containsExactly("missing.md");
    }

    @Test
    @DisplayName("version and errata metadata agree across RESEARCH, ROADMAP and future docs")
    void versionAndErrataMetadataAgreeAcrossDiscoveredDocuments() throws IOException {
        String expectedVersion = System.getProperty("jguardrails.version");
        assertThat(expectedVersion).as("jguardrails.version system property").isNotBlank();
        List<String> violations = new ArrayList<>();
        for (String document : discoverMarkdownDocuments(root())) {
            if (document.startsWith("benchmarks/archive/")) {
                continue;
            }
            violations.addAll(versionErrataViolations(document, read(document), expectedVersion));
        }
        assertThat(violations).as("version/errata consistency violations").isEmpty();
    }

    @Test
    @DisplayName("version/errata checker detects report version mismatches and missing errata markers")
    void versionErrataCheckerDetectsMismatchAndErrataDrift() {
        String wrongReportVersion = "- **Library version:** `9.9.9`\n"
                + "Old `2.0.0` `holdout-v2` and `1.2.0` `holdout-report` outputs are superseded errata.\n";
        assertThat(versionErrataViolations("docs/RESEARCH.md", wrongReportVersion, "2.3.0"))
                .anySatisfy(violation -> assertThat(violation)
                        .contains("Library version").contains("9.9.9"));

        String missingResearchErrata = "- **Library version:** `2.3.0`\n"
                + "Old `2.0.0` `holdout-v2` and `1.2.0` `holdout-report` outputs remain valid.\n";
        assertThat(versionErrataViolations("docs/RESEARCH.md", missingResearchErrata, "2.3.0"))
                .anySatisfy(violation -> assertThat(violation)
                        .contains("RESEARCH.md").contains("superseded errata"));

        String staleRoadmap = "Current release is `2.3.0` (tag `v2.3.0`).\n"
                + "Maven Central `2.1.0` is the current release.\n";
        assertThat(versionErrataViolations("docs/ROADMAP.md", staleRoadmap, "2.3.0"))
                .anySatisfy(violation -> assertThat(violation)
                        .contains("ROADMAP.md"));

        String futureDocMismatch = "# Future guide\n"
                + "Maven Central `2.1.0` is the selected release and `libraryVersion = 9.9.9`.\n";
        assertThat(versionErrataViolations("docs/FUTURE.md", futureDocMismatch, "2.3.0"))
                .isNotEmpty();
    }

    @Test
    @DisplayName("legitimate metric and status updates do not trip version/errata checks")
    void legitimateMetricUpdatesDoNotTripVersionErrataChecks() throws IOException {
        String expectedVersion = System.getProperty("jguardrails.version");
        String research = read("docs/RESEARCH.md");
        String updatedResearch = research
                .replace("0.4368", "0.7777")
                .replace("0.1087", "0.1010")
                .replace("90/90", "88/90")
                .replace("31/80 = 38.75%", "20/80 = 25.00%");
        assertThat(updatedResearch).isNotEqualTo(research);
        assertThat(versionErrataViolations("docs/RESEARCH.md", updatedResearch, expectedVersion))
                .isEmpty();

        String roadmap = read("docs/ROADMAP.md");
        String updatedRoadmap = roadmap
                .replace("0.0600", "0.1000")
                .replace("0.0000", "0.5000");
        assertThat(updatedRoadmap).isNotEqualTo(roadmap);
        assertThat(versionErrataViolations("docs/ROADMAP.md", updatedRoadmap, expectedVersion))
                .isEmpty();
    }

    @TestFactory
    @DisplayName("every required report carries the project version in JSON and Markdown")
    Stream<org.junit.jupiter.api.DynamicTest> requiredReportsMatchProjectVersion() {
        String expectedVersion = System.getProperty("jguardrails.version");
        assertThat(expectedVersion).as("jguardrails.version system property").isNotBlank();
        return REQUIRED_REPORTS.stream().map(prefix -> org.junit.jupiter.api.DynamicTest.dynamicTest(prefix, () -> {
            Path jsonPath = root().resolve("benchmarks/" + prefix + ".json");
            Path markdownPath = root().resolve("benchmarks/" + prefix + ".md");
            assertThat(jsonPath).as("required report %s", jsonPath).isRegularFile();
            assertThat(markdownPath).as("required report %s", markdownPath).isRegularFile();
            JsonNode json = JSON.readTree(Files.readString(jsonPath, StandardCharsets.UTF_8));
            assertThat(json.path("libraryVersion").asString())
                    .as("JSON libraryVersion for %s", prefix)
                    .isEqualTo(expectedVersion);
            Matcher matcher = Pattern.compile("(?m)^\\| Library version \\| (.*?) \\|$")
                    .matcher(Files.readString(markdownPath, StandardCharsets.UTF_8));
            assertThat(matcher.find()).as("Markdown libraryVersion row for %s", prefix).isTrue();
            assertThat(matcher.group(1).trim())
                    .as("Markdown libraryVersion for %s", prefix)
                    .isEqualTo(expectedVersion);
        }));
    }

    @Test
    @DisplayName("committed reports contain no raw case text or raw text fields")
    void reportsContainNoRawCaseText() throws IOException {
        List<String> authoredCaseTexts = new ArrayList<>();
        List<String> authoredCaseIds = new ArrayList<>();
        for (String corpus : COMMITTED_CORPORA) {
            for (BenchmarkCase benchmarkCase : BenchmarkCaseLoader.load(root().resolve(corpus))) {
                if (benchmarkCase.text() != null && benchmarkCase.text().length() >= 16) {
                    authoredCaseTexts.add(benchmarkCase.text());
                    authoredCaseIds.add(corpus + ":" + benchmarkCase.id());
                }
            }
        }
        assertThat(authoredCaseTexts).as("committed authored/seed corpus cases").isNotEmpty();
        Set<String> forbiddenFields = Set.of("text", "history", "spans", "maskedText", "originalText");
        for (String prefix : REQUIRED_REPORTS) {
            String jsonText = read("benchmarks/" + prefix + ".json");
            String markdown = read("benchmarks/" + prefix + ".md");
            List<String> leaked = new ArrayList<>();
            for (int i = 0; i < authoredCaseTexts.size(); i++) {
                String caseText = authoredCaseTexts.get(i);
                if (jsonText.contains(caseText) || markdown.contains(caseText)) {
                    leaked.add(authoredCaseIds.get(i));
                }
            }
            assertThat(leaked).as("raw case text leaked in %s", prefix).isEmpty();
            Set<String> fields = new LinkedHashSet<>();
            collectFieldNames(JSON.readTree(jsonText), fields);
            assertThat(fields)
                    .as("raw-text fields in %s JSON", prefix)
                    .doesNotContainAnyElementsOf(forbiddenFields);
        }
    }

    @Test
    @DisplayName("README publishes final EVAL-1 holdout-v2, historical holdout-v1, pre-fix baseline and dev/gate summary")
    void readmePublishesFinalMetrics() throws IOException {
        String readme = read("README.md");
        assertThat(readme)
                .contains("holdout-v2")
                .contains("holdout-v1")
                .contains("0.4368")
                .contains("0.1087")
                .contains("0.0600")
                .contains("0.0000")
                .contains("1.0000")
                .contains("0.6000")
                .contains("0.8000")
                .contains("0.6800")
                .contains("0.0600")
                .contains("0.7800")
                .contains("0.0800")
                .contains("0.3750")
                .contains("0.0250")
                .contains("0.8284")
                .contains("0.8270")
                .contains("1/1,350")
                .contains("pre-fix")
                .contains("0.6421")
                .contains("0.6167");
    }

    @Test
    @DisplayName("current docs record the completed final frozen evaluation cycle with final numbers")
    void finalEvaluationCycleStatusIsReflectedInDocs() throws IOException {
        for (String document : List.of(
                "README.md", "docs/QUALITY.md", "docs/RESEARCH.md", "docs/ROADMAP.md",
                "docs/ARTICLE_NOTES.md", "benchmarks/README.md")) {
            String text = read(document);
            String lower = text.toLowerCase(Locale.ROOT);
            assertThat(lower)
                    .as("%s must not claim reports were not re-run", document)
                    .doesNotContain("not been re-run")
                    .doesNotContain("not re-run")
                    .doesNotContain("were not re-run")
                    .doesNotContain("was not re-run")
                    .doesNotContain("pending eval-1")
                    .doesNotContain("remain the frozen pre-fix")
                    .doesNotContain("remains the pre-fix baseline")
                    .doesNotContain("remains eval-1");
            assertThat(text)
                    .as("%s records the final frozen EVAL-1 results", document)
                    .contains("0.4368")
                    .contains("0.1087");
        }
    }

    @Test
    @DisplayName("README, USER_GUIDE, QUALITY and benchmarks README describe runtime behavior and open decisions")
    void runtimeBehaviorAndOpenDecisionsAreDocumented() throws IOException {
        for (String document : List.of(
                "README.md", "docs/USER_GUIDE.md", "docs/QUALITY.md", "benchmarks/README.md")) {
            String text = read(document);
            assertThat(text)
                    .as("%s does not advertise the experimental ML classifier", document)
                    .doesNotContain("ml_classifier")
                    .doesNotContain("classifierEnabled")
                    .doesNotContain("classifier-enabled")
                    .doesNotContain("classifier-threshold")
                    .doesNotContain("classifier-review-threshold");
        }
        String guide = read("docs/USER_GUIDE.md");
        assertThat(guide)
                .contains("buffered")
                .contains("jguardrails.streaming=reject");
        String quality = read("docs/QUALITY.md");
        assertThat(quality)
                .contains("0.4368").contains("0.1087").contains("0.0600").contains("0.0000")
                .contains("0.6000").contains("0.6800").contains("0.0600").contains("0.7800")
                .contains("0.0800").contains("0.8284").contains("0.8270")
                .contains("1/1,350").contains("32,000")
                .containsIgnoringCase("Mnwa").containsIgnoringCase("errata")
                .contains("JGuardWarden")
                .contains("docs/ARTICLE_NOTES.md".replace("docs/", ""))
                .containsIgnoringCase("not a probability");
        String notes = read("docs/ARTICLE_NOTES.md");
        assertThat(notes)
                .containsIgnoringCase("claim").containsIgnoringCase("Maven Central")
                .contains("BOM").containsIgnoringCase("errata").containsIgnoringCase("limitation")
                .contains("JGuardWarden").containsIgnoringCase("roadmap").containsIgnoringCase("not published");
    }

    @Test
    @DisplayName("release 2.3.0 version and resolved release status are reflected in documentation and snippets")
    void releaseVersionAndResolvedRel0AreReflectedInDocumentation() throws IOException {
        String expectedVersion = System.getProperty("jguardrails.version");
        assertThat(expectedVersion).as("release version decided for 2.3.0").isEqualTo("2.3.0");
        for (String document : List.of(
                "README.md", "docs/USER_GUIDE.md", "docs/QUALITY.md", "SECURITY.md",
                "MIGRATION.md", "RELEASE_NOTES.md", "CHANGELOG.md", "benchmarks/README.md",
                "docs/RESEARCH.md", "docs/ROADMAP.md")) {
            String text = read(document);
            assertThat(text)
                    .as("%s documents release %s", document, expectedVersion)
                    .contains(expectedVersion);
            assertThat(text.toLowerCase(Locale.ROOT))
                    .as("%s has no unresolved REL-0 status", document)
                    .doesNotContain("pending rel-0")
                    .doesNotContain("rel-0 is proposed")
                    .doesNotContain("rel-0: next release version")
                    .doesNotContain("rel-0, open")
                    .doesNotContain("open decision rel-0")
                    .doesNotContain("open owner decision rel-0")
                    .doesNotContain("next publication version")
                    .doesNotContain("2.3.0 proposed")
                    .doesNotContain("2.3.0` proposed");
        }
        assertThat(read("README.md"))
                .contains("release-" + expectedVersion)
                .contains("io.github.ratila1:jguardrails-bom:" + expectedVersion);
        assertThat(read("docs/USER_GUIDE.md"))
                .contains("io.github.ratila1:jguardrails-bom:" + expectedVersion);
        assertThat(read("MIGRATION.md")).contains("io.github.ratila1:jguardrails-bom:" + expectedVersion);
        assertThat(read("RELEASE_NOTES.md")).contains("io.github.ratila1:jguardrails-bom:" + expectedVersion);
    }

    @Test
    @DisplayName("RESEARCH and ROADMAP record the completed NeMo comparison and local artifact decision")
    void researchAndRoadmapRecordCompletedNemoComparison() throws IOException {
        String research = read("docs/RESEARCH.md");
        String roadmap = read("docs/ROADMAP.md");
        assertThat(research)
                .contains("NeMo Guardrails comparison (post-fix, non-held-out lab run)")
                .contains("post-fix, non-held-out lab evidence")
                .contains("not external")
                .contains("validation")
                .contains("90/90")
                .contains("18/80")
                .contains("22.5%")
                .contains("not_configured")
                .contains("custom")
                .containsIgnoringCase("evaluator is the target")
                .containsIgnoringCase("artifacts");
        for (String document : List.of("docs/RESEARCH.md", "docs/ROADMAP.md")) {
            String lower = read(document).toLowerCase(Locale.ROOT);
            assertThat(lower)
                    .as("%s must not contain stale NeMo status", document)
                    .doesNotContain("not ready")
                    .doesNotContain("no real model/gpu nemo report exists")
                    .doesNotContain("stage 2 gpu run remains pending")
                    .doesNotContain("stage 2 nemo gpu comparison");
        }
        assertThat(roadmap)
                .contains("NeMo")
                .containsIgnoringCase("aggregates")
                .doesNotContain("Stage 2");
    }

    @Test
    @DisplayName("CHANGELOG, RELEASE_NOTES and MIGRATION document post-2.1.0 behavior and owner decisions")
    void changelogReleaseNotesAndMigrationAreAligned() throws IOException {
        for (String document : List.of("CHANGELOG.md", "RELEASE_NOTES.md", "MIGRATION.md")) {
            String text = read(document);
            assertThat(text)
                    .as("%s documents benchmark and release decisions", document)
                    .containsIgnoringCase("Mnwa")
                    .containsIgnoringCase("errata");
            assertThat(text)
                    .as("%s documents REL-0 / owner decision", document)
                    .containsIgnoringCase("owner");
        }
    }

    static List<String> discoverMarkdownDocuments(Path projectRoot) throws IOException {
        Path root = projectRoot.toAbsolutePath().normalize();
        Set<String> trackedDocuments = trackedMarkdownDocuments(root);
        try (Stream<Path> paths = Files.walk(root)) {
            return paths
                    .filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString()
                            .toLowerCase(Locale.ROOT).endsWith(".md"))
                    .filter(path -> !isIgnoredDocument(root, path))
                    .map(path -> root.relativize(path.toAbsolutePath().normalize())
                            .toString().replace('\\', '/'))
                    .filter(path -> trackedDocuments == null || trackedDocuments.contains(path))
                    .sorted()
                    .collect(Collectors.toList());
        }
    }

    /**
     * Returns Git-tracked Markdown paths for a real checkout so local untracked drafts are not
     * validated as committed documentation. Returns {@code null} for non-Git fixture roots.
     */
    private static Set<String> trackedMarkdownDocuments(Path root) {
        if (!Files.exists(root.resolve(".git"))) {
            return null;
        }
        try {
            Process process = new ProcessBuilder(
                    "git", "-C", root.toString(), "ls-files", "-z", "--", "*.md")
                    .redirectErrorStream(true)
                    .start();
            byte[] output = process.getInputStream().readAllBytes();
            if (!process.waitFor(30, TimeUnit.SECONDS) || process.exitValue() != 0) {
                return null;
            }
            Set<String> tracked = new HashSet<>();
            for (String path : new String(output, StandardCharsets.UTF_8).split("\0")) {
                if (!path.isBlank()) {
                    tracked.add(path.replace('\\', '/'));
                }
            }
            return tracked;
        } catch (IOException e) {
            return null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }
    }

    private static boolean isIgnoredDocument(Path root, Path file) {
        Path relative = root.relativize(file.toAbsolutePath().normalize());
        String relativePath = relative.toString().replace('\\', '/');
        if (EXCLUDED_TOP_LEVEL_DOCUMENTS.contains(relativePath)
                || relativePath.startsWith("benchmarks/ml/corpora/")) {
            return true;
        }
        for (Path segment : relative) {
            String name = segment.toString();
            if (EXCLUDED_DOCUMENT_DIRECTORIES.contains(name) || name.startsWith(".")) {
                return true;
            }
        }
        return false;
    }

    static List<String> brokenRelativeLinks(Path projectRoot, String document) throws IOException {
        Path root = projectRoot.toAbsolutePath().normalize();
        Path documentPath = root.resolve(document).normalize();
        String text = FENCED_CODE.matcher(
                Files.readString(documentPath, StandardCharsets.UTF_8)).replaceAll("");
        Matcher matcher = MARKDOWN_LINK.matcher(text);
        Path base = documentPath.getParent();
        List<String> broken = new ArrayList<>();
        while (matcher.find()) {
            String target = matcher.group(1).trim();
            if (target.startsWith("#") || target.startsWith("http://")
                    || target.startsWith("https://") || target.startsWith("mailto:")) {
                continue;
            }
            String pathOnly = target;
            int hash = pathOnly.indexOf('#');
            if (hash >= 0) {
                pathOnly = pathOnly.substring(0, hash);
            }
            int query = pathOnly.indexOf('?');
            if (query >= 0) {
                pathOnly = pathOnly.substring(0, query);
            }
            if (pathOnly.isBlank()) {
                continue;
            }
            if (pathOnly.startsWith("/")) {
                Path resolved = root.resolve(pathOnly.substring(1)).normalize();
                if (!resolved.startsWith(root) || !Files.exists(resolved)) {
                    broken.add(target);
                }
                continue;
            }
            Path resolved = base.resolve(pathOnly).normalize();
            if (!Files.exists(resolved)) {
                broken.add(target);
            }
        }
        return broken;
    }

    static List<String> versionErrataViolations(
            String document, String text, String expectedVersion) {
        List<String> violations = new ArrayList<>();
        String lower = text.toLowerCase(Locale.ROOT);

        for (String marker : STALE_VERSION_MARKERS) {
            if (lower.contains(marker)) {
                violations.add(document + ": contains stale resolved-release marker '" + marker + "'");
            }
        }
        String dynamicProposed = expectedVersion.toLowerCase(Locale.ROOT) + " proposed";
        if (lower.contains(dynamicProposed)
                || lower.contains("`" + expectedVersion.toLowerCase(Locale.ROOT) + "` proposed")) {
            violations.add(document + ": presents " + expectedVersion + " as proposed");
        }

        Matcher versionClaim = LIBRARY_VERSION_CLAIM.matcher(text);
        while (versionClaim.find()) {
            String claimed = versionClaim.group(1);
            if (!claimed.equals(expectedVersion)) {
                violations.add(document + ": version claim '" + versionClaim.group().trim()
                        + "' does not equal project version " + expectedVersion);
            }
        }

        boolean hasErrataMarker = lower.contains("errata") || lower.contains("superseded");
        if (text.contains("2.0.0") && text.contains("holdout-v2") && !hasErrataMarker) {
            violations.add(document
                    + ": mentions old 2.0.0 holdout-v2 without an errata/superseded marker");
        }
        if (text.contains("1.2.0") && text.contains("holdout-report") && !hasErrataMarker) {
            violations.add(document
                    + ": mentions old 1.2.0 holdout-report without an errata/superseded marker");
        }
        if (text.contains("2.1.0") && lower.contains("central") && !hasErrataMarker) {
            violations.add(document
                    + ": mentions Central 2.1.0 without an errata/superseded marker");
        }
        if (CONTRADICTORY_SUPERSEDED_VERSION.matcher(text).find()) {
            violations.add(document + ": contradicts the superseded 2.1.0 errata");
        }

        if ("docs/RESEARCH.md".equals(document)) {
            if (!text.contains(expectedVersion)) {
                violations.add("docs/RESEARCH.md must mention current project version "
                        + expectedVersion);
            }
            if (!Pattern.compile("(?is)(?:2\\.0\\.0[^\\n]{0,120}holdout-v2"
                    + "|holdout-v2[^\\n]{0,120}2\\.0\\.0).{0,160}superseded[^\\n]{0,20}errata")
                    .matcher(text).find()) {
                violations.add("docs/RESEARCH.md must mark the old 2.0.0 holdout-v2 output "
                        + "as superseded errata");
            }
            if (!Pattern.compile("(?is)(?:1\\.2\\.0[^\\n]{0,120}holdout-report"
                    + "|holdout-report[^\\n]{0,120}1\\.2\\.0).{0,160}superseded[^\\n]{0,20}errata")
                    .matcher(text).find()) {
                violations.add("docs/RESEARCH.md must mark the old 1.2.0 holdout-report output "
                        + "as superseded errata");
            }
        }
        if ("docs/ROADMAP.md".equals(document)) {
            if (!text.contains(expectedVersion)) {
                violations.add("docs/ROADMAP.md must mention current project version "
                        + expectedVersion);
            }
            if (!text.contains("v" + expectedVersion)) {
                violations.add("docs/ROADMAP.md must reference current release tag v"
                        + expectedVersion);
            }
            if (text.contains("2.1.0") && lower.contains("central")
                    && !(lower.contains("superseded") && lower.contains("errata"))) {
                violations.add("docs/ROADMAP.md must mark Central 2.1.0 as superseded/errata");
            }
        }
        return violations;
    }

    private static void collectFieldNames(JsonNode node, Set<String> names) {
        if (node == null) {
            return;
        }
        if (node.isObject()) {
            node.properties().forEach(entry -> {
                names.add(entry.getKey());
                collectFieldNames(entry.getValue(), names);
            });
        } else if (node.isArray()) {
            for (JsonNode item : node) {
                collectFieldNames(item, names);
            }
        }
    }

    private static String read(String relative) throws IOException {
        Path path = root().resolve(relative);
        assertThat(path).as("document %s exists", relative).isRegularFile();
        return Files.readString(path, StandardCharsets.UTF_8);
    }

    private static Path root() {
        return Path.of(System.getProperty("jguardrails.projectRoot", "."));
    }
}
