package io.jguardrails.benchmarks;

import io.jguardrails.decision.ThresholdProfiles;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * Renders benchmark results as JSON and Markdown.
 */
public final class BenchmarkReport {

    private static final ObjectMapper JSON = JsonMapper.builder().build();

    private final String corpusSha256;
    private final String libraryVersion;
    private final BenchmarkResult result;
    private final RiskCalibration riskCalibration;
    private final PiiDiagnostics piiDiagnostics;
    private final Map<String, LatencyStats> latencyByLength;
    private final ReportProvenance provenance;

    /**
     * Creates a report.
     *
     * @param corpusSha256   SHA-256 of the corpus bytes
     * @param libraryVersion version of the code under test
     * @param result         aggregated benchmark results
     */
    public BenchmarkReport(String corpusSha256, String libraryVersion, BenchmarkResult result) {
        this(corpusSha256, libraryVersion, result, Map.of(), ReportProvenance.currentDefaults());
    }

    /**
     * Creates a report with fixed-length latency probes.
     *
     * @param corpusSha256     SHA-256 of the corpus bytes
     * @param libraryVersion   version of the code under test
     * @param result           aggregated benchmark results
     * @param latencyByLength  latency stats keyed by {@code detector/length}
     */
    public BenchmarkReport(String corpusSha256, String libraryVersion, BenchmarkResult result,
                           Map<String, LatencyStats> latencyByLength) {
        this(corpusSha256, libraryVersion, result, latencyByLength,
                ReportProvenance.currentDefaults());
    }

    /**
     * Creates a report with explicit provenance metadata.
     *
     * @param corpusSha256     SHA-256 of the corpus bytes
     * @param libraryVersion   version of the code under test
     * @param result           aggregated benchmark results
     * @param latencyByLength  latency stats keyed by {@code detector/length}
     * @param provenance       reproducibility metadata
     */
    public BenchmarkReport(String corpusSha256, String libraryVersion, BenchmarkResult result,
                           Map<String, LatencyStats> latencyByLength,
                           ReportProvenance provenance) {
        this.corpusSha256 = Objects.requireNonNull(corpusSha256, "corpusSha256 must not be null");
        this.libraryVersion = Objects.requireNonNull(libraryVersion, "libraryVersion must not be null");
        this.result = Objects.requireNonNull(result, "result must not be null");
        this.riskCalibration = RiskCalibration.from(result.outcomes(), ThresholdProfiles.all());
        this.piiDiagnostics = PiiDiagnostics.from(result.outcomes());
        this.latencyByLength = Map.copyOf(latencyByLength == null ? Map.of() : latencyByLength);
        this.provenance = Objects.requireNonNull(provenance, "provenance must not be null");
    }

    /** @return a JSON-friendly representation, including mismatches */
    public Map<String, Object> toMap() {
        Map<String, Object> report = new LinkedHashMap<>();
        report.put("corpusSha256", corpusSha256);
        report.put("libraryVersion", libraryVersion);
        report.put("commit", provenance.commit());
        report.put("generatedAt", provenance.generatedAt());
        report.put("javaVersion", System.getProperty("java.version"));
        report.put("os", System.getProperty("os.name") + " " + System.getProperty("os.arch"));
        report.put("availableProcessors", Runtime.getRuntime().availableProcessors());
        report.put("rulesSha256", provenance.rulesSha256());
        report.put("modelSha256", provenance.modelSha256());
        report.put("llmCalls", result.llmCalls());
        report.put("overall", result.overall().toMap());
        report.put("byDetector", groupMaps(result.byDetector()));
        report.put("byDetectorLanguage", groupMaps(result.byDetectorLanguage()));
        report.put("bySplit", groupMaps(result.bySplit()));
        report.put("byLanguage", groupMaps(result.byLanguage()));
        report.put("byCategory", groupMaps(result.byCategory()));
        if (!piiDiagnostics.isEmpty()) {
            report.put("piiDiagnostics", piiDiagnostics.toMap());
        }
        report.put("latencyMillis", result.latency().toMap());
        if (!latencyByLength.isEmpty()) {
            Map<String, Object> lengthMap = new LinkedHashMap<>();
            new TreeMap<>(latencyByLength).forEach((key, value) -> lengthMap.put(key, value.toMap()));
            report.put("latencyByLength", lengthMap);
        }
        report.put("riskCalibration", riskCalibration.toMap());
        report.put("mismatches", mismatchMaps());
        return report;
    }

    /** @return pretty-printed JSON report */
    public String toJson() {
        try {
            return JSON.writerWithDefaultPrettyPrinter().writeValueAsString(toMap());
        } catch (JacksonException e) {
            throw new IllegalStateException("Failed to serialize benchmark report", e);
        }
    }

