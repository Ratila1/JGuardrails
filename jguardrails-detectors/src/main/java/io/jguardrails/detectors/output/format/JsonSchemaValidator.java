package io.jguardrails.detectors.output.format;

/**
 * Deprecated compatibility alias for {@link JsonSyntaxValidator}.
 *
 * <p>Despite its historical name, this class only validates JSON syntax and does not validate
 * a JSON Schema. New code should use {@link JsonSyntaxValidator} or a dedicated schema-aware
 * validator.</p>
 *
 * @deprecated use {@link JsonSyntaxValidator} for syntax checks
 */
@Deprecated(since = "1.0.1", forRemoval = true)
public class JsonSchemaValidator extends JsonSyntaxValidator {

    private JsonSchemaValidator(Builder builder) {
        super(builder);
    }

    /** @return a new builder for the deprecated alias */
    public static Builder builder() {
        return new Builder();
    }

    /** Builder for the deprecated {@link JsonSchemaValidator} alias. */
    public static final class Builder extends JsonSyntaxValidator.Builder {

        @Override
        public JsonSchemaValidator build() {
            return new JsonSchemaValidator(this);
        }
    }
}
