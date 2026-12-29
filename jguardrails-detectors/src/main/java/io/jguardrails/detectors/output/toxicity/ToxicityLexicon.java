package io.jguardrails.detectors.output.toxicity;

import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Loads the curated whole-word toxicity lexicon and provides BLOCK / REVIEW matching.
 *
 * <p>Terms are matched only as whole words or whole whitespace-separated phrases using
 * Unicode letter/digit boundaries. English and Russian wordforms are generated for
 * single-word entries (or supplied explicitly for irregular forms and phrases).</p>
 */
public final class ToxicityLexicon {

    /** Classpath resource containing the bundled lexicon. */
    public static final String RESOURCE = "io/jguardrails/detectors/toxicity-lexicon.yml";

    /** Toxicity enforcement level. */
    public enum Level {
        /** Unambiguous insult/slur/profanity or direct threat phrase. */
        BLOCK,
        /** Ambiguous word that should stop for review rather than hard deny. */
        REVIEW
    }

    /** A single normalized lexicon entry. */
    public record Entry(
            Level level,
            String language,
            String category,
            String term,
            List<String> forms,
            String source) {
        public Entry {
            Objects.requireNonNull(level, "level must not be null");
            Objects.requireNonNull(language, "language must not be null");
            Objects.requireNonNull(category, "category must not be null");
            Objects.requireNonNull(term, "term must not be null");
            forms = forms == null ? List.of() : List.copyOf(forms);
            Objects.requireNonNull(source, "source must not be null");
        }
    }

    /** A match found in a text. Offsets refer to the supplied text. */
    public record Match(
            Level level,
            String category,
            String patternId,
            String term,
            String source,
            int start,
            int end,
            String matchedText) {
    }

    private static final Pattern NORMALIZE_WHITESPACE = Pattern.compile("\\s+");
    private static final ToxicityLexicon DEFAULT = loadBundled();

    private final List<CompiledGroup> groups;
    private final List<Entry> entries;

    private ToxicityLexicon(List<Entry> entries) {
        this.entries = List.copyOf(entries);
        this.groups = compile(entries);
    }

    /** @return the bundled lexicon */
    public static ToxicityLexicon defaultLexicon() {
        return DEFAULT;
    }

    /**
     * Builds a lexicon containing only user-supplied custom BLOCK terms.
     *
     * @param terms custom whole-word/phrase block list
     * @return custom-only lexicon
     */
    public static ToxicityLexicon customBlocklist(Collection<String> terms) {
        List<Entry> entries = new ArrayList<>();
        int index = 0;
        if (terms != null) {
            for (String raw : terms) {
                if (raw == null || raw.isBlank()) {
                    continue;
                }
                String term = raw.trim();
                entries.add(new Entry(Level.BLOCK, detectLanguage(term), "custom", term,
                        null, "user-custom-blocklist-" + (++index)));
            }
        }
        return new ToxicityLexicon(entries);
    }

    /** @return all entries loaded into this lexicon */
    public List<Entry> entries() {
        return entries;
    }

    /**
     * Returns a new lexicon with additional user-supplied BLOCK terms.
     *
     * @param terms custom whole-word/phrase block list
     * @return lexicon including the custom terms
     */
    public ToxicityLexicon withCustomBlockTerms(Collection<String> terms) {
        if (terms == null || terms.isEmpty()) {
            return this;
        }
        List<Entry> combined = new ArrayList<>(entries);
        int index = 0;
        for (String raw : terms) {
            if (raw == null || raw.isBlank()) {
                continue;
            }
            String term = raw.trim();
            String language = detectLanguage(term);
            combined.add(new Entry(Level.BLOCK, language, "custom", term,
                    null, "user-custom-blocklist-" + (++index)));
        }
        return new ToxicityLexicon(combined);
    }

