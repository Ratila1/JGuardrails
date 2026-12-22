package io.jguardrails.detectors.output.format;

import io.jguardrails.core.OutputRail;
import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailResult;
import io.jguardrails.internal.json.JsonMappers;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Schema-aware JSON output validator rail.
 *
 * <p>Validates that an LLM response is valid JSON and conforms to an explicit JSON Schema
 * subset supplied at build time. This is intentionally stricter than
 * {@link JsonSyntaxValidator} (which only checks syntax): schema keywords are validated when
 * the rail is built, and unknown/unsupported keywords fail closed instead of being silently
 * ignored.</p>
 *
 * <p>Supported keywords: {@code type} (string or array of strings), {@code properties},
 * {@code required}, {@code additionalProperties} (boolean), {@code items}, {@code enum},
 * {@code const}, {@code minimum}/{@code maximum}, {@code exclusiveMinimum}/{@code
 * exclusiveMaximum}, {@code minLength}/{@code maxLength}, {@code pattern}, {@code minItems}/
 * {@code maxItems}, {@code minProperties}/{@code maxProperties}, and ignored metadata
 * {@code title}/{@code description}/{@code $schema}. Unsupported keywords such as
 * {@code allOf}/{@code anyOf}/{@code oneOf}/{@code $ref} are rejected at build time.</p>
 *
 * <p>Audit/error reasons never echo response values or parser messages.</p>
 */
public class JsonSchemaOutputValidator implements OutputRail {

    private static final Logger log = LoggerFactory.getLogger(JsonSchemaOutputValidator.class);
    private static final ObjectMapper MAPPER = JsonMappers.json();
    private static final int MAX_SCHEMA_DEPTH = 64;

    private static final Set<String> SUPPORTED_KEYWORDS = Set.of(
            "type", "properties", "required", "additionalProperties", "items", "enum", "const",
            "minimum", "maximum", "exclusiveMinimum", "exclusiveMaximum", "minLength",
            "maxLength", "pattern", "minItems", "maxItems", "minProperties", "maxProperties",
            "title", "description", "$schema");

    private static final Set<String> JSON_TYPES = Set.of(
            "object", "array", "string", "number", "integer", "boolean", "null");

    private final String name;
    private final boolean enabled;
    private final int priority;
    private final SchemaNode schema;

    private JsonSchemaOutputValidator(Builder builder) {
        if (builder.schema == null || builder.schema.isBlank()) {
            throw new IllegalArgumentException("schema must not be blank");
        }
        this.name = builder.name;
        this.enabled = builder.enabled;
        this.priority = builder.priority;
        this.schema = parseSchema(builder.schema);
    }

    @Override
    public String name() {
        return name;
    }

    @Override
    public int priority() {
        return priority;
    }

    @Override
    public boolean isEnabled() {
        return enabled;
    }

    @Override
    public String signalCategory() {
        return "format";
    }

    @Override
    public RailResult process(String output, String originalInput, RailContext context) {
        Objects.requireNonNull(output, "output must not be null");
        if (!enabled) {
            return RailResult.pass(output, name());
        }
        JsonNode root;
        try {
            root = MAPPER.readTree(output);
            if (root == null || root.isMissingNode()) {
                return RailResult.block(name(), "LLM response is not valid JSON");
            }
        } catch (JacksonException e) {
            log.debug("JSON schema validation failed to parse: {}",
                    e.getClass().getSimpleName());
            return RailResult.block(name(), "LLM response is not valid JSON");
        }
        String error = validate(schema, root, "$");
        if (error != null) {
            return RailResult.block(name(),
                    "LLM response does not match JSON schema: " + error);
        }
        return RailResult.pass(output, name());
    }

    private static SchemaNode parseSchema(String schemaJson) {
        JsonNode root;
        try {
            root = MAPPER.readTree(schemaJson);
        } catch (JacksonException e) {
            throw new IllegalArgumentException("Invalid JSON schema", e);
        }
        if (root == null || !root.isObject()) {
            throw new IllegalArgumentException("JSON schema must be an object");
        }
        return compileSchema(root, 0, "$");
    }

