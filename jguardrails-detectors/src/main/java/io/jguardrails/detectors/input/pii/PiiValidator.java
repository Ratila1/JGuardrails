package io.jguardrails.detectors.input.pii;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Structural checksum and context validation for regex matches produced by
 * {@link PiiPattern}. Regex matching alone is deliberately permissive; this class removes
 * false positives from invalid checksums, versions, timestamps and unlabeled numbers.
 */
public final class PiiValidator {

    private static final Pattern CARD_ENDING =
            Pattern.compile("(?i)^card\\s+ending\\s+\\d{4}(?:[\\s-]\\d{4})*$");
    private static final Pattern DATE_IN_TEXT =
            Pattern.compile("\\b\\d{4}[-/.]\\d{1,2}[-/.]\\d{1,2}\\b");
    private static final Pattern VERSION_CONTEXT =
            Pattern.compile("(?i)(?:\\b(?:version|release|runtime|app|build|firmware|driver|kernel|library|api|v))\\s*$");
    private static final Pattern BIRTH_CONTEXT =
            Pattern.compile("(?iu)(?<!\\p{L})(?:born|birth|birthday|birthdate|dob|"
                    + "date\\s+of\\s+birth|родил(?:ся|ась)|дата\\s+рождения|д\\.\\s?р\\.)(?!\\p{L})");
    private static final Pattern PASSPORT_CONTEXT =
            Pattern.compile("(?iu)(?<!\\p{L})(?:passport|паспорт\\p{L}{0,3}|"
                    + "travel\\s+document)(?!\\p{L})");
    private static final String PHONE_CONTEXT_WORDS =
            "phone|tel|telephone|mobile|cell|whatsapp|sms|call|телефон\\p{L}{0,3}|"
                    + "тел\\.?|моб\\.?|позвони\\p{L}{0,3}|звони\\p{L}{0,3}|my\\s+number(?:\\s+is)?";
    private static final Pattern PHONE_CONTEXT = Pattern.compile(
            "(?iu)(?<!\\p{L})(?:" + PHONE_CONTEXT_WORDS + ")(?!\\p{L})");
    private static final Pattern VERSION_ANYWHERE =
            Pattern.compile("(?i).*\\b(?:version|release|runtime|app|build|firmware|driver|kernel|library|api)\\b.*");
    private static final Pattern PLACEHOLDER_SECRET = Pattern.compile(
            "(?iu)^(?:<[^>]*>?|\\$\\{[^}]*\\}?|\\{\\{[^}]*\\}?|%[^%]*%?|\\[[^\\]]*\\]?|"
                    + "your[ _-]?(?:api[ _-]?key|key|pass(?:word)?|token|secret|credential|value)[\\w .-]*|"
                    + "(?:change|replace)[ _-]?me|replace[ _-]?with[\\w .-]*|"
                    + "example[\\w .-]*|sample[\\w .-]*|placeholder[\\w .-]*|"
                    + "dummy[\\w .-]*|fake[\\w .-]*|redacted|masked|todo|tbd|none|null|n/a|"
                    + "password|passwd|pwd|secret|token|key|value|required|"
                    + "not[ _-]?set|not[ _-]?configured|changeme|x{3,}|\\*{3,}|\\.{3,})$");

    private static final Pattern STANDALONE_PASSWORD_TOKEN =
            Pattern.compile("[A-Za-z]{3,}[!@#$%^&*+?~][0-9]{2,}[A-Za-z0-9]{2,}");

    private PiiValidator() {
    }

    public static boolean isValid(PiiEntity entity, String value, String text, int start, int end) {
        return switch (entity) {
            case CREDIT_CARD -> isCreditCard(value, text, start);
            case IBAN -> isIban(value);
            case IP_ADDRESS -> isIpAddress(value, text, start);
            case PHONE -> isPhone(value, text);
            case DATE_OF_BIRTH -> hasBirthContext(text, start);
            case PASSPORT -> hasPassportContext(text, start);
            case SECRET_ASSIGNMENT -> isValidSecretAssignment(value);
            default -> true;
        };
    }

    private static boolean isCreditCard(String value, String text, int start) {
        if (hasIbanPrefix(text, start)) {
            return false;
        }
        String trimmed = value.trim();
        if (CARD_ENDING.matcher(trimmed).matches()) {
            return true;
        }
        String digits = trimmed.replaceAll("\\D", "");
        if (digits.length() < 13 || digits.length() > 19) {
            return false;
        }
        return luhnValid(digits);
    }