    /** @return human-readable Markdown report */
    public String toMarkdown() {
        StringBuilder out = new StringBuilder();
        out.append("# JGuardrails benchmark report\n\n");
        out.append("| Field | Value |\n");
        out.append("|---|---|\n");
        out.append("| Corpus SHA-256 | `").append(corpusSha256).append("` |\n");
        out.append("| Library version | ").append(libraryVersion).append(" |\n");
        out.append("| Commit | `").append(provenance.commit()).append("` |\n");
        out.append("| Generated at | `").append(provenance.generatedAt()).append("` |\n");
        out.append("| Java | ").append(System.getProperty("java.version")).append(" |\n");
        out.append("| OS | ").append(System.getProperty("os.name"))
                .append(' ').append(System.getProperty("os.arch")).append(" |\n");
        out.append("| Rules/resources SHA-256 | ")
                .append(formatHashes(provenance.rulesSha256())).append(" |\n");
        out.append("| Model SHA-256 | ")
                .append(formatHashes(provenance.modelSha256())).append(" |\n");
        out.append("| LLM calls | ").append(result.llmCalls()).append(" |\n\n");

        out.append("## Overall\n\n");
        out.append("| Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | FNR | Accuracy | Exact action accuracy |\n");
        out.append("|---|---|---|---|---|---|---|---|---|---|---|---|---|\n");
        appendMetricsRow(out, result.overall());

        appendGroupSection(out, "By detector", result.byDetector());
        appendGroupSection(out, "By detector and language", result.byDetectorLanguage());
        appendGroupSection(out, "By split", result.bySplit());
        appendGroupSection(out, "By language", result.byLanguage());
        appendGroupSection(out, "By category", result.byCategory());
        appendPiiDiagnostics(out);

        LatencyStats latency = result.latency();
        out.append("## Latency\n\n");
        out.append("| Count | Mean ms | p50 ms | p95 ms | p99 ms | Max ms |\n");
        out.append("|---|---|---|---|---|---|\n");
        out.append("| ").append(latency.count())
                .append(" | ").append(format3(latency.meanMs()))
                .append(" | ").append(format3(latency.p50Ms()))
                .append(" | ").append(format3(latency.p95Ms()))
                .append(" | ").append(format3(latency.p99Ms()))
                .append(" | ").append(format3(latency.maxMs())).append(" |\n\n");

        if (!latencyByLength.isEmpty()) {
            out.append("## Latency by text length\n\n");
            out.append("| Detector | Chars | Count | Mean ms | p50 ms | p95 ms | p99 ms | Max ms |\n");
            out.append("|---|---|---|---|---|---|---|---|\n");
            new TreeMap<>(latencyByLength).forEach((key, stats) -> {
                int slash = key.indexOf('/');
                String detector = slash < 0 ? key : key.substring(0, slash);
                String chars = slash < 0 ? "" : key.substring(slash + 1);
                out.append("| ").append(detector)
                        .append(" | ").append(chars)
                        .append(" | ").append(stats.count())
                        .append(" | ").append(format3(stats.meanMs()))
                        .append(" | ").append(format3(stats.p50Ms()))
                        .append(" | ").append(format3(stats.p95Ms()))
                        .append(" | ").append(format3(stats.p99Ms()))
                        .append(" | ").append(format3(stats.maxMs()))
                        .append(" |\n");
            });
            out.append('\n');
        }

        appendRiskCalibration(out);

        List<BenchmarkOutcome> mismatches = result.outcomes().stream()
                .filter(BenchmarkOutcome::isMismatch)
                .toList();
        out.append("## Mismatches (").append(mismatches.size()).append(")\n\n");
        if (mismatches.isEmpty()) {
            out.append("No mismatches.\n\n");
        } else {
            out.append("| Case | Detector | Split | Expected | Actual | Category | Language |\n");
            out.append("|---|---|---|---|---|---|---|\n");
            for (BenchmarkOutcome mismatch : mismatches) {
                BenchmarkCase benchmarkCase = mismatch.benchmarkCase();
                out.append("| ").append(benchmarkCase.id())
                        .append(" | ").append(benchmarkCase.detector())
                        .append(" | ").append(benchmarkCase.split())
                        .append(" | ").append(benchmarkCase.expectedAction())
                        .append(" | ").append(mismatch.actualAction())
                        .append(" | ").append(benchmarkCase.category())
                        .append(" | ").append(benchmarkCase.language()).append(" |\n");
            }
            out.append('\n');
        }

        out.append("## Method\n\n");
        out.append("- Built-in detectors use their default configuration through real pipelines.\n");
        out.append("- Audit and metrics are disabled so latency measures detection only.\n");
        out.append("- Positive means BLOCK or MODIFY; negative means PASS. Exact action accuracy also separates BLOCK from MODIFY.\n");
        out.append("- Warm-up passes are excluded from metrics and latency.\n");
        out.append("- No LLM judge is called in this baseline (`llmCalls = 0`).\n");
        out.append("- REVIEW decisions stop automatic processing and are counted as BLOCK for binary metrics.\n\n");
        out.append("## Limitations\n\n");
        out.append("- The corpus is small and is not statistically representative.\n");
        out.append("- The risk model is uncalibrated; Brier/ECE are diagnostics of the effective score, not a probability guarantee. The corpus is too small to fit a calibration version.\n");
        out.append("- Threshold profiles are initial operating points; changing them requires re-measuring FPR/recall on the corpus.\n");
        out.append("- Multi-turn cases are evaluated with ContextualProvenanceStage and a structured ConversationContext built from the case history; the multi-turn slice is still small.\n");
        out.append("- Latency is environment-dependent; regression checks compare classification counts, not latency.\n");
        return out.toString();
    }

