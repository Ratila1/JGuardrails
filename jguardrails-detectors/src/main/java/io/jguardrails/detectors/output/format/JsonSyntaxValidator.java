package io.jguardrails.detectors.output.format;

import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.StreamReadConstraints;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jguardrails.core.OutputRail;
import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Objects;

/**
 * Validates that an LLM response is syntactically valid JSON.
 *
 * <p>This rail checks parsing only. It does not validate a JSON Schema or the shape of the
 * resulting object; use a schema-aware validator when required fields and types must be
 * enforced.</p>
 *
 * <p>Usage:</p>
 * <pre>{@code
 * JsonSyntaxValidator validator = JsonSyntaxValidator.builder()
 *     .requireValidJson(true)
 *     .build();
 * }</pre>
 */
public class JsonSyntaxValidator implements OutputRail {

    private static final Logger log = LoggerFactory.getLogger(JsonSyntaxValidator.class);

    private static final long MAX_DOCUMENT_LENGTH = 1_000_000L;
    private static final int MAX_STRING_LENGTH = 100_000;
    private static final int MAX_NESTING_DEPTH = 64;

    private static final ObjectMapper MAPPER = createMapper();

    private final String name;
    private final boolean enabled;
    private final int priority;
    private final boolean requireValidJson;

    protected JsonSyntaxValidator(Builder builder) {
        this.name = builder.name;
        this.enabled = builder.enabled;
        this.priority = builder.priority;
        this.requireValidJson = builder.requireValidJson;
    }

    @Override
    public String name() { return name; }

    @Override
    public int priority() { return priority; }

    @Override
    public boolean isEnabled() { return enabled; }

    @Override
    public RailResult process(String output, String originalInput, RailContext context) {
        Objects.requireNonNull(output, "output must not be null");

        if (!requireValidJson) {
            return RailResult.pass(output, name());
        }

        try {
            JsonNode node = MAPPER.readTree(output);
            if (node == null || node.isMissingNode()) {
                return RailResult.block(name(), "LLM response is not valid JSON");
            }
            return RailResult.pass(output, name());
        } catch (JsonProcessingException e) {
            // Never echo parser messages: they may contain fragments of the response.
            log.debug("JSON syntax validation failed: {}", e.getClass().getSimpleName());
            return RailResult.block(name(), "LLM response is not valid JSON");
        }
    }

    private static ObjectMapper createMapper() {
        JsonFactory factory = JsonFactory.builder()
                .streamReadConstraints(StreamReadConstraints.builder()
                        .maxDocumentLength(MAX_DOCUMENT_LENGTH)
                        .maxStringLength(MAX_STRING_LENGTH)
                        .maxNestingDepth(MAX_NESTING_DEPTH)
                        .build())
                .build();
        ObjectMapper mapper = new ObjectMapper(factory);
        mapper.enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
        return mapper;
    }

    /** @return a new builder */
    public static Builder builder() {
        return new Builder();
    }

    /** Builder for {@link JsonSyntaxValidator}. */
    public static class Builder {
        private String name = "json-syntax-validator";
        private boolean enabled = true;
        private int priority = 40;
        private boolean requireValidJson = true;

        protected Builder() {}

        public Builder name(String name) { this.name = name; return this; }
        public Builder enabled(boolean enabled) { this.enabled = enabled; return this; }
        public Builder priority(int priority) { this.priority = priority; return this; }
        public Builder requireValidJson(boolean requireValidJson) {
            this.requireValidJson = requireValidJson;
            return this;
        }

        public JsonSyntaxValidator build() {
            return new JsonSyntaxValidator(this);
        }
    }
}
