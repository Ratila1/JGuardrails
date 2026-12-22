package io.jguardrails.normalize;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Default text normalization pipeline applied once before all detectors.
 *
 * <p>Steps applied in order:</p>
 * <ol>
 *   <li><strong>NFKC</strong> — Unicode compatibility decomposition followed by canonical
 *       composition. Collapses full-width Latin ({@code ａ}→{@code a}), ligatures
 *       ({@code ﬁ}→{@code fi}), superscripts, circled letters, etc.</li>
 *   <li><strong>Lowercase</strong> — {@code Locale.ROOT} to avoid locale-specific case-folding
 *       surprises (e.g. Turkish dotted-I).</li>
 *   <li><strong>Invisible / zero-width / bidi character removal</strong> — strips zero-width
 *       characters (U+200B–U+200D, U+FEFF, U+2060), soft hyphens (U+00AD), bidi controls
 *       (U+061C, U+200E, U+200F, U+202A–U+202E, U+2066–U+2069), variation selectors
 *       (U+FE00–U+FE0F and U+E0100–U+E01EF), and Unicode tag characters.</li>
 *   <li><strong>Leet-speak folding</strong> — maps common digit/symbol substitutions back to
 *       their letter equivalents via a compact lookup table:
 *       {@code @→a, 0→o, 1→i, 3→e, 4→a, 5→s, 7→t, $→s}.</li>
 *   <li><strong>Whitespace collapse</strong> — runs of spaces, tabs, newlines, carriage returns,
 *       and Unicode space-separator characters (category Zs) are collapsed to a single ASCII
 *       space; leading/trailing whitespace is trimmed.</li>
 * </ol>
 *
 * <p>The result is intentionally lossy: numbers and symbols may be altered.
 * <strong>Never use the normalized form for PII detection or masking</strong> —
 * always operate on the original input for those purposes.</p>
 *
 * <p>Additional de-obfuscation (diacritics, homoglyphs, punctuation, encodings) lives in
 * {@link DefaultDetectionViewGenerator}; this class remains the canonical view so callers that
 * supplied a custom normalizer keep the pre-M3 behavior.</p>
 */
public final class DefaultTextNormalizer implements TextNormalizer {

    private static final List<String> TRANSFORMATIONS = List.of(
            "nfkc", "casefold", "invisible-strip", "leet-fold", "whitespace-collapse");

    /**
     * Leet-speak character substitution table.
     *
     * <p>Applied after NFKC + toLowerCase, so keys are expected to be ASCII
     * digits or common symbol characters.</p>
     */
    private static final Map<Character, Character> LEET = Map.of(
            '@', 'a',
            '0', 'o',
            '1', 'i',
            '3', 'e',
            '4', 'a',
            '5', 's',
            '7', 't',
            '$', 's'
    );

    @Override
    public String normalize(String text) {
        if (text == null) return null;

        // Step 1 — NFKC: full-width Latin, ligatures, circled letters, superscripts, …
        String s = Normalizer.normalize(text, Normalizer.Form.NFKC);

        // Step 2 — Lowercase (Locale.ROOT avoids locale-specific surprises)
        s = s.toLowerCase(Locale.ROOT);

        // Step 3 — Remove zero-width / invisible / bidi controls, variation selectors and tags
        //   U+200B..U+200D zero-width characters, U+2060 word joiner
        //   U+FEFF BOM / zero-width no-break space
        //   U+00AD soft hyphen
        //   U+061C, U+200E, U+200F, U+202A..U+202E, U+2066..U+2069 bidi controls
        //   U+FE00..U+FE0F variation selectors, U+E0100..U+E01EF variation selectors supplement
        //   U+E0000..U+E007F Unicode tag characters
        s = s.replaceAll(
                "[\\u200B-\\u200D\\u2060\\uFEFF\\u00AD"
                        + "\\u061C\\u200E\\u200F\\u202A-\\u202E\\u2066-\\u2069"
                        + "\\uFE00-\\uFE0F\\x{E0100}-\\x{E01EF}\\x{E0000}-\\x{E007F}]", "");

        // Step 4 — Leet-speak folding via lookup map
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            Character replacement = LEET.get(c);
            sb.append(replacement != null ? replacement : c);
        }
        s = sb.toString();

        // Step 5 — Collapse whitespace (ASCII + Unicode Zs category) to single space
        s = s.replaceAll("[\\s\\p{Z}]+", " ").trim();

        return s;
    }

    @Override
    public List<String> transformations() {
        return TRANSFORMATIONS;
    }
}
