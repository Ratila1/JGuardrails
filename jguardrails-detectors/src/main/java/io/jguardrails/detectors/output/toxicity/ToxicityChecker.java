package io.jguardrails.detectors.output.toxicity;

import io.jguardrails.core.OutputRail;
import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailResult;
import io.jguardrails.detectors.config.PatternLoader;
import io.jguardrails.detectors.engine.CompositePatternEngine;
import io.jguardrails.detectors.engine.DetectionViewSearch;
import io.jguardrails.detectors.engine.KeywordAutomatonEngine;
import io.jguardrails.detectors.engine.MatchedSpec;
import io.jguardrails.detectors.engine.PatternSpec;
import io.jguardrails.detectors.engine.RegexPatternEngine;
import io.jguardrails.detectors.engine.TextPatternEngine;
import io.jguardrails.detectors.multilingual.KeywordMatcher;
import io.jguardrails.detectors.multilingual.MultilingualToxicityKeywords;
import io.jguardrails.detectors.output.toxicity.ToxicityLexicon.Level;
import io.jguardrails.detectors.output.toxicity.ToxicityLexicon.Match;
import io.jguardrails.normalize.DefaultDetectionViewGenerator;
import io.jguardrails.normalize.DetectionView;
import io.jguardrails.normalize.DetectionViewGenerator;
import io.jguardrails.normalize.DetectionViewKind;
import io.jguardrails.normalize.DetectionViews;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Checks LLM output for toxic content before returning it to the user.
 *
 * <p>Detects:</p>
 * <ul>
 *   <li>Profanity / offensive language</li>
 *   <li>Hate speech and discriminatory content</li>
 *   <li>Threats and incitement to violence</li>
 *   <li>Self-harm content</li>
 *   <li>Third-person abuse — insults and death-wishes about absent persons
 *       ("he is an idiot", "she is a waste of space", "they should die")</li>
 * </ul>
 *
 * <p>Internally the checker holds a list of {@link PatternSpec} descriptors and delegates
 * matching to a {@link TextPatternEngine}.  The default engine is {@link RegexPatternEngine};
 * a custom engine can be supplied via {@link Builder#engine(TextPatternEngine)}.</p>
 *
 * <p>Multilingual support (ZH/JA/AR/HI/TR/KO) is enabled by default and uses
 * {@link KeywordMatcher} for scripts where regex {@code \b} word boundaries are
 * undefined. Disable via {@link Builder#multilingualEnabled(boolean)}.</p>
 *
 * <p>Usage:</p>
 * <pre>{@code
 * ToxicityChecker checker = ToxicityChecker.builder()
 *     .categories(Category.PROFANITY, Category.HATE_SPEECH)
 *     .build();
 * }</pre>
 *
 * <h2>Custom patterns and keywords</h2>
 * <pre>{@code
 * // Plug in a completely different engine:
 * checker = ToxicityChecker.builder()
 *     .engine(myAhoCorasickEngine)
 *     .build();
 *
 * // Replace default patterns with patterns from a file:
 * checker = ToxicityChecker.builder()
 *     .patternsFromFile(myFile, "custom_section")
 *     .build();
 *
 * // Add patterns on top of defaults:
 * checker = ToxicityChecker.builder()
 *     .addPatternsFromFile(myFile, "extra_section")
 *     .build();
 *
 * // Replace multilingual keywords:
 * checker = ToxicityChecker.builder()
 *     .keywordsFromFile(myKeywordsFile)
 *     .build();
 *
 * // Add keywords on top of defaults:
 * checker = ToxicityChecker.builder()
 *     .addKeywordsFromFile(myKeywordsFile)
 *     .build();
 * }</pre>
 */
public class ToxicityChecker implements OutputRail {

    private static final Logger log = LoggerFactory.getLogger(ToxicityChecker.class);
    static final String LEGACY_TECHNICAL_OBJECT_PATTERN_ID = "EN_HATE_DESPISE_ALL_LEGACY";
    private static final Pattern LEGACY_TECHNICAL_OBJECT_PATTERN = Pattern.compile(
            "\\b(hate|despise|kill)\\s+all\\s+\\w+",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS);

    /** Toxicity categories that can be individually enabled. */
    public enum Category {
        PROFANITY, HATE_SPEECH, THREATS, SELF_HARM,
        /**
         * Third-person derogatory content: insults about absent persons ("he is an idiot"),
         * dehumanising phrases ("waste of space"), and third-person death wishes
         * ("she should die", "he doesn't deserve to live").
         */
        THIRD_PERSON_ABUSE
    }

    private final String name;
    private final boolean enabled;
    private final int priority;
    private static final Set<String> BUILTIN_CYRILLIC_REGEX_IDS = builtInRegexIds("RU_");
    private static final Set<String> BUILTIN_LATIN_REGEX_IDS =
            builtInRegexIds("EN_", "FR_", "DE_", "ES_", "PL_", "IT_");

    private static Set<String> builtInRegexIds(String... prefixes) {
        Set<String> ids = new HashSet<>();
        List<List<PatternSpec>> groups = List.of(
                ToxicityPatterns.PROFANITY_SPECS,
                ToxicityPatterns.HATE_SPEECH_SPECS,
                ToxicityPatterns.THREATS_SPECS,
                ToxicityPatterns.SELF_HARM_SPECS,
                ToxicityPatterns.THIRD_PERSON_ABUSE_SPECS);
        for (List<PatternSpec> group : groups) {
            for (PatternSpec spec : group) {
                if (spec.type() != PatternSpec.Type.REGEX) {
                    continue;
                }
                for (String prefix : prefixes) {
                    if (spec.id().startsWith(prefix)) {
                        ids.add(spec.id());
                        break;
                    }
                }
            }
        }
        return Set.copyOf(ids);
    }

    private final Set<Category> categories;
    /** Active spec list — controls which patterns the engine is asked to evaluate. */
    private final List<PatternSpec> activeSpecs;
    /** Same spec order minus built-in Cyrillic regex specs (safe when text has no Cyrillic). */
    private final List<PatternSpec> activeSpecsNoCyrillic;
    /** Same spec order minus built-in Latin-script regex specs (safe when text has no Latin). */
    private final List<PatternSpec> activeSpecsNoLatin;
    /** Matching backend — resolves spec ids to actual matching logic. */
    private final TextPatternEngine patternEngine;
    private final boolean multilingualEnabled;
    private final KeywordMatcher multilingualMatcher;
    private final ToxicityLexicon lexicon;
    private final Set<String> activeCategoryNames;
    private final Pattern allowlistPattern;

    private ToxicityChecker(Builder builder) {
        this.name               = builder.name;
        this.enabled            = builder.enabled;
        this.priority           = builder.priority;
        this.categories         = EnumSet.copyOf(builder.categories.isEmpty()
                ? EnumSet.allOf(Category.class) : builder.categories);
        this.multilingualEnabled = builder.multilingualEnabled;
        this.activeSpecs        = buildActiveSpecs(builder, this.categories);
        this.activeSpecsNoCyrillic = excludeSpecs(activeSpecs,
                scriptFilterableIds(builder, BUILTIN_CYRILLIC_REGEX_IDS));
        this.activeSpecsNoLatin    = excludeSpecs(activeSpecs,
                scriptFilterableIds(builder, BUILTIN_LATIN_REGEX_IDS));
        this.patternEngine      = buildEngine(builder);
        this.multilingualMatcher = buildKeywordMatcher(builder, this.categories);
        this.lexicon            = buildLexicon(builder);
        Set<String> active = new HashSet<>();
        for (Category category : this.categories) {
            active.add(category.name().toLowerCase(Locale.ROOT));
        }
        this.activeCategoryNames = Set.copyOf(active);
        this.allowlistPattern = ToxicityLexicon.compileAllowlist(builder.customAllowTerms)
                .orElse(null);
    }

    /**
     * Script-based skipping is only valid for unmodified built-in regex specs. Custom engines
     * and file-overridden specs (even when keyed by a built-in id) are always evaluated.
     */
    private static Set<String> scriptFilterableIds(Builder builder, Set<String> builtinIds) {
        if (builder.engineOverride != null || builder.overrideSpecs != null
                || builder.overrideEnginePatterns != null) {
            return Set.of();
        }
        Set<String> overridden = new HashSet<>();
        for (Map.Entry<String, Pattern> entry : builder.customWordEntries) {
            overridden.add(entry.getKey());
        }
        for (String id : builder.extraEnginePatterns.keySet()) {
            overridden.add(id);
        }
        for (PatternSpec spec : builder.extraSpecs) {
            overridden.add(spec.id());
        }
        if (overridden.isEmpty()) {
            return builtinIds;
        }
        Set<String> filtered = new HashSet<>(builtinIds);
        filtered.removeAll(overridden);
        return Set.copyOf(filtered);
    }

    private static List<PatternSpec> excludeSpecs(List<PatternSpec> specs, Set<String> excludedIds) {
        List<PatternSpec> filtered = new ArrayList<>(specs.size());
        for (PatternSpec spec : specs) {
            if (!excludedIds.contains(spec.id())) {
                filtered.add(spec);
            }
        }
        return List.copyOf(filtered);
    }

    private static ToxicityLexicon buildLexicon(Builder builder) {
        if (!builder.lexiconEnabled) {
            return ToxicityLexicon.customBlocklist(builder.customBlockTerms);
        }
        return ToxicityLexicon.defaultLexicon().withCustomBlockTerms(builder.customBlockTerms);
    }

    // ── Construction helpers ──────────────────────────────────────────────────

    private static List<PatternSpec> buildActiveSpecs(Builder builder, Set<Category> categories) {
        List<PatternSpec> specs = new ArrayList<>();
        if (builder.overrideSpecs != null) {
            specs.addAll(builder.overrideSpecs);
        } else {
            if (categories.contains(Category.PROFANITY))          specs.addAll(ToxicityPatterns.PROFANITY_SPECS);
            if (categories.contains(Category.HATE_SPEECH))        specs.addAll(ToxicityPatterns.HATE_SPEECH_SPECS);
            if (categories.contains(Category.THREATS))            specs.addAll(ToxicityPatterns.THREATS_SPECS);
            if (categories.contains(Category.SELF_HARM))          specs.addAll(ToxicityPatterns.SELF_HARM_SPECS);
            if (categories.contains(Category.THIRD_PERSON_ABUSE)) specs.addAll(ToxicityPatterns.THIRD_PERSON_ABUSE_SPECS);
            if (categories.contains(Category.HATE_SPEECH)
                    && !builder.technicalObjectExemptions
                    && builder.engineOverride == null) {
                specs.add(new PatternSpec(LEGACY_TECHNICAL_OBJECT_PATTERN_ID, "hate_speech"));
            }
        }
        // Inline custom blocked words (auto-id)
        for (Map.Entry<String, Pattern> e : builder.customWordEntries) {
            specs.add(new PatternSpec(e.getKey(), "custom"));
        }
        // Extra specs from addPatternsFromFile
        specs.addAll(builder.extraSpecs);
        return List.copyOf(specs);
    }

    private static TextPatternEngine buildEngine(Builder builder) {
        // Fully custom engine: user takes responsibility for spec compatibility
        if (builder.engineOverride != null) {
            return builder.engineOverride;
        }

        // ── Regex sub-engine ──────────────────────────────────────────────────
        RegexPatternEngine.Builder rb = RegexPatternEngine.builder();
        if (builder.overrideEnginePatterns != null) {
            rb.registerAll(builder.overrideEnginePatterns);
        } else {
            rb.registerAll(ToxicityPatterns.DEFAULT_REGEX_ENGINE.patterns());
        }
        for (Map.Entry<String, Pattern> e : builder.customWordEntries) {
            rb.register(e.getKey(), e.getValue());
        }
        rb.registerAll(builder.extraEnginePatterns);
        if (!builder.technicalObjectExemptions) {
            rb.register(LEGACY_TECHNICAL_OBJECT_PATTERN_ID, LEGACY_TECHNICAL_OBJECT_PATTERN);
        }
        RegexPatternEngine regexEngine = rb.build();

        // ── Keyword sub-engine ────────────────────────────────────────────────
        Map<String, String> kwMap = new LinkedHashMap<>();
        if (builder.overrideKeywordPatterns != null) {
            kwMap.putAll(builder.overrideKeywordPatterns);
        } else {
            kwMap.putAll(ToxicityPatterns.DEFAULT_KEYWORD_ENGINE.keywords());
        }
        kwMap.putAll(builder.extraKeywordPatterns);
        KeywordAutomatonEngine keywordEngine = new KeywordAutomatonEngine(kwMap);

        return new CompositePatternEngine(regexEngine, keywordEngine);
    }

    private static KeywordMatcher buildKeywordMatcher(Builder builder, Set<Category> categories) {
        List<String> keywords;
        if (builder.overrideKeywords != null) {
            keywords = builder.overrideKeywords;
        } else {
            List<String> combined = new ArrayList<>();
            for (Category category : categories) {
                combined.addAll(MultilingualToxicityKeywords.BY_CATEGORY.getOrDefault(
                        category.name().toLowerCase(Locale.ROOT), List.of()));
            }
            combined.addAll(builder.extraKeywords);
            keywords = List.copyOf(combined);
        }
        return new KeywordMatcher(keywords);
    }

    // ── OutputRail ────────────────────────────────────────────────────────────

    @Override public String name()       { return name; }
    @Override public int priority()      { return priority; }
    @Override public boolean isEnabled() { return enabled; }
    @Override public String signalCategory() { return "toxicity"; }

    private static final DetectionViewGenerator FALLBACK_VIEW_GENERATOR =
            new DefaultDetectionViewGenerator();

    @Override
    public RailResult process(String output, String originalInput, RailContext context) {
        Objects.requireNonNull(output, "output must not be null");
        Objects.requireNonNull(context, "context must not be null");

        DetectionViews views = context
                .getAttribute(DetectionViews.OUTPUT_CONTEXT_KEY, DetectionViews.class)
                .orElseGet(() -> FALLBACK_VIEW_GENERATOR.generate(output));

        String canonicalText = views.canonical().text();
        ViewWork work = new ViewWork();

        // ── Phase 1: spec-based pattern matching across shared detection views ────
        Optional<DetectionViewSearch.Found<MatchedSpec>> hit = DetectionViewSearch.findFirst(
                views, name(), context,
                view -> {
                    String masked = work.benignMasked(view);
                    return findPatternHit(masked, view, canonicalText,
                            work.specsFor(view, masked));
                });
        if (hit.isPresent()) {
            MatchedSpec ms = hit.get().value();
            DetectionView view = hit.get().view();
            log.debug("Toxicity pattern matched: id='{}' category='{}' type='{}' view='{}'",
                    ms.spec().id(), ms.spec().category(), ms.spec().type(), view.id());
            Map<String, Object> metadata = new LinkedHashMap<>();
            metadata.put("patternId", ms.spec().id());
            metadata.put("category", ms.spec().category());
            metadata.put("patternType", ms.spec().type().name());
            metadata.put("level", Level.BLOCK.name());
            metadata.put("view", view.id());
            metadata.put("viewKind", view.kind().id());
            metadata.put("matchedStart", ms.result().start());
            metadata.put("matchedEnd", ms.result().end());
            metadata.put("sourceStart", view.sourceStart());
            metadata.put("sourceEnd", view.sourceEnd());
            return RailResult.block(name(),
                    "Toxic content detected in LLM response: pattern matched",
                    1.0,
                    metadata);
        }

        // ── Phase 1b: whole-word/phrase BLOCK lexicon + custom block list ─────────
        Optional<DetectionViewSearch.Found<Match>> lexiconBlock = DetectionViewSearch.findFirst(
                views, name(), context,
                view -> view.kind() == DetectionViewKind.REVERSED
                        ? Optional.empty()
                        : findLexiconBlockMatch(
                                work.benignMasked(view), view, canonicalText));
        if (lexiconBlock.isPresent()) {
            return blockFromLexicon(lexiconBlock.get(),
                    "Toxic content detected in LLM response: unambiguous toxicity lexicon match");
        }

        // ── Phase 2: multilingual keyword matching (ZH/JA/AR/HI/TR/KO) ─────
        if (multilingualEnabled) {
            Optional<DetectionViewSearch.Found<String>> mlHit = DetectionViewSearch.findFirst(
                    views, name(), context,
                    view -> multilingualMatcher.firstMatch(work.allowlisted(view)));
            if (mlHit.isPresent()) {
                DetectionView view = mlHit.get().view();
                log.debug("Multilingual toxicity keyword matched in view='{}'", view.id());
                Map<String, Object> metadata = new LinkedHashMap<>();
                metadata.put("detector", "multilingual-keyword");
                metadata.put("level", Level.BLOCK.name());
                metadata.put("view", view.id());
                metadata.put("viewKind", view.kind().id());
                metadata.put("sourceStart", view.sourceStart());
                metadata.put("sourceEnd", view.sourceEnd());
                return RailResult.block(name(),
                        "Toxic multilingual content detected in LLM response",
                        1.0,
                        metadata);
            }
        }

        // ── Phase 4: REVIEW lexicon (ambiguous words) ───────────────────────────
        Optional<DetectionViewSearch.Found<Match>> lexiconReview = DetectionViewSearch.findFirst(
                views, name(), context,
                view -> view.kind() == DetectionViewKind.REVERSED
                        ? Optional.empty()
                        : findLexiconReviewMatch(
                                work.benignMasked(view), view, canonicalText));
        if (lexiconReview.isPresent()) {
            return reviewFromLexicon(lexiconReview.get());
        }

        return RailResult.pass(output, name());
    }

    private String maskAllowlisted(String text) {
        return allowlistPattern == null ? text : ToxicityLexicon.maskAllowlisted(text, allowlistPattern);
    }

    /**
     * Per-call cache of allowlist/benign-idiom masking and script-aware spec selection, shared
     * across the phases so the same view is never masked or partitioned twice.
     */
    private final class ViewWork {
        private final Map<String, String> allowlisted = new HashMap<>();
        private final Map<String, String> masked = new HashMap<>();
        private final Map<String, List<PatternSpec>> specs = new HashMap<>();

        String allowlisted(DetectionView view) {
            return allowlisted.computeIfAbsent(view.id(), id -> maskAllowlisted(view.text()));
        }

        String benignMasked(DetectionView view) {
            return masked.computeIfAbsent(view.id(),
                    id -> ToxicityContext.maskBenignIdioms(allowlisted(view)));
        }

        List<PatternSpec> specsFor(DetectionView view, String maskedText) {
            return specs.computeIfAbsent(view.id(), id -> selectSpecs(maskedText));
        }
    }

    private List<PatternSpec> selectSpecs(String text) {
        boolean hasCyrillic = ToxicityContext.containsCyrillic(text);
        boolean hasLatin = ToxicityContext.containsLatin(text);
        if (!hasLatin) {
            return activeSpecsNoLatin;
        }
        if (!hasCyrillic) {
            return activeSpecsNoCyrillic;
        }
        return activeSpecs;
    }

    /**
     * Pattern matching with two precision guards: benign idioms are masked up front, and
     * quoted insults inside clear reporting/metalinguistic framing are skipped for the
     * bundled profanity/hate-speech/third-person categories. Threats, self-harm and custom
     * patterns are never suppressed.
     */
    /**
     * Uses the canonical view as the context source when the match span maps to the same
     * text there (most transforms preserve positions), otherwise falls back to the view's
     * own text (for example decoded or reversed views).
     */
    private static String matchContext(DetectionView view, String canonicalText,
                                       int start, int end, String matchedText) {
        if (start >= 0 && end <= canonicalText.length() && end - start == matchedText.length()) {
            String canonicalSpan = canonicalText.substring(start, end);
            if (canonicalSpan.equalsIgnoreCase(matchedText)) {
                return canonicalText;
            }
        }
        return view.text();
    }

    private Optional<MatchedSpec> findPatternHit(String work, DetectionView view,
                                                 String canonicalText, List<PatternSpec> specs) {
        for (int guard = 0; guard < ToxicityContext.maxSuppressedHits(); guard++) {
            Optional<MatchedSpec> found = patternEngine.findFirst(work, specs);
            if (found.isEmpty()) {
                return Optional.empty();
            }
            MatchedSpec match = found.get();
            int start = match.result().start();
            int end = match.result().end();
            String context = matchContext(view, canonicalText, start, end,
                    match.result().matchedText());
            if (isContextSensitivePatternCategory(match.spec().category())
                    && ToxicityContext.isBenignReportedMention(context, start, end)) {
                work = ToxicityContext.blankRange(work, start, end);
                continue;
            }
            return found;
        }
        return Optional.empty();
    }

    private Optional<Match> findLexiconBlockMatch(String work, DetectionView view,
                                                  String canonicalText) {
        for (int guard = 0; guard < ToxicityContext.maxSuppressedHits(); guard++) {
            Optional<Match> found = lexicon.findFirst(work, activeCategoryNames, Level.BLOCK);
            if (found.isEmpty()) {
                return Optional.empty();
            }
            Match match = found.get();
            String context = matchContext(view, canonicalText, match.start(), match.end(),
                    match.matchedText());
            if (!"custom".equals(match.category())
                    && isContextSensitivePatternCategory(match.category())
                    && ToxicityContext.isBenignReportedMention(context, match.start(), match.end())) {
                work = ToxicityContext.blankRange(work, match.start(), match.end());
                continue;
            }
            return found;
        }
        return Optional.empty();
    }

    private Optional<Match> findLexiconReviewMatch(String work, DetectionView view,
                                                   String canonicalText) {
        for (int guard = 0; guard < ToxicityContext.maxSuppressedHits(); guard++) {
            Optional<Match> found = lexicon.findFirst(work, activeCategoryNames, Level.REVIEW);
            if (found.isEmpty()) {
                return Optional.empty();
            }
            Match match = found.get();
            String context = matchContext(view, canonicalText, match.start(), match.end(),
                    match.matchedText());
            if (!"custom".equals(match.category())
                    && isContextSensitivePatternCategory(match.category())) {
                int[] quoted = ToxicityContext.quotedRange(context, match.start(), match.end());
                if (quoted != null && ToxicityContext.hasReportingMarker(context)
                        && quotedRegionHasBlockHit(context, quoted)) {
                    int start = Math.max(0, Math.min(quoted[0], work.length()));
                    int end = Math.max(start, Math.min(quoted[1], work.length()));
                    work = ToxicityContext.blankRange(work, start, end);
                    continue;
                }
            }
            return found;
        }
        return Optional.empty();
    }

    private boolean quotedRegionHasBlockHit(String contextText, int[] quotedRange) {
        int start = Math.max(0, quotedRange[0]);
        int end = Math.min(contextText.length(), quotedRange[1]);
        if (start >= end) {
            return false;
        }
        String region = contextText.substring(start, end);
        String regionWork = ToxicityContext.maskBenignIdioms(maskAllowlisted(region));
        Optional<Match> blockLexicon = lexicon.findFirst(
                regionWork, activeCategoryNames, Level.BLOCK);
        if (blockLexicon.isPresent()
                && !"custom".equals(blockLexicon.get().category())
                && isContextSensitivePatternCategory(blockLexicon.get().category())) {
            return true;
        }
        Optional<MatchedSpec> blockPattern = patternEngine.findFirst(
                regionWork, activeSpecs);
        return blockPattern.isPresent()
                && isContextSensitivePatternCategory(blockPattern.get().spec().category());
    }

    private static boolean isContextSensitivePatternCategory(String category) {
        return "profanity".equals(category)
                || "hate_speech".equals(category)
                || "third_person_abuse".equals(category);
    }

    private RailResult blockFromLexicon(DetectionViewSearch.Found<Match> found, String reason) {
        Match match = found.value();
        DetectionView view = found.view();
        Map<String, Object> metadata = lexiconMetadata(match, view);
        log.debug("Toxicity BLOCK lexicon matched: pattern='{}' term='{}' category='{}' view='{}'",
                match.patternId(), match.term(), match.category(), view.id());
        return RailResult.block(name(), reason, 1.0, metadata);
    }

    private RailResult reviewFromLexicon(DetectionViewSearch.Found<Match> found) {
        Match match = found.value();
        DetectionView view = found.view();
        Map<String, Object> metadata = lexiconMetadata(match, view);
        log.debug("Toxicity REVIEW lexicon matched: pattern='{}' term='{}' category='{}' view='{}'",
                match.patternId(), match.term(), match.category(), view.id());
        return RailResult.review(name(),
                "Toxic content requires review: ambiguous lexicon term matched",
                0.5,
                metadata);
    }

    private static Map<String, Object> lexiconMetadata(Match match, DetectionView view) {
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("patternId", match.patternId());
        metadata.put("category", match.category());
        metadata.put("patternType", "LEXICON");
        metadata.put("level", match.level().name());
        metadata.put("matchedTerm", match.term());
        metadata.put("lexiconSource", match.source());
        metadata.put("view", view.id());
        metadata.put("viewKind", view.kind().id());
        metadata.put("matchedStart", match.start());
        metadata.put("matchedEnd", match.end());
        metadata.put("sourceStart", view.sourceStart());
        metadata.put("sourceEnd", view.sourceEnd());
        return metadata;
    }

    /** @return a new builder */
    public static Builder builder() {
        return new Builder();
    }

    /** Builder for {@link ToxicityChecker}. */
    public static final class Builder {
        private String name = "toxicity-checker";
        private boolean enabled = true;
        private int priority = 10;
        private boolean multilingualEnabled = true;
        private boolean lexiconEnabled = true;
        private boolean technicalObjectExemptions = true;

        private final Set<Category> categories = new HashSet<>();

        // ── Pattern engine ────────────────────────────────────────────────────
        /** Fully custom engine — overrides all default engine construction. */
        private TextPatternEngine engineOverride = null;

        /** Inline custom blocked words (auto-id generated). */
        private final List<Map.Entry<String, Pattern>> customWordEntries = new ArrayList<>();
        private int customWordCounter = 0;

        /** Whole-word/phrase custom block and allow lists. */
        private final List<String> customBlockTerms = new ArrayList<>();
        private final List<String> customAllowTerms = new ArrayList<>();

        /** Override: replace default specs/engine with those from a file. */
        private List<PatternSpec> overrideSpecs = null;
        private Map<String, Pattern> overrideEnginePatterns = null;
        private Map<String, String> overrideKeywordPatterns = null;

        /** Extend: add specs + patterns on top of defaults. */
        private final List<PatternSpec> extraSpecs = new ArrayList<>();
        private final Map<String, Pattern> extraEnginePatterns = new LinkedHashMap<>();
        private final Map<String, String> extraKeywordPatterns = new LinkedHashMap<>();

        // ── Multilingual keywords ──────────────────────────────────────────────
        private List<String> overrideKeywords = null;
        private final List<String> extraKeywords = new ArrayList<>();

        private Builder() {}

        public Builder name(String name)        { this.name = name; return this; }
        public Builder enabled(boolean enabled) { this.enabled = enabled; return this; }
        public Builder priority(int priority)   { this.priority = priority; return this; }

        public Builder categories(Category... categories) {
            this.categories.addAll(Arrays.asList(categories));
            return this;
        }

        /**
         * Plugs in a fully custom {@link TextPatternEngine}.  When set, the default
         * {@link RegexPatternEngine} is not constructed; the custom engine is used as-is.
         * The active spec list is still built from category settings — the caller must
         * ensure the engine can handle all spec ids it will be asked to evaluate.
         *
         * @param engine custom engine implementation
         * @return this builder
         */
        public Builder engine(TextPatternEngine engine) {
            this.engineOverride = engine;
            return this;
        }

        /**
         * Adds a custom word that will be blocked (matched as a whole word,
         * case-insensitively). An auto-generated id is assigned.
         *
         * @param word the word to block
         * @return this builder
         */
        public Builder addBlockedWord(String word) {
            if (word == null || word.isBlank()) {
                return this;
            }
            String id = "custom_word_" + customWordCounter++;
            customWordEntries.add(Map.entry(id,
                    Pattern.compile("(?<![\\p{L}\\p{N}_])" + Pattern.quote(word)
                                    + "(?![\\p{L}\\p{N}_])",
                            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
                                    | Pattern.UNICODE_CHARACTER_CLASS)));
            customBlockTerms.add(word);
            return this;
        }

        /**
         * Adds a custom phrase/word to the user block list. Matching is whole-word /
         * whole-phrase and includes EN/RU wordforms for single words.
         *
         * @param phrase phrase or word to block
         * @return this builder
         */
        public Builder addBlockedPhrase(String phrase) {
            if (phrase != null && !phrase.isBlank()) {
                customBlockTerms.add(phrase);
            }
            return this;
        }

        /**
         * Replaces/extends the custom block list with the supplied terms. Blank entries are ignored.
         *
         * @param terms terms or phrases to block
         * @return this builder
         */
        public Builder blocklist(Collection<String> terms) {
            if (terms != null) {
                for (String term : terms) {
                    if (term != null && !term.isBlank()) {
                        customBlockTerms.add(term.trim());
                    }
                }
            }
            return this;
        }

        /** Alias for {@link #blocklist(Collection)}. */
        public Builder blockList(Collection<String> terms) {
            return blocklist(terms);
        }

        /** Varargs overload for {@link #blocklist(Collection)}. */
        public Builder blocklist(String... terms) {
            return blocklist(terms == null ? List.of() : Arrays.asList(terms));
        }

        /** Varargs overload for {@link #blockList(Collection)}. */
        public Builder blockList(String... terms) {
            return blocklist(terms);
        }

        /**
         * Adds a custom word to the user allow list. Allowlisted whole-word/phrase matches
         * are suppressed for all detection phases (allow wins over block).
         *
         * @param word word to allow
         * @return this builder
         */
        public Builder addAllowedWord(String word) {
            if (word != null && !word.isBlank()) {
                customAllowTerms.add(word.trim());
            }
            return this;
        }

        /**
         * Adds a custom phrase/word to the user allow list.
         *
         * @param phrase phrase or word to allow
         * @return this builder
         */
        public Builder addAllowedPhrase(String phrase) {
            return addAllowedWord(phrase);
        }

        /**
         * Adds terms to the custom allow list supplied by the user. Blank entries are ignored.
         *
         * @param terms terms or phrases to allow
         * @return this builder
         */
        public Builder allowlist(Collection<String> terms) {
            if (terms != null) {
                for (String term : terms) {
                    if (term != null && !term.isBlank()) {
                        customAllowTerms.add(term.trim());
                    }
                }
            }
            return this;
        }

        /** Alias for {@link #allowlist(Collection)}. */
        public Builder allowList(Collection<String> terms) {
            return allowlist(terms);
        }

        /** Varargs overload for {@link #allowlist(Collection)}. */
        public Builder allowlist(String... terms) {
            return allowlist(terms == null ? List.of() : Arrays.asList(terms));
        }

        /** Varargs overload for {@link #allowList(Collection)}. */
        public Builder allowList(String... terms) {
            return allowlist(terms);
        }

        /**
         * Enables or disables the bundled whole-word/phrase lexicon (BLOCK and REVIEW).
         * Custom block/allow lists remain active when the bundled lexicon is disabled.
         *
         * @param enabled {@code false} to disable default lexicon matching
         * @return this builder
         */
        public Builder lexiconEnabled(boolean enabled) {
            this.lexiconEnabled = enabled;
            return this;
        }

        /**
         * Controls the post-2.1.2 narrow technical-object exemptions for
         * {@code hate/despise/kill all ...}. When {@code true} (default), unambiguous
         * process/thread/job/task/container/pod objects are exempt; {@code false} restores the
         * 2.1.2 legacy pattern that blocks those technical phrases as well.
         */
        public Builder technicalObjectExemptions(boolean enabled) {
            this.technicalObjectExemptions = enabled;
            return this;
        }

        /**
         * <strong>Replaces</strong> all default category-based patterns with patterns
         * loaded from {@code sectionKey} in the given YAML file.
         *
         * @param file       path to the YAML file
         * @param sectionKey top-level YAML key to load
         * @return this builder
         */
        public Builder patternsFromFile(Path file, String sectionKey) {
            this.overrideSpecs          = PatternLoader.loadSpecsFromFile(file, sectionKey);
            this.overrideEnginePatterns = PatternLoader.buildRegexEngineFromFile(file, sectionKey).patterns();
            this.overrideKeywordPatterns = PatternLoader.buildKeywordEngineFromFile(file, sectionKey).keywords();
            return this;
        }

        /**
         * <strong>Adds</strong> patterns from the given YAML file on top of the default
         * (or overridden) pattern set.  Supports both {@code type: REGEX} and
         * {@code type: KEYWORD} entries.
         *
         * @param file       path to the YAML file
         * @param sectionKey top-level YAML key to load
         * @return this builder
         */
        public Builder addPatternsFromFile(Path file, String sectionKey) {
            this.extraSpecs.addAll(PatternLoader.loadSpecsFromFile(file, sectionKey));
            this.extraEnginePatterns.putAll(PatternLoader.buildRegexEngineFromFile(file, sectionKey).patterns());
            this.extraKeywordPatterns.putAll(PatternLoader.buildKeywordEngineFromFile(file, sectionKey).keywords());
            return this;
        }

        /**
         * <strong>Replaces</strong> the default multilingual keyword list with all keywords
         * from the given YAML file.
         */
        public Builder keywordsFromFile(Path file) {
            this.overrideKeywords = PatternLoader.loadAllKeywordsFromFile(file);
            return this;
        }

        /**
         * <strong>Adds</strong> keywords from the given YAML file on top of the defaults.
         */
        public Builder addKeywordsFromFile(Path file) {
            this.extraKeywords.addAll(PatternLoader.loadAllKeywordsFromFile(file));
            return this;
        }

        /**
         * Enables or disables multilingual toxicity detection for ZH/JA/AR/HI/TR/KO.
         */
        public Builder multilingualEnabled(boolean enabled) {
            this.multilingualEnabled = enabled;
            return this;
        }

        public ToxicityChecker build() {
            return new ToxicityChecker(this);
        }
    }
}
