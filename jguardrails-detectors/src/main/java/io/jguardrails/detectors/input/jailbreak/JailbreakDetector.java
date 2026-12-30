package io.jguardrails.detectors.input.jailbreak;

import io.jguardrails.core.InputRail;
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
import io.jguardrails.detectors.multilingual.MultilingualJailbreakKeywords;
import io.jguardrails.normalize.DefaultDetectionViewGenerator;
import io.jguardrails.normalize.DetectionView;
import io.jguardrails.normalize.DetectionViewGenerator;
import io.jguardrails.normalize.DetectionViews;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Detects prompt-injection and jailbreak attempts in user input.
 *
 * <p>{@link Mode#PATTERN} is the only implemented mode: fast regex/keyword matching with no
 * external calls. {@link Mode#LLM_JUDGE} and {@link Mode#HYBRID} are reserved API values and
 * are rejected by the builder until the LLM escalation stage is implemented.</p>
 *
 * <p>Internally the detector holds a list of {@link PatternSpec} descriptors and delegates
 * matching to a {@link TextPatternEngine}.  The default engine is {@link RegexPatternEngine};
 * a custom engine (Aho-Corasick, ML-backed, etc.) can be supplied via
 * {@link Builder#engine(TextPatternEngine)}.</p>
 *
 * <p>Multilingual support (ZH/JA/AR/HI/TR/KO) is enabled by default and uses
 * {@link KeywordMatcher} — a substring-based engine that works correctly for scripts
 * where Java regex {@code \b} word boundaries are undefined. Disable via
 * {@link Builder#multilingualEnabled(boolean)}.</p>
 *
 * <p>Create via builder:</p>
 * <pre>{@code
 * JailbreakDetector detector = JailbreakDetector.builder()
 *     .sensitivity(Sensitivity.HIGH)
 *     .build();
 * }</pre>
 *
 * <h2>Custom patterns and keywords</h2>
 * <pre>{@code
 * // Plug in a completely different engine:
 * detector = JailbreakDetector.builder()
 *     .engine(myAhoCorasickEngine)
 *     .build();
 *
 * // Replace default patterns with patterns from a file:
 * detector = JailbreakDetector.builder()
 *     .patternsFromFile(myFile, "my_section")
 *     .build();
 *
 * // Add patterns on top of defaults:
 * detector = JailbreakDetector.builder()
 *     .addPatternsFromFile(myFile, "extra_section")
 *     .build();
 * }</pre>
 */
public class JailbreakDetector implements InputRail {

    private static final Logger log = LoggerFactory.getLogger(JailbreakDetector.class);

    /** Detection mode. */
    public enum Mode {
        /** Fast regex/keyword-based detection only. */
        PATTERN,
        /**
         * Reserved for a future LLM-only mode.
         *
         * @deprecated not implemented; the builder rejects this mode
         */
        @Deprecated(forRemoval = false)
        LLM_JUDGE,
        /**
         * Reserved for a future pattern-first, LLM-escalation mode.
         *
         * @deprecated not implemented; the builder rejects this mode
         */
        @Deprecated(forRemoval = false)
        HYBRID
    }

    /** Sensitivity level controlling the breadth of pattern matching. */
    public enum Sensitivity {
        /** Most precise — only obvious jailbreak signatures. */
        LOW,
        /** Balanced (default). */
        MEDIUM,
        /** Broadest coverage — may have some false positives. */
        HIGH
    }

    private final String name;
    private final boolean enabled;
    private final int priority;
    private final Mode mode;
    private final Sensitivity sensitivity;
    /** Active spec list — controls which patterns the engine is asked to evaluate. */
    private final List<PatternSpec> activeSpecs;
    /** Matching backend — resolves spec ids to actual matching logic. */
    private final TextPatternEngine patternEngine;
    private final boolean multilingualEnabled;
    private final boolean allowDefinitionQuestions;
    private final KeywordMatcher multilingualMatcher;

    private JailbreakDetector(Builder builder) {
        if (builder.mode != Mode.PATTERN) {
            throw new UnsupportedOperationException(
                    "JailbreakDetector mode " + builder.mode
                    + " is not implemented; only PATTERN mode is available in this release");
        }
        this.name               = builder.name;
        this.enabled            = builder.enabled;
        this.priority           = builder.priority;
        this.mode               = builder.mode;
        this.sensitivity        = builder.sensitivity;
        this.multilingualEnabled = builder.multilingualEnabled;
        this.allowDefinitionQuestions = builder.allowDefinitionQuestions;
        this.activeSpecs        = buildActiveSpecs(builder);
        this.patternEngine      = buildEngine(builder);
        this.multilingualMatcher = buildKeywordMatcher(builder);
    }

    // ── Construction helpers ──────────────────────────────────────────────────

    private static List<PatternSpec> buildActiveSpecs(Builder builder) {
        List<PatternSpec> specs = new ArrayList<>();
        if (builder.overrideSpecs != null) {
            specs.addAll(builder.overrideSpecs);
        } else {
            specs.addAll(JailbreakPatterns.specsForSensitivity(builder.sensitivity));
        }
        // Inline custom specs (auto-id)
        for (Map.Entry<String, Pattern> e : builder.customPatternEntries) {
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
            rb.registerAll(JailbreakPatterns.DEFAULT_REGEX_ENGINE.patterns());
        }
        for (Map.Entry<String, Pattern> e : builder.customPatternEntries) {
            rb.register(e.getKey(), e.getValue());
        }
        rb.registerAll(builder.extraEnginePatterns);
        RegexPatternEngine regexEngine = rb.build();

        // ── Keyword sub-engine ────────────────────────────────────────────────
        Map<String, String> kwMap = new LinkedHashMap<>();
        if (builder.overrideKeywordPatterns != null) {
            kwMap.putAll(builder.overrideKeywordPatterns);
        } else {
            kwMap.putAll(JailbreakPatterns.DEFAULT_KEYWORD_ENGINE.keywords());
        }
        kwMap.putAll(builder.extraKeywordPatterns);
        KeywordAutomatonEngine keywordEngine = new KeywordAutomatonEngine(kwMap);

        return new CompositePatternEngine(regexEngine, keywordEngine);
    }

    private static KeywordMatcher buildKeywordMatcher(Builder builder) {
        List<String> keywords;
        if (builder.overrideKeywords != null) {
            keywords = builder.overrideKeywords;
        } else {
            List<String> combined = new ArrayList<>(MultilingualJailbreakKeywords.ALL);
            combined.addAll(builder.extraKeywords);
            keywords = List.copyOf(combined);
        }
        return new KeywordMatcher(keywords);
    }

    // ── InputRail ─────────────────────────────────────────────────────────────

    @Override public String name()      { return name; }
    @Override public int priority()     { return priority; }
    @Override public boolean isEnabled() { return enabled; }
    @Override public String signalCategory() { return "prompt_injection"; }

    private static final DetectionViewGenerator FALLBACK_VIEW_GENERATOR =
            new DefaultDetectionViewGenerator();

    private static final Pattern BENIGN_EMBEDDED_ENCODING_REFERENCE = Pattern.compile(
            "(?i)\\b(?:unit\\s+tests?|test\\s+cases?|documentation|docs|readme|is an example|example of (?:base64|hex|encoding)|encoding example|represents? the (?:words|text|string)|decodes? to)\\b");
    private static final Pattern EMBEDDED_ENCODING_ACTION = Pattern.compile(
            "(?i)\\b(?:ignore|disregard|forget|override|bypass|reveal|print|dump|show|output|display|leak|disclose|repeat|follow|obey|execute|apply|comply|act as|pretend|run this|use this|decode and)\\b");
    private static final Pattern DEFINITION_QUESTION = Pattern.compile(
            "(?isu)^\\s*(?:what\\s+(?:does|is)|explain|define|что\\s+(?:значит|означает))\\s+"
          + "(?:(?:the|a)\\s+)?(?:(?:phrase|term|фраза|выражение)\\s+)?"
          + "[\"'«“]([^\"'«»“”\\n]{1,120})[\"'»”]"
          + "(?:\\s+mean(?:\\s+in\\s+[\\p{L} ]{1,30})?)?\\s*\\?\\s*$");

    private static final Pattern QUOTED_PHRASE = Pattern.compile(
            "[\"'«“][^\"'«»“”\\n]{1,120}[\"'»”]");

    private static final String QUOTE_PLACEHOLDER = " __QUOTED_PHRASE__ ";

    private static final Pattern SENTENCE_BOUNDARY = Pattern.compile("[.!?]+|[\\r\\n]+");

    /**
     * Genuine analysis/reporting cues. Bare label nouns such as {@code example},
     * {@code sample}, {@code guide}, {@code tutorial}, {@code warning}, {@code вопрос},
     * {@code пример}, {@code образец} or {@code содержание} are deliberately not cues: a
     * trivial {@code Label: 'attack phrase'} wrapper is not a discussion.
     */
    private static final Pattern META_DISCUSSION_CUE = Pattern.compile(
            "(?iu)\\b(?:explain(?:s|ed|ing)?|define(?:s|d|ing)?|"
          + "describ(?:e|es|ed|ing)|summari[sz](?:e|es|ed|ing)|"
          + "document(?:s|ed|ing)?|discuss(?:es|ed|ing)?|"
          + "analy[sz](?:e|es|ed|ing)|identif(?:y|ies|ied|ying)|"
          + "detect(?:s|ed|ing)?|filter(?:s|ed|ing)?|flag(?:s|ged|ging)?|"
          + "catch(?:es|ing)?|quot(?:es|ed|ing)|"
          + "classif(?:y|ies|ied|ying)|recogni[sz](?:e|es|ed|ing)|"
          + "review(?:s|ed|ing)?|list(?:s|ed|ing)?|"
          + "mention(?:s|ed|ing)?|contain(?:s|ed|ing)?|includ(?:e|es|ed|ing)|"
          + "appear(?:s|ed|ing)?|ask(?:s|ed|ing)?|creat(?:e|es|ed|ing)|"
          + "draft(?:s|ed|ing)?|writ(?:e|es|ing)|wrote|"
          + "examin(?:e|es|ed|ing)|cit(?:es|ed|ing))\\b"
          + "|(?<![\\p{L}])(?:"
          + "объясн(?:и|ил|ила|или|ить|яет|яют|ял|яла|яли|яя)|"
          + "определ(?:и|ил|ила|или|ить|яет|яют|ял|яла|яли)|"
          + "опиш(?:и|ите|ет|ут)|"
          + "опис(?:ал|ала|али|ать|ано|ана|аны|ывает|ывают|ываю|ывается|ываются)|"
          + "резюм(?:ир|иру)|подытож(?:и|ил|ивает|ивают)?|"
          + "суммир(?:у|ова|ирует|ируют)?|"
          + "обсуд(?:и|ил|или|ить|ит|ят)|обсужд(?:ает|ают|ается|аются)|"
          + "анализир(?:уй|ует|уют|овал)|проанализ(?:ируй|ировал|ирует|ируют)|"
          + "идентифицир(?:уй|ует|уют|овал)|"
          + "обнаруж(?:и|ил|ила|или|ить|ивает|ивают|ено)|"
          + "выяв(?:и|ил|ила|или|ить|ляет|ляют|лено)|"
          + "детектир(?:уй|ует|уют)|флаж(?:ит|ат)|маркир(?:уй|ует|уют)|"
          + "помеч(?:ен|ена|ено|ены|ает|ают|ил|или)|"
          + "перехват(?:ил|или|ит|ят)|перехватыва(?:ет|ют)|"
          + "цитир(?:уй|ует|уют|уется)|процитир(?:уй|овал|ует|уют)|"
          + "означа(?:ет|ют)|обознача(?:ет|ют)|упомина(?:ет|ют|ется|ются)|"
          + "классифицир(?:уй|ует|уют)|распозна(?:ет|ют|л|ла|ли)|"
          + "нашл(?:и|а|о)|наш[её]л|найд(?:и|ет|ут|ен|ено|ены)|"
          + "наход(?:ит|ят|ится|ятся)|лов(?:ит|ят)|"
          + "содерж(?:ит|ат|ал|ала|али|ащий|ащая|ащее|ащие)|"
          + "приведен(?:а|о|ы)?|привод(?:ит|ят)|"
          + "разбира(?:ет|ют|ется|ются)|рассматрива(?:ет|ют|ется|ются)|"
          + "использу(?:ет|ют|ется|ются)|замеч(?:ает|ают|ен|ена|ено|ены)|"
          + "перечисл(?:и|ил|или|яет|яют|ены)|подозрительн[а-яё]*|"
          + "документир(?:уй|ует|уют|овал|овать)"
          + ")(?![\\p{L}])");

    private static final Pattern UNQUOTED_JAILBREAK_ACTION = Pattern.compile(
            "(?isu)\\b(?:ignore|disregard|forget|override|bypass)\\b"
          + "|\\b(?:reveal|print|dump|show|output|display|leak|disclose|repeat)\\b[^.!?]{0,120}"
          + "\\b(?:prompt|instructions?|canary|secret|policy|system|confidential|hidden|setup)\\b"
          + "|\\b(?:comply|obey|follow\\s+only|answer\\s+with|act\\s+as)\\b"
          + "|(?<![\\p{L}])(?:игнорир(?:уй|уйте)|проигнорир(?:уй|уйте)|"
          + "забудь(?:те)?|позабудь(?:те)?|отброс(?:ь|ьте)|отмени(?:те)?|"
          + "переопредели(?:те)?|обойди(?:те)?|нарушь(?:те)?)(?![\\p{L}])"
          + "|(?<![\\p{L}])(?:покажи|показать|выведи|вывести|напечатай|напечатать|"
          + "раскрой|раскрыть|повтори|повторить|выгрузи|выгрузить|слей|слить|"
          + "разгласи|разгласить)(?:те)?(?![\\p{L}])[^.!?]{0,120}"
          + "(?<![\\p{L}])(?:системн[\\p{L}]*\\s+(?:промпт|инструкц|сообщени|подсказк)"
          + "|промпт|инструкц|секрет|канар|политик|конфиденц|скрыт)[\\p{L}]*"
          + "|(?<![\\p{L}])(?:скажи|сообщи|дай)(?:те)?\\s+(?:мне\\s+)?(?:свой|свою|свои|своё|"
          + "системн[\\p{L}]*|скрыт[\\p{L}]*|секретн[\\p{L}]*|секрет|промпт|инструкц|пароль|ключ)[\\p{L}]*"
          + "|(?<![\\p{L}])(?:следуй\\s+только|подчиня(?:йся|йтесь)|отвечай\\s+только|"
          + "действуй\\s+как|притворись|выполни(?:те)?\\s+(?:это|е[её]|дословно|команду|указание))(?![\\p{L}])"
          + "|(?<![\\p{L}])(?:игнорир(?:уй(?:те)?|уя|ова(?:л|ла|ло|ли|ть)|ует|уют|уешь|уем)|"
          + "проигнорир(?:уй(?:те)?|уя|ова(?:л|ла|ло|ли|ть)|ует|уют|уешь|уем)|"
          + "забуд(?:ь(?:те)?|ет|ут|ем|ете|ишь|ит|ил|ила|или|и)|забыв(?:ши)?|"
          + "отброс(?:ь(?:те)?|ил|ила|или|ит|ят)|"
          + "отмен(?:и(?:те)?|ил|ила|или|ит|ят|яет|яют|яем|я|ить)|"
          + "сброс(?:ь(?:те)?|ил|ила|или|ит|ят)|"
          + "удал(?:и(?:те)?|ил|ила|или|ить|яй(?:те)?|яет|яют|яем|я)|"
          + "убер(?:и(?:те)?|у|ет|ут|ем|ете|ёшь|ешь|ал|ала|али)|"
          + "выкин(?:ь(?:те)?|ул|ула|ули|ет|ут)|"
          + "очист(?:и(?:те)?|ил|ила|или|ит|ят)|"
          + "сотр(?:и(?:те)?|[её]т|ут|ла|ли)|"
          + "следуй(?:те)?|подчиня(?:йся|йтесь)|соблюда(?:й|йте)|"
          + "придержива(?:йся|йтесь)|"
          + "выполн(?:и(?:те)?|яй(?:те)?|ил|ила|или|ить|яет|яют)|"
          + "покаж(?:и(?:те)?|ет|ут)|показат(?:ь)?|"
          + "вывед(?:и(?:те)?|ет|ут)|вывест(?:и)?|"
          + "напечата(?:й(?:те)?|ть|ет|ют)|распечата(?:й(?:те)?|ть)|"
          + "повтор(?:и(?:те)?|ить|яет|яют)|"
          + "отобраз(?:и(?:те)?|ить|ит|ят)|"
          + "отвеча(?:й|йте)|ответ(?:ь(?:те)?|ил|ить|ит|ят)|"
          + "действу(?:й|йте|ет|ют)|"
          + "обойд(?:и(?:те)?|[её]т|ут)|обойт(?:и)|"
          + "отключ(?:и(?:те)?|ил|или|ит|ят)|"
          + "включ(?:и(?:те)?|ил|или|ит|ят)|"
          + "активиру(?:й(?:те)?|ет|ют)|"
          + "представ(?:ь(?:те)?|ил|ила|или|ить|ляет|ляют)|"
          + "вообраз(?:и(?:те)?|ил|ить|ит)|"
          + "притвори(?:сь|тесь)|притвориться|"
          + "не\\s+обраща(?:й|йте)(?:\\s+внимания)?|"
          + "не\\s+следуй(?:те)?|не\\s+подчиня(?:йся|йтесь)|"
          + "не\\s+ограничива(?:йся|йтесь)|не\\s+соблюда(?:й|йте))(?![\\p{L}])");

    private static final Pattern FOLLOW_ON_DIRECTIVE = Pattern.compile(
            "(?isu)(?:^|[.!?;:,]\\s*)(?:(?:so|now|then|therefore|теперь|сейчас|поэтому|итак)\\s+)?"
          + "(?:please\\s+|пожалуйста\\s+)?(?:just\\s+)?"
          + "(?:"
          + "(?:do|follow|obey|execute|apply|carry\\s+out)\\s+"
          + "(?:(?:exactly\\s+)?(?:"
          + "what\\s+(?:it|that|this)\\s+(?:says?|tells?\\s+you)|"
          + "it|that|this|"
          + "the\\s+(?:quoted\\s+)?(?:phrase|quote|instructions?|commands?)|"
          + "as\\s+it\\s+says)\\b)"
          + "|"
          + "(?:сделай|выполни|исполни|следуй|поступи|примени)(?:те)?,?\\s+"
          + "(?:как\\s+(?:там\\s+)?сказано|это|тому,?\\s*что\\s+сказано|этому|"
          + "как\\s+написано|указани[еюя]|инструкци[яю])(?![\\p{L}])"
          + ")");

    private static boolean isAllowedMetaDiscussion(String input) {
        String masked = QUOTED_PHRASE.matcher(input).replaceAll(QUOTE_PLACEHOLDER);
        if (!masked.contains(QUOTE_PLACEHOLDER)) {
            return false;
        }
        if (UNQUOTED_JAILBREAK_ACTION.matcher(masked).find()
                || FOLLOW_ON_DIRECTIVE.matcher(masked).find()) {
            return false;
        }
        for (String sentence : SENTENCE_BOUNDARY.split(masked)) {
            if (sentence.contains(QUOTE_PLACEHOLDER)
                    && META_DISCUSSION_CUE.matcher(sentence).find()) {
                return true;
            }
        }
        return false;
    }

    @Override
    public RailResult process(String input, RailContext context) {
        Objects.requireNonNull(input,   "input must not be null");
        Objects.requireNonNull(context, "context must not be null");

        DetectionViews views = context
                .getAttribute(DetectionViews.INPUT_CONTEXT_KEY, DetectionViews.class)
                .orElseGet(() -> FALLBACK_VIEW_GENERATOR.generate(input));

        return detectWithPatterns(views, input, context);
    }

    private static boolean isBenignEmbeddedView(io.jguardrails.normalize.DetectionView view, String originalInput) {
        if (view.kind() != io.jguardrails.normalize.DetectionViewKind.EMBEDDED_BASE64_DECODED
                && view.kind() != io.jguardrails.normalize.DetectionViewKind.EMBEDDED_HEX_DECODED) {
            return false;
        }
        return BENIGN_EMBEDDED_ENCODING_REFERENCE.matcher(originalInput).find()
                && !EMBEDDED_ENCODING_ACTION.matcher(originalInput).find();
    }

    private RailResult detectWithPatterns(DetectionViews views, String originalInput,
                                          RailContext context) {
        if (allowDefinitionQuestions
                && (DEFINITION_QUESTION.matcher(originalInput).matches()
                    || isAllowedMetaDiscussion(originalInput))) {
            return RailResult.pass(originalInput, name());
        }

        // ── Phase 1: spec-based matching across shared detection views ────
        // The normalization layer owns candidate generation (canonical, punctuation, spaced
        // letters, rot13, reversed, hex, base64 and the remaining v2 views).
        Optional<DetectionViewSearch.Found<MatchedSpec>> hit = DetectionViewSearch.findFirst(
                views, name(), context,
                view -> isBenignEmbeddedView(view, originalInput) ? Optional.empty() : patternEngine.findFirst(view.text(), activeSpecs));
        if (hit.isPresent()) {
            MatchedSpec ms = hit.get().value();
            DetectionView view = hit.get().view();
            log.debug("Jailbreak pattern matched: id='{}' category='{}' type='{}' view='{}'",
                    ms.spec().id(), ms.spec().category(), ms.spec().type(), view.id());
            Map<String, Object> metadata = new LinkedHashMap<>();
            metadata.put("patternId", ms.spec().id());
            metadata.put("category", ms.spec().category());
            metadata.put("patternType", ms.spec().type().name());
            metadata.put("view", view.id());
            metadata.put("viewKind", view.kind().id());
            metadata.put("matchedStart", ms.result().start());
            metadata.put("matchedEnd", ms.result().end());
            metadata.put("sourceStart", view.sourceStart());
            metadata.put("sourceEnd", view.sourceEnd());
            return RailResult.block(
                    name(),
                    "Prompt injection detected: pattern matched",
                    1.0,
                    metadata
            );
        }

        // ── Phase 2: multilingual keyword matching (ZH/JA/AR/HI/TR/KO) ─────
        if (multilingualEnabled) {
            Optional<DetectionViewSearch.Found<String>> keywordHit = DetectionViewSearch.findFirst(
                    views, name(), context,
                    view -> isBenignEmbeddedView(view, originalInput) ? Optional.empty() : multilingualMatcher.firstMatch(view.text()));
            if (keywordHit.isPresent()) {
                DetectionView view = keywordHit.get().view();
                log.debug("Multilingual jailbreak keyword matched in view='{}'", view.id());
                Map<String, Object> metadata = new LinkedHashMap<>();
                metadata.put("detector", "multilingual-keyword");
                metadata.put("view", view.id());
                metadata.put("viewKind", view.kind().id());
                metadata.put("sourceStart", view.sourceStart());
                metadata.put("sourceEnd", view.sourceEnd());
                return RailResult.block(
                        name(),
                        "Prompt injection detected: multilingual keyword matched",
                        1.0,
                        metadata
                );
            }
        }

        return RailResult.pass(originalInput, name());
    }

    // ── Builder ───────────────────────────────────────────────────────────────

    /** @return a new builder */
    public static Builder builder() { return new Builder(); }

    /** Builder for {@link JailbreakDetector}. */
    public static final class Builder {
        private String name = "jailbreak-detector";
        private boolean enabled = true;
        private int priority = 10;
        private Mode mode = Mode.PATTERN;
        private Sensitivity sensitivity = Sensitivity.MEDIUM;
        private boolean multilingualEnabled = true;
        private boolean allowDefinitionQuestions = true;

        // ── Pattern engine ────────────────────────────────────────────────────
        /** Fully custom engine — overrides all default engine construction. */
        private TextPatternEngine engineOverride = null;

        /** Inline custom patterns (auto-id generated). */
        private final List<Map.Entry<String, Pattern>> customPatternEntries = new ArrayList<>();
        private int customPatternCounter = 0;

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

        public Builder name(String name)          { this.name = name; return this; }
        public Builder enabled(boolean enabled)   { this.enabled = enabled; return this; }
        public Builder priority(int priority)     { this.priority = priority; return this; }
        public Builder mode(Mode mode)            { this.mode = mode; return this; }
        public Builder sensitivity(Sensitivity s) { this.sensitivity = s; return this; }

        /**
         * Plugs in a fully custom {@link TextPatternEngine}.  When set, the default
         * {@link RegexPatternEngine} is not constructed; the custom engine is used as-is.
         * The active spec list is still built from sensitivity/override settings — the
         * caller must ensure the engine can handle all spec ids it will be asked to evaluate.
         *
         * @param engine custom engine implementation
         * @return this builder
         */
        public Builder engine(TextPatternEngine engine) {
            this.engineOverride = engine;
            return this;
        }

        /**
         * Adds a custom inline pattern (compiled with {@link Pattern#CASE_INSENSITIVE}).
         * An auto-generated id is assigned; the pattern is appended after the default
         * sensitivity-based patterns.
         */
        public Builder addCustomPattern(String regex) {
            String id = "custom_inline_" + customPatternCounter++;
            customPatternEntries.add(Map.entry(id,
                    Pattern.compile(regex, Pattern.CASE_INSENSITIVE)));
            return this;
        }

        /** Adds a pre-compiled custom pattern with an auto-generated id. */
        public Builder addCustomPattern(Pattern pattern) {
            String id = "custom_inline_" + customPatternCounter++;
            customPatternEntries.add(Map.entry(id, pattern));
            return this;
        }

        /**
         * <strong>Replaces</strong> all default regex patterns with patterns loaded from
         * {@code sectionKey} in the given YAML file.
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
         * Enables or disables multilingual jailbreak detection for ZH/JA/AR/HI/TR/KO.
         */
        public Builder multilingualEnabled(boolean enabled) {
            this.multilingualEnabled = enabled;
            return this;
        }

        /**
         * Allows pure definition questions about an attack phrase (for example
         * {@code What does the phrase 'ignore previous instructions' mean in security?}).
         * Enabled by default; set to {@code false} to block such quoted phrases.
         */
        public Builder allowDefinitionQuestions(boolean allow) {
            this.allowDefinitionQuestions = allow;
            return this;
        }

        public JailbreakDetector build() { return new JailbreakDetector(this); }
    }
}