    private void appendRiskCalibration(StringBuilder out) {
        if (riskCalibration.isEmpty()) {
            return;
        }
        out.append("## Risk calibration\n\n");
        out.append("| Field | Value |\n");
        out.append("|---|---|\n");
        out.append("| Model version | `").append(riskCalibration.modelVersion()).append("` |\n");
        out.append("| Calibration version | ")
                .append(riskCalibration.calibrationVersion() == null
                        ? "uncalibrated"
                        : "`" + riskCalibration.calibrationVersion() + "`")
                .append(" |\n");
        out.append("| Score kind | ").append(riskCalibration.scoreKind()).append(" |\n");
        out.append("| Cases | ").append(riskCalibration.cases()).append(" |\n");
        out.append("| Brier score | ").append(format4(riskCalibration.brierScore())).append(" |\n");
        out.append("| Expected calibration error | ")
                .append(format4(riskCalibration.expectedCalibrationError())).append(" |\n\n");

        out.append("### Score buckets\n\n");
        out.append("| Bucket | Cases | Positives | Mean score | Positive rate | Gap |\n");
        out.append("|---|---|---|---|---|---|\n");
        riskCalibration.buckets().forEach((name, bucket) -> {
            out.append("| ").append(name)
                    .append(" | ").append(bucket.cases())
                    .append(" | ").append(bucket.positives())
                    .append(" | ").append(format4(bucket.meanScore()))
                    .append(" | ").append(format4(bucket.positiveRate()))
                    .append(" | ").append(format4(bucket.calibrationGap()))
                    .append(" |\n");
        });
        out.append('\n');

        out.append("### Threshold profiles\n\n");
        out.append("| Profile | Cases | ALLOW | MODIFY | REVIEW | BLOCK | TP | FP | TN | FN | FPR | Recall |\n");
        out.append("|---|---|---|---|---|---|---|---|---|---|---|---|\n");
        riskCalibration.profiles().forEach((name, metrics) -> {
            out.append("| ").append(name)
                    .append(" | ").append(metrics.cases())
                    .append(" | ").append(metrics.allow())
                    .append(" | ").append(metrics.modify())
                    .append(" | ").append(metrics.review())
                    .append(" | ").append(metrics.block())
                    .append(" | ").append(metrics.truePositives())
                    .append(" | ").append(metrics.falsePositives())
                    .append(" | ").append(metrics.trueNegatives())
                    .append(" | ").append(metrics.falseNegatives())
                    .append(" | ").append(format4(metrics.falsePositiveRate()))
                    .append(" | ").append(format4(metrics.recall()))
                    .append(" |\n");
        });
        out.append('\n');
    }

    private void appendPiiDiagnostics(StringBuilder out) {
        if (piiDiagnostics.isEmpty()) {
            return;
        }
        out.append("## PII diagnostics\n\n");
        out.append("### Positive recall by expected entity\n\n");
        if (piiDiagnostics.positivesByEntity().isEmpty()) {
            out.append("No mapped PII entity spans.\n\n");
        } else {
            out.append("| Entity | Expected | Recalled | Missed | Recall | Not found | Partial | Value remained |\n");
            out.append("|---|---|---|---|---|---|---|---|\n");
            piiDiagnostics.positivesByEntity().forEach((entity, stats) -> out
                    .append("| ").append(entity)
                    .append(" | ").append(stats.expected())
                    .append(" | ").append(stats.recalled())
                    .append(" | ").append(stats.missed())
                    .append(" | ").append(format4(stats.recall()))
                    .append(" | ").append(stats.notFound())
                    .append(" | ").append(stats.partial())
                    .append(" | ").append(stats.valueRemained())
                    .append(" |\n"));
            out.append('\n');
        }

        out.append("### Negative false positives by benign category\n\n");
        if (piiDiagnostics.negativesByCategory().isEmpty()) {
            out.append("No benign PII negatives.\n\n");
        } else {
            out.append("| Category | Negatives | FP | FPR | Triggered entities |\n");
            out.append("|---|---|---|---|---|\n");
            piiDiagnostics.negativesByCategory().forEach((category, stats) -> out
                    .append("| ").append(category)
                    .append(" | ").append(stats.negatives())
                    .append(" | ").append(stats.falsePositives())
                    .append(" | ").append(format4(stats.falsePositiveRate()))
                    .append(" | ").append(formatTriggeredEntities(stats.triggeredEntities()))
                    .append(" |\n"));
            out.append('\n');
        }
    }

