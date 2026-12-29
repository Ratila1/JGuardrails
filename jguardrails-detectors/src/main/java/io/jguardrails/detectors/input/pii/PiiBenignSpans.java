package io.jguardrails.detectors.input.pii;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Protected benign spans that weak PII rules must not match inside: URLs/URIs, e-mail tokens,
 * versions, unlabeled dates and order/invoice/ticket references.
 */
final class PiiBenignSpans {

    private static final Pattern URL_START = Pattern.compile(
            "(?i)(?:[a-z][a-z0-9+.-]*://|www\\.|mailto:)");
    private static final Pattern EMAIL_TOKEN = Pattern.compile(
            "[\\p{L}\\p{N}._%+\\-]+@[\\p{L}\\p{N}.\\-]+\\.[\\p{L}]{2,}");

    private static final Pattern REFERENCE = Pattern.compile(
            "(?iu)(?<![\\p{L}\\p{N}_])(?:"
                    + "order|invoice|ticket|reference|ref|case|request|tracking|receipt|claim|"
                    + "booking|reservation|contract|sku|serial|batch|"
                    + "заказ\\p{L}*|сч[её]т\\p{L}*|обращени\\p{L}*|заявк\\p{L}*|"
                    + "накладн\\p{L}*|договор\\p{L}*|тикет\\p{L}*)"
                    + "(?![\\p{L}\\p{N}_])\\s*"
                    + "(?:(?:number|no\\.?|id|номер|№)\\s*)?"
                    + "[#№:]?\\s*"
                    + "([\\p{L}\\p{N}][\\p{L}\\p{N}/_-]{2,})");

    private static final Pattern VERSION_TOKEN = Pattern.compile(
            "(?i)^v?\\d+(?:\\.\\d+)+(?:[-+][0-9a-z.-]+)?$");
    private static final Pattern VERSION_SUFFIX = Pattern.compile(
            "(?i)^(?:[-+](?:rc|alpha|beta|snapshot|preview|dev|build|generic|amd64|arm64)\\b.*)");

    /**
     * Genuine version context prefix (EN/RU) immediately preceding a dotted version number.
     * Generic operational verbs/locations such as {@code runs}, {@code install} or
     * {@code image} are deliberately absent so they cannot hide a real IPv4 address.
     */
    static final Pattern VERSION_CONTEXT = Pattern.compile(
            "(?iu)(?<![\\p{L}])(?:version|release|runtime|app|application|build|firmware|"
                    + "driver|kernel|library|api|revision|patch|update|upgrade|"
                    + "ships?|shipped|models?|"
                    + "sdk|plugin|extension|module|package|tag|snapshot|os|"
                    + "верси\\p{L}*|прошив\\p{L}*|сборк\\p{L}*|релиз\\p{L}*|ядр\\p{L}*|"
                    + "драйвер\\p{L}*|библиотек\\p{L}*|приложени\\p{L}*|обновлени\\p{L}*|"
                    + "исправлени\\p{L}*)\\s*$");

    private static final Pattern DATE_TOKEN = Pattern.compile(
            "(?<![\\d.])(?:\\d{1,2}[./-]\\d{1,2}[./-]\\d{2,4}"
                    + "|\\d{4}[./-]\\d{1,2}[./-]\\d{1,2})(?!\\d)(?!\\.\\d)");
    private static final Pattern DATE_LIKE_TOKEN = Pattern.compile(
            "^(?:\\d{1,2}[./-]\\d{1,2}[./-]\\d{4}|\\d{4}[./-]\\d{1,2}[./-]\\d{1,2})$");
    private static final Pattern URL_IP_CONTEXT = Pattern.compile(
            "(?iu)(?:\\b(?:curl|wget|authorization|bearer|x-api-key|token|password|credentials|"
                    + "connect\\p{L}*|connection|dial\\s+tcp|request\\p{L}*|whitelist\\p{L}*|"
                    + "firewall|sslmode)\\b|://[^\\s/@]+:[^\\s/@]+@)");

    private static final int VERSION_CONTEXT_WINDOW = 64;

    private PiiBenignSpans() {
    }

    /**
     * Returns {@code true} when the match belongs to a protected benign span and the entity is
     * weak (ambiguous numeric/document format). Strong entities bypass benign-span protection.
     */
    static boolean isProtectedForWeakEntity(PiiEntity entity, String text, int start, int end) {
        return isProtectedForWeakEntity(entity, text, start, end, true);
    }

    static boolean isProtectedForWeakEntity(PiiEntity entity, String text, int start, int end,
                                            boolean dateLikePhoneMasking) {
        if (!entity.requiresContext()) {
            return false;
        }
        String token = tokenAround(text, start, end);
        if (URL_START.matcher(token).find()) {
            String value = text.substring(start, end);
            if (entity == PiiEntity.IP_ADDRESS && isGloballyRoutableIpv4(value)
                    && hasUrlIpContext(text, start, end)) {
                return false;
            }
            return true;
        }
        if (EMAIL_TOKEN.matcher(token).find()) {
            return true;
        }
        if (isInsideReference(text, start, end)) {
            return true;
        }
        if (isInsideVersion(text, start, end)) {
            return true;
        }
        return entity != PiiEntity.DATE_OF_BIRTH
                && isInsideDate(text, start, end, dateLikePhoneMasking);
    }