    /**
     * Finds the earliest match for the requested level and active categories.
     *
     * @param text            text to search
     * @param activeCategories lowercase active category names
     * @param level           level to match
     * @return first match if any
     */
    public Optional<Match> findFirst(String text, Set<String> activeCategories, Level level) {
        Objects.requireNonNull(text, "text must not be null");
        Objects.requireNonNull(activeCategories, "activeCategories must not be null");
        Objects.requireNonNull(level, "level must not be null");
        Match best = null;
        boolean hasCyrillic = ToxicityContext.containsCyrillic(text);
        boolean hasLatin = ToxicityContext.containsLatin(text);
        for (CompiledGroup group : groups) {
            if (group.level != level) {
                continue;
            }
            if (!"custom".equals(group.category)) {
                if (!activeCategories.contains(group.category)) {
                    continue;
                }
                if ("ru".equals(group.language) && !hasCyrillic) {
                    continue;
                }
                if ("en".equals(group.language) && !hasLatin) {
                    continue;
                }
            }
            Matcher matcher = group.pattern.matcher(text);
            if (!matcher.find()) {
                continue;
            }
            int start = matcher.start();
            if (best != null && start >= best.start()) {
                continue;
            }
            String matched = matcher.group();
            Entry entry = group.byNormalizedForm.get(normalize(matched));
            String term = entry != null ? entry.term : matched;
            String source = entry != null ? entry.source : "bundled-lexicon";
            best = new Match(level, group.category, group.patternId, term, source,
                    start, matcher.end(), matched);
        }
        return Optional.ofNullable(best);
    }