    private static SchemaNode compileSchema(JsonNode node, int depth, String path) {
        if (depth > MAX_SCHEMA_DEPTH) {
            throw new IllegalArgumentException("JSON schema nesting is too deep at " + path);
        }
        if (!node.isObject()) {
            throw new IllegalArgumentException("JSON schema at " + path + " must be an object");
        }
        Set<String> keywords = new HashSet<>();
        for (String field : node.propertyNames()) {
            keywords.add(field);
        }
        for (String keyword : keywords) {
            if (!SUPPORTED_KEYWORDS.contains(keyword)) {
                throw new IllegalArgumentException(
                        "Unsupported JSON schema keyword '" + keyword + "' at " + path);
            }
        }

        List<String> types = null;
        if (node.get("type") != null) {
            JsonNode typeNode = node.get("type");
            List<String> parsedTypes = new ArrayList<>();
            if (typeNode.isString()) {
                parsedTypes.add(requireType(typeNode.asString(), path));
            } else if (typeNode.isArray()) {
                if (typeNode.isEmpty()) {
                    throw new IllegalArgumentException(
                            "JSON schema 'type' must not be empty at " + path);
                }
                for (JsonNode item : typeNode) {
                    if (!item.isString()) {
                        throw new IllegalArgumentException(
                                "JSON schema 'type' entries must be strings at " + path);
                    }
                    parsedTypes.add(requireType(item.asString(), path));
                }
            } else {
                throw new IllegalArgumentException(
                        "JSON schema 'type' must be a string or array at " + path);
            }
            types = List.copyOf(parsedTypes);
        }

        Set<String> required = new HashSet<>();
        if (node.get("required") != null) {
            JsonNode requiredNode = node.get("required");
            if (!requiredNode.isArray()) {
                throw new IllegalArgumentException(
                        "JSON schema 'required' must be an array at " + path);
            }
            for (JsonNode item : requiredNode) {
                if (!item.isString() || item.asString().isBlank()) {
                    throw new IllegalArgumentException(
                            "JSON schema 'required' entries must be non-blank strings at " + path);
                }
                if (!required.add(item.asString())) {
                    throw new IllegalArgumentException(
                            "JSON schema 'required' contains a duplicate at " + path);
                }
            }
        }

        java.util.Map<String, SchemaNode> properties = java.util.Map.of();
        boolean additionalProperties = true;
        JsonNode propertiesNode = node.get("properties");
        if (propertiesNode != null) {
            if (!propertiesNode.isObject()) {
                throw new IllegalArgumentException(
                        "JSON schema 'properties' must be an object at " + path);
            }
            java.util.Map<String, SchemaNode> childProperties = new java.util.LinkedHashMap<>();
            for (String property : propertiesNode.propertyNames()) {
                childProperties.put(property, compileSchema(propertiesNode.get(property),
                        depth + 1, path + ".properties." + property));
            }
            properties = java.util.Collections.unmodifiableMap(childProperties);
        }
        if (node.get("additionalProperties") != null) {
            JsonNode additional = node.get("additionalProperties");
            if (!additional.isBoolean()) {
                throw new IllegalArgumentException(
                        "JSON schema 'additionalProperties' must be a boolean at " + path);
            }
            additionalProperties = additional.asBoolean();
        }

        SchemaNode itemSchema = null;
        if (node.get("items") != null) {
            JsonNode itemsNode = node.get("items");
            if (!itemsNode.isObject()) {
                throw new IllegalArgumentException(
                        "JSON schema 'items' must be an object at " + path);
            }
            itemSchema = compileSchema(itemsNode, depth + 1, path + ".items");
        }

        List<JsonNode> enumValues = null;
        if (node.get("enum") != null) {
            JsonNode enumNode = node.get("enum");
            if (!enumNode.isArray() || enumNode.isEmpty()) {
                throw new IllegalArgumentException(
                        "JSON schema 'enum' must be a non-empty array at " + path);
            }
            enumValues = new ArrayList<>();
            for (JsonNode item : enumNode) {
                enumValues.add(item);
            }
        }
        JsonNode constValue = node.get("const");

        Double minimum = optionalNumber(node, "minimum", path);
        Double maximum = optionalNumber(node, "maximum", path);
        Double exclusiveMinimum = optionalNumber(node, "exclusiveMinimum", path);
        Double exclusiveMaximum = optionalNumber(node, "exclusiveMaximum", path);
        if (minimum != null && maximum != null && minimum > maximum) {
            throw new IllegalArgumentException(
                    "JSON schema minimum > maximum at " + path);
        }
        Integer minLength = optionalNonNegativeInt(node, "minLength", path);
        Integer maxLength = optionalNonNegativeInt(node, "maxLength", path);
        if (minLength != null && maxLength != null && minLength > maxLength) {
            throw new IllegalArgumentException("JSON schema minLength > maxLength at " + path);
        }
        Pattern pattern = null;
        if (node.get("pattern") != null) {
            JsonNode patternNode = node.get("pattern");
            if (!patternNode.isString()) {
                throw new IllegalArgumentException(
                        "JSON schema 'pattern' must be a string at " + path);
            }
            try {
                pattern = Pattern.compile(patternNode.asString());
            } catch (PatternSyntaxException e) {
                throw new IllegalArgumentException(
                        "Invalid JSON schema 'pattern' at " + path, e);
            }
        }
        Integer minItems = optionalNonNegativeInt(node, "minItems", path);
        Integer maxItems = optionalNonNegativeInt(node, "maxItems", path);
        if (minItems != null && maxItems != null && minItems > maxItems) {
            throw new IllegalArgumentException("JSON schema minItems > maxItems at " + path);
        }
        Integer minProperties = optionalNonNegativeInt(node, "minProperties", path);
        Integer maxProperties = optionalNonNegativeInt(node, "maxProperties", path);
        if (minProperties != null && maxProperties != null && minProperties > maxProperties) {
            throw new IllegalArgumentException(
                    "JSON schema minProperties > maxProperties at " + path);
        }

        return new SchemaNode(types, properties,
                additionalProperties, required, itemSchema, enumValues, constValue, minimum,
                maximum, exclusiveMinimum, exclusiveMaximum, minLength, maxLength, pattern,
                minItems, maxItems, minProperties, maxProperties);
    }

