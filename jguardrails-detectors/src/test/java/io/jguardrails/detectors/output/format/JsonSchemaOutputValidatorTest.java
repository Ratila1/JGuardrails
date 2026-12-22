package io.jguardrails.detectors.output.format;

import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("JsonSchemaOutputValidator")
class JsonSchemaOutputValidatorTest {

    private static final String SCHEMA = """
            {
              "type": "object",
              "required": ["answer", "score"],
              "additionalProperties": false,
              "properties": {
                "answer": {
                  "type": "string",
                  "minLength": 2,
                  "maxLength": 20,
                  "pattern": "^[A-Za-z ]+$"
                },
                "score": {"type": "integer", "minimum": 0, "maximum": 100},
                "tags": {
                  "type": "array",
                  "items": {"enum": ["a", "b"]},
                  "minItems": 1,
                  "maxItems": 2
                },
                "meta": {
                  "type": "object",
                  "required": ["ok"],
                  "properties": {"ok": {"type": "boolean"}},
                  "additionalProperties": true
                }
              }
            }
            """;

    private final JsonSchemaOutputValidator validator = JsonSchemaOutputValidator.builder()
            .schema(SCHEMA)
            .build();

    @Test
    @DisplayName("valid structured response passes")
    void validResponsePasses() {
        RailResult result = validator.process("""
                {"answer":"hello","score":42,"tags":["a"],
                 "meta":{"ok":true,"extra":1}}
                """, "question", RailContext.empty());

        assertThat(result.isPassed()).isTrue();
    }

    @Test
    @DisplayName("missing required field, extra field and type mismatch block safely")
    void requiredAdditionalAndType() {
        assertBlocked("{\"answer\":\"hello\"}", "missing required property 'score'");
        assertBlocked("{\"answer\":\"hello\",\"score\":1,\"extra\":true}",
                "additional property 'extra' is not allowed");
        assertBlocked("{\"answer\":42,\"score\":1}", "unexpected type");
        assertBlocked("{\"answer\":\"hello\",\"score\":1.5}", "unexpected type");
    }

    @Test
    @DisplayName("numeric, string, array and nested constraints are enforced")
    void constraints() {
        assertBlocked("{\"answer\":\"hello\",\"score\":101}", "above maximum");
        assertBlocked("{\"answer\":\"hello\",\"score\":-1}", "below minimum");
        assertBlocked("{\"answer\":\"a\",\"score\":1}", "shorter than minLength");
        assertBlocked("{\"answer\":\"hello123\",\"score\":1}", "does not match pattern");
        assertBlocked("{\"answer\":\"hello\",\"score\":1,\"tags\":[]}",
                "fewer than minItems");
        assertBlocked("{\"answer\":\"hello\",\"score\":1,\"tags\":[\"c\"]}",
                "value is not in enum");
        assertBlocked("{\"answer\":\"hello\",\"score\":1,\"tags\":[\"a\",\"b\",\"a\"]}",
                "more than maxItems");
        assertBlocked("{\"answer\":\"hello\",\"score\":1,\"meta\":{\"ok\":\"yes\"}}",
                "unexpected type");
        assertBlocked("{\"answer\":\"hello\",\"score\":1,\"meta\":{}}",
                "missing required property 'ok'");
    }

    @Test
    @DisplayName("malformed JSON is blocked without echoing response fragments")
    void malformedJsonSafe() {
        RailResult result = validator.process(
                "{\"answer\":\"top-secret\",", "question", RailContext.empty());

        assertThat(result.isBlocked()).isTrue();
        assertThat(result.reason()).isEqualTo("LLM response is not valid JSON")
                .doesNotContain("top-secret");
    }

    @Test
    @DisplayName("invalid or unsupported schema fails at build time")
    void invalidSchemaRejectedAtBuild() {
        assertThatThrownBy(() -> JsonSchemaOutputValidator.builder().build())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("schema must not be blank");
        assertThatThrownBy(() -> JsonSchemaOutputValidator.builder()
                .schema("{\"oneOf\":[{\"type\":\"string\"}]}").build())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Unsupported JSON schema keyword 'oneOf'");
        assertThatThrownBy(() -> JsonSchemaOutputValidator.builder()
                .schema("{\"type\":\"unknown\"}").build())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Unknown JSON schema type");
        assertThatThrownBy(() -> JsonSchemaOutputValidator.builder()
                .schema("{\"type\":\"string\",\"pattern\":\"[\"}").build())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid JSON schema 'pattern'");
        assertThatThrownBy(() -> JsonSchemaOutputValidator.builder()
                .schema("[]").build())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("JSON schema must be an object");
        assertThatThrownBy(() -> JsonSchemaOutputValidator.builder()
                .schema("{\"type\":\"string\"} trailing").build())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid JSON schema");
    }

    @Test
    @DisplayName("disabled validator passes malformed content and reports disabled")
    void disabledValidator() {
        JsonSchemaOutputValidator disabled = JsonSchemaOutputValidator.builder()
                .schema(SCHEMA)
                .enabled(false)
                .build();

        assertThat(disabled.isEnabled()).isFalse();
        assertThat(disabled.process("not json", "q", RailContext.empty()).isPassed()).isTrue();
    }

    private void assertBlocked(String json, String reasonFragment) {
        RailResult result = validator.process(json, "question", RailContext.empty());
        assertThat(result.isBlocked()).isTrue();
        assertThat(result.reason())
                .startsWith("LLM response does not match JSON schema: ")
                .contains(reasonFragment);
    }
}
