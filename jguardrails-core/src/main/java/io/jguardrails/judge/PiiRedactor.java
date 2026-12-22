package io.jguardrails.judge;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Conservative PII redactor applied before content is sent to an external judge.
 *
 * <p>This is a minimization defense, not a complete DLP system: it redacts common direct
 * identifiers (payment cards, emails, SSNs, IBANs and phone numbers). Callers that need broader
 * redaction can disable external providers or wrap the judge in a custom redacting
 * implementation.</p>
 */
public final class PiiRedactor {

    private static final List<Replacement> REPLACEMENTS = List.of(
            new Replacement(Pattern.compile(
                    "(?<![0-9A-Za-z])(?:\\d[ -]?){13,19}(?![0-9A-Za-z])"),
                    "[CARD REDACTED]"),
            new Replacement(Pattern.compile(
                    "\\b[A-Z]{2}\\d{2}(?:\\s?[A-Z0-9]{4}){2,8}(?:\\s?[A-Z0-9]{1,4})?\\b"),
                    "[IBAN REDACTED]"),
            new Replacement(Pattern.compile(
                    "(?i)\\b[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}\\b"),
                    "[EMAIL REDACTED]"),
            new Replacement(Pattern.compile(
                    "\\b(?!000|666|9\\d{2})\\d{3}[\\s-](?!00)\\d{2}[\\s-](?!0000)\\d{4}\\b"),
                    "[SSN REDACTED]"),
            new Replacement(Pattern.compile(
                    "(?<![A-Za-z0-9])(?:\\+?\\d[\\s.()-]?){7,14}\\d(?![A-Za-z0-9])"),
                    "[PHONE REDACTED]")
    );

    private PiiRedactor() {
    }

    /**
     * Redacts common direct identifiers.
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
            result = replacement.pattern().matcher(result)
                    .replaceAll(java.util.regex.Matcher.quoteReplacement(replacement.marker()));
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

    private record Replacement(Pattern pattern, String marker) {
    }
}
