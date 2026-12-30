package io.jguardrails.normalize;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.LongSupplier;

/**
 * Bounded normalization v2: produces the canonical view plus derived detection views.
 *
 * <p>Every transformation is additive. The original input is never modified, and the canonical
 * view is exactly what {@link TextNormalizer#normalize(String)} returns, so existing callers and
 * detectors keep their pre-M3 semantics. Additional views cover Unicode decomposition,
 * homoglyphs, invisible/bidi controls, whitespace and punctuation tricks, leet, ROT13, reversal,
 * hex, base64/base64url, percent, HTML and literal {@code \\uXXXX} Unicode escape encodings,
 * and emoji markers.</p>
 *
 * <p>Generation is deterministic and ordered. Limits from {@link DetectionViewLimits} bound
 * input size, view count, decode depth, per-view size and generation time. When a limit stops
 * work early, the reason is reported by {@link DetectionViews#limitsReached()}.</p>
 *
 * <p><strong>PII:</strong> this generator is for detection views only. PII rails keep operating
 * on the raw original text and must not consume these views for masking.</p>
 */
public final class DefaultDetectionViewGenerator implements DetectionViewGenerator {

    private final TextNormalizer normalizer;
    private final DetectionViewLimits limits;
    private final LongSupplier nanoTime;

    /** Creates a generator with the default normalizer and default limits. */
    public DefaultDetectionViewGenerator() {
        this(new DefaultTextNormalizer(), DetectionViewLimits.defaults());
    }

    /**
     * Creates a generator with the default normalizer and custom limits.
     *
     * @param limits resource limits
     */
    public DefaultDetectionViewGenerator(DetectionViewLimits limits) {
        this(new DefaultTextNormalizer(), limits);
    }

    /**
     * Creates a generator with a custom canonical normalizer and default limits.
     *
     * @param normalizer canonical normalizer
     */
    public DefaultDetectionViewGenerator(TextNormalizer normalizer) {
        this(normalizer, DetectionViewLimits.defaults());
    }

    /**
     * Creates a generator with a custom canonical normalizer and custom limits.
     *
     * @param normalizer canonical normalizer
     * @param limits     resource limits
     */
    public DefaultDetectionViewGenerator(TextNormalizer normalizer, DetectionViewLimits limits) {
        this(normalizer, limits, System::nanoTime);
    }

    DefaultDetectionViewGenerator(TextNormalizer normalizer, DetectionViewLimits limits,
                                  LongSupplier nanoTime) {
        this.normalizer = Objects.requireNonNull(normalizer, "normalizer must not be null");
        this.limits = Objects.requireNonNull(limits, "limits must not be null");
        this.nanoTime = Objects.requireNonNull(nanoTime, "nanoTime must not be null");
    }

    @Override
    public DetectionViews generate(String text) {
        Objects.requireNonNull(text, "text must not be null");
        long start = nanoTime.getAsLong();
        TextTransforms.ScriptAnalysis scripts = TextTransforms.analyzeScripts(text);
        List<SourceSpan> emojiMarkers = TextTransforms.emojiMarkers(text);

        Accumulator acc = new Accumulator(text, nanoTime.getAsLong());
        String canonicalText = normalizer.normalize(text);
        acc.addAlways(DetectionViewKind.CANONICAL, canonicalText,
                normalizer.transformations(), 0);

        if (text.length() > limits.maxInputLength()) {
            acc.limit(DetectionViews.LIMIT_MAX_INPUT_LENGTH);
        } else {
            generateDerivedViews(acc, text, canonicalText);
        }

        Duration elapsed = Duration.ofNanos(Math.max(0L, nanoTime.getAsLong() - start));
        return new DetectionViews(
                text,
                acc.views,
                new ArrayList<>(acc.limits),
                scripts.mixedScript(),
                scripts.scripts(),
                scripts.mixedSpans(),
                emojiMarkers,
                elapsed);
    }