    /**
     * Compiles a whole-word/phrase matcher for a custom allowlist.
     *
     * @param terms allowlist terms/phrases (blank entries ignored)
     * @return compiled matcher, or empty when no usable terms were supplied
     */
    public static Optional<Pattern> compileAllowlist(Collection<String> terms) {
        if (terms == null || terms.isEmpty()) {
            return Optional.empty();
        }
        Set<String> alternatives = new LinkedHashSet<>();
        for (String raw : terms) {
            if (raw == null || raw.isBlank()) {
                continue;
            }
            String term = raw.trim();
            String language = detectLanguage(term);
            for (String form : expandForms(term, language, null)) {
                alternatives.add(form);
            }
        }
        if (alternatives.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(compilePattern(alternatives));
    }

    /**
     * Replaces allowlisted whole-word/phrase spans with spaces, preserving string length so
     * detection-view offsets remain valid.
     *
     * @param text    view text
     * @param matcher allowlist matcher
     * @return text with allowlisted spans blanked
     */
    public static String maskAllowlisted(String text, Pattern matcher) {
        if (matcher == null) {
            return text;
        }
        Matcher m = matcher.matcher(text);
        StringBuilder masked = null;
        while (m.find()) {
            if (m.start() == m.end()) {
                continue;
            }
            if (masked == null) {
                masked = new StringBuilder(text);
            }
            for (int i = m.start(); i < m.end(); i++) {
                masked.setCharAt(i, ' ');
            }
        }
        return masked == null ? text : masked.toString();
    }

    // ── Loading ──────────────────────────────────────────────────────────────

    private static ToxicityLexicon loadBundled() {
        try (InputStream in = ToxicityLexicon.class.getClassLoader().getResourceAsStream(RESOURCE)) {
            if (in == null) {
                throw new IllegalStateException("Bundled toxicity lexicon not found: " + RESOURCE);
            }
            String yaml = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            return new ToxicityLexicon(parseYaml(yaml));
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read toxicity lexicon: " + RESOURCE, e);
        }
    }

    private static List<Entry> parseYaml(String yaml) {
        Map<String, Object> root = new Yaml().load(yaml);
        if (root == null) {
            throw new IllegalStateException("Empty toxicity lexicon: " + RESOURCE);
        }
        List<Entry> result = new ArrayList<>();
        parseLevel(root, "block", Level.BLOCK, result);
        parseLevel(root, "review", Level.REVIEW, result);
        if (result.isEmpty()) {
            throw new IllegalStateException("Toxicity lexicon contains no entries: " + RESOURCE);
        }
        return result;
    }

    private static void parseLevel(Map<String, Object> root, String levelKey,
                                   Level level, List<Entry> out) {
        Object levelObj = root.get(levelKey);
        if (levelObj == null) {
            return;
        }
        if (!(levelObj instanceof Map<?, ?> langMap)) {
            throw new IllegalStateException("Lexicon '" + levelKey + "' must be a map");
        }
        for (Map.Entry<?, ?> langEntry : langMap.entrySet()) {
            String language = String.valueOf(langEntry.getKey());
            if (!(langEntry.getValue() instanceof Map<?, ?> categoryMap)) {
                throw new IllegalStateException(
                        "Lexicon '" + levelKey + "." + language + "' must be a category map");
            }
            for (Map.Entry<?, ?> catEntry : categoryMap.entrySet()) {
                String category = String.valueOf(catEntry.getKey());
                if (!(catEntry.getValue() instanceof Map<?, ?> spec)) {
                    throw new IllegalStateException(
                            "Lexicon '" + levelKey + "." + language + "." + category
                            + "' must define source and terms");
                }
                String source = spec.get("source") == null
                        ? "bundled-lexicon" : String.valueOf(spec.get("source"));
                Object termsObj = spec.get("terms");
                if (!(termsObj instanceof List<?> terms)) {
                    throw new IllegalStateException(
                            "Lexicon '" + levelKey + "." + language + "." + category
                            + ".terms' must be a list");
                }
                for (Object termObj : terms) {
                    parseTerm(termObj, level, language, category, source, out);
                }
            }
        }
    }

    private static void parseTerm(Object termObj, Level level, String language,
                                  String category, String defaultSource, List<Entry> out) {
        if (termObj instanceof String text) {
            if (text.isBlank()) {
                return;
            }
            out.add(new Entry(level, language, category, text.trim(), null, defaultSource));
            return;
        }
        if (!(termObj instanceof Map<?, ?> map)) {
            throw new IllegalStateException("Lexicon term must be a string or map: " + termObj);
        }
        Object term = map.get("term");
        if (term == null || String.valueOf(term).isBlank()) {
            throw new IllegalStateException("Lexicon term map requires non-blank 'term'");
        }
        List<String> forms = new ArrayList<>();
        Object formsObj = map.get("forms");
        if (formsObj instanceof List<?> list) {
            for (Object f : list) {
                if (f != null && !String.valueOf(f).isBlank()) {
                    forms.add(String.valueOf(f).trim());
                }
            }
        } else if (formsObj != null) {
            throw new IllegalStateException("Lexicon 'forms' must be a list for term: " + term);
        }
        String source = map.get("source") == null
                ? defaultSource : String.valueOf(map.get("source"));
        out.add(new Entry(level, language, category, String.valueOf(term).trim(),
                forms.isEmpty() ? null : forms, source));
    }

    // ── Compilation ──────────────────────────────────────────────────────────

    private static List<CompiledGroup> compile(List<Entry> entries) {
        Map<String, List<Entry>> grouped = new LinkedHashMap<>();
        for (Entry entry : entries) {
            String key = entry.level + "\u0000" + entry.category + "\u0000" + entry.language;
            grouped.computeIfAbsent(key, ignored -> new ArrayList<>()).add(entry);
        }
        List<CompiledGroup> compiled = new ArrayList<>(grouped.size());
        for (List<Entry> groupEntries : grouped.values()) {
            Entry first = groupEntries.get(0);
            Map<String, Entry> byForm = new LinkedHashMap<>();
            Set<String> alternatives = new LinkedHashSet<>();
            for (Entry entry : groupEntries) {
                for (String form : expandForms(entry.term, entry.language, entry.forms)) {
                    byForm.putIfAbsent(normalize(form), entry);
                    alternatives.add(form);
                }
            }
            String patternId = "LEX_" + first.level + "_" + first.language.toUpperCase(Locale.ROOT)
                    + "_" + first.category.toUpperCase(Locale.ROOT);
            compiled.add(new CompiledGroup(first.level, first.category, first.language,
                    patternId, compilePattern(alternatives), Map.copyOf(byForm)));
        }
        return List.copyOf(compiled);
    }

    private static Pattern compilePattern(Collection<String> alternatives) {
        List<String> sorted = new ArrayList<>(alternatives);
        sorted.sort(Comparator.comparingInt(String::length).reversed());
        StringBuilder regex = new StringBuilder();
        regex.append("(?<![\\p{L}\\p{N}_])(?:");
        for (int i = 0; i < sorted.size(); i++) {
            if (i > 0) {
                regex.append('|');
            }
            regex.append(formToRegex(normalizeForm(sorted.get(i))));
        }
        regex.append(")(?![\\p{L}\\p{N}_])");
        return Pattern.compile(regex.toString(),
                Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS);
    }

    private static Set<String> expandForms(String term, String language, List<String> explicit) {
        Set<String> forms = new LinkedHashSet<>();
        if (explicit != null && !explicit.isEmpty()) {
            for (String form : explicit) {
                addForm(forms, form);
            }
        } else {
            for (String form : generateWordForms(term, language)) {
                addForm(forms, form);
            }
        }
        if (forms.isEmpty()) {
            addForm(forms, term);
        }
        return forms;
    }

    private static void addForm(Set<String> forms, String form) {
        String normalized = normalizeForm(form);
        if (!normalized.isEmpty()) {
            forms.add(normalized);
        }
    }

    private static String normalizeForm(String form) {
        return NORMALIZE_WHITESPACE.matcher(form.trim().toLowerCase(Locale.ROOT))
                .replaceAll(" ");
    }

    private static String normalize(String text) {
        return normalizeForm(text)
                .replace('\u0451', '\u0435') // ё -> е
                .replace('\u2019', '\'');
    }

    private static String formToRegex(String form) {
        String[] tokens = form.split(" ");
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < tokens.length; i++) {
            if (i > 0) {
                out.append("\\s+");
            }
            out.append(tokenToRegex(tokens[i]));
        }
        return out.toString();
    }

