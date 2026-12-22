package io.jguardrails.internal.json;

import tools.jackson.core.StreamReadConstraints;
import tools.jackson.core.json.JsonFactory;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.dataformat.yaml.YAMLFactory;
import tools.jackson.dataformat.yaml.YAMLMapper;

/**
 * Shared, immutable Jackson 3 mappers used by JGuardrails internals.
 *
 * <p><strong>Internal API:</strong> not part of the public JGuardrails contract. Signatures may
 * change between minor releases. Application code should not depend on this class.</p>
 *
 * <p>All mappers apply the same read limits and never enable default typing.</p>
 */
public final class JsonMappers {

    /** Maximum accepted document length (bytes/chars depending on the input). */
    public static final long MAX_DOCUMENT_LENGTH = 1_000_000L;
    /** Maximum accepted string length. */
    public static final int MAX_STRING_LENGTH = 100_000;
    /** Maximum accepted nesting depth. */
    public static final int MAX_NESTING_DEPTH = 64;

    private static final ObjectMapper JSON = createJsonMapper();
    private static final YAMLMapper YAML = createYamlMapper();

    private JsonMappers() {}

    /** @return shared JSON mapper with bounded reads */
    public static ObjectMapper json() {
        return JSON;
    }

    /** @return shared YAML mapper with bounded reads and strict config parsing */
    public static YAMLMapper yaml() {
        return YAML;
    }

    private static StreamReadConstraints streamReadConstraints() {
        return StreamReadConstraints.builder()
                .maxDocumentLength(MAX_DOCUMENT_LENGTH)
                .maxStringLength(MAX_STRING_LENGTH)
                .maxNestingDepth(MAX_NESTING_DEPTH)
                .build();
    }

    private static ObjectMapper createJsonMapper() {
        JsonFactory factory = JsonFactory.builder()
                .streamReadConstraints(streamReadConstraints())
                .build();
        return JsonMapper.builder(factory)
                .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                .build();
    }

    private static YAMLMapper createYamlMapper() {
        YAMLFactory factory = YAMLFactory.builder()
                .streamReadConstraints(streamReadConstraints())
                .build();
        return YAMLMapper.builder(factory)
                // Config mistakes must fail at startup, not silently weaken guardrails.
                .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                .build();
    }
}
