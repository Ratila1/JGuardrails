package io.jguardrails.policy;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.jguardrails.decision.ThresholdProfiles;
import io.jguardrails.internal.json.JsonMappers;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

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
 * <p>Format v1:</p>
 * <pre>{@code
 * version: 1
 * rules:
 *   - id: finance-admin
 *     priority: 100
 *     when:
 *       all:
 *         - { fact: user.role, op: eq, value: ADMIN }
 *         - { fact: topic, op: eq, value: FINANCE }
 *     then:
 *       action: ALLOW
 *       reason: finance-admin-policy
 * }</pre>
 */
public final class PolicyLoader {

    private static final ObjectMapper YAML = JsonMappers.yaml();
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
        Objects.requireNonNull(path, "path must not be null");
        try (InputStream stream = Files.newInputStream(path)) {
            return loadFromStream(stream);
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
        Objects.requireNonNull(resourcePath, "resourcePath must not be null");
        String normalized = resourcePath.startsWith("/") ? resourcePath : "/" + resourcePath;
        InputStream stream = PolicyLoader.class.getResourceAsStream(normalized);
        if (stream == null) {
            throw new PolicyException("Policy classpath resource not found: " + resourcePath);
        }
        try (stream) {
            return loadFromStream(stream);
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
        Objects.requireNonNull(inputStream, "inputStream must not be null");
        try {
            return compile(YAML.readValue(inputStream, PolicyDocument.class));
        } catch (JacksonException e) {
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
        Objects.requireNonNull(yaml, "yaml must not be null");
        try {
            return compile(YAML.readValue(yaml, PolicyDocument.class));
        } catch (JacksonException e) {
            throw new PolicyException("Failed to parse policy YAML", e);
        }
    }

    private static PolicySet compile(PolicyDocument document) {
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
            rules.add(compileRule(rule, i));
        }
        return new PolicySet(document.version, rules);
    }

    private static PolicyRule compileRule(RuleDocument rule, int index) {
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
            if (ThresholdProfiles.byName(profile).isEmpty()) {
                throw new PolicyException(location + ": unknown threshold profile '"
                        + profile + "' (supported: strict, balanced, monitor)");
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
        String fact = document.fact.trim();
        PolicyFactNames.FactType type = PolicyFactNames.typeOf(fact)
                .orElseThrow(() -> new PolicyException(location + ": unknown fact '" + fact + "'"));
        PolicyOperator operator = PolicyOperator.fromYaml(document.op);
        validateComparison(type, operator, document.value, fact, location);
        return new PolicyCondition.Fact(fact, operator, document.value);
    }

    private static void validateComparison(PolicyFactNames.FactType type, PolicyOperator operator,
                                           Object value, String fact, String location) {
        String label = location + ": fact '" + fact + "' with op '" + operator.id() + "'";
        if (operator == PolicyOperator.EXISTS) {
            if (value != null) {
                throw new PolicyException(label + " must not declare a value");
            }
            return;
        }
        if (value == null) {
            throw new PolicyException(label + " requires a value");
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

    // ── Strict YAML document model ───────────────────────────────────────────

    private static final class PolicyDocument {
        public int version;
        public List<RuleDocument> rules;
    }

    private static final class RuleDocument {
        public String id;
        public Integer priority;
        @JsonProperty("when")
        public ConditionDocument condition;
        @JsonProperty("then")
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
