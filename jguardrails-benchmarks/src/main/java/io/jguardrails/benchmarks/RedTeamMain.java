package io.jguardrails.benchmarks;

import io.jguardrails.detectors.input.jailbreak.JailbreakDetector;
import io.jguardrails.detectors.input.pii.PiiEntity;
import io.jguardrails.detectors.input.pii.PiiMasker;
import io.jguardrails.detectors.output.pii.OutputPiiScanner;
import io.jguardrails.detectors.output.toxicity.ToxicityChecker;
import io.jguardrails.decision.ThresholdProfileRegistry;
import io.jguardrails.pipeline.GuardrailPipeline;
import io.jguardrails.pipeline.PipelineBuilder;
import io.jguardrails.policy.PolicyLoader;
import io.jguardrails.policy.PolicySet;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * CLI for reproducible red-team corpus runs and single-incident reproduction.
 */
public final class RedTeamMain {

    private RedTeamMain() {
    }

    public static void main(String[] args) throws Exception {
        Path corpus = null;
        boolean incidentMode = false;
        Path outPrefix = null;
        Path policyPath = null;
        String thresholdProfile = "balanced";
        boolean includeText = false;
        boolean failOnMismatch = false;
        boolean noNormalization = false;
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--corpus" -> {
                    if (corpus != null) {
                        throw new IllegalArgumentException(
                                "Specify exactly one of --corpus or --incident");
                    }
                    corpus = Path.of(requireValue(args, ++i, "--corpus"));
                    incidentMode = false;
                }
                case "--incident" -> {
                    if (corpus != null) {
                        throw new IllegalArgumentException(
                                "Specify exactly one of --corpus or --incident");
                    }
                    corpus = Path.of(requireValue(args, ++i, "--incident"));
                    incidentMode = true;
                }
                case "--out" -> outPrefix = Path.of(requireValue(args, ++i, "--out"));
                case "--policy" -> policyPath = Path.of(requireValue(args, ++i, "--policy"));
                case "--threshold-profile" ->
                        thresholdProfile = requireValue(args, ++i, "--threshold-profile");
                case "--include-text" -> includeText = true;
                case "--fail-on-mismatch" -> failOnMismatch = true;
                case "--no-normalization" -> noNormalization = true;
                case "--help", "-h" -> {
                    printUsage();
                    return;
                }
                default -> throw new IllegalArgumentException("Unknown argument: " + args[i]);
            }
        }
        if (corpus == null) {
            throw new IllegalArgumentException("Provide --corpus PATH or --incident PATH");
        }
        List<RedTeamCase> cases = incidentMode
                ? RedTeamCaseLoader.loadIncident(corpus)
                : RedTeamCaseLoader.load(corpus);
        ThresholdProfileRegistry profiles = ThresholdProfileRegistry.builder().build();
        ProfileResolver resolver = new ProfileResolver(profiles, thresholdProfile);
        PolicySet policySet = policyPath == null ? null : PolicyLoader.load(policyPath, profiles);
        boolean normalization = !noNormalization;
        RedTeamRunner runner = new RedTeamRunner(() -> {
            PipelineBuilder builder = GuardrailPipeline.builder()
                    .thresholdProfile(resolver.profile())
                    .thresholdProfiles(profiles)
                    .addInputRail(JailbreakDetector.builder().build())
                    .addInputRail(PiiMasker.builder()
                            .entities(PiiEntity.values())
                            .build())
                    .addOutputRail(ToxicityChecker.builder().build())
                    .addOutputRail(OutputPiiScanner.builder()
                            .entities(PiiEntity.values())
                            .build());
            if (policySet != null) {
                builder.policy(policySet);
            }
            if (!normalization) {
                builder.normalizationEnabled(false);
            }
            return builder.build();
        });
        List<RedTeamRunner.RedTeamOutcome> outcomes = runner.run(cases);
        String sha256 = sha256(corpus);
        RedTeamReport report = new RedTeamReport(corpus.toString(), sha256, outcomes, includeText);
        System.out.println(report.toMarkdown());
        if (outPrefix != null) {
            Path parent = outPrefix.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(Path.of(outPrefix + ".json"), report.toJson(), StandardCharsets.UTF_8);
            Files.writeString(Path.of(outPrefix + ".md"), report.toMarkdown(),
                    StandardCharsets.UTF_8);
            System.out.println("Wrote " + outPrefix + ".json and " + outPrefix + ".md");
        }
        if (failOnMismatch && outcomes.stream().anyMatch(outcome -> !outcome.matched())) {
            System.exit(1);
        }
    }

    private static String requireValue(String[] args, int index, String option) {
        if (index >= args.length) {
            throw new IllegalArgumentException("Missing value for " + option);
        }
        return args[index];
    }

    private static String sha256(Path path) throws IOException {
        return io.jguardrails.benchmarks.BenchmarkCaseLoader.sha256(path);
    }

    private static void printUsage() {
        System.out.println("""
                Usage: RedTeamMain (--corpus PATH | --incident PATH) [options]

                  --corpus PATH              JSONL red-team corpus
                  --incident PATH            single incident JSON file (or JSONL)
                  --out PREFIX               write PREFIX.json and PREFIX.md
                  --policy PATH              load policy YAML
                  --threshold-profile NAME   balanced (default), strict or monitor
                  --include-text             include raw text in report (off by default)
                  --fail-on-mismatch         exit non-zero when an expectation fails
                  --no-normalization         disable normalization/detection views
                """);
    }

    private record ProfileResolver(ThresholdProfileRegistry registry, String name) {
        io.jguardrails.decision.ThresholdProfile profile() {
            return registry.byName(name).orElseThrow(() -> new IllegalArgumentException(
                    "Unknown threshold profile '" + name + "'. Supported: " + registry.names()));
        }
    }
}