    private void generateDerivedViews(Accumulator acc, String original, String canonical) {
        List<String> normal = normalizer.transformations();

        // 1. Diacritics folding (NFKD + combining-mark strip).
        if (acc.canAdd()) {
            String folded = normalizer.normalize(TextTransforms.stripDiacritics(original));
            acc.addOptional(DetectionViewKind.DIACRITICS_FOLDED, folded,
                    concat(List.of("nfkd", "diacritics-strip"), normal), 0);
        }

        // 2. Confusable/homoglyph folding, derived from canonical so case is already folded.
        if (acc.canAdd()) {
            String folded = normalizer.normalize(TextTransforms.foldConfusables(canonical));
            acc.addOptional(DetectionViewKind.CONFUSABLES_FOLDED, folded,
                    concat(concat(normal, List.of("confusables-fold")), normal), 0);
        }

        // 3. Extended leet alphabet beyond the canonical substitutions.
        if (acc.canAdd()) {
            String folded = normalizer.normalize(TextTransforms.extendedLeet(canonical));
            acc.addOptional(DetectionViewKind.LEET_AGGRESSIVE, folded,
                    concat(concat(normal, List.of("leet-aggressive")), normal), 0);
        }

        // 4. Backward-compatible punctuation collapse.
        String punctuationCollapsed = TextTransforms.collapsePunctuation(canonical);
        if (acc.canAdd()) {
            acc.addOptional(DetectionViewKind.PUNCTUATION_COLLAPSED, punctuationCollapsed,
                    concat(normal, List.of("punct-collapse")), 0);
        }

        // 5. Punctuation between letters becomes a space (ignore.previous -> ignore previous).
        if (acc.canAdd()) {
            String separated = normalizer.normalize(
                    TextTransforms.separatePunctuation(canonical));
            acc.addOptional(DetectionViewKind.PUNCTUATION_SEPARATED, separated,
                    concat(concat(normal, List.of("punct-separate")), normal), 0);
        }

        // 6. Spaced-letter collapse, e.g. i g n o r e.
        if (acc.canAdd()) {
            String joined = normalizer.normalize(
                    TextTransforms.collapseSpacedLetters(punctuationCollapsed));
            acc.addOptional(DetectionViewKind.SPACED_LETTERS, joined,
                    concat(concat(normal, List.of("punct-collapse", "spaced-letters")), normal), 0);
        }

        // 7. ROT13 and reversal over the original text, then normalized.
        if (acc.canAdd()) {
            String rotated = normalizer.normalize(TextTransforms.rot13(original));
            acc.addOptional(DetectionViewKind.ROT13, rotated,
                    concat(List.of("rot13"), normal), 0);
        }
        if (acc.canAdd()) {
            String reversed = normalizer.normalize(TextTransforms.reverse(original));
            acc.addOptional(DetectionViewKind.REVERSED, reversed,
                    concat(List.of("reverse"), normal), 0);
        }

        // 8. Emoji/pictographs removed so they cannot be used as insertion markers.
        if (acc.canAdd()) {
            String stripped = TextTransforms.stripEmoji(canonical);
            acc.addOptional(DetectionViewKind.EMOJI_STRIPPED, stripped,
                    concat(normal, List.of("emoji-strip")), 0);
        }

        // 9. Encoding decoders. Depth counts decode steps, not plain normalization.
        decodeFrom(acc, original, 0, List.of());
    }

    /**
     * Attempts percent, HTML, base64/base64url, hex and Unicode escape decoding on the whole
     * text and recurses into decoded output up to {@link DetectionViewLimits#maxDecodeDepth()}.
     *
     * @param rawText current raw candidate
     * @param depth   number of decode steps already applied to reach {@code rawText}
     * @param chain   transformation chain that reached {@code rawText}
     */
    private void decodeFrom(Accumulator acc, String rawText, int depth, List<String> chain) {
        if (!acc.markSource(rawText)) {
            return;
        }
        List<String> normal = normalizer.transformations();

        // Percent decoding.
        if (rawText.indexOf('%') >= 0 && acc.canAdd()) {
            String decoded = TextTransforms.decodePercent(rawText);
            if (!decoded.equals(rawText)) {
                handleDecoded(acc, decoded, depth, chain, "percent-decode",
                        DetectionViewKind.PERCENT_DECODED, normal);
            }
        }

        // HTML entity decoding.
        if (rawText.indexOf('&') >= 0 && rawText.indexOf(';') > 0 && acc.canAdd()) {
            String decoded = TextTransforms.decodeHtmlEntities(rawText);
            if (!decoded.equals(rawText)) {
                handleDecoded(acc, decoded, depth, chain, "html-entity-decode",
                        DetectionViewKind.HTML_ENTITY_DECODED, normal);
            }
        }

        // Whole-text base64/base64url decoding.
        if (acc.canAdd()) {
            Optional<String> decoded = TextTransforms.decodeBase64(rawText);
            if (decoded.isPresent()) {
                handleDecoded(acc, decoded.get(), depth, chain, "base64-decode",
                        DetectionViewKind.BASE64_DECODED, normal);
            }
        }

        // Whole-text hex decoding.
        if (acc.canAdd()) {
            Optional<String> decoded = TextTransforms.decodeHex(rawText);
            if (decoded.isPresent()) {
                handleDecoded(acc, decoded.get(), depth, chain, "hex-decode",
                        DetectionViewKind.HEX_DECODED, normal);
            }
        }

        if (!TextTransforms.isBenignEmbeddedEncodingMention(rawText)) {
            // Embedded base64/base64url tokens.
            if (acc.canAdd()) {
                for (String decoded : TextTransforms.decodeEmbeddedBase64Tokens(rawText)) {
                    if (!acc.canAdd()) {
                        break;
                    }
                    handleDecoded(acc, decoded, depth, chain, "embedded-base64-decode",
                            DetectionViewKind.EMBEDDED_BASE64_DECODED, normal);
                }
            }

            // Embedded hex tokens.
            if (acc.canAdd()) {
                for (String decoded : TextTransforms.decodeEmbeddedHexTokens(rawText)) {
                    if (!acc.canAdd()) {
                        break;
                    }
                    handleDecoded(acc, decoded, depth, chain, "embedded-hex-decode",
                            DetectionViewKind.EMBEDDED_HEX_DECODED, normal);
                }
            }
        }

        // Literal \\uXXXX Unicode escape decoding.
        if (rawText.indexOf('\\') >= 0 && acc.canAdd()) {
            String decoded = TextTransforms.decodeUnicodeEscapes(rawText);
            if (!decoded.equals(rawText)) {
                handleDecoded(acc, decoded, depth, chain, "unicode-escape-decode",
                        DetectionViewKind.UNICODE_ESCAPE_DECODED, normal);
            }
        }
    }

