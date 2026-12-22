package io.jguardrails.normalize;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * The complete, immutable set of {@link DetectionView views} generated for one text.
 *
 * <p>The set always contains at least one view; the first view is the primary/canonical view
 * used for backward-compatible normalized text. The original text is retained alongside all
 * views, and the set also records cheap script and emoji observations that do not require a
 * separate text representation.</p>
 *
 * <p>Views are stored in the context under
 * {@link #INPUT_CONTEXT_KEY} or {@link #OUTPUT_CONTEXT_KEY} depending on the pipeline phase.</p>
 */
public final class DetectionViews {

    /** {@link io.jguardrails.core.RailContext} key for input views. */
    public static final String INPUT_CONTEXT_KEY = "jg.detectionViews.input";

    /** {@link io.jguardrails.core.RailContext} key for output views. */
    public static final String OUTPUT_CONTEXT_KEY = "jg.detectionViews.output";

    /** Limit names recorded when generation stops early. */
    public static final String LIMIT_MAX_INPUT_LENGTH = "max-input-length";
    public static final String LIMIT_MAX_VIEWS = "max-views";
    public static final String LIMIT_MAX_DECODE_DEPTH = "max-decode-depth";
    public static final String LIMIT_MAX_VIEW_LENGTH = "max-view-length";
    public static final String LIMIT_GENERATION_TIME = "generation-time";

    private final String originalText;
    private final List<DetectionView> views;
    private final List<String> limitsReached;
    private final boolean mixedScript;
    private final Set<String> scripts;
    private final List<SourceSpan> mixedScriptSpans;
    private final List<SourceSpan> emojiMarkers;
    private final Duration generationTime;

    /**
     * Creates an immutable detection-view set.
     *
     * @param originalText     original text; never {@code null}
     * @param views            at least one view; the first is the canonical view
     * @param limitsReached    names of limits that stopped generation early
     * @param mixedScript      whether a single token mixes scripts
     * @param scripts          scripts present in the text
     * @param mixedScriptSpans spans of mixed-script tokens
     * @param emojiMarkers     spans of emoji/pictograph markers
     * @param generationTime   generation duration
     */
    public DetectionViews(
            String originalText,
            List<DetectionView> views,
            List<String> limitsReached,
            boolean mixedScript,
            Set<String> scripts,
            List<SourceSpan> mixedScriptSpans,
            List<SourceSpan> emojiMarkers,
            Duration generationTime) {
        this.originalText = Objects.requireNonNull(originalText, "originalText must not be null");
        Objects.requireNonNull(views, "views must not be null");
        if (views.isEmpty()) {
            throw new IllegalArgumentException("At least one detection view is required");
        }
        this.views = List.copyOf(views);
        List<String> limits = limitsReached == null ? List.of() : List.copyOf(limitsReached);
        this.limitsReached = Collections.unmodifiableList(new ArrayList<>(limits));
        this.mixedScript = mixedScript;
        this.scripts = scripts == null
                ? Set.of()
                : Collections.unmodifiableSet(new LinkedHashSet<>(scripts));
        this.mixedScriptSpans = mixedScriptSpans == null ? List.of() : List.copyOf(mixedScriptSpans);
        this.emojiMarkers = emojiMarkers == null ? List.of() : List.copyOf(emojiMarkers);
        this.generationTime = Objects.requireNonNull(generationTime, "generationTime must not be null");
        Set<String> ids = new LinkedHashSet<>();
        for (DetectionView view : this.views) {
            if (!ids.add(view.id())) {
                throw new IllegalArgumentException("Duplicate detection view id: " + view.id());
            }
        }
    }

    /**
     * Creates a single-view set used when normalization is disabled.
     *
     * @param originalText original text
     * @param kind         view kind
     * @param id           view id
     * @param transforms   transformation chain
     * @return single-view set
     */
    public static DetectionViews single(String originalText, DetectionViewKind kind,
                                        String id, List<String> transforms) {
        DetectionView view = new DetectionView(id, kind, originalText, transforms, 0,
                0, originalText.length());
        return new DetectionViews(originalText, List.of(view), List.of(), false, Set.of(),
                List.of(), List.of(), Duration.ZERO);
    }

    /** @return original text from which all views were derived */
    public String originalText() {
        return originalText;
    }

    /** @return immutable ordered list of views; first is canonical */
    public List<DetectionView> all() {
        return views;
    }

    /** @return canonical/primary view */
    public DetectionView canonical() {
        return views.get(0);
    }

    /**
     * Finds a view by id.
     *
     * @param id view id
     * @return optional view
     */
    public Optional<DetectionView> byId(String id) {
        for (DetectionView view : views) {
            if (view.id().equals(id)) {
                return Optional.of(view);
            }
        }
        return Optional.empty();
    }

    /** @return names of limits that stopped view generation early; empty when complete */
    public List<String> limitsReached() {
        return limitsReached;
    }

    /** @return {@code true} when a single token contains letters from more than one script */
    public boolean mixedScript() {
        return mixedScript;
    }

    /** @return script names present in the original text */
    public Set<String> scripts() {
        return scripts;
    }

    /**
     * @return {@code true} when the text contains letters from more than one script
     *         (a cheap mixed-language/mixed-script observation, not a language detector)
     */
    public boolean multipleScripts() {
        return scripts.size() > 1;
    }

    /** @return spans of tokens that mix scripts */
    public List<SourceSpan> mixedScriptSpans() {
        return mixedScriptSpans;
    }

    /** @return spans of emoji/pictograph markers in the original text */
    public List<SourceSpan> emojiMarkers() {
        return emojiMarkers;
    }

    /** @return time spent generating this view set */
    public Duration generationTime() {
        return generationTime;
    }

    /** @return number of views */
    public int size() {
        return views.size();
    }
}
