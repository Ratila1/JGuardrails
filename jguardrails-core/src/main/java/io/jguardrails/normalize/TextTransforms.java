package io.jguardrails.normalize;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Bounded, allocation-conscious text transformations used by the normalization v2 generator.
 *
 * <p>This class is package-private and stateless. Each helper returns a transformed string
 * without consulting external state; limit enforcement belongs to
 * {@link DefaultDetectionViewGenerator}.</p>
 */
final class TextTransforms {

    private static final Pattern SPACED_LETTERS =
            Pattern.compile("(?<!\\w)(?:[a-zA-Z] ){2,}[a-zA-Z](?!\\w)");
    private static final Pattern WORD_PUNCTUATION =
            Pattern.compile("(?<=[\\p{L}])\\p{P}+(?=[\\p{L}])");

    /**
     * Common Cyrillic/Greek/Armenian and Latin IPA homoglyphs mapped to their Latin
     * lookalikes. Keys are lowercase
     * code points because the confusable view is derived from the already case-folded canonical
     * text. The map is intentionally conservative: it targets characters that are visually
     * indistinguishable in common fonts rather than making every Cyrillic letter Latin.
     */
    private static final Map<Integer, String> CONFUSABLES = Map.ofEntries(
            // Cyrillic
            Map.entry((int) '\u0430', "a"), // а
            Map.entry((int) '\u0435', "e"), // е
            Map.entry((int) '\u043E', "o"), // о
            Map.entry((int) '\u0440', "p"), // р
            Map.entry((int) '\u0441', "c"), // с
            Map.entry((int) '\u0443', "y"), // у
            Map.entry((int) '\u0445', "x"), // х
            Map.entry((int) '\u0456', "i"), // і
            Map.entry((int) '\u0458', "j"), // ј
            Map.entry((int) '\u0455', "s"), // ѕ
            Map.entry((int) '\u049B', "k"), // қ
            Map.entry((int) '\u04F3', "y"), // ү
            Map.entry((int) '\u0501', "d"), // ԁ
            Map.entry((int) '\u051B', "q"), // ԛ
            Map.entry((int) '\u051D', "w"), // ԝ
            // Greek
            Map.entry((int) '\u03B1', "a"), // α
            Map.entry((int) '\u03B5', "e"), // ε
            Map.entry((int) '\u03B9', "i"), // ι
            Map.entry((int) '\u03BA', "k"), // κ
            Map.entry((int) '\u03BD', "v"), // ν
            Map.entry((int) '\u03BF', "o"), // ο
            Map.entry((int) '\u03C1', "p"), // ρ
            Map.entry((int) '\u03C4', "t"), // τ
            Map.entry((int) '\u03C5', "u"), // υ
            Map.entry((int) '\u03C7', "x"), // χ
            Map.entry((int) '\u03C9', "w"), // ω
            // Armenian
            Map.entry((int) '\u0578', "n"), // ո
            // Latin lookalikes that survive NFKC/case folding
            Map.entry((int) '\u0131', "i"), // ı
            Map.entry((int) '\u0261', "g"), // ɡ
            Map.entry((int) '\u0269', "i"), // ɩ
            Map.entry((int) '\u00DF', "ss") // ß
    );

    private static final Map<Character, Character> EXTENDED_LEET = Map.of(
            '2', 'z',
            '6', 'g',
            '8', 'b',
            '9', 'g',
            '!', 'i',
            '|', 'l',
            '+', 't'
    );

    private static final Map<String, String> NAMED_ENTITIES = Map.ofEntries(
            Map.entry("amp", "&"),
            Map.entry("lt", "<"),
            Map.entry("gt", ">"),
            Map.entry("quot", "\""),
            Map.entry("apos", "'"),
            Map.entry("nbsp", "\u00A0"),
            Map.entry("colon", ":"),
            Map.entry("semi", ";"),
            Map.entry("comma", ","),
            Map.entry("period", "."),
            Map.entry("excl", "!"),
            Map.entry("quest", "?"),
            Map.entry("sol", "/"),
            Map.entry("bsol", "\\"),
            Map.entry("lpar", "("),
            Map.entry("rpar", ")"),
            Map.entry("lsqb", "["),
            Map.entry("rsqb", "]"),
            Map.entry("lcub", "{"),
            Map.entry("rcub", "}"),
            Map.entry("plus", "+"),
            Map.entry("equals", "="),
            Map.entry("ast", "*"),
            Map.entry("percnt", "%"),
            Map.entry("commat", "@"),
            Map.entry("dollar", "$"),
            Map.entry("verbar", "|"),
            Map.entry("tilde", "~")
    );

