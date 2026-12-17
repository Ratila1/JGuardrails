package io.jguardrails.detectors.config;

import io.jguardrails.detectors.engine.CompositePatternEngine;
import io.jguardrails.detectors.engine.KeywordAutomatonEngine;
import io.jguardrails.detectors.engine.PatternSpec;
import io.jguardrails.detectors.engine.RegexPatternEngine;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Loads and compiles regex patterns and keyword lists from YAML configuration files.
 *
 * <h2>Bundled resources</h2>
 * <p>Default patterns ship inside the JAR under {@code io/jguardrails/detectors/} and are
 * loaded via the classloader.  The resource paths are exposed as constants
 * ({@link #JAILBREAK_RESOURCE}, {@link #TOXICITY_RESOURCE}, etc.).</p>
 *
 * <h2>User override / extension</h2>
 * <p>Call {@link #loadPatternsFromFile(Path, String)} to load patterns from a user-supplied
 * YAML file that follows the same structure as the bundled resources.  Use
 * {@link #merge(List, List)} to combine user patterns with the defaults.</p>
 *
 * <h2>YAML format — pattern sections (jailbreak / toxicity)</h2>
 * <pre>{@code
 * section_name:
 *   - id: HUMAN_READABLE_ID
 *     flags: CI          # CI | U | UC | NONE  (defaults to CI when absent)
 *     pattern: "\\bexample\\b"
 * }</pre>
 *
 * <h2>YAML format — keyword sections (multilingual)</h2>
 * <pre>{@code
 * zh:
 *   - "keyword1"
 *   - "keyword2"
 * ja:
 *   - "keyword3"
 * }</pre>
 *
 * <h2>YAML format — PII entity patterns</h2>
 * <pre>{@code
 * EMAIL:
 *   flags: NONE
 *   pattern: "[a-zA-Z0-9._%+\\-]+@[a-zA-Z0-9.\\-]+\\.[a-zA-Z]{2,}"
 * }</pre>
 *
 * <h2>Flag abbreviations</h2>
 * <ul>
 *   <li>{@code CI}   — {@link Pattern#CASE_INSENSITIVE}</li>
 *   <li>{@code U}    — {@code CASE_INSENSITIVE | UNICODE_CASE}</li>
 *   <li>{@code UC}   — {@code CASE_INSENSITIVE | UNICODE_CASE | UNICODE_CHARACTER_CLASS}</li>
 *   <li>{@code NONE} — no flags (compile with Java default behaviour)</li>
 * </ul>
 */
public final class PatternLoader {

    private static final Logger log = LoggerFactory.getLogger(PatternLoader.class);

    private PatternLoader() {}

    // ── Bundled resource paths ────────────────────────────────────────────────

    /** Classpath path to the bundled jailbreak pattern definitions. */
    public static final String JAILBREAK_RESOURCE =
            "io/jguardrails/detectors/jailbreak-patterns.yml";

    /** Classpath path to the bundled toxicity pattern definitions. */
    public static final String TOXICITY_RESOURCE =
            "io/jguardrails/detectors/toxicity-patterns.yml";

    /** Classpath path to the bundled PII pattern definitions. */
    public static final String PII_RESOURCE =
            "io/jguardrails/detectors/pii-patterns.yml";

    /** Classpath path to the bundled multilingual jailbreak keywords. */
    public static final String ML_JAILBREAK_RESOURCE =
            "io/jguardrails/detectors/multilingual-jailbreak-keywords.yml";

    /** Classpath path to the bundled multilingual toxicity keywords. */
    public static final String ML_TOXICITY_RESOURCE =
            "io/jguardrails/detectors/multilingual-toxicity-keywords.yml";

    // ── Classpath loading ─────────────────────────────────────────────────────

    /**
     * Loads and compiles patterns from a bundled classpath resource, navigating to the
     * top-level key {@code sectionKey}.
     *
     * @param resource   classpath-relative resource path (no leading {@code /})
     * @param sectionKey top-level YAML key whose value is the list of pattern entries
     * @return immutable list of compiled patterns
     * @throws IllegalStateException if the resource is not found or the YAML is malformed
     */
    public static List<Pattern> loadPatterns(String resource, String sectionKey) {
        Map<String, Object> yaml = loadYamlResource(resource);
        return compileSection(yaml, sectionKey, resource);
    }

    /**
     * Loads all keywords from a multilingual keywords resource and returns them as a
     * flat combined list (all languages merged in declaration order).
     *
     * @param resource classpath-relative resource path
     * @return immutable combined keyword list
     */
    public static List<String> loadAllKeywords(String resource) {
        Map<String, Object> yaml = loadYamlResource(resource);
        return collectAllKeywords(yaml, resource);
    }

    /**
     * Loads keywords for a specific section (language) from a bundled classpath resource.
     *
     * @param resource   classpath-relative resource path
     * @param sectionKey top-level YAML key whose value is a list of strings (e.g. {@code "zh"})
     * @return immutable keyword list for that section; empty if section not found
     */
    public static List<String> loadKeywords(String resource, String sectionKey) {
        Map<String, Object> yaml = loadYamlResource(resource);
        return getKeywordSection(yaml, sectionKey, resource);
    }

    /**
     * Loads categorized keywords from the given language sections.
     *
     * <p>Use this for keyword resources whose language section is a map of
     * {@code category -> [keyword, ...]}, such as the multilingual toxicity resource. Keywords
     * from all requested languages are merged per category. Flat language sections are not
     * accepted by this method.</p>
     *
     * @param resource      classpath-relative resource path
     * @param languageKeys  language section keys to merge (for example {@code "zh"}, {@code "ja"})
     * @return immutable map of category name to keywords, preserving declaration order
     */
    public static Map<String, List<String>> loadCategorizedKeywords(String resource,
                                                                    String... languageKeys) {
        Map<String, Object> yaml = loadYamlResource(resource);
        Map<String, List<String>> grouped = new LinkedHashMap<>();
        for (String language : languageKeys) {
            Object section = yaml.get(language);
            if (section == null) {
                log.warn("Keyword section '{}' not found in '{}'; skipping", language, resource);
                continue;
            }
            if (!(section instanceof Map<?, ?> categories)) {
                throw new IllegalStateException(
                        "Keyword section '" + language + "' in '" + resource
                        + "' must be a category map, not " + section.getClass().getSimpleName());
            }
            for (Map.Entry<?, ?> entry : categories.entrySet()) {
                String category = String.valueOf(entry.getKey());
                if (category.isBlank()) {
                    throw new IllegalStateException(
                            "Blank keyword category in '" + resource + "' section '" + language + "'");
                }
                List<String> keywords = new ArrayList<>();
                collectStrings(entry.getValue(), keywords, resource, language + "." + category);
                grouped.computeIfAbsent(category, ignored -> new ArrayList<>()).addAll(keywords);
            }
        }
        Map<String, List<String>> result = new LinkedHashMap<>();
        grouped.forEach((category, keywords) -> result.put(category, List.copyOf(keywords)));
        return Collections.unmodifiableMap(result);
    }

    /**
     * Loads per-entity PII patterns from a bundled classpath resource.
     * Keys in the returned map correspond to {@link io.jguardrails.detectors.input.pii.PiiEntity}
     * names (e.g. {@code "EMAIL"}, {@code "CREDIT_CARD"}).
     *
     * @param resource classpath-relative resource path
     * @return immutable map: entity name → compiled pattern
     */
    public static Map<String, Pattern> loadPiiPatterns(String resource) {
        Map<String, Object> yaml = loadYamlResource(resource);
        return compilePiiPatterns(yaml, resource);
    }

    /**
     * Loads {@link PatternSpec} descriptors (id + category) from a bundled classpath resource,
     * navigating to the top-level key {@code sectionKey}.  The category of each spec is set to
     * {@code sectionKey}.  Unlike {@link #loadPatterns}, this method preserves pattern ids and
     * does not compile the regex.
     *
     * @param resource   classpath-relative resource path
     * @param sectionKey top-level YAML key
     * @return immutable list of specs; empty if section not found
     */
    public static List<PatternSpec> loadSpecs(String resource, String sectionKey) {
        Map<String, Object> yaml = loadYamlResource(resource);
        return buildSpecList(yaml, sectionKey, resource);
    }

    /**
     * Builds a {@link RegexPatternEngine} pre-populated with all patterns from the specified
     * sections of a bundled classpath resource.  Multiple sections are merged into a single
     * engine; id collisions from later sections override earlier ones.
     *
     * @param resource    classpath-relative resource path
     * @param sectionKeys one or more top-level YAML keys to include
     * @return engine containing all compiled patterns from the requested sections
     */
    public static RegexPatternEngine buildRegexEngine(String resource, String... sectionKeys) {
        Map<String, Object> yaml = loadYamlResource(resource);
        RegexPatternEngine.Builder b = RegexPatternEngine.builder();
        for (String key : sectionKeys) {
            addSectionToEngine(yaml, key, resource, b);
        }
        return b.build();
    }

    /**
     * Loads {@link PatternSpec} descriptors from a user-supplied YAML file.
     *
     * @param file       path to the YAML file
     * @param sectionKey top-level YAML key
     * @return immutable list of specs; empty if section not found
     */
    public static List<PatternSpec> loadSpecsFromFile(Path file, String sectionKey) {
        Map<String, Object> yaml = loadYamlFile(file);
        return buildSpecList(yaml, sectionKey, file.toString());
    }

    /**
     * Builds a {@link RegexPatternEngine} from a single section of a user-supplied YAML file.
     *
     * @param file       path to the YAML file
     * @param sectionKey top-level YAML key to load
     * @return engine containing compiled patterns from that section
     */
    public static RegexPatternEngine buildRegexEngineFromFile(Path file, String sectionKey) {
        Map<String, Object> yaml = loadYamlFile(file);
        RegexPatternEngine.Builder b = RegexPatternEngine.builder();
        addSectionToEngine(yaml, sectionKey, file.toString(), b);
        return b.build();
    }

    /**
     * Builds a {@link RegexPatternEngine} from the PII patterns resource, using entity names
     * (e.g. {@code "EMAIL"}, {@code "PHONE"}) as pattern ids.
     *
     * @param resource classpath-relative PII resource path
     * @return engine keyed by PII entity name
     */
    public static RegexPatternEngine buildPiiRegexEngine(String resource) {
        return new RegexPatternEngine(loadPiiPatterns(resource));
    }

    /**
     * Loads PII entity {@link PatternSpec} descriptors from a bundled PII resource.
     * Each spec has {@code category = "pii"} and {@code id = entity name}.
     *
     * @param resource classpath-relative PII resource path
     * @return immutable list of PII specs
     */
    public static List<PatternSpec> loadPiiSpecs(String resource) {
        Map<String, Object> yaml = loadYamlResource(resource);
        List<PatternSpec> specs = new ArrayList<>(yaml.size());
        for (String entityName : yaml.keySet()) {
            specs.add(new PatternSpec(entityName, "pii"));
        }
        return List.copyOf(specs);
    }

    /**
     * Builds a {@link KeywordAutomatonEngine} pre-populated with all {@code type: KEYWORD}
     * entries from the specified sections of a bundled classpath resource.
     *
     * @param resource    classpath-relative resource path
     * @param sectionKeys one or more top-level YAML keys to include
     * @return engine containing all keyword entries from the requested sections
     */
    public static KeywordAutomatonEngine buildKeywordEngine(String resource, String... sectionKeys) {
        Map<String, Object> yaml = loadYamlResource(resource);
        Map<String, String> keywords = new LinkedHashMap<>();
        for (String key : sectionKeys) {
            keywords.putAll(collectKeywordSection(yaml, key, resource));
        }
        return new KeywordAutomatonEngine(keywords);
    }

    /**
     * Builds a {@link KeywordAutomatonEngine} from a single section of a user-supplied YAML file.
     *
     * @param file       path to the YAML file
     * @param sectionKey top-level YAML key to load
     * @return engine containing keyword entries from that section
     */
    public static KeywordAutomatonEngine buildKeywordEngineFromFile(Path file, String sectionKey) {
        Map<String, Object> yaml = loadYamlFile(file);
        return new KeywordAutomatonEngine(collectKeywordSection(yaml, sectionKey, file.toString()));
    }

    /**
     * Builds a {@link CompositePatternEngine} pre-populated with all patterns from the
     * specified sections of a bundled classpath resource.
     * {@code type: REGEX} entries go to the {@link RegexPatternEngine};
     * {@code type: KEYWORD} entries go to the {@link KeywordAutomatonEngine}.
     *
     * @param resource    classpath-relative resource path
     * @param sectionKeys one or more top-level YAML keys to include
     * @return composite engine wrapping both sub-engines
     */
    public static CompositePatternEngine buildCompositeEngine(String resource,
                                                              String... sectionKeys) {
        RegexPatternEngine   rx  = buildRegexEngine(resource, sectionKeys);
        KeywordAutomatonEngine kw = buildKeywordEngine(resource, sectionKeys);
        return new CompositePatternEngine(rx, kw);
    }

    /**
     * Builds a {@link CompositePatternEngine} from a single section of a user-supplied YAML file.
     *
     * @param file       path to the YAML file
     * @param sectionKey top-level YAML key to load
     * @return composite engine for that section
     */
    public static CompositePatternEngine buildCompositeEngineFromFile(Path file,
                                                                      String sectionKey) {
        RegexPatternEngine    rx  = buildRegexEngineFromFile(file, sectionKey);
        KeywordAutomatonEngine kw = buildKeywordEngineFromFile(file, sectionKey);
        return new CompositePatternEngine(rx, kw);
    }

    // ── File-system loading ───────────────────────────────────────────────────

    /**
     * Loads and compiles patterns from a user-supplied YAML file.
     * The file must follow the same structure as the bundled pattern resources.
     *
     * @param file       path to the YAML file
     * @param sectionKey top-level YAML key to navigate to
     * @return immutable list of compiled patterns
     * @throws IllegalStateException if the file cannot be read or the YAML is malformed
     */
    public static List<Pattern> loadPatternsFromFile(Path file, String sectionKey) {
        Map<String, Object> yaml = loadYamlFile(file);
        return compileSection(yaml, sectionKey, file.toString());
    }

    /**
     * Loads all keywords from a user-supplied YAML file (same format as the bundled
     * multilingual keyword resources).
     *
     * @param file path to the YAML file
     * @return immutable combined keyword list
     */
    public static List<String> loadAllKeywordsFromFile(Path file) {
        Map<String, Object> yaml = loadYamlFile(file);
        return collectAllKeywords(yaml, file.toString());
    }

    /**
     * Loads keywords for a specific section (language) from a user-supplied YAML file.
     *
     * @param file       path to the YAML file
     * @param sectionKey top-level YAML key whose value is a list of strings
     * @return immutable keyword list for that section; empty if section not found
     */
    public static List<String> loadKeywordsFromFile(Path file, String sectionKey) {
        Map<String, Object> yaml = loadYamlFile(file);
        return getKeywordSection(yaml, sectionKey, file.toString());
    }

    /**
     * Loads per-entity PII patterns from a user-supplied YAML file.
     *
     * @param file path to the YAML file
     * @return immutable map: entity name → compiled pattern
     */
    public static Map<String, Pattern> loadPiiPatternsFromFile(Path file) {
        Map<String, Object> yaml = loadYamlFile(file);
        return compilePiiPatterns(yaml, file.toString());
    }

    // ── Merge ─────────────────────────────────────────────────────────────────

    /**
     * Returns a new immutable list containing all patterns from {@code base} followed by
     * all patterns from {@code extra}.  Use this to extend a default pattern list with
     * user-supplied additions.
     *
     * @param base  default (bundled) patterns
     * @param extra additional (user-supplied) patterns
     * @return merged immutable list
     */
    public static List<Pattern> merge(List<Pattern> base, List<Pattern> extra) {
        List<Pattern> merged = new ArrayList<>(base.size() + extra.size());
        merged.addAll(base);
        merged.addAll(extra);
        return List.copyOf(merged);
    }

    // ── Flag parsing ──────────────────────────────────────────────────────────

    /**
     * Converts a flag abbreviation string to a {@link Pattern} flags integer.
     *
     * <table border="1">
     *   <caption>Supported flag abbreviations</caption>
     *   <tr><th>String</th><th>Compiled value</th></tr>
     *   <tr><td>{@code CI}</td>
     *       <td>{@link Pattern#CASE_INSENSITIVE}</td></tr>
     *   <tr><td>{@code U}</td>
     *       <td>{@code CASE_INSENSITIVE | UNICODE_CASE}</td></tr>
     *   <tr><td>{@code UC}</td>
     *       <td>{@code CASE_INSENSITIVE | UNICODE_CASE | UNICODE_CHARACTER_CLASS}</td></tr>
     *   <tr><td>{@code NONE} / {@code DEFAULT} / blank</td>
     *       <td>{@code 0} (no flags)</td></tr>
     * </table>
     *
     * @param flags flag abbreviation (case-insensitive); {@code null} treated as {@code CI}
     * @return compiled flags integer
     * @throws IllegalArgumentException for unrecognised abbreviations
     */
    public static int parseFlags(String flags) {
        if (flags == null || flags.isBlank()) return Pattern.CASE_INSENSITIVE;
        return switch (flags.toUpperCase(Locale.ROOT).strip()) {
            case "NONE", "DEFAULT" -> 0;
            case "CI"              -> Pattern.CASE_INSENSITIVE;
            case "U"               -> Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
            case "UC"              -> Pattern.CASE_INSENSITIVE
                                    | Pattern.UNICODE_CASE
                                    | Pattern.UNICODE_CHARACTER_CLASS;
            default -> throw new IllegalArgumentException(
                    "Unknown pattern flag abbreviation: '" + flags
                    + "'. Supported values: CI, U, UC, NONE.");
        };
    }

    // ── Private helpers ───────────────────────────────────────────────────────

    private static List<Pattern> compileSection(
            Map<String, Object> yaml, String key, String source) {
        List<Map<String, Object>> entries = patternEntries(yaml, key, source);
        if (entries == null) {
            log.warn("Pattern section '{}' not found in '{}'; returning empty list", key, source);
            return List.of();
        }
        List<Pattern> compiled = new ArrayList<>(entries.size());
        Set<String> ids = new HashSet<>();
        for (int i = 0; i < entries.size(); i++) {
            Map<String, Object> entry = entries.get(i);
            String id = requireId(entry, source, key, i, ids);
            String pat = requirePattern(entry, source, key, i);
            PatternSpec.Type type = parseType(entry, source, key, i);
            if (type == PatternSpec.Type.KEYWORD) continue;
            String flags = entry.containsKey("flags")
                    ? String.valueOf(entry.get("flags")) : "CI";
            try {
                compiled.add(Pattern.compile(pat, parseFlags(flags)));
            } catch (PatternSyntaxException ex) {
                log.error("Invalid regex for id='{}' in '{}': {}", id, source, ex.getMessage());
                throw new IllegalStateException(
                        "Invalid regex pattern id='" + id + "' in " + source, ex);
            }
        }
        return List.copyOf(compiled);
    }

    private static List<String> collectAllKeywords(Map<String, Object> yaml, String source) {
        List<String> all = new ArrayList<>();
        for (Map.Entry<String, Object> entry : yaml.entrySet()) {
            collectStrings(entry.getValue(), all, source, entry.getKey());
        }
        return List.copyOf(all);
    }

    private static List<String> getKeywordSection(
            Map<String, Object> yaml, String sectionKey, String source) {
        Object section = yaml.get(sectionKey);
        if (section == null) {
            log.warn("Keyword section '{}' not found in '{}'; returning empty list", sectionKey, source);
            return List.of();
        }
        List<String> keywords = new ArrayList<>();
        collectStrings(section, keywords, source, sectionKey);
        return List.copyOf(keywords);
    }

    private static List<PatternSpec> buildSpecList(
            Map<String, Object> yaml, String key, String source) {
        List<Map<String, Object>> entries = patternEntries(yaml, key, source);
        if (entries == null) {
            log.warn("Pattern section '{}' not found in '{}'; returning empty spec list", key, source);
            return List.of();
        }
        List<PatternSpec> specs = new ArrayList<>(entries.size());
        Set<String> ids = new HashSet<>();
        for (int i = 0; i < entries.size(); i++) {
            Map<String, Object> entry = entries.get(i);
            String id = requireId(entry, source, key, i, ids);
            requirePattern(entry, source, key, i);
            PatternSpec.Type type = parseType(entry, source, key, i);
            specs.add(new PatternSpec(id, key, type));   // category = section key
        }
        return List.copyOf(specs);
    }

    private static void addSectionToEngine(
            Map<String, Object> yaml, String key, String source,
            RegexPatternEngine.Builder builder) {
        List<Map<String, Object>> entries = patternEntries(yaml, key, source);
        if (entries == null) {
            log.warn("Pattern section '{}' not found in '{}'; skipping for engine", key, source);
            return;
        }
        Set<String> ids = new HashSet<>();
        for (int i = 0; i < entries.size(); i++) {
            Map<String, Object> entry = entries.get(i);
            String id = requireId(entry, source, key, i, ids);
            String pat = requirePattern(entry, source, key, i);
            PatternSpec.Type type = parseType(entry, source, key, i);
            if (type == PatternSpec.Type.KEYWORD) continue;
            String flags = entry.containsKey("flags")
                    ? String.valueOf(entry.get("flags")) : "CI";
            try {
                builder.register(id, Pattern.compile(pat, parseFlags(flags)));
            } catch (PatternSyntaxException ex) {
                log.error("Invalid regex for id='{}' in '{}': {}", id, source, ex.getMessage());
                throw new IllegalStateException(
                        "Invalid regex pattern id='" + id + "' in " + source, ex);
            }
        }
    }

    private static Map<String, String> collectKeywordSection(
            Map<String, Object> yaml, String key, String source) {
        List<Map<String, Object>> entries = patternEntries(yaml, key, source);
        if (entries == null) {
            log.debug("Pattern section '{}' not found in '{}'; no keywords collected", key, source);
            return Map.of();
        }
        Map<String, String> result = new LinkedHashMap<>();
        Set<String> ids = new HashSet<>();
        for (int i = 0; i < entries.size(); i++) {
            Map<String, Object> entry = entries.get(i);
            String id = requireId(entry, source, key, i, ids);
            String pattern = requirePattern(entry, source, key, i);
            PatternSpec.Type type = parseType(entry, source, key, i);
            if (type != PatternSpec.Type.KEYWORD) continue;
            result.put(id, pattern);
        }
        return result;
    }

    private static List<Map<String, Object>> patternEntries(
            Map<String, Object> yaml, String key, String source) {
        Object section = yaml.get(key);
        if (section == null) return null;
        if (!(section instanceof List<?> rawEntries)) {
            throw new IllegalStateException(
                    "Pattern section '" + key + "' in '" + source
                    + "' must be a list, not " + section.getClass().getSimpleName());
        }
        List<Map<String, Object>> entries = new ArrayList<>(rawEntries.size());
        for (int i = 0; i < rawEntries.size(); i++) {
            Object raw = rawEntries.get(i);
            if (!(raw instanceof Map<?, ?> map)) {
                throw new IllegalStateException(
                        "Pattern entry " + i + " in '" + source + "' section '" + key
                        + "' must be a map");
            }
            Map<String, Object> entry = new LinkedHashMap<>();
            for (Map.Entry<?, ?> field : map.entrySet()) {
                if (!(field.getKey() instanceof String fieldName)) {
                    throw new IllegalStateException(
                            "Pattern entry " + i + " in '" + source + "' section '" + key
                            + "' has a non-string key");
                }
                entry.put(fieldName, field.getValue());
            }
            entries.add(entry);
        }
        return entries;
    }

    private static String requireId(Map<String, Object> entry, String source, String section,
                                    int index, Set<String> seenIds) {
        Object value = entry.get("id");
        if (!(value instanceof String id) || id.isBlank()) {
            throw new IllegalStateException(
                    "Missing or blank 'id' at " + source + " section '" + section
                    + "', entry " + index);
        }
        id = id.trim();
        if (!seenIds.add(id)) {
            throw new IllegalStateException(
                    "Duplicate pattern id '" + id + "' in " + source + " section '" + section + "'");
        }
        return id;
    }

    private static String requirePattern(Map<String, Object> entry, String source, String section,
                                         int index) {
        Object value = entry.get("pattern");
        if (!(value instanceof String pattern) || pattern.isBlank()) {
            throw new IllegalStateException(
                    "Missing or blank 'pattern' at " + source + " section '" + section
                    + "', entry " + index);
        }
        return pattern.trim();
    }

    private static PatternSpec.Type parseType(Map<String, Object> entry, String source,
                                              String section, int index) {
        Object value = entry.get("type");
        if (value == null) return PatternSpec.Type.REGEX;
        if (!(value instanceof String type) || type.isBlank()) {
            throw new IllegalStateException(
                    "Blank 'type' at " + source + " section '" + section + "', entry " + index);
        }
        try {
            return PatternSpec.Type.valueOf(type.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException(
                    "Unknown pattern type '" + value + "' at " + source + " section '" + section
                    + "', entry " + index + ". Supported values: REGEX, KEYWORD", e);
        }
    }

    private static void collectStrings(Object node, List<String> out, String source, String path) {
        if (node instanceof String keyword) {
            if (keyword.isBlank()) {
                throw new IllegalStateException(
                        "Blank keyword at " + source + " section '" + path + "'");
            }
            out.add(keyword);
            return;
        }
        if (node instanceof List<?> list) {
            for (Object item : list) {
                collectStrings(item, out, source, path);
            }
            return;
        }
        if (node instanceof Map<?, ?> map) {
            for (Object value : map.values()) {
                collectStrings(value, out, source, path);
            }
            return;
        }
        throw new IllegalStateException(
                "Expected keyword string, list or category map at " + source
                + " section '" + path + "', found "
                + (node == null ? "null" : node.getClass().getSimpleName()));
    }

    private static Map<String, Pattern> compilePiiPatterns(
            Map<String, Object> yaml, String source) {
        Map<String, Pattern> result = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : yaml.entrySet()) {
            String entityName = entry.getKey();
            if (entityName == null || entityName.isBlank()) {
                throw new IllegalStateException("Blank PII entity name in " + source);
            }
            if (!(entry.getValue() instanceof Map<?, ?> def)) {
                throw new IllegalStateException(
                        "PII entity '" + entityName + "' in " + source + " must be a map");
            }
            Object patternValue = def.get("pattern");
            if (!(patternValue instanceof String pattern) || pattern.isBlank()) {
                throw new IllegalStateException(
                        "Missing or blank 'pattern' for PII entity '" + entityName + "' in " + source);
            }
            String flags = def.containsKey("flags")
                    ? String.valueOf(def.get("flags")) : "NONE";
            try {
                result.put(entityName, Pattern.compile(pattern.trim(), parseFlags(flags)));
            } catch (PatternSyntaxException ex) {
                log.error("Invalid PII regex for entity '{}' in '{}': {}",
                        entityName, source, ex.getMessage());
                throw new IllegalStateException(
                        "Invalid PII pattern for entity '" + entityName + "' in " + source, ex);
            }
        }
        return Map.copyOf(result);
    }

    private static Map<String, Object> loadYamlResource(String resource) {
        ClassLoader cl = Thread.currentThread().getContextClassLoader();
        InputStream in = (cl != null) ? cl.getResourceAsStream(resource) : null;
        if (in == null) {
            in = PatternLoader.class.getClassLoader().getResourceAsStream(resource);
        }
        if (in == null) {
            throw new IllegalStateException(
                    "Pattern resource not found on classpath: " + resource);
        }
        return parseYaml(in, resource);
    }

    private static Map<String, Object> loadYamlFile(Path file) {
        try (InputStream in = Files.newInputStream(file)) {
            return parseYaml(in, file.toString());
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to read pattern file: " + file, ex);
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> parseYaml(InputStream in, String source) {
        try (in) {
            Map<String, Object> result = new Yaml().load(in);
            if (result == null) {
                throw new IllegalStateException("Pattern source is empty: " + source);
            }
            return result;
        } catch (IOException ex) {
            throw new IllegalStateException(
                    "Failed to close YAML stream for: " + source, ex);
        }
    }
}
