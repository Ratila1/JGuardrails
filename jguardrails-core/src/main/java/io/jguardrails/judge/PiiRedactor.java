package io.jguardrails.judge;

import java.util.List;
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
            Replacement.regex(Pattern.compile(
                    "(?iu)(?<!\\p{L})(password|passwd|pwd|secret|api[_-]?key|пароль)"
                            + "(\\s*[:=]\\s*)([^\\s,;]{4,200})"),
                    "$1$2[SECRET REDACTED]"),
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
            result = replacement.literal()
                    ? matcher.replaceAll(Matcher.quoteReplacement(replacement.replacement()))
                    : matcher.replaceAll(replacement.replacement());
        }
        return result;
    }

    /**
     * @param text input text
     * @return {@code true} if redaction would change the text
     */
    public static boolean containsPii(String text) {
        return text != null && !redact(text).equals(text);
    }

    private record Replacement(Pattern pattern, String replacement, boolean literal) {
        private static Replacement literal(Pattern pattern, String marker) {
            return new Replacement(pattern, marker, true);
        }

        private static Replacement regex(Pattern pattern, String replacementExpression) {
            return new Replacement(pattern, replacementExpression, false);
        }
    }
}
