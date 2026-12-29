package io.jguardrails.benchmarks;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Documentation consistency checks for the 2.1.x quality/claims cleanup (BEN-3/ART-1).
 *
 * <p>Reads only committed documentation, reports and authored/committed corpora. It never opens
 * holdout corpora.</p>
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

    private static final List<String> DOCUMENTS_WITH_LINKS = List.of(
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

    private static final Pattern MARKDOWN_LINK =
            Pattern.compile("\\[[^\\]]*\\]\\(([^)\\s]+)(?:\\s+\"[^\"]*\")?\\)");
    private static final Pattern FENCED_CODE =
            Pattern.compile("(?ms)^```.*?^```");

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
    @DisplayName("SECURITY.md documents the supported 2.1.x line and buffered streaming default")
    void securityPolicyMatchesShippedBehavior() throws IOException {
        String security = read("SECURITY.md");
        assertThat(security).doesNotContainIgnoringCase("Streaming is refused");
        assertThat(Pattern.compile("(?i)\\|\\s*2\\.1\\.x\\s*\\|\\s*Yes").matcher(security).find())
                .as("SECURITY.md supported-versions table marks 2.1.x as supported")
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
        for (String document : DOCUMENTS_WITH_LINKS) {
            assertRelativeLinksResolve(document);
        }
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
    @DisplayName("README publishes holdout-v2, historical holdout-v1 and dev/gate summary")
    void readmePublishesFinalMetrics() throws IOException {
        String readme = read("README.md");
        assertThat(readme)
                .contains("holdout-v2")
                .contains("holdout-v1")
                .contains("0.6421")
                .contains("0.1609")
                .contains("0.9000")
                .contains("0.2600")
                .contains("0.2923")
                .contains("0.0500")
                .contains("1.0000")
                .contains("0.6000")
                .contains("0.8000")
                .contains("0.6800")
                .contains("0.0600")
                .contains("0.7400")
                .contains("0.0400")
                .contains("0.6167")
                .contains("0.1917")
                .contains("0.8284")
                .contains("0.7360")
                .contains("3/1,350");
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
                .contains("0.6421").contains("0.1609").contains("0.2923").contains("0.2600")
                .contains("0.6000").contains("0.6800").contains("0.0600").contains("0.7400")
                .contains("0.0400").contains("0.0000").contains("0.8284").contains("0.7360")
                .contains("3/1,350").contains("32,000")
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
    @DisplayName("release 2.1.2 version and resolved REL-0 are reflected in documentation and snippets")
    void releaseVersionAndResolvedRel0AreReflectedInDocumentation() throws IOException {
        String expectedVersion = System.getProperty("jguardrails.version");
        assertThat(expectedVersion).as("release version decided in REL-0").isEqualTo("2.1.2");
        for (String document : List.of(
                "README.md", "docs/USER_GUIDE.md", "docs/QUALITY.md", "SECURITY.md",
                "MIGRATION.md", "RELEASE_NOTES.md", "CHANGELOG.md", "benchmarks/README.md")) {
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
                    .doesNotContain("2.1.2 proposed")
                    .doesNotContain("2.1.2` proposed");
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

    private static void assertRelativeLinksResolve(String document) throws IOException {
        String text = FENCED_CODE.matcher(read(document)).replaceAll("");
        Matcher matcher = MARKDOWN_LINK.matcher(text);
        Path base = root().resolve(document).getParent();
        List<String> broken = new ArrayList<>();
        while (matcher.find()) {
            String target = matcher.group(1).trim();
            if (target.startsWith("#") || target.startsWith("http://") || target.startsWith("https://")
                    || target.startsWith("mailto:")) {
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
                if (!root().resolve(pathOnly.substring(1)).toAbsolutePath().normalize()
                        .startsWith(root().toAbsolutePath().normalize())
                        || !Files.exists(root().resolve(pathOnly.substring(1)))) {
                    broken.add(target);
                }
                continue;
            }
            Path resolved = base.resolve(pathOnly).normalize();
            if (!Files.exists(resolved)) {
                broken.add(target);
            }
        }
        assertThat(broken).as("broken relative links in %s", document).isEmpty();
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