    private static String requireType(String type, String path) {
        if (!JSON_TYPES.contains(type)) {
            throw new IllegalArgumentException(
                    "Unknown JSON schema type '" + type + "' at " + path);
        }
        return type;
    }

    private static Double optionalNumber(JsonNode node, String keyword, String path) {
        JsonNode value = node.get(keyword);
        if (value == null) {
            return null;
        }
        if (!value.isNumber()) {
            throw new IllegalArgumentException(
                    "JSON schema '" + keyword + "' must be a number at " + path);
        }
        return value.asDouble();
    }

    private static Integer optionalNonNegativeInt(JsonNode node, String keyword, String path) {
        JsonNode value = node.get(keyword);
        if (value == null) {
            return null;
        }
        if (!value.isIntegralNumber() || value.asInt() < 0) {
            throw new IllegalArgumentException(
                    "JSON schema '" + keyword + "' must be a non-negative integer at " + path);
        }
        return value.asInt();
    }

    private static String validate(SchemaNode schema, JsonNode value, String path) {
        if (schema.types != null && schema.types.stream().noneMatch(type -> matchesType(type, value))) {
            return path + ": unexpected type";
        }
        if (schema.enumValues != null) {
            boolean found = false;
            for (JsonNode allowed : schema.enumValues) {
                if (allowed.equals(value)) {
                    found = true;
                    break;
                }
            }
            if (!found) {
                return path + ": value is not in enum";
            }
        }
        if (schema.constValue != null && !schema.constValue.equals(value)) {
            return path + ": value does not match const";
        }
        if (value.isNumber()) {
            double number = value.asDouble();
            if (schema.minimum != null && number < schema.minimum) {
                return path + ": below minimum";
            }
            if (schema.maximum != null && number > schema.maximum) {
                return path + ": above maximum";
            }
            if (schema.exclusiveMinimum != null && number <= schema.exclusiveMinimum) {
                return path + ": not above exclusiveMinimum";
            }
            if (schema.exclusiveMaximum != null && number >= schema.exclusiveMaximum) {
                return path + ": not below exclusiveMaximum";
            }
        }
        if (value.isString()) {
            int length = value.asString().length();
            if (schema.minLength != null && length < schema.minLength) {
                return path + ": shorter than minLength";
            }
            if (schema.maxLength != null && length > schema.maxLength) {
                return path + ": longer than maxLength";
            }
            if (schema.pattern != null && !schema.pattern.matcher(value.asString()).find()) {
                return path + ": does not match pattern";
            }
        }
        if (value.isArray()) {
            if (schema.minItems != null && value.size() < schema.minItems) {
                return path + ": fewer than minItems";
            }
            if (schema.maxItems != null && value.size() > schema.maxItems) {
                return path + ": more than maxItems";
            }
            if (schema.itemSchema != null) {
                for (int i = 0; i < value.size(); i++) {
                    String error = validate(schema.itemSchema, value.get(i), path + "[" + i + "]");
                    if (error != null) {
                        return error;
                    }
                }
            }
        }
        if (value.isObject()) {
            int count = value.size();
            if (schema.minProperties != null && count < schema.minProperties) {
                return path + ": fewer than minProperties";
            }
            if (schema.maxProperties != null && count > schema.maxProperties) {
                return path + ": more than maxProperties";
            }
            for (String requiredProperty : schema.required) {
                if (value.get(requiredProperty) == null) {
                    return path + ": missing required property '" + requiredProperty + "'";
                }
            }
            for (String property : value.propertyNames()) {
                SchemaNode child = schema.properties.get(property);
                if (child != null) {
                    String error = validate(child, value.get(property),
                            path + "." + property);
                    if (error != null) {
                        return error;
                    }
                } else if (!schema.additionalProperties) {
                    return path + ": additional property '" + property + "' is not allowed";
                }
            }
        }
        return null;
    }