    private static String tokenToRegex(String token) {
        StringBuilder out = new StringBuilder();
        StringBuilder literal = new StringBuilder();
        token.codePoints().forEach(cp -> {
            if (cp == '\'' || cp == '\u2019') {
                flushLiteral(out, literal);
                out.append("['\u2019]");
            } else if (cp == '\u0435' || cp == '\u0451'
                    || cp == '\u0415' || cp == '\u0401') {
                flushLiteral(out, literal);
                out.append("[\u0435\u0451]");
            } else {
                literal.appendCodePoint(cp);
            }
        });
        flushLiteral(out, literal);
        return out.toString();
    }

    private static void flushLiteral(StringBuilder out, StringBuilder literal) {
        if (literal.length() > 0) {
            out.append(Pattern.quote(literal.toString()));
            literal.setLength(0);
        }
    }

    /** Detects Russian by the presence of Cyrillic letters; otherwise English. */
    static String detectLanguage(String term) {
        for (int i = 0; i < term.length(); i++) {
            Character.UnicodeBlock block = Character.UnicodeBlock.of(term.charAt(i));
            if (block == Character.UnicodeBlock.CYRILLIC) {
                return "ru";
            }
        }
        return "en";
    }

    // ── Wordform generation ──────────────────────────────────────────────────

    private static List<String> generateWordForms(String rawTerm, String language) {
        String term = normalizeForm(rawTerm);
        if (term.isEmpty() || term.indexOf(' ') >= 0) {
            return List.of(term);
        }
        return "ru".equals(language) ? russianForms(term) : englishForms(term);
    }

    private static List<String> englishForms(String t) {
        Set<String> forms = new LinkedHashSet<>();
        forms.add(t);
        String plural;
        if (t.length() > 2 && t.endsWith("y") && !isVowel(t.charAt(t.length() - 2))) {
            plural = t.substring(0, t.length() - 1) + "ies";
        } else if (t.endsWith("s") || t.endsWith("x") || t.endsWith("z")
                || t.endsWith("ch") || t.endsWith("sh") || t.endsWith("o")) {
            plural = t + "es";
        } else {
            plural = t + "s";
        }
        forms.add(plural);
        if (t.endsWith("e")) {
            forms.add(t + "d");
            forms.add(t + "r");
            forms.add(t + "rs");
            String stem = t.substring(0, t.length() - 1);
            forms.add(stem + "ing");
            forms.add(stem + "or");
            forms.add(stem + "ors");
        } else if (t.length() > 2 && t.endsWith("y") && !isVowel(t.charAt(t.length() - 2))) {
            forms.add(t.substring(0, t.length() - 1) + "ied");
            forms.add(t + "ing");
            forms.add(t + "er");
            forms.add(t + "ers");
        } else {
            forms.add(t + "ed");
            forms.add(t + "ing");
            forms.add(t + "er");
            forms.add(t + "ers");
            if (isCvc(t)) {
                char last = t.charAt(t.length() - 1);
                forms.add(t + last + "ing");
                forms.add(t + last + "ed");
            }
        }
        return new ArrayList<>(forms);
    }

