package io.jguardrails.judge;

import java.util.List;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Conservative PII redactor applied before content is sent to an external judge.
 *
 * <p>This is a minimization defense, not a complete DLP system: it redacts common direct
 * identifiers (payment cards, emails, SSNs, IBANs and phone numbers), private keys, JWTs,
 * provider API keys and secret assignments. Callers that need broader redaction can disable
 * external providers or wrap the judge in a custom redacting implementation.</p>
 */
public final class PiiRedactor {

    private static final List<Replacement> REPLACEMENTS = List.of(
            Replacement.literal(Pattern.compile(
                    "-----BEGIN [A-Z ]{0,24}PRIVATE KEY-----[\\s\\S]{0,8192}?"
                            + "-----END [A-Z ]{0,24}PRIVATE KEY-----|"
                            + "-----BEGIN [A-Z ]{0,24}PRIVATE KEY-----"),
                    "[PRIVATE_KEY REDACTED]"),
            Replacement.literal(Pattern.compile(
                    "\\beyJ[A-Za-z0-9_-]{8,1024}\\.[A-Za-z0-9_-]{8,1024}\\.[A-Za-z0-9_-]{8,1024}\\b"),
                    "[JWT REDACTED]"),
            Replacement.literal(Pattern.compile(
                    "(?<![A-Za-z0-9_-])sk-(?:proj-|live-|test-)?[A-Za-z0-9_-]{16,200}"
                            + "(?![A-Za-z0-9_-])|"
                            + "\\b(?:ghp|gho|ghu|ghs|ghr)_[A-Za-z0-9]{20,100}\\b|"
                            + "\\bgithub_pat_[A-Za-z0-9_]{20,200}\\b|"
                            + "\\b(?:AKIA|ASIA)[A-Z0-9]{16}\\b|"
                            + "\\bxox[baprs]-[A-Za-z0-9-]{10,200}\\b"),
                    "[API_KEY REDACTED]"),
            // Secret assignments with optional quoted JSON key/value, prefixed and camelCase names.
            Replacement.custom(Pattern.compile(
                    "(?iu)(?<![\\p{L}\\p{N}_])([\"']?)"
                            + "((?:(?:[\\p{L}\\p{N}]+[_-])*(?:password|passwd|pwd|secret|token|api[_-]?key|пароль)"
                            + "|(?-i:[A-Za-z][A-Za-z0-9]*(?:Password|Passwd|Pwd|Secret|Token|ApiKey))))"
                            + "(?![\\p{L}\\p{N}_])\\1(\\s*[:=]\\s*)(?:\"((?:[^\"\\\\\\r\\n]|\\\\.){4,200})\"|"
                            + "'((?:[^'\\\\\\r\\n]|\\\\.){4,200})'|([^\\s,;]{4,200}(?<!})))"),
                    PiiRedactor::redactSecretAssignment),
            Replacement.literal(Pattern.compile(
                    "(?<![0-9A-Za-z])(?:\\d[ -]?){13,19}(?![0-9A-Za-z])"),
                    "[CARD REDACTED]"),
            Replacement.literal(Pattern.compile(
                    "\\b[A-Z]{2}\\d{2}(?:\\s?[A-Z0-9]{4}){2,8}(?:\\s?[A-Z0-9]{1,4})?\\b"),
                    "[IBAN REDACTED]"),
            Replacement.literal(Pattern.compile(
                    "(?i)\\b[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}\\b"),
                    "[EMAIL REDACTED]"),
            Replacement.literal(Pattern.compile(
                    "\\b(?!000|666|9\\d{2})\\d{3}[\\s-](?!00)\\d{2}[\\s-](?!0000)\\d{4}\\b"),
                    "[SSN REDACTED]"),
            Replacement.literal(Pattern.compile(
                    "(?<![A-Za-z0-9])(?:\\+?\\d[\\s.()-]?){7,14}\\d(?![A-Za-z0-9])"),
                    "[PHONE REDACTED]")
    );

    private PiiRedactor() {
    }

    /**
     * Redacts common direct identifiers and secrets.
     *
     * @param text input text
     * @return redacted text (the input unchanged when no marker is present)
     */
    public static String redact(String text) {
        if (text == null || text.isEmpty()) {
            return text == null ? "" : text;
        }
        String result = text;
        for (Replacement replacement : REPLACEMENTS) {
            Matcher matcher = replacement.pattern().matcher(result);
            if (replacement.custom() != null) {
                StringBuilder out = new StringBuilder();
                boolean found = false;
                while (matcher.find()) {
                    found = true;
                    matcher.appendReplacement(out, Matcher.quoteReplacement(
                            replacement.custom().apply(matcher)));
                }
                if (found) {
                    matcher.appendTail(out);
                    result = out.toString();
                }
            } else {
                result = replacement.literal()
                        ? matcher.replaceAll(Matcher.quoteReplacement(replacement.replacement()))
                        : matcher.replaceAll(replacement.replacement());
            }
        }
        return result;
    }

    private static String redactSecretAssignment(Matcher matcher) {
        String matched = matcher.group();
        int separator = -1;
        for (int i = 0; i < matched.length(); i++) {
            char c = matched.charAt(i);
            if (c == ':' || c == '=') {
                separator = i;
                break;
            }
        }
        if (separator < 0) {
            return "[SECRET REDACTED]";
        }
        int valueStart = separator + 1;
        while (valueStart < matched.length()
                && Character.isWhitespace(matched.charAt(valueStart))) {
            valueStart++;
        }
        char quote = 0;
        if (valueStart < matched.length()
                && (matched.charAt(valueStart) == '"' || matched.charAt(valueStart) == '\'')) {
            quote = matched.charAt(valueStart);
            valueStart++;
        }
        int valueEnd = matched.length();
        if (quote != 0 && valueEnd > valueStart && matched.charAt(valueEnd - 1) == quote) {
            valueEnd--;
        }
        return matched.substring(0, valueStart) + "[SECRET REDACTED]"
                + matched.substring(valueEnd);
    }

    /**
     * @param text input text
     * @return {@code true} if redaction would change the text
     */
    public static boolean containsPii(String text) {
        return text != null && !redact(text).equals(text);
    }

    private record Replacement(Pattern pattern, String replacement, boolean literal,
                               Function<Matcher, String> custom) {
        private static Replacement literal(Pattern pattern, String marker) {
            return new Replacement(pattern, marker, true, null);
        }

        private static Replacement regex(Pattern pattern, String replacementExpression) {
            return new Replacement(pattern, replacementExpression, false, null);
        }

        private static Replacement custom(Pattern pattern, Function<Matcher, String> replacer) {
            return new Replacement(pattern, null, false, replacer);
        }
    }
}
