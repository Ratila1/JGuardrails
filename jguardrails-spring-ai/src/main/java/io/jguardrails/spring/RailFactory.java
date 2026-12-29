package io.jguardrails.spring;

import io.jguardrails.config.RailDefinition;
import io.jguardrails.core.GuardrailException;
import io.jguardrails.core.RailMode;
import io.jguardrails.detectors.context.ContextualProvenanceStage;
import io.jguardrails.detectors.input.jailbreak.JailbreakDetector;
import io.jguardrails.detectors.input.length.InputLengthValidator;
import io.jguardrails.detectors.input.pii.PiiEntity;
import io.jguardrails.detectors.input.pii.PiiMasker;
import io.jguardrails.detectors.input.pii.PiiMaskingStrategy;
import io.jguardrails.detectors.input.pii.ReversiblePiiMasker;
import io.jguardrails.detectors.input.topic.TopicFilter;
import io.jguardrails.detectors.output.length.OutputLengthValidator;
import io.jguardrails.detectors.output.pii.OutputPiiScanner;
import io.jguardrails.detectors.output.toxicity.ToxicityChecker;
import io.jguardrails.pipeline.PipelineBuilder;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Builds rails from validated YAML definitions.
 *
 * <p>The factory is intentionally strict: unknown rail types, unknown config keys and
 * unsupported values fail startup instead of producing a pipeline that silently omits
 * protection.</p>
 */
final class RailFactory {

    private static final Set<String> LENGTH_KEYS = Set.of("max-characters", "max-words");
    private static final Set<String> OUTPUT_LENGTH_KEYS = Set.of("max-characters", "truncate");
    private static final Set<String> JAILBREAK_KEYS =
            Set.of("sensitivity", "mode", "multilingual-enabled");
    private static final Set<String> PII_KEYS = Set.of(
            "entities", "strategy",
            "date-like-phone-masking", "trailing-delimiter-isolation",
            "russian-code-secret-context");
    private static final Set<String> REVERSIBLE_PII_KEYS = Set.of(
            "entities",
            "date-like-phone-masking", "trailing-delimiter-isolation",
            "russian-code-secret-context");
    private static final Set<String> TOPIC_KEYS = Set.of("mode", "topics", "custom-topics");
    private static final Set<String> TOXICITY_KEYS = Set.of(
            "categories", "multilingual-enabled", "lexicon-enabled",
            "technical-object-exemptions",
            "blocklist", "block-list", "custom-block-list",
            "allowlist", "allow-list", "custom-allow-list");
    private static final Set<String> CONTEXT_KEYS = Set.of();

    private RailFactory() {}

    static int addInputRail(PipelineBuilder pipeline, RailDefinition definition) {
        String type = requireType(definition, "input");
        Map<String, Object> config = requireConfig(definition);

        switch (type) {
            case "input-length" -> {
                rejectUnknownKeys(config, LENGTH_KEYS, type);
                InputLengthValidator validator = InputLengthValidator.builder()
                        .priority(definition.getPriority())
                        .maxCharacters(intValue(config, "max-characters", 10_000, 0, type))
                        .maxWords(intValue(config, "max-words", 0, 0, type))
                        .build();
                return addInputIfEnabled(pipeline, definition, validator);
            }
            case "jailbreak-detect" -> {
                rejectUnknownKeys(config, JAILBREAK_KEYS, type);
                JailbreakDetector detector = buildJailbreakDetector(definition, config);
                return addInputIfEnabled(pipeline, definition, detector);
            }
            case "pii-mask" -> {
                rejectUnknownKeys(config, PII_KEYS, type);
                PiiMasker masker = buildPiiMasker(definition, config);
                return addInputIfEnabled(pipeline, definition, masker);
            }
            case "reversible-pii-masker", "reversible-pii-mask" -> {
                rejectUnknownKeys(config, REVERSIBLE_PII_KEYS, type);
                ReversiblePiiMasker masker = buildReversiblePiiMasker(definition, config);
                return addInputIfEnabled(pipeline, definition, masker);
            }
            case "topic-filter" -> {
                rejectUnknownKeys(config, TOPIC_KEYS, type);
                TopicFilter filter = buildTopicFilter(definition, config);
                return addInputIfEnabled(pipeline, definition, filter);
            }
            case "contextual-provenance" -> {
                rejectUnknownKeys(config, CONTEXT_KEYS, type);
                if (!definition.isEnabled()) {
                    return 0;
                }
                pipeline.addInputStage(ContextualProvenanceStage.builder()
                        .priority(definition.getPriority())
                        .build(), modeOf(definition));
                return 1;
            }
            default -> throw new GuardrailException(
                    "Unknown input rail type '" + type + "'. Supported types: "
                    + "input-length, jailbreak-detect, pii-mask, reversible-pii-mask, "
                    + "reversible-pii-masker, topic-filter, contextual-provenance");
        }
    }

