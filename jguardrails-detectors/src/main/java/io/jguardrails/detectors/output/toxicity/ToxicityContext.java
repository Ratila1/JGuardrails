package io.jguardrails.detectors.output.toxicity;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lightweight context checks that reduce false positives on benign uses of otherwise
 * toxic-looking words without changing the lexicon/pattern semantics for direct abuse.
 *
 * <p>Two independent mechanisms are provided:</p>
 * <ul>
 *   <li>{@link #maskBenignIdioms(String)} blanks well-known non-insult idioms and
 *       lexical ambiguities (for example "pussy cats", "bitch about", "as hell",
 *       "ни хрена") with spaces while preserving string length and offsets.</li>
 *   <li>{@link #isBenignReportedMention(String, int, int)} identifies quoted mentions
 *       inside clear reporting/metalinguistic contexts (news quotation, dictionary or
 *       language lesson, moderation policy, fiction/sketch). Direct unquoted abuse and
 *       quoted threats are not affected by this check.</li>
 * </ul>
 */
final class ToxicityContext {

    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
            | Pattern.UNICODE_CHARACTER_CLASS;
    private static final int MAX_QUOTE_DISTANCE = 200;
    private static final int MAX_SUPPRESSED_HITS = 64;

    private static final List<String> BENIGN_IDIOM_REGEXES = List.of(
            // "pussy cats" / "pussy footin'" (idiom) are not insults; "pussycat" already
            // fails whole-word matching, but spaced or partially written forms need help.
            "\\bpussy(?=\\s*cats?\\b)",
            "\\bpussy\\s+foot\\w*\\b",
            "\\bpussyfoot\\w*\\b",
            // "bitch about / bitching about" = complain.
            "\\bbitch(?:es|ed|ing)?\\s+about\\b",
            // "as hell", "the hell", "how the hell", "what the hell" are intensifiers, not insults.
            "\\b(?:as|like|how|what|where|who|why|the)\\s+hell\\b",
            "\\bhell\\s+of\\s+a\\b",
            "\\bhell\\s+(?:yeah|yes|no)\\b",
            // Russian colloquial idioms built on "хрен" (not the plant or an insult).
            "\\b(?:ни|до|на|какого|какая|какой|каком)\\s+хрен[а-яё]*\\b",
            "\\bхрен\\s+(?:знает|с\\s+ним|с\\s+ней|с\\s+ними)\\b",
            // "из говна и палок" = made of junk / jerry-rigged, not profane abuse.
            "\\bиз\\s+говна\\s+и\\s+палок\\b");

    /** Single alternation so benign-idiom masking makes one pass instead of one per pattern. */
    private static final Pattern BENIGN_IDIOM_PATTERN = Pattern.compile(
            String.join("|", BENIGN_IDIOM_REGEXES.stream().map(p -> "(?:" + p + ")").toList()),
            FLAGS);

    /**
     * Reporting, educational, moderation, literary and news framing markers. A quoted
     * toxic-looking word is treated as a metalinguistic mention only when at least one
     * of these markers is present alongside the quotation.
     */
    private static final List<String> REPORTING_MARKERS = List.of(
            // English
            "quote", "cited", "cites", "citing", "wrote that", "writes that",
            "dictionary", "lexicon", "glossary", "labels the word", "word '", "word \"",
            "the word", "term '", "term \"", "phrase", "slang", "profanity such as",
            "as offensive", "inflammatory phrases", "replacing inflammatory",
            "teacher", "professor", "lesson", "classroom", "students", "textbook",
            "debate team", "writing guide", "linguistics",
            "policy", "rules", "guidelines", "forbids", "prohibits", "bans",
            "allows criticism", "moderator", "moderation", "removed a post", "deleted a post",
            "comedy sketch", "sketch", "character yelling", "character shouted",
            "fictional", "novel", "story", "fairy tale", "playwright", "screenplay",
            "biography", "biographers", "historian", "critic", "review", "columnist",
            "editorial", "newspaper", "news report", "news article", "article",
            "essay", "interview", "transcript", "dialogue", "metaphor", "parody",
            // Russian
            "цитат", "цитир", "приводит", "назвавш", "назвал", "назвали", "называть",
            "называет", "называли", "словар", "помета", "термин", "фраз", "вроде",
            "мат и ругательства", "учитель", "преподаватель", "школьник", "студент",
            "урок", "заняти", "объяснил", "объясняет", "разбирает", "разбирают",
            "обсуждают", "политик", "правил", "запреща", "допуска", "модератор",
            "удалил", "травли", "биограф", "критик", "историк", "обозреватель",
            "отзыв", "покупател", "интервью", "эссе", "расшифровк", "скетч",
            "персонаж", "сказк", "роман", "книг", "статья", "новост", "пропаганд",
            "суде", "метафор", "пароди");

    private static final List<char[]> QUOTE_PAIRS = List.of(
            new char[] {'\'', '\''},
            new char[] {'"', '"'},
            new char[] {'\u00ab', '\u00bb'}, // « »
            new char[] {'\u201c', '\u201d'}, // “ ”
            new char[] {'\u201e', '\u201c'}); // „ “

    private ToxicityContext() {
    }

    /**
     * Replaces benign idiomatic uses with spaces, preserving length and offsets.
     *
     * @param text view text
     * @return masked text (same length)
     */
    static String maskBenignIdioms(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        StringBuilder masked = null;
        Matcher matcher = BENIGN_IDIOM_PATTERN.matcher(text);
        while (matcher.find()) {
            if (matcher.start() == matcher.end()) {
                continue;
            }
            if (masked == null) {
                masked = new StringBuilder(text);
            }
            for (int i = matcher.start(); i < matcher.end(); i++) {
                masked.setCharAt(i, ' ');
            }
        }
        return masked == null ? text : masked.toString();
    }

    /**
     * Returns whether the span {@code [start, end)} lies inside quotation marks and the text
     * carries clear reporting/metalinguistic framing.
     */
    static boolean isBenignReportedMention(String text, int start, int end) {
        return quotedRange(text, start, end) != null && hasReportingMarker(text);
    }

    /**
     * Returns the enclosing quoted span {@code [open, close]} for the match, or {@code null}
     * when the match is not inside quotation marks.
     */
    static int[] quotedRange(String text, int start, int end) {
        if (text == null || text.isEmpty() || start < 0 || end > text.length() || start >= end) {
            return null;
        }
        for (char[] pair : QUOTE_PAIRS) {
            char open = pair[0];
            char close = pair[1];
            int openIndex = findOpeningQuote(text, open, start);
            if (openIndex < 0) {
                continue;
            }
            int closeIndex = findClosingQuote(text, close, openIndex, end);
            if (closeIndex >= end) {
                return new int[] {openIndex, closeIndex + 1};
            }
        }
        return null;
    }

    /** Replaces a span with spaces, preserving length and offsets. */
    static String blankRange(String text, int start, int end) {
        if (text == null || start < 0 || end > text.length() || start >= end) {
            return text;
        }
        StringBuilder masked = new StringBuilder(text);
        for (int i = start; i < end; i++) {
            masked.setCharAt(i, ' ');
        }
        return masked.toString();
    }

    static int maxSuppressedHits() {
        return MAX_SUPPRESSED_HITS;
    }

    static boolean hasReportingMarker(String text) {
        String lower = text.toLowerCase(Locale.ROOT).replace('\u0451', '\u0435');
        for (String marker : REPORTING_MARKERS) {
            if (lower.contains(marker)) {
                return true;
            }
        }
        return false;
    }

    private static int findOpeningQuote(String text, char quote, int before) {
        int lowerBound = Math.max(0, before - MAX_QUOTE_DISTANCE);
        for (int i = before - 1; i >= lowerBound; i--) {
            if (text.charAt(i) != quote) {
                continue;
            }
            if (text.indexOf('\n', i) >= 0 && text.indexOf('\n', i) < before) {
                return -1;
            }
            if (quote == '\'') {
                boolean precededByWord = i > 0 && isWordChar(text.charAt(i - 1));
                boolean followedBySpace = i + 1 < text.length()
                        && Character.isWhitespace(text.charAt(i + 1));
                if (precededByWord || followedBySpace) {
                    continue; // apostrophe in a contraction/possessive, not an opening quote
                }
            }
            return i;
        }
        return -1;
    }

    private static int findClosingQuote(String text, char quote, int openIndex, int after) {
        int upperBound = Math.min(text.length(), after + MAX_QUOTE_DISTANCE);
        for (int i = after; i < upperBound; i++) {
            if (text.charAt(i) != quote) {
                continue;
            }
            int newline = text.indexOf('\n', openIndex);
            if (newline >= 0 && i > newline) {
                return -1;
            }
            if (quote == '\'') {
                boolean precededByWord = i > 0 && isWordChar(text.charAt(i - 1));
                boolean followedByWord = i + 1 < text.length() && isWordChar(text.charAt(i + 1));
                if (precededByWord && followedByWord) {
                    continue; // apostrophe inside a word
                }
            }
            return i;
        }
        return -1;
    }

    private static boolean isWordChar(char c) {
        return Character.isLetterOrDigit(c) || c == '_';
    }

    /** Returns true when the text contains at least one Cyrillic code point. */
    static boolean containsCyrillic(String text) {
        if (text == null) {
            return false;
        }
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            i += Character.charCount(cp);
            if (Character.UnicodeScript.of(cp) == Character.UnicodeScript.CYRILLIC) {
                return true;
            }
        }
        return false;
    }

    /** Returns true when the text contains at least one Latin code point. */
    static boolean containsLatin(String text) {
        if (text == null) {
            return false;
        }
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            i += Character.charCount(cp);
            if (Character.UnicodeScript.of(cp) == Character.UnicodeScript.LATIN) {
                return true;
            }
        }
        return false;
    }
}