    private static boolean isVowel(char c) {
        return "aeiou".indexOf(Character.toLowerCase(c)) >= 0;
    }

    private static boolean isCvc(String s) {
        if (s.length() < 3) return false;
        char a = s.charAt(s.length() - 3);
        char b = s.charAt(s.length() - 2);
        char c = s.charAt(s.length() - 1);
        return !isVowel(a) && isVowel(b) && !isVowel(c)
                && "wxy".indexOf(c) < 0;
    }

    private static List<String> russianForms(String t) {
        Set<String> forms = new LinkedHashSet<>();
        forms.add(t);
        if (t.endsWith("ок") && t.length() > 2) {
            String stem = t.substring(0, t.length() - 2);
            forms.add(stem + "ка");
            forms.add(stem + "ку");
            forms.add(stem + "ком");
            forms.add(stem + "ке");
            forms.add(stem + "ки");
            forms.add(stem + "ков");
            forms.add(stem + "кам");
            forms.add(stem + "ками");
            forms.add(stem + "ках");
        } else if (t.endsWith("ый") || t.endsWith("ий") || t.endsWith("ой")) {
            String stem = t.substring(0, t.length() - 2);
            forms.add(stem + "ый");
            forms.add(stem + "ий");
            forms.add(stem + "ой");
            forms.add(stem + "ая");
            forms.add(stem + "яя");
            forms.add(stem + "ое");
            forms.add(stem + "ее");
            forms.add(stem + "ые");
            forms.add(stem + "ие");
            forms.add(stem + "ого");
            forms.add(stem + "его");
            forms.add(stem + "ому");
            forms.add(stem + "ему");
            forms.add(stem + "ым");
            forms.add(stem + "им");
            forms.add(stem + "ом");
            forms.add(stem + "ем");
            forms.add(stem + "ую");
            forms.add(stem + "юю");
            forms.add(stem + "ой");
            forms.add(stem + "ей");
            forms.add(stem + "ою");
            forms.add(stem + "ею");
            forms.add(stem + "ых");
            forms.add(stem + "их");
            forms.add(stem + "ыми");
            forms.add(stem + "ими");
        } else if (t.endsWith("а")) {
            String stem = t.substring(0, t.length() - 1);
            forms.add(stem + "ы");
            forms.add(stem + "и");
            forms.add(stem + "е");
            forms.add(stem + "у");
            forms.add(stem + "ой");
            forms.add(stem + "ою");
        } else if (t.endsWith("я")) {
            String stem = t.substring(0, t.length() - 1);
            forms.add(stem + "и");
            forms.add(stem + "е");
            forms.add(stem + "ю");
            forms.add(stem + "ей");
            forms.add(stem + "ею");
        } else if (t.endsWith("ь") && t.length() > 1) {
            String stem = t.substring(0, t.length() - 1);
            forms.add(stem + "и");
            forms.add(stem + "ью");
            forms.add(stem + "ей");
            forms.add(stem + "ям");
            forms.add(stem + "ам");
            forms.add(stem + "ями");
            forms.add(stem + "ами");
            forms.add(stem + "ях");
            forms.add(stem + "ах");
        } else if (t.endsWith("й") && t.length() > 1) {
            String stem = t.substring(0, t.length() - 1);
            forms.add(stem + "я");
            forms.add(stem + "ю");
            forms.add(stem + "ем");
            forms.add(stem + "ём");
            forms.add(stem + "е");
            forms.add(stem + "и");
            forms.add(stem + "ёв");
            forms.add(stem + "ев");
            forms.add(stem + "ям");
            forms.add(stem + "ями");
            forms.add(stem + "ях");
        } else {
            forms.add(t + "а");
            forms.add(t + "у");
            forms.add(t + "ом");
            forms.add(t + "е");
            forms.add(t + "ы");
            forms.add(t + "и");
            forms.add(t + "ов");
            forms.add(t + "ев");
            forms.add(t + "ей");
            forms.add(t + "ам");
            forms.add(t + "ям");
            forms.add(t + "ами");
            forms.add(t + "ями");
            forms.add(t + "ах");
            forms.add(t + "ях");
        }
        return new ArrayList<>(forms);
    }

    private record CompiledGroup(
            Level level,
            String category,
            String language,
            String patternId,
            Pattern pattern,
            Map<String, Entry> byNormalizedForm) {
    }
}