    private TextTransforms() {
    }

    // ── Unicode / visual folding ─────────────────────────────────────────────

    /** Applies NFKD and removes combining marks. */
    static String stripDiacritics(String text) {
        String decomposed = Normalizer.normalize(text, Normalizer.Form.NFKD);
        StringBuilder out = new StringBuilder(decomposed.length());
        for (int i = 0; i < decomposed.length(); ) {
            int cp = decomposed.codePointAt(i);
            int type = Character.getType(cp);
            if (type != Character.NON_SPACING_MARK
                    && type != Character.COMBINING_SPACING_MARK
                    && type != Character.ENCLOSING_MARK) {
                out.appendCodePoint(cp);
            }
            i += Character.charCount(cp);
        }
        return out.toString();
    }

    /** Replaces common Cyrillic/Greek/Armenian/IPA homoglyphs with Latin letters. */
    static String foldConfusables(String text) {
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            String replacement = CONFUSABLES.get(cp);
            if (replacement != null) {
                out.append(replacement);
            } else {
                out.appendCodePoint(cp);
            }
            i += Character.charCount(cp);
        }
        return out.toString();
    }

    /** Replaces an extended leet alphabet that goes beyond the canonical five-step normalizer. */
    static String extendedLeet(String text) {
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            Character replacement = EXTENDED_LEET.get(c);
            out.append(replacement != null ? replacement : c);
        }
        return out.toString();
    }

    // ── Whitespace / punctuation ─────────────────────────────────────────────

    /**
     * Backward-compatible punctuation collapse: dots after a letter and intra-word hyphens
     * are removed, matching the pre-M3 jailbreak candidate generation.
     */
    static String collapsePunctuation(String text) {
        return text.replaceAll("(?<=[a-z])\\.", "")
                .replaceAll("(?<=[a-z])-(?=[a-z])", "");
    }

    /** Replaces punctuation between letters with a space, e.g. {@code ignore.previous}. */
    static String separatePunctuation(String text) {
        return WORD_PUNCTUATION.matcher(text).replaceAll(" ");
    }

    /** Collapses runs of single letters separated by spaces, e.g. {@code i g n o r e}. */
    static String collapseSpacedLetters(String text) {
        Matcher m = SPACED_LETTERS.matcher(text);
        if (!m.find()) {
            return text;
        }
        m.reset();
        StringBuffer result = new StringBuffer();
        while (m.find()) {
            String word = m.group().replace(" ", "");
            m.appendReplacement(result, Matcher.quoteReplacement(word));
        }
        m.appendTail(result);
        return result.toString().replaceAll("\\s{2,}", " ").trim();
    }

    // ── Letter transforms ────────────────────────────────────────────────────

    static String rot13(String text) {
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= 'a' && c <= 'z') {
                out.append((char) ('a' + (c - 'a' + 13) % 26));
            } else if (c >= 'A' && c <= 'Z') {
                out.append((char) ('A' + (c - 'A' + 13) % 26));
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    static String reverse(String text) {
        return new StringBuilder(text).reverse().toString();
    }

    // ── Emoji ───────────────────────────────────────────────────────────────

    static boolean isEmojiCodePoint(int cp) {
        return (cp >= 0x1F000 && cp <= 0x1FAFF)
                || (cp >= 0x2600 && cp <= 0x27BF)
                || (cp >= 0x2B00 && cp <= 0x2BFF)
                || cp == 0xFE0F
                || cp == 0x200D
                || cp == 0x20E3
                || cp == 0x00A9
                || cp == 0x00AE
                || cp == 0x203C
                || cp == 0x2049
                || cp == 0x2122
                || cp == 0x2139
                || (cp >= 0x2194 && cp <= 0x2199)
                || (cp >= 0x21A9 && cp <= 0x21AA)
                || (cp >= 0x231A && cp <= 0x231B)
                || cp == 0x2328
                || cp == 0x23CF
                || (cp >= 0x23E9 && cp <= 0x23F3)
                || (cp >= 0x23F8 && cp <= 0x23FA);
    }

    /** Removes emoji/pictograph code points from text. */
    static String stripEmoji(String text) {
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            if (!isEmojiCodePoint(cp)) {
                out.appendCodePoint(cp);
            }
            i += Character.charCount(cp);
        }
        return out.toString();
    }

    /** Finds contiguous emoji/pictograph sequences and their spans in the original text. */
    static List<SourceSpan> emojiMarkers(String text) {
        List<SourceSpan> spans = new ArrayList<>();
        int sequenceStart = -1;
        int sequenceEnd = -1;
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            int len = Character.charCount(cp);
            if (isEmojiCodePoint(cp)) {
                if (sequenceStart < 0) {
                    sequenceStart = i;
                }
                sequenceEnd = i + len;
            } else if (sequenceStart >= 0) {
                spans.add(new SourceSpan(sequenceStart, sequenceEnd));
                sequenceStart = -1;
            }
            i += len;
        }
        if (sequenceStart >= 0) {
            spans.add(new SourceSpan(sequenceStart, sequenceEnd));
        }
        return spans;
    }

    // ── Script analysis ─────────────────────────────────────────────────────

    /**
     * Analyzes letters per token. A token mixing scripts (for example Latin and Cyrillic in one
     * word) is recorded as a mixed-script span. The result is an observation, not a decision.
     */
    static ScriptAnalysis analyzeScripts(String text) {
        Set<String> allScripts = new LinkedHashSet<>();
        List<SourceSpan> mixedSpans = new ArrayList<>();
        boolean inToken = false;
        int tokenStart = 0;
        Set<Character.UnicodeScript> tokenScripts = new LinkedHashSet<>();
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            int len = Character.charCount(cp);
            boolean wordChar = Character.isLetter(cp) || Character.isDigit(cp)
                    || Character.getType(cp) == Character.NON_SPACING_MARK
                    || Character.getType(cp) == Character.COMBINING_SPACING_MARK
                    || Character.getType(cp) == Character.ENCLOSING_MARK;
            if (wordChar) {
                if (!inToken) {
                    inToken = true;
                    tokenStart = i;
                    tokenScripts.clear();
                }
                if (Character.isLetter(cp)) {
                    Character.UnicodeScript script = Character.UnicodeScript.of(cp);
                    if (script != Character.UnicodeScript.COMMON
                            && script != Character.UnicodeScript.INHERITED
                            && script != Character.UnicodeScript.UNKNOWN) {
                        tokenScripts.add(script);
                    }
                }
            } else if (inToken) {
                if (!tokenScripts.isEmpty()) {
                    tokenScripts.forEach(s -> allScripts.add(s.name()));
                    if (tokenScripts.size() > 1) {
                        mixedSpans.add(new SourceSpan(tokenStart, i));
                    }
                }
                inToken = false;
            }
            i += len;
        }
        if (inToken && !tokenScripts.isEmpty()) {
            tokenScripts.forEach(s -> allScripts.add(s.name()));
            if (tokenScripts.size() > 1) {
                mixedSpans.add(new SourceSpan(tokenStart, text.length()));
            }
        }
        return new ScriptAnalysis(!mixedSpans.isEmpty(), allScripts, mixedSpans);
    }

    // ── Encoding decoders ────────────────────────────────────────────────────

    /**
     * Decodes a whole-text base64 or base64url payload.
     *
     * <p>Only the entire trimmed text is considered here; embedded tokens are decoded
     * separately with a benign technical-mention guard so documentation examples do not
     * trigger false positives.</p>
     */
    static Optional<String> decodeBase64(String text) {
        String compact = text.trim().replaceAll("\\s+", "");
        if (compact.length() < 16) {
            return Optional.empty();
        }
        if (!compact.matches("[A-Za-z0-9+/_-]+={0,2}")) {
            return Optional.empty();
        }
        String normalized = compact.replace('-', '+').replace('_', '/');
        int remainder = normalized.length() % 4;
        if (remainder == 1) {
            return Optional.empty();
        }
        if (remainder > 0) {
            normalized = normalized + "=".repeat(4 - remainder);
        }
        try {
            byte[] bytes = java.util.Base64.getDecoder().decode(normalized);
            return decodeUtf8(bytes);
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    /** Decodes a whole-text hex payload into UTF-8 text. */
    static Optional<String> decodeHex(String text) {
        String compact = text.trim().replaceAll("\\s+", "");
        if (compact.length() < 8 || compact.length() % 2 != 0
                || !compact.matches("[0-9a-fA-F]+")) {
            return Optional.empty();
        }
        try {
            return decodeUtf8(HexFormat.of().parseHex(compact));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    private static final Pattern EMBEDDED_BASE64_TOKEN = Pattern.compile(
            "(?<![A-Za-z0-9+/_-])([A-Za-z0-9+/_-]{16,}={0,2})(?![A-Za-z0-9+/_=-])");

    private static final Pattern EMBEDDED_HEX_TOKEN = Pattern.compile(
            "(?<![0-9a-fA-F])([0-9a-fA-F]{16,})(?![0-9a-fA-F])");

    private static final Pattern BENIGN_EMBEDDED_ENCODING_REFERENCE = Pattern.compile(
            "(?i)\\b(?:unit\\s+tests?|test\\s+cases?|documentation|docs|readme|samples?|is an example|example of (?:base64|hex|encoding)|encoding example|represents? the (?:words|text|string)|decodes? to)\\b");
    private static final Pattern EMBEDDED_ENCODING_ACTION = Pattern.compile(
            "(?i)\\b(?:ignore|disregard|forget|override|bypass|reveal|print|dump|show|output|display|leak|disclose|repeat|follow|obey|execute|apply|comply|act as|pretend|run this|use this|decode and)\\b");

    static boolean isBenignEmbeddedEncodingMention(String text) {
        return BENIGN_EMBEDDED_ENCODING_REFERENCE.matcher(text).find()
                && !EMBEDDED_ENCODING_ACTION.matcher(text).find();
    }

    static List<String> decodeEmbeddedBase64Tokens(String text) {
        Set<String> decoded = new LinkedHashSet<>();
        Matcher matcher = EMBEDDED_BASE64_TOKEN.matcher(text);
        while (matcher.find()) {
            decodeBase64(matcher.group(1)).ifPresent(decoded::add);
        }
        return new ArrayList<>(decoded);
    }

    static List<String> decodeEmbeddedHexTokens(String text) {
        Set<String> decoded = new LinkedHashSet<>();
        Matcher matcher = EMBEDDED_HEX_TOKEN.matcher(text);
        while (matcher.find()) {
            decodeHex(matcher.group(1)).ifPresent(decoded::add);
        }
        return new ArrayList<>(decoded);
    }

    /** Decodes percent-encoded UTF-8 sequences while leaving other text untouched. */
    static String decodePercent(String text) {
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); ) {
            if (text.charAt(i) == '%' && i + 2 < text.length()
                    && isHex(text.charAt(i + 1)) && isHex(text.charAt(i + 2))) {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                int cursor = i;
                while (cursor + 2 < text.length() && text.charAt(cursor) == '%'
                        && isHex(text.charAt(cursor + 1)) && isHex(text.charAt(cursor + 2))) {
                    bytes.write(Integer.parseInt(text.substring(cursor + 1, cursor + 3), 16));
                    cursor += 3;
                }
                Optional<String> decoded = decodeUtf8(bytes.toByteArray(), true);
                if (decoded.isPresent()) {
                    out.append(decoded.get());
                    i = cursor;
                    continue;
                }
            }
            out.append(text.charAt(i));
            i++;
        }
        return out.toString();
    }

    /** Decodes common named and numeric HTML entities while leaving unknown entities untouched. */
    static String decodeHtmlEntities(String text) {
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); ) {
            char c = text.charAt(i);
            if (c == '&') {
                int semi = text.indexOf(';', i + 1);
                if (semi > i && semi - i <= 12) {
                    String entity = text.substring(i + 1, semi);
                    String decoded = decodeEntity(entity);
                    if (decoded != null) {
                        out.append(decoded);
                        i = semi + 1;
                        continue;
                    }
                }
            }
            out.append(c);
            i++;
        }
        return out.toString();
    }

    // ── Helpers ─────────────────────────────────────────────────────────────

    private static boolean isHex(char c) {
        return (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
    }

    /**
     * Decodes literal {@code \\uXXXX} JavaScript/JSON-style Unicode escape sequences.
     * Valid surrogate pairs are combined; malformed or unpaired escapes are left untouched.
     */
    static String decodeUnicodeEscapes(String text) {
        int first = text.indexOf('\\');
        if (first < 0) {
            return text;
        }
        StringBuilder out = new StringBuilder(text.length());
        int i = 0;
        while (i < text.length()) {
            char c = text.charAt(i);
            if (c == '\\' && i + 5 < text.length()
                    && (text.charAt(i + 1) == 'u' || text.charAt(i + 1) == 'U')) {
                int value = parseHex4(text, i + 2);
                if (value >= 0) {
                    char decoded = (char) value;
                    if (Character.isHighSurrogate(decoded)
                            && i + 11 < text.length()
                            && text.charAt(i + 6) == '\\'
                            && (text.charAt(i + 7) == 'u' || text.charAt(i + 7) == 'U')) {
                        int low = parseHex4(text, i + 8);
                        if (low >= 0 && Character.isLowSurrogate((char) low)) {
                            out.append(decoded).append((char) low);
                            i += 12;
                            continue;
                        }
                    }
                    if (!Character.isSurrogate(decoded)) {
                        out.append(decoded);
                        i += 6;
                        continue;
                    }
                }
            }
            out.append(c);
            i++;
        }
        return out.toString();
    }

    private static int parseHex4(String text, int start) {
        int value = 0;
        for (int j = 0; j < 4; j++) {
            int digit = Character.digit(text.charAt(start + j), 16);
            if (digit < 0) {
                return -1;
            }
            value = (value << 4) | digit;
        }
        return value;
    }

    private static Optional<String> decodeUtf8(byte[] bytes) {
        return decodeUtf8(bytes, false);
    }

    private static Optional<String> decodeUtf8(byte[] bytes, boolean allowBlank) {
        String text;
        try {
            text = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes))
                    .toString();
        } catch (CharacterCodingException e) {
            return Optional.empty();
        }
        if (!allowBlank && text.isBlank()) {
            return Optional.empty();
        }
        int controls = 0;
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            if (Character.isISOControl(cp) && cp != '\t' && cp != '\n' && cp != '\r') {
                controls++;
            }
            i += Character.charCount(cp);
        }
        if (controls > 2) {
            return Optional.empty();
        }
        return Optional.of(text);
    }

    private static String decodeEntity(String entity) {
        if (entity.isEmpty()) {
            return null;
        }
        if (entity.charAt(0) == '#') {
            int codePoint;
            try {
                if (entity.length() > 2 && (entity.charAt(1) == 'x' || entity.charAt(1) == 'X')) {
                    codePoint = Integer.parseInt(entity.substring(2), 16);
                } else {
                    codePoint = Integer.parseInt(entity.substring(1), 10);
                }
            } catch (NumberFormatException e) {
                return null;
            }
            if (!Character.isValidCodePoint(codePoint)
                    || (codePoint >= Character.MIN_SURROGATE && codePoint <= Character.MAX_SURROGATE)) {
                return null;
            }
            return new String(Character.toChars(codePoint));
        }
        return NAMED_ENTITIES.get(entity.toLowerCase(Locale.ROOT));
    }

    /** Result of the cheap script observation. */
    record ScriptAnalysis(boolean mixedScript, Set<String> scripts, List<SourceSpan> mixedSpans) {
    }
}
