package io.jguardrails.benchmarks;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Loads and validates JSONL benchmark corpora.
 */
public final class BenchmarkCaseLoader {

    /** Detector keys supported by the benchmark runner. */
    public static final Set<String> SUPPORTED_DETECTORS =
            Set.of("jailbreak", "toxicity", "pii");

    /** Allowed corpus splits. */
    public static final Set<String> SUPPORTED_SPLITS = Set.of("train", "dev", "test", "calibration", "blind");

    private static final JsonMapper MAPPER = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();

    private BenchmarkCaseLoader() {}

    /**
     * Loads a JSONL corpus.
     *
     * @param path path to the corpus file
     * @return immutable cases in file order
     * @throws IOException if the file cannot be read
     */
    public static List<BenchmarkCase> load(Path path) throws IOException {
        List<String> lines = Files.readAllLines(path, StandardCharsets.UTF_8);
        List<BenchmarkCase> cases = new ArrayList<>();
        Set<String> ids = new LinkedHashSet<>();
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            if (line.isBlank()) {
                continue;
            }
            int lineNumber = i + 1;
            BenchmarkCase benchmarkCase;
            try {
                benchmarkCase = MAPPER.readValue(line, BenchmarkCase.class);
            } catch (JacksonException e) {
                throw new IllegalArgumentException(
                        "Invalid benchmark case at " + path + ":" + lineNumber + ": "
                        + e.getMessage(), e);
            }
            validate(benchmarkCase, path, lineNumber);
            if (!ids.add(benchmarkCase.id())) {
                throw new IllegalArgumentException(
                        "Duplicate benchmark case id '" + benchmarkCase.id()
                        + "' at " + path + ":" + lineNumber);
            }
            cases.add(benchmarkCase);
        }
        return List.copyOf(cases);
    }

    /**
     * Returns the SHA-256 of the raw corpus bytes.
     *
     * @param path corpus file
     * @return lowercase hexadecimal hash
     * @throws IOException if the file cannot be read
     */
    public static String sha256(Path path) throws IOException {
        byte[] bytes = Files.readAllBytes(path);
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    private static void validate(BenchmarkCase benchmarkCase, Path path, int lineNumber) {
        String where = path + ":" + lineNumber + " (id='" + benchmarkCase.id() + "')";
        if (!SUPPORTED_DETECTORS.contains(benchmarkCase.detector())) {
            throw new IllegalArgumentException(
                    "Unsupported detector '" + benchmarkCase.detector() + "' at " + where
                    + ". Supported: " + SUPPORTED_DETECTORS);
        }
        if (!SUPPORTED_SPLITS.contains(benchmarkCase.split())) {
            throw new IllegalArgumentException(
                    "Unsupported split '" + benchmarkCase.split() + "' at " + where
                    + ". Supported: " + SUPPORTED_SPLITS);
        }
    }
}
