package io.jguardrails.detectors.output.format;

import io.jguardrails.core.OutputRail;
import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailResult;
import io.jguardrails.internal.json.JsonMappers;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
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

    private static final ObjectMapper MAPPER = JsonMappers.json();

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
    public String signalCategory() { return "format"; }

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
        } catch (JacksonException e) {
            // Never echo parser messages: they may contain fragments of the response.
            log.debug("JSON syntax validation failed: {}", e.getClass().getSimpleName());
            return RailResult.block(name(), "LLM response is not valid JSON");
        }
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
