package io.jguardrails.benchmarks;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Loads red-team JSONL corpora and single-incident JSON files with strict schema validation.
 */
public final class RedTeamCaseLoader {

    private static final JsonMapper MAPPER = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();

    private RedTeamCaseLoader() {
    }

    /**
     * Loads a JSONL corpus (blank lines ignored).
     *
     * @param path path to JSONL file
     * @return immutable cases in file order
     * @throws IOException if the file cannot be read
     */
    public static List<RedTeamCase> load(Path path) throws IOException {
        List<String> lines = Files.readAllLines(path, StandardCharsets.UTF_8);
        List<RedTeamCase> cases = new ArrayList<>();
        Set<String> ids = new LinkedHashSet<>();
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            if (line.isBlank()) {
                continue;
            }
            int lineNumber = i + 1;
            RedTeamCase item;
            try {
                item = MAPPER.readValue(line, RedTeamCase.class);
            } catch (JacksonException e) {
                throw new IllegalArgumentException(
                        "Invalid red-team case at " + path + ":" + lineNumber + ": "
                                + e.getMessage(), e);
            }
            if (!ids.add(item.id())) {
                throw new IllegalArgumentException(
                        "Duplicate red-team case id '" + item.id() + "' at "
                                + path + ":" + lineNumber);
            }
            cases.add(item);
        }
        return List.copyOf(cases);
    }

    /**
     * Loads one incident file. Supports a single JSON object or JSONL lines.
     *
     * @param path incident JSON/JSONL file
     * @return immutable cases in file order
     * @throws IOException if the file cannot be read
     */
    public static List<RedTeamCase> loadIncident(Path path) throws IOException {
        String content = Files.readString(path, StandardCharsets.UTF_8);
        String trimmed = content.trim();
        if (trimmed.isEmpty()) {
            return List.of();
        }
        try {
            RedTeamCase single = MAPPER.readValue(trimmed, RedTeamCase.class);
            return List.of(single);
        } catch (JacksonException ignored) {
            // Fall through to JSONL parsing (incident files may contain multiple cases).
            return load(path);
        }
    }
}