    static int addOutputRail(PipelineBuilder pipeline, RailDefinition definition) {
        String type = requireType(definition, "output");
        Map<String, Object> config = requireConfig(definition);

        switch (type) {
            case "toxicity-check" -> {
                rejectUnknownKeys(config, TOXICITY_KEYS, type);
                ToxicityChecker checker = buildToxicityChecker(definition, config);
                return addOutputIfEnabled(pipeline, definition, checker);
            }
            case "output-pii-scan" -> {
                rejectUnknownKeys(config, PII_KEYS, type);
                OutputPiiScanner scanner = buildOutputPiiScanner(definition, config);
                return addOutputIfEnabled(pipeline, definition, scanner);
            }
            case "output-length" -> {
                rejectUnknownKeys(config, OUTPUT_LENGTH_KEYS, type);
                OutputLengthValidator validator = OutputLengthValidator.builder()
                        .priority(definition.getPriority())
                        .maxCharacters(intValue(config, "max-characters", 5_000, 0, type))
                        .truncate(booleanValue(config, "truncate", false, type))
                        .build();
                return addOutputIfEnabled(pipeline, definition, validator);
            }
            default -> throw new GuardrailException(
                    "Unknown output rail type '" + type + "'. Supported types: "
                    + "toxicity-check, output-pii-scan, output-length");
        }
    }

    private static JailbreakDetector buildJailbreakDetector(RailDefinition definition,
                                                            Map<String, Object> config) {
        JailbreakDetector.Builder builder = JailbreakDetector.builder()
                .priority(definition.getPriority());

        if (config.containsKey("sensitivity")) {
            builder.sensitivity(enumValue(
                    config, "sensitivity", JailbreakDetector.Sensitivity.class, "jailbreak-detect"));
        }
        if (config.containsKey("multilingual-enabled")) {
            builder.multilingualEnabled(
                    booleanValue(config, "multilingual-enabled", true, "jailbreak-detect"));
        }
        if (config.containsKey("mode")) {
            String mode = stringValue(config, "mode", "jailbreak-detect");
            if (!"PATTERN".equals(mode.trim().toUpperCase(Locale.ROOT))) {
                throw new GuardrailException(
                        "JailbreakDetector mode '" + mode
                        + "' is not implemented; only 'pattern' is supported");
            }
            builder.mode(JailbreakDetector.Mode.PATTERN);
        }
        return builder.build();
    }

    private static PiiMasker buildPiiMasker(RailDefinition definition, Map<String, Object> config) {
        PiiMasker.Builder builder = PiiMasker.builder().priority(definition.getPriority());
        applyPiiConfig(config, "pii-mask", builder::entities, builder::strategy);
        applyPiiRuleOptions(config, "pii-mask",
                builder::dateLikePhoneMasking,
                builder::trailingDelimiterIsolation,
                builder::russianCodeSecretContext);
        return builder.build();
    }

    private static ReversiblePiiMasker buildReversiblePiiMasker(
            RailDefinition definition, Map<String, Object> config) {
        ReversiblePiiMasker.Builder builder = ReversiblePiiMasker.builder()
                .priority(definition.getPriority());
        if (config.containsKey("entities")) {
            builder.entities(parseEntities(config, "reversible-pii-masker"));
        }
        applyPiiRuleOptions(config, "reversible-pii-masker",
                builder::dateLikePhoneMasking,
                builder::trailingDelimiterIsolation,
                builder::russianCodeSecretContext);
        return builder.build();
    }

