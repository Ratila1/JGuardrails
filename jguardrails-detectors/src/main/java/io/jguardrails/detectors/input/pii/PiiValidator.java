package io.jguardrails.detectors.input.pii;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Structural checksum and context validation for regex matches produced by
 * {@link PiiPattern}. Regex matching alone is deliberately permissive; this class removes
 * false positives from invalid checksums, versions, timestamps and unlabeled numbers.
 *
 * <h2>Confidence classes and benign span protection</h2>
 * <p>{@link PiiEntity#confidence()} splits entities into strong (intrinsically validated or
 * credential-shaped, checked wherever they appear) and weak (ambiguous numeric/document formats
 * that require a context or anchor). Weak matches inside URLs/URIs, e-mail tokens, versions,
 * unlabeled dates and order/invoice/ticket references are rejected by
 * {@link PiiBenignSpans}.</p>
 *
 * <h2>IP addresses in URLs</h2>
 * <p>A URL/URI is a protected benign span for weak entities: only userinfo credentials and
 * strong entities/tokens (for example e-mail in userinfo, API keys, JWTs, private keys and
 * secret assignments) are matched unconditionally. The IP-in-URL behavior is explicitly pinned:
 * private, loopback, link-local, CGNAT, multicast/reserved and documentation IPv4 literals
 * (and IPv6 literals) inside a URL are treated as part of the benign URL and are never masked.
 * A globally routable IPv4 literal in a URL is detected as {@code IP_ADDRESS} only when the
 * surrounding text supplies a network-request or credential anchor (for example {@code curl},
 * {@code Authorization}/{@code Bearer}, {@code dial tcp}, URL userinfo, a connection/request
 * verb, or an access/firewall context); a plain link such as {@code https://8.8.8.8/status} is
 * protected. An IP in plain text requires a nearby network/IP context anchor (for example
 * {@code IP}, {@code server}, {@code client}, {@code connect}, {@code firewall}, {@code port}),
 * so router-login instructions without such an anchor stay benign.</p>
 */
public final class PiiValidator {

    private static final Pattern CARD_ENDING =
            Pattern.compile("(?i)^card\\s+ending\\s+\\d{4}(?:[\\s-]\\d{4})*$");
    private static final Pattern DATE_IN_TEXT =
            Pattern.compile("\\b\\d{4}[-/.]\\d{1,2}[-/.]\\d{1,2}\\b");
    private static final Pattern VERSION_CONTEXT =
            Pattern.compile("(?iu)(?:\\b(?:version|release|runtime|app|build|firmware|driver|kernel|library|api|v)|"
                    + "(?<!\\p{L})(?:верси\\p{L}*|прошив\\p{L}*|сборк\\p{L}*|релиз\\p{L}*|"
                    + "ядр\\p{L}*|драйвер\\p{L}*|библиотек\\p{L}*|приложени\\p{L}*))\\s*$");
    private static final Pattern BIRTH_CONTEXT =
            Pattern.compile("(?iu)(?<!\\p{L})(?:born|birth|birthday|birthdate|dob|"
                    + "date\\s+of\\s+birth|родил(?:ся|ась|ись)|рождени\\p{L}*|народженн\\p{L}*|"
                    + "д\\.\\s?р\\.?|др\\.?)(?!\\p{L})");
    private static final Pattern PASSPORT_CONTEXT =
            Pattern.compile("(?iu)(?<!\\p{L})(?:(?:загран)?паспорт\\p{L}{0,4}|"
                    + "passport(?:\\s+(?:number|no\\.?|id))?|travel\\s+document|"
                    + "valid\\s+(?:government[- ]issued\\s+)?id|government[- ]issued\\s+id|"
                    + "identity\\s+(?:confirmation|verification|document|card|check)|"
                    + "identification(?:\\s+(?:document|number|card))?|"
                    + "verification\\p{L}*|confirmation\\p{L}*)(?!\\p{L})");
    private static final String PHONE_CONTEXT_WORDS =
            "phone|tel|telephone|mobile|cell|whatsapp|sms|call|телефон\\p{L}{0,3}|"
                    + "тел\\.?|моб\\.?|позвони\\p{L}{0,3}|звони\\p{L}{0,3}|"
                    + "контактн\\p{L}*\\s+номер|номер\\s+телефон\\p{L}*|my\\s+number(?:\\s+is)?";
    private static final Pattern PHONE_CONTEXT = Pattern.compile(
            "(?iu)(?<!\\p{L})(?:" + PHONE_CONTEXT_WORDS + ")(?!\\p{L})");
    private static final Pattern SSN_CONTEXT = Pattern.compile(
            "(?iu)(?<!\\p{L})(?:ssn|social\\s+security(?:\\s+(?:number|no\\.?))?|"
                    + "social\\s+insurance|снилс|снд|"
                    + "социальн\\p{L}*\\s+страхован\\p{L}*|"
                    + "соціальн\\p{L}*\\s+страхуван\\p{L}*)(?!\\p{L})");
    private static final Pattern IP_CONTEXT = Pattern.compile(
            "(?iu)(?<!\\p{L})(?:ip|ipv4|ipv6|ip[-_ ]?address|айпи|ip[- ]?адрес|"
                    + "client|server|host|gateway|router|resolver|service|proxy|dns|endpoint|firewall|network|"
                    + "subnet|node|pod|cluster|machine|device|interface|source|destination|"
                    + "remote|local|address|loopback|link[- ]?local|public|private|"
                    + "api|http|https|curl|request\\p{L}*|connect\\p{L}*|connection|refused|"
                    + "timeout|timed\\s+out|reachable|unreachable|ping|ssh|tcp|udp|port|dial|"
                    + "traffic|deploy\\p{L}*|access|whitelist\\p{L}*|allowlist\\p{L}*|blocked|"
                    + "from|between|environment|env|config\\p{L}*|"
                    + "сервер|клиент|хост|шлюз|роутер|прокси|сеть|подсет|узл|интерфейс|"
                    + "адрес|подключ\\p{L}*|соединен\\p{L}*|доступ\\p{L}*|порт|фаервол|"
                    + "межсетев\\p{L}*|запрос\\p{L}*)(?!\\p{L})");
    /**
     * Unambiguous IP/network anchors. Generic role/location words such as {@code client},
     * {@code server}, {@code device} or {@code proxy} alone are not enough to override a
     * version-shaped four-part dotted number (for example {@code 1.4.0.2}).
     */
    private static final Pattern STRONG_IP_CONTEXT = Pattern.compile(
            "(?iu)(?<![\\p{L}])(?:ip|ipv4|ipv6|ip[-_ ]?address|айпи|ip[- ]?адрес|"
                    + "gateway|router|firewall|subnet|loopback|link[- ]?local|dns|endpoint|"
                    + "host|client|server|resolver|service|"
                    + "curl|connect\\p{L}*|connection|refused|timeout|timed\\s+out|"
                    + "reachable|unreachable|ping|ssh|tcp|udp|port|dial|traffic|"
                    + "whitelist\\p{L}*|allowlist\\p{L}*|blocked|from|between|source|destination|"
                    + "шлюз|роутер|фаервол|межсетев\\p{L}*|подсет|порт|подключ\\p{L}*|"
                    + "соединен\\p{L}*)(?![\\p{L}])");
    /**
     * Version/identifier cues that keep a version-shaped four-part dotted number benign even
     * near a generic network role such as {@code host}, {@code client} or {@code server}.
     */
    private static final Pattern IP_VERSION_OR_IDENTIFIER_CUE = Pattern.compile(
            "(?iu)(?<![\\p{L}])(?:version|release|runtime|app|application|build|firmware|"
                    + "driver|kernel|library|api|revision|patch|update|upgrade|sdk|plugin|"
                    + "extension|module|package|tag|snapshot|os|ships?|shipped|models?|"
                    + "number|no\\.|serial|part|asset|"
                    + "верси\\p{L}*|прошив\\p{L}*|сборк\\p{L}*|релиз\\p{L}*|ядр\\p{L}*|"
                    + "драйвер\\p{L}*|библиотек\\p{L}*|приложени\\p{L}*|обновлени\\p{L}*|"
                    + "исправлени\\p{L}*)(?![\\p{L}])");
    private static final Set<String> NON_TLD_FILE_EXTENSIONS = Set.of(
            "png", "jpg", "jpeg", "gif", "webp", "avif", "svg", "ico", "bmp", "tif", "tiff",
            "pdf", "html", "htm", "css", "js", "json", "xml", "txt", "csv", "map", "wasm",
            "gz", "tar", "mp4", "webm", "mp3", "woff", "woff2", "ttf", "eot");
    private static final Pattern PLAIN_LOWERCASE_WORD = Pattern.compile("^[a-z]{4,30}$");
    private static final Set<String> AMBIGUOUS_QUERY_KEYS = Set.of("key", "code");
    private static final Set<String> BENIGN_QUERY_VALUES = Set.of(
            "ok", "success", "successful", "error", "failed", "failure", "invalid",
            "expired", "notfound", "not_found", "required", "forbidden", "unauthorized",
            "true", "false", "none", "null", "n/a",
            "architecture", "overview", "reference", "guide", "tutorial", "search",
            "filter", "sort", "category", "default", "latest", "docs", "documentation",
            "example", "sample", "demo", "all");
    private static final Set<String> AMBIGUOUS_REFERENCE_KEYS = Set.of("key", "token", "code", "id");
    private static final Pattern REFERENCE_PREFIX = Pattern.compile(
            "(?iu)(?:^|[^\\p{L}\\p{N}_])(?:order|invoice|ticket|reference|ref|case|request|"
                    + "tracking|receipt|claim|booking|reservation|contract|sku|serial|batch|"
                    + "item|product|part|model|заказ\\p{L}*|сч[её]т\\p{L}*|обращени\\p{L}*|"
                    + "заявк\\p{L}*|накладн\\p{L}*|договор\\p{L}*|тикет\\p{L}*)"
                    + "(?:\\s+(?:number|no\\.?|id|номер|№))?\\s+$");
    /**
     * Auth-adjacent labels that must not exempt a {@code token} assignment as a reference,
     * even when the value is numeric or otherwise reference-shaped.
     */
    private static final Pattern AUTH_ADJACENT_TOKEN_PREFIX = Pattern.compile(
            "(?iu)(?:^|[^\\p{L}\\p{N}_])(?:request|ticket|booking|запрос\\p{L}*|"
                    + "тикет\\p{L}*|бронир\\p{L}*)"
                    + "(?:\\s+(?:number|no\\.?|id|номер|№))?\\s+$");
    /** Numeric, date-shaped or prefixed order/ticket reference identifiers. */
    private static final Pattern REFERENCE_SHAPED_VALUE = Pattern.compile(
            "^(?:#?(?:\\d[\\d/_-]{0,40}|[A-Z]{1,8}[-_/]?\\d[\\d/_-]{0,40})|"
                    + "#?[A-Z]{1,8}[-_/]\\d[\\d/_-]{0,40})$");
    /** Asset/date/version file lookalikes that are not standalone secret tokens. */
    private static final Pattern ASSET_FILE_AT_TOKEN = Pattern.compile(
            "(?i)@(?:\\d+x|\\d{4}-\\d{2}-\\d{2}|v?\\d+(?:\\.\\d+)+)"
                    + "(?:[.-][A-Za-z0-9]+)*\\.(?:png|jpg|jpeg|gif|webp|avif|svg|ico|bmp|"
                    + "tif|tiff|pdf|html|htm|css|js|json|xml|txt|csv|zip|gz|tar|tgz|bz2|xz|"
                    + "7z|rar|mp3|mp4|webm|woff|woff2|ttf|eot)(?:[.,;:!?]*)$");
    private static final Pattern REFUND_CONTEXT = Pattern.compile(
            "(?iu)(?<!\\p{L})(?:refund(?:ed|s)?|chargeback|reversal|reversed|credited|"
                    + "credit\\s+(?:note|memo))(?![\\p{L}])");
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
    private static final Pattern PHRASE_MARKER =
            Pattern.compile("(?iu)(?<=\\s)(?:is|was)(?=\\s)");
    private static final Pattern BEARER_VALUE =
            Pattern.compile("(?iu)^(?:bearer|basic|token)\\s+(.*)$", Pattern.DOTALL);
    private static final Pattern CODE_NON_SECRET_PREFIX = Pattern.compile(
            "(?iu)(?:postal|zip|area|post|promo|coupon|error|status|product|country|currency|"
                    + "color|colour|sort|discount|response|http|exit|branch|region|language|locale)\\s+$");
    private static final Pattern CODE_KEY = Pattern.compile(
            "(?iu)(?:^|[^\\p{L}\\p{N}])(?:code|otp|passcode)(?:$|[^\\p{L}\\p{N}])");
    private static final Pattern PIN_KEY = Pattern.compile(
            "(?iu)(?:^|[^\\p{L}\\p{N}])(?:pin|пин)(?:$|[^\\p{L}\\p{N}])");
    private static final Pattern NON_SECRET_KEY_NAME = Pattern.compile(
            "(?iu)(?:^|[^\\p{L}\\p{N}])(?:cache|sort|public|foreign|primary|partition|routing|"
                    + "group|map|lookup)[ _-]?key(?:$|[^\\p{L}\\p{N}])");
    private static final Pattern NON_SECRET_KEY_CONTEXT = Pattern.compile(
            "(?iu)(?:config|configuration|settings?|property|field|column|parameter|param|"
                    + "schema|mapping|variable|header)\\s+$");
    private static final Pattern EXPLICIT_MULTIWORD_KEY = Pattern.compile(
            "(?iu)[\"']?(?:api|auth|access|refresh|session|client|pairing|verification|sms|"
                    + "secret|private|signing|deploy|device|webhook)[ _-]?"
                    + "(?:key|token|secret|code)[\"']?");
    private static final Pattern RUSSIAN_PASSWORD_PHRASE = Pattern.compile(
            "(?iu)^(?:мой\\s+)?пароль\\s+от\\s+"
                    + "(?:аккаунта|почты|сайта|сервиса|кабинета)\\s*[:\\-–—]?\\s*");
    private static final Pattern SECRET_SQL_COLUMN = Pattern.compile(
            "(?iu)^(?:[\\p{L}\\p{N}]+[_-])*(?:password|passwd|pasword|pwd|passphrase|pass|pw|"
                    + "pin|secret|secret[_-]?value|token|key|sid|sess[_-]?id|session[_-]?id|"
                    + "auth|credentials?|password[_-]?hash)$");
    private static final Pattern SQL_VALUES = Pattern.compile("(?iu)\\bVALUES\\s*\\(");

    private PiiValidator() {
    }

    public static boolean isValid(PiiEntity entity, String value, String text, int start, int end) {
        return isValid(entity, value, text, start, end, PiiValidationOptions.DEFAULTS);
    }

    static boolean isValid(PiiEntity entity, String value, String text, int start, int end,
                           PiiValidationOptions options) {
        if (PiiBenignSpans.isProtectedForWeakEntity(entity, text, start, end,
                options.dateLikePhoneMasking())) {
            return false;
        }
        return switch (entity) {
            case EMAIL -> isEmail(value);
            case CREDIT_CARD -> isCreditCard(value, text, start);
            case IBAN -> isIban(value);
            case IP_ADDRESS -> isIpAddress(value, text, start, end);
            case PHONE -> isPhone(value, text);
            case SSN -> hasSsnContext(text, start, end);
            case DATE_OF_BIRTH -> hasBirthContext(text, start);
            case PASSPORT -> hasPassportContext(text, start, end);
            case API_KEY -> isApiKey(value);
            case SECRET_ASSIGNMENT -> isValidSecretAssignment(value, text, start, options);
            default -> true;
        };
    }

    /**
     * Rejects asset/version tokens that superficially match an e-mail address inside URLs or
     * file names (for example {@code logo@2x.png}, {@code report@2024-03-15.pdf} and
     * {@code app-release@v1.2.3.tar.gz}) while keeping normal and URL-userinfo e-mail addresses.
     */
    private static boolean isEmail(String value) {
        int at = value.indexOf('@');
        if (at <= 0 || at != value.lastIndexOf('@')) {
            return false;
        }
        String local = value.substring(0, at);
        String domain = value.substring(at + 1);
        if (local.startsWith(".") || local.endsWith(".") || local.contains("..")
                || domain.startsWith(".") || domain.endsWith(".") || domain.contains("..")) {
            return false;
        }
        String[] labels = domain.split("\\.");
        if (labels.length < 2) {
            return false;
        }
        String tld = labels[labels.length - 1].toLowerCase(Locale.ROOT);
        if (tld.length() < 2 || !tld.chars().allMatch(Character::isLetter)
                || NON_TLD_FILE_EXTENSIONS.contains(tld)) {
            return false;
        }
        for (String label : labels) {
            if (label.isEmpty() || label.startsWith("-") || label.endsWith("-")) {
                return false;
            }
        }
        // Numeric and short version-like domain labels are valid in real e-mail domains
        // (alice@163.com, user@vip.163.com, user@v2.example.com, user@2x.io). Asset/file
        // lookalikes such as logo@2x.png, report@2024-03-15.pdf and app-release@v1.2.3.tar.gz
        // are rejected above by their non-TLD file extension.
        return true;
    }

    /**
     * Rejects lowercase hyphenated URL slugs that match the broad {@code sk-}/{@code xapp-}
     * API-key shapes while preserving credential-shaped tokens (including all-lowercase keys
     * without slug separators).
     */
    private static boolean isApiKey(String value) {
        if (value.startsWith("sk-")) {
            String rest = value.substring(3);
            if (rest.startsWith("proj-") || rest.startsWith("live-") || rest.startsWith("test-")) {
                rest = rest.substring(5);
            }
            int hyphens = 0;
            boolean hasLetter = false;
            boolean hasDigit = false;
            boolean slugLike = true;
            for (int i = 0; i < rest.length(); i++) {
                char c = rest.charAt(i);
                if (c == '-') {
                    hyphens++;
                } else if (c >= 'a' && c <= 'z') {
                    hasLetter = true;
                } else if (c >= '0' && c <= '9') {
                    hasDigit = true;
                } else {
                    slugLike = false;
                    break;
                }
            }
            if (slugLike && hasLetter && hyphens >= 2 && (!hasDigit || hyphens >= 3)) {
                return false;
            }
        }
        if (value.startsWith("xapp-")) {
            String rest = value.substring(5);
            boolean lowercaseSlug = !rest.isEmpty() && rest.chars().allMatch(
                    c -> (c >= 'a' && c <= 'z') || c == '-');
            if (lowercaseSlug) {
                return false;
            }
        }
        return true;
    }

    private static boolean isCreditCard(String value, String text, int start) {
        if (hasIbanPrefix(text, start)) {
            return false;
        }
        String trimmed = value.trim();
        if (CARD_ENDING.matcher(trimmed).matches()) {
            // "refund issued to card ending 4421" is an accounting reference, not a credential.
            int from = Math.max(0, start - 48);
            return !REFUND_CONTEXT.matcher(text.substring(from, start)).find();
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

    private static boolean isIpAddress(String value, String text, int start, int end) {
        int from = Math.max(0, start - 48);
        String before = text.substring(from, start);
        if (VERSION_CONTEXT.matcher(before).find()
                || PiiBenignSpans.isInsideVersion(text, start, end)) {
            return false;
        }
        if (value.indexOf(':') >= 0) {
            // IPv6 still needs a network/IP context anchor.
            return hasIpContext(text, start, end);
        }
        // Four-part dotted versions with all single-digit components are versions, not IPs.
        String[] parts = value.split("\\.");
        boolean allSingleDigit = parts.length == 4;
        for (String part : parts) {
            if (part.length() != 1) {
                allSingleDigit = false;
                break;
            }
        }
        if (allSingleDigit && PiiBenignSpans.hasVersionContext(text, start)) {
            return false;
        }
        if (allSingleDigit && VERSION_CONTEXT.matcher(before).find()) {
            return false;
        }
        if (looksLikeVersionNumber(value)
                && hasIpVersionOrIdentifierCue(text, start, end)) {
            return false;
        }
        if (looksLikeVersionNumber(value) && !hasStrongIpContext(text, start, end)) {
            return false;
        }
        return hasIpContext(text, start, end);
    }

    private static boolean hasIpVersionOrIdentifierCue(String text, int start, int end) {
        int from = Math.max(0, start - 64);
        int to = Math.min(text.length(), end + 40);
        String window = text.substring(from, Math.min(start, to))
                + " " + text.substring(Math.min(end, to), to);
        return IP_VERSION_OR_IDENTIFIER_CUE.matcher(window).find();
    }

    /**
     * Returns {@code true} for a four-part dotted number whose shape is typical of a software
     * version rather than an IP address: all octets are small, at least one octet is zero or all
     * octets are single-digit, it is not an all-equal literal like {@code 8.8.8.8}, and it is not
     * in a private/loopback/link-local/reserved IPv4 range. Such tokens are only masked as IP
     * addresses when an unambiguous network anchor is present.
     */
    private static boolean looksLikeVersionNumber(String value) {
        String[] parts = value.split("\\.");
        if (parts.length != 4) {
            return false;
        }
        int[] octets = new int[4];
        for (int i = 0; i < 4; i++) {
            try {
                octets[i] = Integer.parseInt(parts[i]);
            } catch (NumberFormatException ex) {
                return false;
            }
            if (octets[i] > 31) {
                return false;
            }
        }
        if (octets[0] == octets[1] && octets[1] == octets[2] && octets[2] == octets[3]) {
            return false;
        }
        int first = octets[0];
        if (first == 10 || first == 127 || first == 0 || first >= 224
                || (first == 169 && octets[1] == 254)
                || (first == 172 && octets[1] >= 16 && octets[1] <= 31)
                || (first == 192 && octets[1] == 168)
                || (first == 100 && octets[1] >= 64 && octets[1] <= 127)) {
            return false;
        }
        boolean hasZero = octets[0] == 0 || octets[1] == 0 || octets[2] == 0 || octets[3] == 0;
        int max = Math.max(Math.max(octets[0], octets[1]), Math.max(octets[2], octets[3]));
        return hasZero || max <= 9;
    }

    private static boolean hasStrongIpContext(String text, int start, int end) {
        int from = Math.max(0, start - 48);
        int to = Math.min(text.length(), end + 32);
        String window = text.substring(from, Math.min(start, to))
                + " " + text.substring(Math.min(end, to), to);
        return STRONG_IP_CONTEXT.matcher(window).find();
    }

    private static boolean hasIpContext(String text, int start, int end) {
        int from = Math.max(0, start - 48);
        int to = Math.min(text.length(), end + 32);
        String window = text.substring(from, Math.min(start, to))
                + " " + text.substring(Math.min(end, to), to);
        return IP_CONTEXT.matcher(window).find();
    }

    private static boolean hasSsnContext(String text, int start, int end) {
        int from = Math.max(0, start - 48);
        int to = Math.min(text.length(), end + 16);
        String window = text.substring(from, Math.min(start, to))
                + " " + text.substring(Math.min(end, to), to);
        return SSN_CONTEXT.matcher(window).find();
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
        if (isSqlInsert(matched)) {
            int[] range = sqlValueRange(matched);
            return range == null ? -1 : range[0];
        }
        int markerStart = -1;
        int markerEnd = -1;
        java.util.regex.Matcher marker = PHRASE_MARKER.matcher(matched);
        if (marker.find()) {
            markerStart = marker.start();
            markerEnd = marker.end();
        }
        int separator = findExplicitSeparator(matched, markerStart);
        int offset;
        if (separator >= 0) {
            offset = skipWhitespace(matched, separator + 1);
        } else if (markerStart >= 0) {
            offset = skipWhitespace(matched, markerEnd);
        } else {
            // Free-text form such as "password VALUE", "Password - VALUE",
            // "пароль временный VALUE" or "пароль от аккаунта VALUE".
            java.util.regex.Matcher ru = RUSSIAN_PASSWORD_PHRASE.matcher(matched);
            if (ru.lookingAt()) {
                offset = ru.end();
            } else {
                offset = 0;
                if (offset < matched.length()
                        && (matched.charAt(offset) == '"' || matched.charAt(offset) == '\'')) {
                    offset++;
                }
                while (offset < matched.length()) {
                    char c = matched.charAt(offset);
                    if (Character.isWhitespace(c) || c == ':') {
                        break;
                    }
                    offset++;
                }
                offset = skipWhitespace(matched, offset);
                if (offset < matched.length()
                        && (matched.charAt(offset) == '-' || matched.charAt(offset) == '–'
                        || matched.charAt(offset) == '—')) {
                    offset = skipWhitespace(matched, offset + 1);
                }
            }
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

    private static int findExplicitSeparator(String matched, int markerStart) {
        boolean quotedKey = matched.startsWith("\"") || matched.startsWith("'");
        for (int i = 0; i < matched.length(); i++) {
            char c = matched.charAt(i);
            if (c != ':' && c != '=') {
                continue;
            }
            if (markerStart >= 0 && i >= markerStart) {
                return -1;
            }
            String before = matched.substring(0, i).trim();
            if (!quotedKey) {
                if (before.indexOf('"') >= 0 || before.indexOf('\'') >= 0) {
                    return -1;
                }
            }
            if (before.matches(".*\\s.*") && !EXPLICIT_MULTIWORD_KEY.matcher(before).matches()) {
                return -1;
            }
            return i;
        }
        return -1;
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
        return secretAssignmentValue(matched, PiiValidationOptions.DEFAULTS);
    }

    static String secretAssignmentValue(String matched, PiiValidationOptions options) {
        int start = secretAssignmentValueOffset(matched);
        int end = secretAssignmentValueEnd(matched, options);
        if (start <= 0 || end <= start || end > matched.length()) {
            return "";
        }
        return matched.substring(start, end);
    }

    private static boolean isValidSecretAssignment(String matched, String text, int matchStart,
                                                   PiiValidationOptions options) {
        String value = secretAssignmentValue(matched, options);
        if (value.isEmpty()) {
            if (matched.chars().anyMatch(Character::isWhitespace)) {
                return false;
            }
            return isStandaloneSecretToken(matched.trim(), text, matchStart,
                    matchStart + matched.length());
        }
        String trimmed = value.trim();
        String placeholderCandidate = trimmed;
        java.util.regex.Matcher bearer = BEARER_VALUE.matcher(trimmed);
        if (bearer.matches()) {
            placeholderCandidate = bearer.group(1).trim();
        }
        if (PLACEHOLDER_SECRET.matcher(placeholderCandidate).matches()
                || PLACEHOLDER_SECRET.matcher(stripTrailingPunctuation(placeholderCandidate))
                        .matches()) {
            return false;
        }
        int firstSpace = trimmed.indexOf(' ');
        if (firstSpace > 0
                && PLACEHOLDER_SECRET.matcher(trimmed.substring(0, firstSpace)).matches()) {
            return false;
        }
        if (isSqlInsert(matched)) {
            return true;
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
        boolean quoted = start > 0
                && (matched.charAt(start - 1) == '"' || matched.charAt(start - 1) == '\'');
        String keyPart = matched.substring(0, Math.max(0, start));
        if (NON_SECRET_KEY_NAME.matcher(keyPart).find()) {
            return false;
        }
        String normalizedKey = keyPart.replaceAll("^[\"']|[\\s:=]+$|[\"']$", "").trim();
        if (normalizedKey.equalsIgnoreCase("key") && isNonSecretKeyContext(text, matchStart)) {
            return false;
        }
        if (!hasExplicitSeparator) {
            if (options.russianCodeSecretContext() && isBareRussianCodePhrase(matched)) {
                return false;
            }
            if (CODE_KEY.matcher(keyPart).find()) {
                if (isExcludedCodeContext(text, matchStart)) {
                    return false;
                }
                if (isDigitsWithSpaces(trimmed)) {
                    int digits = digitCount(trimmed);
                    return digits >= 4 && digits <= 8;
                }
                return isSecretLikeToken(trimmed);
            }
            if (PIN_KEY.matcher(keyPart).find() && isDigitsWithSpaces(trimmed)) {
                int digits = digitCount(trimmed);
                return digits >= 4 && digits <= 8;
            }
            if (!quoted) {
                if (trimmed.length() < 6) {
                    return false;
                }
                if (!hasSecretSignal(trimmed, options.trailingDelimiterIsolation())) {
                    return false;
                }
            }
        }
        if (hasExplicitSeparator
                && (isBenignQueryValue(normalizedKey, text, matchStart, trimmed)
                || isReferenceKeyAssignment(normalizedKey, text, matchStart, trimmed))) {
            return false;
        }
        return true;
    }

    /**
     * A URL query parameter named {@code key} or {@code code} is benign only for the documented
     * non-credential status/search values (for example {@code ?key=architecture} or
     * {@code ?code=notfound}). Other lowercase values (for example {@code ?key=mysecretvalue}
     * or {@code ?code=authorizationcode}) are masked as secrets.
     */
    private static boolean isBenignQueryValue(String normalizedKey, String text, int matchStart,
                                              String value) {
        String key = normalizedKey.toLowerCase(Locale.ROOT);
        if (!AMBIGUOUS_QUERY_KEYS.contains(key)) {
            return false;
        }
        if (matchStart <= 0) {
            return false;
        }
        char previous = text.charAt(matchStart - 1);
        if (previous != '?' && previous != '&') {
            return false;
        }
        if (!PLAIN_LOWERCASE_WORD.matcher(value).matches()) {
            return false;
        }
        return BENIGN_QUERY_VALUES.contains(value.toLowerCase(Locale.ROOT));
    }

    /**
     * {@code Order key: 12345678}, {@code Invoice key: INV-2024-004512} or
     * {@code Order token: 48291034} label a reference field only when the value is
     * reference-shaped (numeric, date-shaped or a prefixed id). Auth-adjacent
     * {@code request}/{@code ticket}/{@code booking} labels never exempt a {@code token}
     * assignment; arbitrary secrets remain masked.
     */
    private static boolean isReferenceKeyAssignment(String normalizedKey, String text,
                                                     int matchStart, String value) {
        String key = normalizedKey.toLowerCase(Locale.ROOT);
        if (!AMBIGUOUS_REFERENCE_KEYS.contains(key)) {
            return false;
        }
        String trimmed = value.trim();
        String firstToken = trimmed.isEmpty() ? "" : trimmed.split("\\s+", 2)[0];
        String candidate = stripTrailingPunctuation(firstToken);
        if (!REFERENCE_SHAPED_VALUE.matcher(candidate).matches()) {
            return false;
        }
        int from = Math.max(0, matchStart - 48);
        String prefixWindow = text.substring(from, matchStart);
        if ("token".equals(key)
                && AUTH_ADJACENT_TOKEN_PREFIX.matcher(prefixWindow).find()) {
            return false;
        }
        return REFERENCE_PREFIX.matcher(prefixWindow).find();
    }

    private static boolean isSqlInsert(String matched) {
        return matched.regionMatches(true, 0, "INSERT", 0, 6);
    }

    private static int[] sqlValueRange(String matched) {
        java.util.regex.Matcher valuesMatcher = SQL_VALUES.matcher(matched);
        if (!valuesMatcher.find()) {
            return null;
        }
        int colOpen = matched.indexOf('(');
        int colClose = colOpen < 0 ? -1 : matched.indexOf(')', colOpen + 1);
        int valOpen = valuesMatcher.end() - 1;
        int valClose = matched.lastIndexOf(')');
        if (colOpen < 0 || colClose < 0 || valOpen <= colClose || valClose <= valOpen) {
            return null;
        }
        String columnsPart = matched.substring(colOpen + 1, colClose);
        String valuesPart = matched.substring(valOpen + 1, valClose);
        int secretIndex = -1;
        String[] columns = columnsPart.split(",", -1);
        for (int i = 0; i < columns.length; i++) {
            String column = columns[i].trim().replace("\"", "").replace("`", "");
            if (SECRET_SQL_COLUMN.matcher(column).matches()) {
                secretIndex = i;
                break;
            }
        }
        if (secretIndex < 0) {
            return null;
        }
        java.util.List<int[]> tokens = new java.util.ArrayList<>();
        int tokenStart = 0;
        boolean inQuote = false;
        for (int i = 0; i < valuesPart.length(); i++) {
            char c = valuesPart.charAt(i);
            if (c == '\\' && inQuote && i + 1 < valuesPart.length()) {
                i++;
                continue;
            }
            if (c == '\'') {
                if (inQuote && i + 1 < valuesPart.length() && valuesPart.charAt(i + 1) == '\'') {
                    i++;
                    continue;
                }
                inQuote = !inQuote;
            } else if (c == ',' && !inQuote) {
                tokens.add(new int[]{tokenStart, i});
                tokenStart = i + 1;
            }
        }
        tokens.add(new int[]{tokenStart, valuesPart.length()});
        if (secretIndex >= tokens.size()) {
            return null;
        }
        int[] token = tokens.get(secretIndex);
        int start = token[0];
        int end = token[1];
        while (start < end && Character.isWhitespace(valuesPart.charAt(start))) {
            start++;
        }
        while (end > start && Character.isWhitespace(valuesPart.charAt(end - 1))) {
            end--;
        }
        if (start >= end) {
            return null;
        }
        int absStart = valOpen + 1 + start;
        int absEnd = valOpen + 1 + end;
        if (valuesPart.charAt(start) == '\'' && valuesPart.charAt(end - 1) == '\''
                && absEnd - absStart >= 2) {
            absStart++;
            absEnd--;
        }
        if (absEnd <= absStart) {
            return null;
        }
        return new int[]{absStart, absEnd};
    }

    private static String stripTrailingPunctuation(String value) {
        int end = value.length();
        while (end > 0 && ".?!,;:".indexOf(value.charAt(end - 1)) >= 0) {
            end--;
        }
        return value.substring(0, end);
    }

    private static boolean isNonSecretKeyContext(String text, int matchStart) {
        if (text == null || matchStart <= 0) {
            return false;
        }
        int from = Math.max(0, matchStart - 32);
        return NON_SECRET_KEY_CONTEXT.matcher(text.substring(from, matchStart)).find();
    }

    private static int trimTrailingDelimiterMarkers(String value, int end) {
        int current = end;
        while (current > 0) {
            int candidateEnd = current;
            while (candidateEnd > 0 && Character.isWhitespace(value.charAt(candidateEnd - 1))) {
                candidateEnd--;
            }
            if (candidateEnd == 0 || value.charAt(candidateEnd - 1) != '>') {
                break;
            }
            int open = value.lastIndexOf('<', candidateEnd - 2);
            if (open < 0) {
                break;
            }
            String inner = value.substring(open + 1, candidateEnd - 1);
            if (inner.length() < 3 || inner.length() > 64
                    || !inner.startsWith("|") || !inner.endsWith("|")
                    || inner.indexOf('<') >= 0 || inner.indexOf('>') >= 0
                    || inner.chars().anyMatch(Character::isWhitespace)) {
                break;
            }
            current = open;
        }
        return current;
    }

    private static boolean hasSecretSignal(String value) {
        return hasSecretSignal(value, true);
    }

    private static boolean hasSecretSignal(String value, boolean trailingDelimiterIsolation) {
        int end = trailingDelimiterIsolation
                ? trimTrailingDelimiterMarkers(value, value.length())
                : value.length();
        while (end > 0 && ".?!,;:".indexOf(value.charAt(end - 1)) >= 0) {
            end--;
        }
        for (int i = 0; i < end; i++) {
            char c = value.charAt(i);
            if (Character.isDigit(c) || !Character.isLetterOrDigit(c)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isStandaloneSecretToken(String token, String text, int start, int end) {
        if (token.isEmpty() || PLACEHOLDER_SECRET.matcher(token).matches()) {
            return false;
        }
        if (isAssetOrFileContext(text, start, end)) {
            return false;
        }
        if (STANDALONE_PASSWORD_TOKEN.matcher(token).matches()) {
            return true;
        }
        if (token.length() < 6 || token.length() > 200) {
            return false;
        }
        boolean hasLetter = false;
        boolean hasDigitOrSymbol = false;
        for (int i = 0; i < token.length(); i++) {
            char c = token.charAt(i);
            if (Character.isLetter(c)) {
                hasLetter = true;
            } else if (Character.isDigit(c) || !Character.isLetterOrDigit(c)) {
                hasDigitOrSymbol = true;
            }
        }
        return hasLetter && hasDigitOrSymbol;
    }

    /**
     * Returns {@code true} only for tokens that are part of an actual asset/date/version file
     * name (for example {@code report@2024-03-15.pdf} or
     * {@code app-release@v1.2.3.tar.gz}); password-shaped {@code word@digits} tokens such as
     * {@code Secret@1234} remain secrets.
     */
    private static boolean isAssetOrFileContext(String text, int start, int end) {
        if (text == null || start < 0 || end > text.length() || start >= end) {
            return false;
        }
        int tokenStart = start;
        while (tokenStart > 0 && !Character.isWhitespace(text.charAt(tokenStart - 1))
                && "<>\"'`()[]{}".indexOf(text.charAt(tokenStart - 1)) < 0) {
            tokenStart--;
        }
        int tokenEnd = end;
        while (tokenEnd < text.length() && !Character.isWhitespace(text.charAt(tokenEnd))
                && "<>\"'`()[]{}".indexOf(text.charAt(tokenEnd)) < 0) {
            tokenEnd++;
        }
        String surrounding = text.substring(tokenStart, tokenEnd);
        if (isEmail(surrounding)) {
            return false;
        }
        return ASSET_FILE_AT_TOKEN.matcher(surrounding).find();
    }

    private static boolean isExcludedCodeContext(String text, int matchStart) {
        if (text == null || matchStart <= 0) {
            return false;
        }
        int from = Math.max(0, matchStart - 32);
        return CODE_NON_SECRET_PREFIX.matcher(text.substring(from, matchStart)).find();
    }

    private static boolean isDigitsWithSpaces(String value) {
        boolean sawDigit = false;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (Character.isDigit(c)) {
                sawDigit = true;
            } else if (c != ' ' && c != '\t') {
                return false;
            }
        }
        return sawDigit;
    }

    private static int digitCount(String value) {
        int count = 0;
        for (int i = 0; i < value.length(); i++) {
            if (Character.isDigit(value.charAt(i))) {
                count++;
            }
        }
        return count;
    }

    private static boolean isSecretLikeToken(String value) {
        if (value.length() < 6 || value.length() > 200) {
            return false;
        }
        boolean hasLetter = false;
        boolean hasDigit = false;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (Character.isLetter(c)) {
                hasLetter = true;
            } else if (Character.isDigit(c)) {
                hasDigit = true;
            }
        }
        return hasLetter && hasDigit;
    }

    /**
     * Returns the exclusive end offset of the secret assignment value, excluding a closing
     * quote when the value is quoted.
     */
    static int secretAssignmentValueEnd(String matched) {
        return secretAssignmentValueEnd(matched, PiiValidationOptions.DEFAULTS);
    }

    static int secretAssignmentValueEnd(String matched, PiiValidationOptions options) {
        if (isSqlInsert(matched)) {
            int[] range = sqlValueRange(matched);
            return range == null ? -1 : range[1];
        }
        int start = secretAssignmentValueOffset(matched);
        if (start < 1 || start >= matched.length()) {
            return -1;
        }
        int end = options.trailingDelimiterIsolation()
                ? trimTrailingDelimiterMarkers(matched, matched.length())
                : matched.length();
        char quote = matched.charAt(start - 1);
        if ((quote == '"' || quote == '\'')
                && end > start && matched.charAt(end - 1) == quote) {
            return end - 1;
        }
        return end > start ? end : -1;
    }

    private static boolean isBareRussianCodePhrase(String matched) {
        String lower = matched.toLowerCase(Locale.ROOT);
        if (!lower.startsWith("код")) {
            return false;
        }
        if (lower.length() > 3 && Character.isLetterOrDigit(lower.charAt(3))) {
            return false;
        }
        String rest = lower.substring(3).stripLeading();
        return !(rest.startsWith("доступа") || rest.startsWith("подтверждения"));
    }

    private static boolean hasBirthContext(String text, int start) {
        int from = Math.max(0, start - 40);
        return BIRTH_CONTEXT.matcher(text.substring(from, start)).find();
    }

    private static boolean hasPassportContext(String text, int start, int end) {
        int from = Math.max(0, start - 80);
        int to = Math.min(text.length(), end + 48);
        String window = text.substring(from, Math.min(start, to))
                + " " + text.substring(Math.min(end, to), to);
        return PASSPORT_CONTEXT.matcher(window).find();
    }
}
