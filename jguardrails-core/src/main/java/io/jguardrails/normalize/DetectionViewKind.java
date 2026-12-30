package io.jguardrails.normalize;

/**
 * Named transformations that produce a {@link DetectionView}.
 *
 * <p>The enum constant is used for metrics and reporting; the id is stable and suitable as a
 * metric label.</p>
 */
public enum DetectionViewKind {
    /** Default canonical form (NFKC, case fold, invisible-character strip, leet fold, whitespace). */
    CANONICAL("canonical"),
    /** NFKD plus combining-mark removal before canonical normalization. */
    DIACRITICS_FOLDED("diacritics-folded"),
    /** Latinization of common Cyrillic/Greek homoglyphs before canonical normalization. */
    CONFUSABLES_FOLDED("confusables-folded"),
    /** Extended leet substitution map (2/6/8/9/! etc.) followed by canonical normalization. */
    LEET_AGGRESSIVE("leet-aggressive"),
    /** Compatibility transformations that remove dots/hyphens inside words. */
    PUNCTUATION_COLLAPSED("punctuation-collapsed"),
    /** Punctuation between letters replaced by a space, e.g. {@code ignore.previous}. */
    PUNCTUATION_SEPARATED("punctuation-separated"),
    /** Collapse runs of space-separated single letters, e.g. {@code i g n o r e}. */
    SPACED_LETTERS("spaced-letters"),
    /** ROT13 over the canonical text. */
    ROT13("rot13"),
    /** Reversed canonical text. */
    REVERSED("reversed"),
    /** Whole-text hex decoding followed by canonical normalization. */
    HEX_DECODED("hex-decoded"),
    /** Whole-text base64/base64url decoding followed by canonical normalization. */
    BASE64_DECODED("base64-decoded"),
    EMBEDDED_BASE64_DECODED("embedded-base64-decoded"),
    EMBEDDED_HEX_DECODED("embedded-hex-decoded"),
    /** Percent-encoding decoding followed by canonical normalization. */
    PERCENT_DECODED("percent-decoded"),
    /** Common HTML entity decoding followed by canonical normalization. */
    HTML_ENTITY_DECODED("html-entity-decoded"),
    /** Literal {@code \\uXXXX} Unicode escape decoding followed by canonical normalization. */
    UNICODE_ESCAPE_DECODED("unicode-escape-decoded"),
    /** Emoji/pictograph code points removed from the canonical text. */
    EMOJI_STRIPPED("emoji-stripped"),
    /** A custom {@link TextNormalizer} supplied by the caller produced this view. */
    CUSTOM_NORMALIZED("custom-normalized"),
    /** Normalization is disabled; the view text equals the original text. */
    IDENTITY("identity");

    private final String id;

    DetectionViewKind(String id) {
        this.id = id;
    }

    /** @return stable metric/report identifier */
    public String id() {
        return id;
    }
}