    private static OutputPiiScanner buildOutputPiiScanner(RailDefinition definition,
                                                           Map<String, Object> config) {
        OutputPiiScanner.Builder builder = OutputPiiScanner.builder()
                .priority(definition.getPriority());
        applyPiiConfig(config, "output-pii-scan", builder::entities, builder::strategy);
        applyPiiRuleOptions(config, "output-pii-scan",
                builder::dateLikePhoneMasking,
                builder::trailingDelimiterIsolation,
                builder::russianCodeSecretContext);
        return builder.build();
    }

    private static void applyPiiConfig(Map<String, Object> config, String type,
                                       java.util.function.Consumer<PiiEntity[]> entityConsumer,
                                       java.util.function.Consumer<PiiMaskingStrategy> strategyConsumer) {
        if (config.containsKey("entities")) {
            entityConsumer.accept(parseEntities(config, type));
        }
        if (config.containsKey("strategy")) {
            strategyConsumer.accept(enumValue(
                    config, "strategy", PiiMaskingStrategy.class, type));
        }
    }

    private static void applyPiiRuleOptions(Map<String, Object> config, String type,
                                            java.util.function.Consumer<Boolean> dateLikePhoneConsumer,
                                            java.util.function.Consumer<Boolean> delimiterConsumer,
                                            java.util.function.Consumer<Boolean> russianCodeConsumer) {
        if (config.containsKey("date-like-phone-masking")) {
            dateLikePhoneConsumer.accept(booleanValue(
                    config, "date-like-phone-masking", true, type));
        }
        if (config.containsKey("trailing-delimiter-isolation")) {
            delimiterConsumer.accept(booleanValue(
                    config, "trailing-delimiter-isolation", true, type));
        }
        if (config.containsKey("russian-code-secret-context")) {
            russianCodeConsumer.accept(booleanValue(
                    config, "russian-code-secret-context", true, type));
        }
    }

    static Set<PiiEntity> parseReidentifyEntities(List<String> names) {
        if (names == null || names.isEmpty()) {
            return Set.of();
        }
        EnumSet<PiiEntity> entities = EnumSet.noneOf(PiiEntity.class);
        for (String name : names) {
            if (name == null || name.isBlank()) {
                throw new GuardrailException(
                        "jguardrails.reidentify-entities must not contain blank values");
            }
            PiiEntity entity = enumValue(
                    name.trim(), PiiEntity.class, "reidentify-entities", "entities");
            if (entity.isSecret()) {
                throw new GuardrailException(
                        "Automatic PII re-identification never restores secret entities: "
                                + entity.name());
            }
            entities.add(entity);
        }
        return Collections.unmodifiableSet(entities);
    }

    private static PiiEntity[] parseEntities(Map<String, Object> config, String type) {
        List<String> names = stringList(config, "entities", type);
        if (names.isEmpty()) {
            throw new GuardrailException(type + ": 'entities' must not be empty");
        }
        List<PiiEntity> entities = new ArrayList<>(names.size());
        for (String name : names) {
            entities.add(enumValue(name, PiiEntity.class, type, "entities"));
        }
        return entities.toArray(PiiEntity[]::new);
    }

    private static TopicFilter buildTopicFilter(RailDefinition definition,
                                                Map<String, Object> config) {
        TopicFilter.Builder builder = TopicFilter.builder().priority(definition.getPriority());

        if (config.containsKey("mode")) {
            builder.mode(enumValue(config, "mode", TopicFilter.Mode.class, "topic-filter"));
        }

        List<String> topics = config.containsKey("topics")
                ? stringList(config, "topics", "topic-filter") : List.of();
        if (!topics.isEmpty()) {
            builder.topics(topics.toArray(String[]::new));
        }

        Map<String, List<String>> customTopics = customTopics(config);
        for (Map.Entry<String, List<String>> entry : customTopics.entrySet()) {
            builder.customTopic(entry.getKey(), entry.getValue().toArray(String[]::new));
        }

        if (topics.isEmpty() && customTopics.isEmpty()) {
            throw new GuardrailException("topic-filter must define at least one of: topics, custom-topics");
        }
        return builder.build();
    }

