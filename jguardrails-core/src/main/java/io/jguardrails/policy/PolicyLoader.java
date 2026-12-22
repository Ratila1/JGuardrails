package io.jguardrails.policy;

import io.jguardrails.decision.ThresholdProfileRegistry;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Strict loader/validator for declarative policy YAML.
 *
 * <p>Unknown fields, facts, operators, actions, profiles, duplicate ids and duplicate priorities
 * fail at load time. The YAML is never evaluated as code.</p>
 *
 * <p>Load methods without an explicit {@link ThresholdProfileRegistry} use the built-in
 * strict/balanced/monitor profiles. Overloads accepting a registry allow custom threshold
 * profiles to be referenced by {@code SET_THRESHOLD_PROFILE}.</p>
 */
public final class PolicyLoader {

    private static final tools.jackson.databind.ObjectMapper YAML =
            io.jguardrails.internal.json.JsonMappers.yaml();
    private static final int MAX_CONDITION_DEPTH = 32;

    private PolicyLoader() {
    }

    /**
     * Loads policy rules from a filesystem path.
     *
     * @param path YAML path
     * @return validated policy set
     */
    public static PolicySet load(Path path) {
        return load(path, ThresholdProfileRegistry.defaults());
    }

    /**
     * Loads policy rules from a filesystem path using custom threshold profiles.
     *
     * @param path      YAML path
     * @param profiles  threshold profile registry
     * @return validated policy set
     */
    public static PolicySet load(Path path, ThresholdProfileRegistry profiles) {
        Objects.requireNonNull(path, "path must not be null");
        try (InputStream stream = Files.newInputStream(path)) {
            return loadFromStream(stream, profiles);
        } catch (IOException e) {
            throw new PolicyException("Failed to read policy file: " + path, e);
        }
    }

    /**
     * Loads policy rules from the classpath.
     *
     * @param resourcePath classpath resource path
     * @return validated policy set
     */
    public static PolicySet loadFromClasspath(String resourcePath) {
        return loadFromClasspath(resourcePath, ThresholdProfileRegistry.defaults());
    }

    /**
     * Loads policy rules from the classpath using custom threshold profiles.
     *
     * @param resourcePath classpath resource path
     * @param profiles     threshold profile registry
     * @return validated policy set
     */
    public static PolicySet loadFromClasspath(String resourcePath,
                                              ThresholdProfileRegistry profiles) {
        Objects.requireNonNull(resourcePath, "resourcePath must not be null");
        String normalized = resourcePath.startsWith("/") ? resourcePath : "/" + resourcePath;
        InputStream stream = PolicyLoader.class.getResourceAsStream(normalized);
        if (stream == null) {
            throw new PolicyException("Policy classpath resource not found: " + resourcePath);
        }
        try (stream) {
            return loadFromStream(stream, profiles);
        } catch (IOException e) {
            throw new PolicyException(
                    "Failed to read policy resource: " + resourcePath, e);
        }
    }

    /**
     * Loads policy rules from an input stream.
     *
     * @param inputStream YAML stream
     * @return validated policy set
     */
    public static PolicySet loadFromStream(InputStream inputStream) {
        return loadFromStream(inputStream, ThresholdProfileRegistry.defaults());
    }

    /**
     * Loads policy rules from an input stream using custom threshold profiles.
     *
     * @param inputStream YAML stream
     * @param profiles    threshold profile registry
     * @return validated policy set
     */
    public static PolicySet loadFromStream(InputStream inputStream,
                                           ThresholdProfileRegistry profiles) {
        Objects.requireNonNull(inputStream, "inputStream must not be null");
        try {
            return compile(YAML.readValue(inputStream, PolicyDocument.class),
                    requireProfiles(profiles));
        } catch (tools.jackson.core.JacksonException e) {
            throw new PolicyException("Failed to parse policy YAML", e);
        }
    }

    /**
     * Loads policy rules from a YAML string.
     *
     * @param yaml YAML text
     * @return validated policy set
     */
    public static PolicySet loadFromString(String yaml) {
        return loadFromString(yaml, ThresholdProfileRegistry.defaults());
    }

    /**
     * Loads policy rules from a YAML string using custom threshold profiles.
     *
     * @param yaml     YAML text
     * @param profiles threshold profile registry
     * @return validated policy set
     */
    public static PolicySet loadFromString(String yaml, ThresholdProfileRegistry profiles) {
        Objects.requireNonNull(yaml, "yaml must not be null");
        try {
            return compile(YAML.readValue(yaml, PolicyDocument.class),
                    requireProfiles(profiles));
        } catch (tools.jackson.core.JacksonException e) {
            throw new PolicyException("Failed to parse policy YAML", e);
        }
    }