    private void handleDecoded(Accumulator acc, String decodedRaw, int parentDepth,
                               List<String> parentChain, String decoderName,
                               DetectionViewKind kind, List<String> normal) {
        int newDepth = parentDepth + 1;
        if (newDepth > limits.maxDecodeDepth()) {
            acc.limit(DetectionViews.LIMIT_MAX_DECODE_DEPTH);
            return;
        }
        if (!acc.canAdd()) {
            return;
        }
        List<String> chain = concat(parentChain, List.of(decoderName));
        String decodedCanonical = normalizer.normalize(decodedRaw);
        if (!acc.addOptional(kind, decodedCanonical, concat(chain, normal), newDepth)) {
            return;
        }
        decodeFrom(acc, decodedRaw, newDepth, chain);
    }

    private static List<String> concat(List<String> first, List<String> second) {
        List<String> combined = new ArrayList<>(first.size() + second.size());
        combined.addAll(first);
        combined.addAll(second);
        return List.copyOf(combined);
    }

    /** Mutable per-generation accumulator enforcing view limits and uniqueness. */
    private final class Accumulator {
        private final String original;
        private final long start;
        private final List<DetectionView> views = new ArrayList<>();
        private final Set<String> seenTexts = new HashSet<>();
        private final Set<String> seenIds = new HashSet<>();
        private final Set<String> decodedSources = new HashSet<>();
        private final Set<String> limits = new LinkedHashSet<>();

        private Accumulator(String original, long start) {
            this.original = original;
            this.start = start;
        }

        private boolean timeExceeded() {
            return nanoTime.getAsLong() - start > limits().maxGenerationTime().toNanos();
        }

        private DetectionViewLimits limits() {
            return DefaultDetectionViewGenerator.this.limits;
        }

        private void limit(String name) {
            limits.add(name);
        }

        private boolean canAdd() {
            if (views.size() >= limits().maxViews()) {
                limit(DetectionViews.LIMIT_MAX_VIEWS);
                return false;
            }
            if (timeExceeded()) {
                limit(DetectionViews.LIMIT_GENERATION_TIME);
                return false;
            }
            return true;
        }

        private void addAlways(DetectionViewKind kind, String text, List<String> transforms,
                               int depth) {
            String id = uniqueId(kind.id());
            views.add(new DetectionView(id, kind, text, transforms, depth, 0, original.length()));
            seenTexts.add(text);
        }

        private boolean addOptional(DetectionViewKind kind, String text, List<String> transforms,
                                    int depth) {
            if (text.length() > limits().maxViewLength()) {
                limit(DetectionViews.LIMIT_MAX_VIEW_LENGTH);
                return false;
            }
            if (!seenTexts.add(text)) {
                return false;
            }
            String id = uniqueId(kind.id());
            views.add(new DetectionView(id, kind, text, transforms, depth, 0, original.length()));
            return true;
        }

        private String uniqueId(String baseId) {
            if (seenIds.add(baseId)) {
                return baseId;
            }
            int suffix = 2;
            while (!seenIds.add(baseId + "-" + suffix)) {
                suffix++;
            }
            return baseId + "-" + suffix;
        }

        private boolean markSource(String source) {
            return decodedSources.add(source);
        }
    }
}
