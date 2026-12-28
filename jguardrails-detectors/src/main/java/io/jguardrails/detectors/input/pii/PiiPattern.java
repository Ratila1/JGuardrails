package io.jguardrails.detectors.input.pii;

import io.jguardrails.detectors.config.PatternLoader;

import java.util.Map;
import java.util.regex.Pattern;

/**
 * Compiled regex patterns for each supported {@link PiiEntity} type.
 *
 * <p>Patterns are loaded at class initialisation time from the bundled classpath resource
 * {@link PatternLoader#PII_RESOURCE} ({@code pii-patterns.yml}).</p>
 *
 * <h2>Design notes — why PII patterns do NOT use {@link io.jguardrails.normalize.TextNormalizer}</h2>
 *
 * <p>{@link io.jguardrails.normalize.DefaultTextNormalizer} is intentionally <em>not</em> applied
 * before PII detection. Here is why:</p>
 * <ul>
 *   <li><strong>Symbol destruction</strong>: the normalizer maps {@code @→a} and {@code $→s}.
 *       Email patterns depend on the literal {@code @} character; normalizing before detection
 *       would break email matching entirely.</li>
 *   <li><strong>Length / offset drift</strong>: leet-folding and whitespace collapse change the
 *       length of the string. The masker replaces matched spans in the <em>original</em> text
 *       using {@link java.util.regex.Matcher#appendReplacement}. If detection ran on a normalized
 *       copy, the match offsets would not correspond to the original positions, making correct
 *       replacement impossible without expensive index remapping.</li>
 *   <li><strong>Format destruction</strong>: phone and credit-card patterns rely on specific
 *       separator characters ({@code +-.()} and {@code -}) and digit groupings that normalization
 *       collapses or alters.</li>
 *   <li><strong>Predictability</strong>: PII masking is a high-stakes operation — false negatives
 *       (missed PII) and false positives (incorrectly masked text) both have real consequences.
 *       Keeping detection on the original, unmodified text maximises pattern precision and
 *       makes behaviour easy to reason about and audit.</li>
 * </ul>
 *
 * <p>If future requirements demand catching leet-obfuscated PII (e.g., {@code j0hn@example.com}),
 * the recommended approach is a second detection pass on the normalised text with offset remapping,
 * implemented as a separate, opt-in component rather than changing the default pipeline.</p>
 *
 * <h2>Pattern ordering</h2>
 * <p>See {@link PiiEntity} for the rationale behind entity processing order.</p>
 */
public final class PiiPattern {

    private PiiPattern() {}

    // ── Patterns loaded from YAML ─────────────────────────────────────────────

    private static final Map<String, Pattern> YAML =
            PatternLoader.loadPiiPatterns(PatternLoader.PII_RESOURCE);

    // ── Per-entity constants (backward-compatible public API) ─────────────────

    /** Email address pattern. */
    public static final Pattern EMAIL         = YAML.get("EMAIL");

    /**
     * Credit card number pattern (Visa, MasterCard, Amex, Discover, JCB, Mir — with optional
     * spaces/dashes). Structural Luhn validation is applied by {@link PiiValidator}.
     */
    public static final Pattern CREDIT_CARD   = YAML.get("CREDIT_CARD");

    /** IBAN — compact and space-formatted; mod-97 validated by {@link PiiValidator}. */
    public static final Pattern IBAN          = YAML.get("IBAN");

    /**
     * US Social Security Number (XXX-XX-XXXX or XXX XX XXXX), plus contextual
     * national insurance/tax identifiers (SNILS and Ukrainian social-insurance numbers).
     * US invalid groups 000, 666, 9xx (ITIN), and all-zero components are excluded.
     */
    public static final Pattern SSN           = YAML.get("SSN");

    /** IPv4 (strict per-octet 0–255) and IPv6 (full and compressed forms). */
    public static final Pattern IP_ADDRESS    = YAML.get("IP_ADDRESS");

    /**
     * Phone numbers — international, separated and labeled formats, 7–15 digits,
     * including Russian 8-prefix and Ukrainian local grouped formats. Bare 8–10 digit
     * identifiers are not treated as phones.
     */
    public static final Pattern PHONE         = YAML.get("PHONE");

    /** Passport numbers — common cross-country format (1–2 letters + 6–9 digits),
     *  Russian internal passport (4+6 digits with optional spaces/dashes) and
     *  2+7 digit numeric formats (all subject to context validation). */
    public static final Pattern PASSPORT      = YAML.get("PASSPORT");

    /** Date of birth in numeric formats (DD.MM.YYYY, MM/DD/YYYY, YYYY-MM-DD) and
     *  English textual month formats (D Month YYYY, Month D, YYYY), with birth context. */
    public static final Pattern DATE_OF_BIRTH = YAML.get("DATE_OF_BIRTH");

    /** API keys and cloud/provider tokens. */
    public static final Pattern API_KEY       = YAML.get("API_KEY");

    /** JSON Web Tokens. */
    public static final Pattern JWT           = YAML.get("JWT");

    /** PEM private key blocks. */
    public static final Pattern PRIVATE_KEY   = YAML.get("PRIVATE_KEY");

    /** Secret assignments ({@code password: value}, {@code api_key=value}); maskers keep the key
     *  and separator and mask only the value. */
    public static final Pattern SECRET_ASSIGNMENT = YAML.get("SECRET_ASSIGNMENT");

    // ── Lookup map ────────────────────────────────────────────────────────────

    /** Lookup map from entity type to compiled pattern. */
    public static final Map<PiiEntity, Pattern> PATTERNS = Map.ofEntries(
        Map.entry(PiiEntity.EMAIL,         EMAIL),
        Map.entry(PiiEntity.PHONE,         PHONE),
        Map.entry(PiiEntity.CREDIT_CARD,   CREDIT_CARD),
        Map.entry(PiiEntity.SSN,           SSN),
        Map.entry(PiiEntity.PASSPORT,      PASSPORT),
        Map.entry(PiiEntity.IP_ADDRESS,    IP_ADDRESS),
        Map.entry(PiiEntity.IBAN,          IBAN),
        Map.entry(PiiEntity.DATE_OF_BIRTH, DATE_OF_BIRTH),
        Map.entry(PiiEntity.API_KEY,       API_KEY),
        Map.entry(PiiEntity.JWT,           JWT),
        Map.entry(PiiEntity.PRIVATE_KEY,   PRIVATE_KEY),
        Map.entry(PiiEntity.SECRET_ASSIGNMENT, SECRET_ASSIGNMENT)
    );

    /**
     * Returns the pattern for a given entity type.
     *
     * @param entity PII entity type
     * @return compiled pattern
     * @throws IllegalArgumentException if no pattern is registered for the given entity
     */
    public static Pattern forEntity(PiiEntity entity) {
        Pattern pattern = PATTERNS.get(entity);
        if (pattern == null) {
            throw new IllegalArgumentException("No pattern registered for PiiEntity: " + entity);
        }
        return pattern;
    }
}