    private static boolean matchesType(String type, JsonNode value) {
        return switch (type) {
            case "object" -> value.isObject();
            case "array" -> value.isArray();
            case "string" -> value.isString();
            case "number" -> value.isNumber();
            case "integer" -> value.isIntegralNumber();
            case "boolean" -> value.isBoolean();
            case "null" -> value.isNull();
            default -> false;
        };
    }

    /** @return a new builder */
    public static Builder builder() {
        return new Builder();
    }

    /** Builder for {@link JsonSchemaOutputValidator}. */
    public static final class Builder {
        private String name = "json-schema-validator";
        private boolean enabled = true;
        private int priority = 40;
        private String schema;

        private Builder() {
        }

        public Builder name(String name) {
            if (name == null || name.isBlank()) {
                throw new IllegalArgumentException("name must not be blank");
            }
            this.name = name;
            return this;
        }

        public Builder enabled(boolean enabled) {
            this.enabled = enabled;
            return this;
        }

        public Builder priority(int priority) {
            this.priority = priority;
            return this;
        }

        /**
         * Sets the JSON Schema document (JSON string).
         *
         * @param schema schema JSON
         * @return this builder
         */
        public Builder schema(String schema) {
            this.schema = schema;
            return this;
        }

        public JsonSchemaOutputValidator build() {
            return new JsonSchemaOutputValidator(this);
        }
    }

    private static final class SchemaNode {
        private final List<String> types;
        private final java.util.Map<String, SchemaNode> properties;
        private final boolean additionalProperties;
        private final Set<String> required;
        private final SchemaNode itemSchema;
        private final List<JsonNode> enumValues;
        private final JsonNode constValue;
        private final Double minimum;
        private final Double maximum;
        private final Double exclusiveMinimum;
        private final Double exclusiveMaximum;
        private final Integer minLength;
        private final Integer maxLength;
        private final Pattern pattern;
        private final Integer minItems;
        private final Integer maxItems;
        private final Integer minProperties;
        private final Integer maxProperties;

        private SchemaNode(List<String> types, java.util.Map<String, SchemaNode> properties,
                           boolean additionalProperties, Set<String> required,
                           SchemaNode itemSchema, List<JsonNode> enumValues, JsonNode constValue,
                           Double minimum, Double maximum, Double exclusiveMinimum,
                           Double exclusiveMaximum, Integer minLength, Integer maxLength,
                           Pattern pattern, Integer minItems, Integer maxItems,
                           Integer minProperties, Integer maxProperties) {
            this.types = types;
            this.properties = properties;
            this.additionalProperties = additionalProperties;
            this.required = required;
            this.itemSchema = itemSchema;
            this.enumValues = enumValues;
            this.constValue = constValue;
            this.minimum = minimum;
            this.maximum = maximum;
            this.exclusiveMinimum = exclusiveMinimum;
            this.exclusiveMaximum = exclusiveMaximum;
            this.minLength = minLength;
            this.maxLength = maxLength;
            this.pattern = pattern;
            this.minItems = minItems;
            this.maxItems = maxItems;
            this.minProperties = minProperties;
            this.maxProperties = maxProperties;
        }

    }
}
