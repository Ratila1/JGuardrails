package io.jguardrails.benchmarks;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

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

        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--corpus" -> corpus = Path.of(requireValue(args, ++i, "--corpus"));
                case "--out" -> outPrefix = Path.of(requireValue(args, ++i, "--out"));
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

        List<BenchmarkCase> cases = BenchmarkCaseLoader.load(corpus);
        String corpusHash = BenchmarkCaseLoader.sha256(corpus);
        String libraryVersion = System.getProperty("jguardrails.version", "dev");

        BenchmarkResult result = new BenchmarkRunner()
                .run(cases, new PipelineBenchmarkEvaluator(), warmupPasses);
        BenchmarkReport report = new BenchmarkReport(corpusHash, libraryVersion, result);

        String markdown = report.toMarkdown();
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

                  --corpus PATH  JSONL corpus file (default: benchmarks/corpus/seed.jsonl)
                  --out PREFIX   write PREFIX.json and PREFIX.md (default: build/benchmark/report)
                  --warmup N     untimed warm-up passes before measurement (default: 2)
                """);
    }
}