    private static boolean hasIbanPrefix(String text, int start) {
        if (text == null || start <= 0) {
            return false;
        }
        int i = start;
        while (i > 0 && Character.isWhitespace(text.charAt(i - 1))) {
            i--;
        }
        if (i < 4) {
            return false;
        }
        if (!Character.isDigit(text.charAt(i - 1)) || !Character.isDigit(text.charAt(i - 2))
                || !isAsciiLetter(text.charAt(i - 3)) || !isAsciiLetter(text.charAt(i - 4))) {
            return false;
        }
        int beforeCountryPrefix = i - 4;
        if (beforeCountryPrefix > 0
                && Character.isLetterOrDigit(text.charAt(beforeCountryPrefix - 1))) {
            return false;
        }
        int k = beforeCountryPrefix;
        while (k > 0 && Character.isWhitespace(text.charAt(k - 1))) {
            k--;
        }
        if (k > 0 && text.charAt(k - 1) == ':') {
            k--;
            while (k > 0 && Character.isWhitespace(text.charAt(k - 1))) {
                k--;
            }
        }
        if (k < 4 || !text.regionMatches(true, k - 4, "IBAN", 0, 4)) {
            return false;
        }
        if (k > 4) {
            char beforeIban = text.charAt(k - 5);
            return !Character.isLetterOrDigit(beforeIban) && beforeIban != '_';
        }
        return true;
    }

