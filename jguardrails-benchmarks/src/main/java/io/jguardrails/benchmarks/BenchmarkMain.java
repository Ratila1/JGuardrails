package io.jguardrails.benchmarks;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * Command-line entry point for the benchmark harness.
 *
 * <p>Usage: {@code java ... BenchmarkMain [--corpus PATH] [--out PREFIX] [--warmup N]}.</p>
 */
public final class BenchmarkMain {

    private static final Path DEFAULT_CORPUS = Path.of("benchmarks/corpus/seed.jsonl");
    private static final Path DEFAULT_OUT = Path.of("build/benchmark/report");

    private BenchmarkMain() {}

    /**
     * Runs the benchmark.
     *
     * @param args CLI arguments
     * @throws Exception on file errors
     */
    public static void main(String[] args) throws Exception {
        Path corpus = DEFAULT_CORPUS;
        Path outPrefix = DEFAULT_OUT;
        int warmupPasses = 2;
        boolean normalizationEnabled = true;
        boolean toxicityClassifierEnabled = false;

        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--corpus" -> corpus = Path.of(requireValue(args, ++i, "--corpus"));
                case "--out" -> outPrefix = Path.of(requireValue(args, ++i, "--out"));
                case "--normalization" -> {
                    String value = requireValue(args, ++i, "--normalization");
                    normalizationEnabled = switch (value) {
                        case "on" -> true;
                        case "off" -> false;
                        default -> throw new IllegalArgumentException(
                                "--normalization must be 'on' or 'off'");
                    };
                }
                case "--toxicity-classifier" -> {
                    String value = requireValue(args, ++i, "--toxicity-classifier");
                    toxicityClassifierEnabled = switch (value) {
                        case "on" -> true;
                        case "off" -> false;
                        default -> throw new IllegalArgumentException(
                                "--toxicity-classifier must be 'on' or 'off'");
                    };
                }
                case "--warmup" -> {
                    String value = requireValue(args, ++i, "--warmup");
                    try {
                        warmupPasses = Integer.parseInt(value);
                    } catch (NumberFormatException e) {
                        throw new IllegalArgumentException("--warmup must be an integer", e);
                    }
                    if (warmupPasses < 0) {
                        throw new IllegalArgumentException("--warmup must be >= 0");
                    }
                }
                case "--help", "-h" -> {
                    printUsage();
                    return;
                }
                default -> throw new IllegalArgumentException("Unknown argument: " + args[i]);
            }
        }

        if (!Files.isRegularFile(corpus)) {
            throw new IllegalArgumentException(
                    "Benchmark corpus not found: " + corpus
                            + ". Generated corpora are built with "
                            + "node benchmarks/corpus/build-v2-corpora.mjs; see benchmarks/README.md.");
        }
        List<BenchmarkCase> cases = BenchmarkCaseLoader.load(corpus);
        String corpusHash = BenchmarkCaseLoader.sha256(corpus);
        String libraryVersion = System.getProperty("jguardrails.version", "dev");

        BenchmarkResult result = new BenchmarkRunner()
                .run(cases, new PipelineBenchmarkEvaluator(
                        normalizationEnabled, toxicityClassifierEnabled), warmupPasses);
        Map<String, LatencyStats> latencyByLength = LengthLatencyProbe.measure(
                new PipelineBenchmarkEvaluator(
                        normalizationEnabled, toxicityClassifierEnabled), 3, 25);
        ReportProvenance provenance = ReportProvenance.capture(
                ReportProvenance.resolveCommit(), ReportProvenance.resolveTimestamp());
        BenchmarkReport report = new BenchmarkReport(
                corpusHash, libraryVersion, result, latencyByLength, provenance);

        String markdown = report.toMarkdown();
        if (!normalizationEnabled) {
            System.out.println("Normalization: disabled (identity view only)");
        }
        if (toxicityClassifierEnabled) {
            System.out.println("Toxicity ML classifier: enabled (opt-in)");
        }
        System.out.println(markdown);

        Path parent = outPrefix.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Files.writeString(Path.of(outPrefix + ".json"), report.toJson(), StandardCharsets.UTF_8);
        Files.writeString(Path.of(outPrefix + ".md"), markdown, StandardCharsets.UTF_8);
        System.out.println("Wrote " + outPrefix + ".json and " + outPrefix + ".md");
    }

    private static String requireValue(String[] args, int index, String option) {
        if (index >= args.length) {
            throw new IllegalArgumentException("Missing value for " + option);
        }
        return args[index];
    }

    private static void printUsage() {
        System.out.println("""
                Usage: BenchmarkMain [--corpus PATH] [--out PREFIX] [--warmup N]
                                     [--normalization on|off] [--toxicity-classifier on|off]

                  --corpus PATH          JSONL corpus file (default: benchmarks/corpus/seed.jsonl)
                  --out PREFIX           write PREFIX.json and PREFIX.md (default: build/benchmark/report)
                  --warmup N             untimed warm-up passes before measurement (default: 2)
                  --normalization on|off disable normalization and detection-view generation (default: on)
                  --toxicity-classifier on|off enable the opt-in toxicity ML classifier (default: off)
                """);
    }
}