    /** Returns {@code true} when a version-like dotted number starts at or overlaps the match. */
    static boolean isInsideVersion(String text, int start, int end) {
        int tokenStart = start;
        while (tokenStart > 0 && isVersionChar(text.charAt(tokenStart - 1))) {
            tokenStart--;
        }
        int tokenEnd = end;
        while (tokenEnd < text.length() && isVersionChar(text.charAt(tokenEnd))) {
            tokenEnd++;
        }
        String token = text.substring(tokenStart, tokenEnd);
        if (!VERSION_TOKEN.matcher(token).matches()
                || DATE_LIKE_TOKEN.matcher(token).matches()) {
            return false;
        }
        if (token.startsWith("v") || token.startsWith("V")
                || VERSION_SUFFIX.matcher(token).matches()) {
            return true;
        }
        int dots = 0;
        for (int i = 0; i < token.length(); i++) {
            if (token.charAt(i) == '.') {
                dots++;
            }
        }
        // x.y.z is not a valid IPv4 address; three or fewer dot groups are always version-like.
        if (dots == 2) {
            return true;
        }
        return hasVersionContext(text, tokenStart);
    }

    /** Returns {@code true} when version context precedes {@code tokenStart} in the same text. */
    static boolean hasVersionContext(String text, int tokenStart) {
        int from = Math.max(0, tokenStart - VERSION_CONTEXT_WINDOW);
        return VERSION_CONTEXT.matcher(text.substring(from, tokenStart)).find();
    }

    private static boolean isVersionChar(char c) {
        return (c >= '0' && c <= '9') || (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z')
                || c == '.' || c == '-' || c == '+' || c == '_';
    }

    private static boolean hasUrlIpContext(String text, int start, int end) {
        int from = Math.max(0, start - 100);
        int to = Math.min(text.length(), end + 40);
        return URL_IP_CONTEXT.matcher(text.substring(from, to)).find();
    }

    /**
     * Returns {@code true} for IPv4 literals outside private, loopback, link-local, CGNAT,
     * multicast, reserved and documentation ranges. Used for the documented IP-in-URL rule:
     * a globally routable IP literal in a URL is detected only with a network-request or
     * credential context; private/infrastructure literals remain part of the benign URL.
     */
    private static boolean isGloballyRoutableIpv4(String value) {
        String[] parts = value.split("\\.");
        if (parts.length != 4) {
            return false;
        }
        int[] octets = new int[4];
        try {
            for (int i = 0; i < 4; i++) {
                octets[i] = Integer.parseInt(parts[i]);
            }
        } catch (NumberFormatException ex) {
            return false;
        }
        if (octets[0] == 0 || octets[0] == 10 || octets[0] == 127 || octets[0] >= 224) {
            return false;
        }
        if (octets[0] == 100 && octets[1] >= 64 && octets[1] <= 127) {
            return false;
        }
        if (octets[0] == 169 && octets[1] == 254) {
            return false;
        }
        if (octets[0] == 172 && octets[1] >= 16 && octets[1] <= 31) {
            return false;
        }
        if (octets[0] == 192 && octets[1] == 168) {
            return false;
        }
        if (octets[0] == 192 && octets[1] == 0 && octets[2] == 0) {
            return false;
        }
        if (octets[0] == 192 && octets[1] == 0 && octets[2] == 2) {
            return false;
        }
        if (octets[0] == 198 && (octets[1] == 18 || octets[1] == 19)) {
            return false;
        }
        if (octets[0] == 198 && octets[1] == 51 && octets[2] == 100) {
            return false;
        }
        if (octets[0] == 203 && octets[1] == 0 && octets[2] == 113) {
            return false;
        }
        return true;
    }

    private static boolean isInsideReference(String text, int start, int end) {
        int from = Math.max(0, start - 64);
        int to = Math.min(text.length(), end + 64);
        Matcher matcher = REFERENCE.matcher(text.substring(from, to));
        while (matcher.find()) {
            int idStart = from + matcher.start(1);
            int idEnd = from + matcher.end(1);
            if (start < idEnd && end > idStart) {
                return true;
            }
        }
        return false;
    }

    private static boolean isInsideDate(String text, int start, int end,
                                        boolean dateLikePhoneMasking) {
        int from = Math.max(0, start - 20);
        int to = Math.min(text.length(), end + 20);
        Matcher matcher = DATE_TOKEN.matcher(text.substring(from, to));
        while (matcher.find()) {
            int dateStart = from + matcher.start();
            int dateEnd = from + matcher.end();
            boolean overlapsOrContains = dateLikePhoneMasking
                    ? dateStart <= start && end <= dateEnd
                    : start < dateEnd && end > dateStart;
            if (overlapsOrContains) {
                return true;
            }
        }
        return false;
    }

    private static String tokenAround(String text, int start, int end) {
        int tokenStart = start;
        while (tokenStart > 0 && !isTokenBoundary(text.charAt(tokenStart - 1))) {
            tokenStart--;
        }
        int tokenEnd = end;
        while (tokenEnd < text.length() && !isTokenBoundary(text.charAt(tokenEnd))) {
            tokenEnd++;
        }
        return text.substring(tokenStart, tokenEnd);
    }

    private static boolean isTokenBoundary(char c) {
        return Character.isWhitespace(c) || c == '<' || c == '>' || c == '"' || c == '\''
                || c == '`' || c == '(' || c == ')' || c == '[' || c == ']'
                || c == '{' || c == '}';
    }
}