    private static boolean isAsciiLetter(char c) {
        return (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z');
    }

    private static boolean luhnValid(String digits) {
        int sum = 0;
        boolean doubleDigit = false;
        for (int i = digits.length() - 1; i >= 0; i--) {
            int digit = digits.charAt(i) - '0';
            if (doubleDigit) {
                digit *= 2;
                if (digit > 9) {
                    digit -= 9;
                }
            }
            sum += digit;
            doubleDigit = !doubleDigit;
        }
        return sum % 10 == 0;
    }

    private static boolean isIban(String value) {
        String iban = value.replaceAll("\\s", "").toUpperCase(Locale.ROOT);
        if (iban.length() < 15 || iban.length() > 34) {
            return false;
        }
        if (!iban.matches("[A-Z]{2}\\d{2}[A-Z0-9]+")) {
            return false;
        }
        String rearranged = iban.substring(4) + iban.substring(0, 4);
        StringBuilder numeric = new StringBuilder(rearranged.length() * 2);
        for (int i = 0; i < rearranged.length(); i++) {
            char c = rearranged.charAt(i);
            if (c >= 'A' && c <= 'Z') {
                numeric.append(c - 'A' + 10);
            } else {
                numeric.append(c);
            }
        }
        int remainder = 0;
        for (int i = 0; i < numeric.length(); i++) {
            remainder = (remainder * 10 + (numeric.charAt(i) - '0')) % 97;
        }
        return remainder == 1;
    }

    private static boolean isIpAddress(String value, String text, int start) {
        if (value.indexOf(':') >= 0) {
            return true;
        }
        StringBuilder current = new StringBuilder();
        for (int i = Math.max(0, start - 24); i < start; i++) {
            current.append(text.charAt(i));
        }
        String before = current.toString();
        if (VERSION_CONTEXT.matcher(before).find()) {
            return false;
        }
        // "3.2.1.0" and similar four-part dotted versions with no octet above 9 are
        // overwhelmingly version numbers when they appear in release notes or docs.
        String[] parts = value.split("\\.");
        boolean allSingleDigit = parts.length == 4;
        for (String part : parts) {
            if (part.length() != 1) {
                allSingleDigit = false;
                break;
            }
        }
        return !(allSingleDigit && VERSION_ANYWHERE.matcher(before).matches());
    }

    private static boolean isPhone(String value, String text) {
        String lower = value.toLowerCase(Locale.ROOT);
        String digits = value.replaceAll("\\D", "");
        if (digits.length() < 7 || digits.length() > 15) {
            return false;
        }
        if (DATE_IN_TEXT.matcher(value).find()) {
            return false;
        }
        // A 4x4 grouped 16-digit value is a card, never a phone number.
        if (digits.length() == 16 && lower.replaceAll("[^\\d]", "").length() == 16
                && value.matches(".*\\d{4}[\\s.-]\\d{4}[\\s.-]\\d{4}[\\s.-]\\d{4}.*")) {
            return false;
        }
        if (!value.contains("+") && !value.matches(".*[\\s().-].*")) {
            // Bare digit strings are only accepted when the regex matched a context word.
            boolean hasContext = PHONE_CONTEXT.matcher(value).find();
            if (!hasContext) {
                return false;
            }
        }
        return true;
    }

    /**
     * Returns the offset of the phone value within a match that may include a context label,
     * or {@code -1} if no phone value character was found.
     */
    static int phoneNumberOffset(String matched) {
        for (int i = 0; i < matched.length(); i++) {
            char c = matched.charAt(i);
            if (c == '+' || c == '(' || (c >= '0' && c <= '9')) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Returns the offset of the assigned value within a {@code key: value} match,
     * or {@code -1} if no separator or value was found.
     */
    static int secretAssignmentValueOffset(String matched) {
        for (int i = 0; i < matched.length(); i++) {
            char c = matched.charAt(i);
            if (c == ':' || c == '=') {
                int offset = i + 1;
                while (offset < matched.length()
                        && Character.isWhitespace(matched.charAt(offset))) {
                    offset++;
                }
                if (offset < matched.length()
                        && (matched.charAt(offset) == '"' || matched.charAt(offset) == '\'')) {
                    offset++;
                }
                return offset < matched.length() ? offset : -1;
            }
        }
        // Free-text form such as "password VALUE", "Password - VALUE",
        // "password is VALUE" or "пароль временный VALUE".
        int offset = 0;
        if (offset < matched.length()
                && (matched.charAt(offset) == '"' || matched.charAt(offset) == '\'')) {
            offset++;
        }
        while (offset < matched.length()
                && !Character.isWhitespace(matched.charAt(offset))) {
            offset++;
        }
        offset = skipWhitespace(matched, offset);
        if (offset < matched.length()
                && (matched.charAt(offset) == '-' || matched.charAt(offset) == '–'
                || matched.charAt(offset) == '—')) {
            offset = skipWhitespace(matched, offset + 1);
        }
        if (startsWithWordIgnoreCase(matched, offset, "is")) {
            offset = skipWhitespace(matched, offset + 2);
        }
        for (String modifier : new String[]{"временный", "новый", "старый", "текущий",
                "temporary", "temp", "new", "current"}) {
            if (startsWithWordIgnoreCase(matched, offset, modifier)) {
                offset = skipWhitespace(matched, offset + modifier.length());
                break;
            }
        }
        if (offset < matched.length()
                && (matched.charAt(offset) == '"' || matched.charAt(offset) == '\'')) {
            offset++;
        }
        return offset < matched.length() ? offset : -1;
    }

    private static int skipWhitespace(String value, int offset) {
        while (offset < value.length() && Character.isWhitespace(value.charAt(offset))) {
            offset++;
        }
        return offset;
    }

    private static boolean startsWithWordIgnoreCase(String value, int offset, String word) {
        if (offset + word.length() > value.length()
                || !value.regionMatches(true, offset, word, 0, word.length())) {
            return false;
        }
        int end = offset + word.length();
        return end == value.length()
                || !Character.isLetterOrDigit(value.charAt(end)) && value.charAt(end) != '_';
    }

    static String secretAssignmentValue(String matched) {
        int start = secretAssignmentValueOffset(matched);
        int end = secretAssignmentValueEnd(matched);
        if (start <= 0 || end <= start || end > matched.length()) {
            return "";
        }
        return matched.substring(start, end);
    }

    private static boolean isValidSecretAssignment(String matched) {
        String value = secretAssignmentValue(matched);
        if (value.isEmpty()) {
            return STANDALONE_PASSWORD_TOKEN.matcher(matched.trim()).matches();
        }
        String trimmed = value.trim();
        if (PLACEHOLDER_SECRET.matcher(trimmed).matches()) {
            return false;
        }
        int start = secretAssignmentValueOffset(matched);
        boolean hasExplicitSeparator = false;
        for (int i = 0; i < start && i < matched.length(); i++) {
            char c = matched.charAt(i);
            if (c == ':' || c == '=') {
                hasExplicitSeparator = true;
                break;
            }
        }
        if (!hasExplicitSeparator) {
            boolean quoted = start > 0
                    && (matched.charAt(start - 1) == '"' || matched.charAt(start - 1) == '\'');
            if (!quoted) {
                if (trimmed.length() < 6) {
                    return false;
                }
                boolean hasDigitOrSymbol = false;
                for (int i = 0; i < trimmed.length(); i++) {
                    char c = trimmed.charAt(i);
                    if (Character.isDigit(c) || !Character.isLetterOrDigit(c)) {
                        hasDigitOrSymbol = true;
                        break;
                    }
                }
                if (!hasDigitOrSymbol) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * Returns the exclusive end offset of the secret assignment value, excluding a closing
     * quote when the value is quoted.
     */
    static int secretAssignmentValueEnd(String matched) {
        int start = secretAssignmentValueOffset(matched);
        if (start < 1 || start >= matched.length()) {
            return -1;
        }
        char quote = matched.charAt(start - 1);
        if ((quote == '"' || quote == '\'')
                && matched.charAt(matched.length() - 1) == quote) {
            return matched.length() - 1;
        }
        return matched.length();
    }

    private static boolean hasBirthContext(String text, int start) {
        int from = Math.max(0, start - 40);
        return BIRTH_CONTEXT.matcher(text.substring(from, start)).find();
    }

    private static boolean hasPassportContext(String text, int start) {
        int from = Math.max(0, start - 40);
        return PASSPORT_CONTEXT.matcher(text.substring(from, start)).find();
    }
}