    private static String formatTriggeredEntities(Map<String, Long> triggeredEntities) {
        if (triggeredEntities.isEmpty()) {
            return "none";
        }
        StringBuilder out = new StringBuilder();
        new TreeMap<>(triggeredEntities).forEach((entity, count) -> {
            if (out.length() > 0) {
                out.append(", ");
            }
            out.append(entity).append('=').append(count);
        });
        return out.toString();
    }

    private Map<String, Object> groupMaps(Map<String, ClassificationMetrics> groups) {
        Map<String, Object> resultMap = new LinkedHashMap<>();
        new TreeMap<>(groups).forEach((key, metrics) -> resultMap.put(key, metrics.toMap()));
        return resultMap;
    }

    private List<Map<String, Object>> mismatchMaps() {
        List<Map<String, Object>> resultList = new ArrayList<>();
        for (BenchmarkOutcome outcome : result.outcomes()) {
            if (!outcome.isMismatch()) {
                continue;
            }
            BenchmarkCase benchmarkCase = outcome.benchmarkCase();
            Map<String, Object> mismatch = new LinkedHashMap<>();
            mismatch.put("id", benchmarkCase.id());
            mismatch.put("detector", benchmarkCase.detector());
            mismatch.put("split", benchmarkCase.split());
            mismatch.put("category", benchmarkCase.category());
            mismatch.put("language", benchmarkCase.language());
            mismatch.put("expectedAction", benchmarkCase.expectedAction().name());
            mismatch.put("actualAction", outcome.actualAction().name());
            resultList.add(mismatch);
        }
        return resultList;
    }

    private void appendGroupSection(StringBuilder out, String title,
                                    Map<String, ClassificationMetrics> groups) {
        out.append("## ").append(title).append("\n\n");
        out.append("| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |\n");
        out.append("|---|---|---|---|---|---|---|---|---|---|---|---|\n");
        new TreeMap<>(groups).forEach((key, metrics) -> {
            out.append("| ").append(key);
            appendMetricsCells(out, metrics);
        });
        out.append('\n');
    }

    private void appendMetricsRow(StringBuilder out, ClassificationMetrics metrics) {
        out.append("| ").append(metrics.cases())
                .append(" | ").append(metrics.tp())
                .append(" | ").append(metrics.fp())
                .append(" | ").append(metrics.tn())
                .append(" | ").append(metrics.fn())
                .append(" | ").append(metrics.exactActions())
                .append(" | ").append(format4(metrics.precision()))
                .append(" | ").append(format4(metrics.recall()))
                .append(" | ").append(format4(metrics.f1()))
                .append(" | ").append(format4(metrics.falsePositiveRate()))
                .append(" | ").append(format4(metrics.falseNegativeRate()))
                .append(" | ").append(format4(metrics.accuracy()))
                .append(" | ").append(format4(metrics.exactActionAccuracy()))
                .append(" |\n");
    }

    private void appendMetricsCells(StringBuilder out, ClassificationMetrics metrics) {
        out.append(" | ").append(metrics.cases())
                .append(" | ").append(metrics.tp())
                .append(" | ").append(metrics.fp())
                .append(" | ").append(metrics.tn())
                .append(" | ").append(metrics.fn())
                .append(" | ").append(metrics.exactActions())
                .append(" | ").append(format4(metrics.precision()))
                .append(" | ").append(format4(metrics.recall()))
                .append(" | ").append(format4(metrics.f1()))
                .append(" | ").append(format4(metrics.falsePositiveRate()))
                .append(" | ").append(format4(metrics.exactActionAccuracy()))
                .append(" |\n");
    }

    private static String formatHashes(Map<String, String> hashes) {
        if (hashes.isEmpty()) {
            return "none";
        }
        StringBuilder out = new StringBuilder();
        for (Map.Entry<String, String> entry : hashes.entrySet()) {
            if (out.length() > 0) {
                out.append("<br>");
            }
            out.append("`").append(entry.getKey()).append("`: `")
                    .append(entry.getValue()).append("`");
        }
        return out.toString();
    }

    private static String format4(double value) {
        return String.format(Locale.ROOT, "%.4f", value);
    }

    private static String format3(double value) {
        return String.format(Locale.ROOT, "%.3f", value);
    }
}