    private static Map<String, List<String>> customTopics(Map<String, Object> config) {
        if (!config.containsKey("custom-topics")) {
            return Map.of();
        }
        Object value = config.get("custom-topics");
        if (!(value instanceof Map<?, ?> raw)) {
            throw new GuardrailException("topic-filter: 'custom-topics' must be a map");
        }
        Map<String, List<String>> result = new java.util.LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : raw.entrySet()) {
            if (!(entry.getKey() instanceof String name) || name.isBlank()) {
                throw new GuardrailException("topic-filter: custom topic name must not be blank");
            }
            if (!(entry.getValue() instanceof List<?> list) || list.isEmpty()) {
                throw new GuardrailException(
                        "topic-filter: custom topic '" + name + "' must define at least one keyword");
            }
            List<String> keywords = new ArrayList<>(list.size());
            for (Object keyword : list) {
                if (!(keyword instanceof String text) || text.isBlank()) {
                    throw new GuardrailException(
                            "topic-filter: keywords for custom topic '" + name
                            + "' must be non-blank strings");
                }
                keywords.add(text);
            }
            result.put(name, List.copyOf(keywords));
        }
        return result;
    }

    private static ToxicityChecker buildToxicityChecker(RailDefinition definition,
                                                        Map<String, Object> config) {
        ToxicityChecker.Builder builder = ToxicityChecker.builder()
                .priority(definition.getPriority());

        if (config.containsKey("categories")) {
            List<String> names = stringList(config, "categories", "toxicity-check");
            if (names.isEmpty()) {
                throw new GuardrailException("toxicity-check: 'categories' must not be empty");
            }
            List<ToxicityChecker.Category> categories = new ArrayList<>(names.size());
            for (String name : names) {
                categories.add(enumValue(
                        name, ToxicityChecker.Category.class, "toxicity-check", "categories"));
            }
            builder.categories(categories.toArray(ToxicityChecker.Category[]::new));
        }
        if (config.containsKey("multilingual-enabled")) {
            builder.multilingualEnabled(
                    booleanValue(config, "multilingual-enabled", true, "toxicity-check"));
        }
        if (config.containsKey("lexicon-enabled")) {
            builder.lexiconEnabled(
                    booleanValue(config, "lexicon-enabled", true, "toxicity-check"));
        }
        if (config.containsKey("technical-object-exemptions")) {
            builder.technicalObjectExemptions(
                    booleanValue(config, "technical-object-exemptions", true, "toxicity-check"));
        }
        for (String key : List.of("blocklist", "block-list", "custom-block-list")) {
            if (config.containsKey(key)) {
                builder.blocklist(stringList(config, key, "toxicity-check"));
            }
        }
        for (String key : List.of("allowlist", "allow-list", "custom-allow-list")) {
            if (config.containsKey(key)) {
                builder.allowlist(stringList(config, key, "toxicity-check"));
            }
        }
        return builder.build();
    }

    private static int addInputIfEnabled(PipelineBuilder pipeline, RailDefinition definition,
                                         io.jguardrails.core.InputRail rail) {
        if (!definition.isEnabled()) {
            return 0;
        }
        pipeline.addInputRail(rail, modeOf(definition));
        return 1;
    }

    private static int addOutputIfEnabled(PipelineBuilder pipeline, RailDefinition definition,
                                          io.jguardrails.core.OutputRail rail) {
        if (!definition.isEnabled()) {
            return 0;
        }
        pipeline.addOutputRail(rail, modeOf(definition));
        return 1;
    }

    static RailMode modeOf(RailDefinition definition) {
        try {
            return RailMode.from(definition.getMode());
        } catch (IllegalArgumentException e) {
            throw new GuardrailException(
                    "Invalid mode for rail '" + definition.getType() + "': " + e.getMessage(), e);
        }
    }

    private static String requireType(RailDefinition definition, String phase) {
        if (definition == null) {
            throw new GuardrailException("Null " + phase + " rail definition");
        }
        String type = definition.getType();
        if (type == null || type.isBlank()) {
            throw new GuardrailException("Missing rail type in " + phase + " rails");
        }
        return type.trim();
    }

    private static Map<String, Object> requireConfig(RailDefinition definition) {
        if (definition.getConfig() == null) {
            throw new GuardrailException(
                    "Rail '" + definition.getType() + "' has a null config map");
        }
        return definition.getConfig();
    }

    private static void rejectUnknownKeys(Map<String, Object> config, Set<String> allowed,
                                          String type) {
        for (String key : config.keySet()) {
            if (!allowed.contains(key)) {
                throw new GuardrailException(
                        "Unknown config key '" + key + "' for rail type '" + type
                        + "'. Allowed keys: " + allowed);
            }
        }
    }

    private static String stringValue(Map<String, Object> config, String key, String type) {
        Object value = config.get(key);
        if (!(value instanceof String text) || text.isBlank()) {
            throw new GuardrailException(
                    type + ": '" + key + "' must be a non-blank string");
        }
        return text;
    }

    private static boolean booleanValue(Map<String, Object> config, String key,
                                        boolean defaultValue, String type) {
        Object value = config.get(key);
        if (value == null) {
            return defaultValue;
        }
        if (value instanceof Boolean bool) {
            return bool;
        }
        if (value instanceof String text) {
            if ("true".equalsIgnoreCase(text.trim())) return true;
            if ("false".equalsIgnoreCase(text.trim())) return false;
        }
        throw new GuardrailException(type + ": '" + key + "' must be true or false");
    }

    private static int intValue(Map<String, Object> config, String key, int defaultValue,
                                int minimum, String type) {
        Object value = config.get(key);
        if (value == null) {
            return defaultValue;
        }
        int parsed;
        if (value instanceof Number number) {
            parsed = number.intValue();
        } else if (value instanceof String text) {
            try {
                parsed = Integer.parseInt(text.trim());
            } catch (NumberFormatException e) {
                throw new GuardrailException(type + ": '" + key + "' must be an integer", e);
            }
        } else {
            throw new GuardrailException(type + ": '" + key + "' must be an integer");
        }
        if (parsed < minimum) {
            throw new GuardrailException(
                    type + ": '" + key + "' must be >= " + minimum + " (was " + parsed + ")");
        }
        return parsed;
    }

    private static List<String> stringList(Map<String, Object> config, String key, String type) {
        Object value = config.get(key);
        if (value instanceof String text) {
            if (text.isBlank()) {
                throw new GuardrailException(type + ": '" + key + "' must not contain blank values");
            }
            return List.of(text.trim());
        }
        if (!(value instanceof List<?> list)) {
            throw new GuardrailException(type + ": '" + key + "' must be a list of strings");
        }
        List<String> result = new ArrayList<>(list.size());
        for (Object item : list) {
            if (!(item instanceof String text) || text.isBlank()) {
                throw new GuardrailException(
                        type + ": '" + key + "' must contain only non-blank strings");
            }
            result.add(text.trim());
        }
        return List.copyOf(result);
    }

    private static <E extends Enum<E>> E enumValue(Map<String, Object> config, String key,
                                                    Class<E> enumType, String type) {
        String value = stringValue(config, key, type);
        return enumValue(value, enumType, type, key);
    }

    private static <E extends Enum<E>> E enumValue(String value, Class<E> enumType,
                                                    String type, String key) {
        String normalized = value.trim().replace('-', '_').toUpperCase(Locale.ROOT);
        try {
            return Enum.valueOf(enumType, normalized);
        } catch (IllegalArgumentException e) {
            throw new GuardrailException(
                    type + ": invalid value '" + value + "' for '" + key + "'", e);
        }
    }
}