    private static ThresholdProfileRegistry requireProfiles(ThresholdProfileRegistry profiles) {
        return profiles == null ? ThresholdProfileRegistry.defaults() : profiles;
    }

    private static PolicySet compile(PolicyDocument document, ThresholdProfileRegistry profiles) {
        if (document == null) {
            throw new PolicyException("Policy document must not be empty");
        }
        if (document.version != 1) {
            throw new PolicyException("Unsupported policy version: " + document.version
                    + " (supported: 1)");
        }
        if (document.rules == null || document.rules.isEmpty()) {
            throw new PolicyException("Policy must define at least one rule");
        }

        List<PolicyRule> rules = new ArrayList<>();
        for (int i = 0; i < document.rules.size(); i++) {
            RuleDocument rule = document.rules.get(i);
            if (rule == null) {
                throw new PolicyException("Policy rule at index " + i + " must not be null");
            }
            rules.add(compileRule(rule, i, profiles));
        }
        return new PolicySet(document.version, rules);
    }

    private static PolicyRule compileRule(RuleDocument rule, int index,
                                          ThresholdProfileRegistry profiles) {
        String location = "rule[" + index + "]";
        if (rule.id == null || rule.id.isBlank()) {
            throw new PolicyException(location + ": id must not be blank");
        }
        String id = rule.id.trim();
        location = "rule '" + id + "'";
        if (rule.priority == null) {
            throw new PolicyException(location + ": priority is required");
        }
        if (rule.condition == null) {
            throw new PolicyException(location + ": when is required");
        }
        if (rule.then == null) {
            throw new PolicyException(location + ": then is required");
        }

        PolicyCondition condition = compileCondition(rule.condition, 0, location);
        PolicyAction action = parseAction(rule.then.action, location);
        String profile = rule.then.profile == null ? null : rule.then.profile.trim();
        if (action == PolicyAction.SET_THRESHOLD_PROFILE) {
            if (profile == null || profile.isBlank()) {
                throw new PolicyException(
                        location + ": SET_THRESHOLD_PROFILE requires then.profile");
            }
            if (profiles.byName(profile).isEmpty()) {
                throw new PolicyException(location + ": unknown threshold profile '"
                        + profile + "' (supported: " + String.join(", ", profiles.names()) + ")");
            }
        } else if (profile != null && !profile.isBlank()) {
            throw new PolicyException(
                    location + ": then.profile is only allowed for SET_THRESHOLD_PROFILE");
        }
        String reason = rule.then.reason == null || rule.then.reason.isBlank()
                ? id
                : rule.then.reason.trim();
        return new PolicyRule(id, rule.priority, condition, action, reason, profile);
    }

    private static PolicyCondition compileCondition(ConditionDocument document, int depth,
                                                    String location) {
        if (depth > MAX_CONDITION_DEPTH) {
            throw new PolicyException(location + ": condition nesting is too deep");
        }
        if (document == null) {
            throw new PolicyException(location + ": condition must not be null");
        }
        int logicalForms = (document.all != null ? 1 : 0)
                + (document.any != null ? 1 : 0)
                + (document.not != null ? 1 : 0);
        boolean comparisonForm = document.fact != null
                || document.op != null
                || document.value != null;
        if (logicalForms + (comparisonForm ? 1 : 0) != 1) {
            throw new PolicyException(location
                    + ": condition must have exactly one of all/any/not or fact+op+value");
        }
        if (document.all != null) {
            if (document.all.isEmpty()) {
                throw new PolicyException(location + ": all must not be empty");
            }
            List<PolicyCondition> children = new ArrayList<>();
            for (ConditionDocument child : document.all) {
                children.add(compileCondition(child, depth + 1, location));
            }
            return new PolicyCondition.All(children);
        }
        if (document.any != null) {
            if (document.any.isEmpty()) {
                throw new PolicyException(location + ": any must not be empty");
            }
            List<PolicyCondition> children = new ArrayList<>();
            for (ConditionDocument child : document.any) {
                children.add(compileCondition(child, depth + 1, location));
            }
            return new PolicyCondition.Any(children);
        }
        if (document.not != null) {
            return new PolicyCondition.Not(
                    compileCondition(document.not, depth + 1, location));
        }

        if (document.fact == null || document.fact.isBlank()) {
            throw new PolicyException(location + ": fact is required");
        }
        if (document.op == null || document.op.isBlank()) {
            throw new PolicyException(location + ": op is required");
        }
        String fact = document.fact.trim();
        if (!PolicyFactNames.isKnown(fact)) {
            throw new PolicyException(location + ": unknown fact '" + fact + "'");
        }
        PolicyOperator operator;
        try {
            operator = PolicyOperator.valueOf(document.op.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new PolicyException(location + ": unknown operator '" + document.op + "'");
        }
        Object value = document.value;
        boolean exists = operator == PolicyOperator.EXISTS;
        if (!exists && value == null) {
            throw new PolicyException(location + ": op '" + operator + "' requires a value");
        }
        if (exists && value != null) {
            throw new PolicyException(location + ": op 'exists' must not have a value");
        }
        PolicyFactNames.FactType type = PolicyFactNames.typeOf(fact)
                .orElseThrow(() -> new PolicyException(location + ": unknown fact '" + fact + "'"));
        validateValue(type, operator, value, location);
        return new PolicyCondition.Fact(fact, operator, value);
    }

    private static void validateValue(PolicyFactNames.FactType type, PolicyOperator operator,
                                      Object value, String label) {
        if (operator == PolicyOperator.EXISTS) {
            return;
        }
        if (operator == PolicyOperator.CONTAINS && type == PolicyFactNames.FactType.STRING_SET) {
            if (!(value instanceof String)) {
                throw new PolicyException(label + " requires a string value");
            }
            return;
        }
        switch (type) {
            case STRING -> {
                if (operator != PolicyOperator.EQ && operator != PolicyOperator.NEQ
                        && operator != PolicyOperator.IN && operator != PolicyOperator.CONTAINS) {
                    throw new PolicyException(label + " is not supported for a string fact");
                }
                if (operator == PolicyOperator.IN) {
                    requireScalarList(value, String.class, label);
                } else if (!(value instanceof String)) {
                    throw new PolicyException(label + " requires a string value");
                }
            }
            case NUMBER -> {
                if (operator == PolicyOperator.CONTAINS) {
                    throw new PolicyException(label + " is not supported for a numeric fact");
                }
                if (operator == PolicyOperator.IN) {
                    requireScalarList(value, Number.class, label);
                } else if (!(value instanceof Number)) {
                    throw new PolicyException(label + " requires a numeric value");
                }
            }
            case BOOLEAN -> {
                if (operator != PolicyOperator.EQ && operator != PolicyOperator.NEQ) {
                    throw new PolicyException(label + " is not supported for a boolean fact");
                }
                if (!(value instanceof Boolean)) {
                    throw new PolicyException(label + " requires a boolean value");
                }
            }
            case STRING_SET -> {
                if (operator != PolicyOperator.CONTAINS) {
                    throw new PolicyException(label + " is only supported with op 'contains'");
                }
                if (!(value instanceof String)) {
                    throw new PolicyException(label + " requires a string value");
                }
            }
        }
    }

    private static void requireScalarList(Object value, Class<?> elementType, String label) {
        if (!(value instanceof List<?> list) || list.isEmpty()) {
            throw new PolicyException(label + " requires a non-empty list value");
        }
        for (Object element : list) {
            if (!elementType.isInstance(element)) {
                throw new PolicyException(label + " has an incompatible list element: " + element);
            }
        }
    }

    private static PolicyAction parseAction(String value, String location) {
        if (value == null || value.isBlank()) {
            throw new PolicyException(location + ": then.action is required");
        }
        try {
            return PolicyAction.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new PolicyException(location + ": unknown policy action '" + value + "'");
        }
    }

    private static final class PolicyDocument {
        public int version;
        public List<RuleDocument> rules;
    }

    private static final class RuleDocument {
        public String id;
        public Integer priority;
        @com.fasterxml.jackson.annotation.JsonProperty("when")
        public ConditionDocument condition;
        @com.fasterxml.jackson.annotation.JsonProperty("then")
        public ThenDocument then;
    }

    private static final class ConditionDocument {
        public List<ConditionDocument> all;
        public List<ConditionDocument> any;
        public ConditionDocument not;
        public String fact;
        public String op;
        public Object value;
    }

    private static final class ThenDocument {
        public String action;
        public String reason;
        public String profile;
    }
}
