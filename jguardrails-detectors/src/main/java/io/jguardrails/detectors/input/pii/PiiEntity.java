package io.jguardrails.detectors.input.pii;

/**
 * Types of Personally Identifiable Information (PII) that JGuardrails can detect and mask.
 *
 * <p><strong>Ordinal order matters.</strong> {@link io.jguardrails.detectors.input.pii.PiiMasker}
 * iterates entities in ordinal (declaration) order via {@link java.util.EnumSet}. Entities that
 * might overlap with later ones must be declared first so they consume the text before the
 * broader pattern can cause a false positive. Current ordering rationale:</p>
 * <ol>
 *   <li>{@link #EMAIL} — anchored to {@code @}, no conflict with other types.</li>
 *   <li>{@link #CREDIT_CARD} — starts with a known BIN prefix; must precede PHONE.</li>
 *   <li>{@link #IBAN} — {@code CC\d\d …} prefix; must precede PHONE.</li>
 *   <li>{@link #SSN} — 3-2-4 digit format is a proper subset of phone patterns.</li>
 *   <li>{@link #IP_ADDRESS} — IP octets separated by dots can partially match PHONE when
 *       a segment follows a separator that is not a digit or letter.</li>
 *   <li>{@link #PHONE} — numeric pattern; must come after more specific types.</li>
 *   <li>{@link #PASSPORT} — alphanumeric; unlikely to conflict with remaining types.</li>
 *   <li>{@link #DATE_OF_BIRTH} — dates can share digit groups with passports.</li>
 *   <li>{@link #API_KEY}, {@link #JWT}, {@link #PRIVATE_KEY}, {@link #SECRET_ASSIGNMENT} —
 *       secrets and credentials, checked after classic PII so structured identifiers keep their
 *       original entity label. {@code SECRET_ASSIGNMENT} masks only the value.</li>
 * </ol>
 *
 * <p>Each entity also carries a {@link PiiConfidence} class: {@code STRONG} entities are masked
 * wherever they occur, while {@code WEAK} entities require a context or anchor and are skipped
 * inside protected benign spans. See {@link PiiValidator} for the protection rules.</p>
 */
public enum PiiEntity {
    /** Email addresses (e.g., {@code user@example.com}). */
    EMAIL(PiiConfidence.STRONG),
    /** Credit card numbers (Visa, MasterCard, Amex, Discover, JCB, Mir) and contextual partial
     *  cards ("card ending XXXX"). Must precede {@link #PHONE}. */
    CREDIT_CARD(PiiConfidence.STRONG),
    /** International Bank Account Numbers — must precede {@link #PHONE} to avoid partial matches. */
    IBAN(PiiConfidence.STRONG),
    /** US Social Security Numbers — must precede {@link #PHONE} (SSN 3-2-4 format is a subset
     *  of phone patterns). */
    SSN(PiiConfidence.WEAK),
    /** IPv4 and IPv6 addresses — must precede {@link #PHONE}: IP octets separated by dots
     *  can match as phone numbers when they follow a non-alphanumeric separator. */
    IP_ADDRESS(PiiConfidence.WEAK),
    /** Phone numbers in international, separated and labeled formats. */
    PHONE(PiiConfidence.WEAK),
    /** Passport numbers (RU, US, EU formats). */
    PASSPORT(PiiConfidence.WEAK),
    /** Dates of birth in common formats, detected when birth context is present. */
    DATE_OF_BIRTH(PiiConfidence.WEAK),
    /** API keys and cloud/provider tokens (OpenAI, GitHub, AWS, Slack). */
    API_KEY(PiiConfidence.STRONG),
    /** JSON Web Tokens (three base64url segments). */
    JWT(PiiConfidence.STRONG),
    /** PEM private key blocks. */
    PRIVATE_KEY(PiiConfidence.STRONG),
    /** Secret assignments such as {@code password: value} or {@code api_key=value}; only the
     *  value is masked. */
    SECRET_ASSIGNMENT(PiiConfidence.STRONG);

    private final PiiConfidence confidence;

    PiiEntity(PiiConfidence confidence) {
        this.confidence = confidence;
    }

    /**
     * Returns the confidence class of this entity.
     *
     * @return {@link PiiConfidence#STRONG} for intrinsically validated/credential entities,
     *         {@link PiiConfidence#WEAK} for context-dependent numeric or document formats
     */
    public PiiConfidence confidence() {
        return confidence;
    }

    /** @return {@code true} when this entity is strong and needs no context */
    public boolean isStrong() {
        return confidence == PiiConfidence.STRONG;
    }

    /** @return {@code true} when this entity is weak and needs context/anchor */
    public boolean isWeak() {
        return confidence == PiiConfidence.WEAK;
    }

    /** @return {@code true} when this entity requires a confirming context or anchor */
    public boolean requiresContext() {
        return isWeak();
    }

    /**
     * Returns {@code true} for secret/credential entities ({@link #API_KEY}, {@link #JWT},
     * {@link #PRIVATE_KEY}, {@link #SECRET_ASSIGNMENT}). Adapters never restore these
     * automatically, even when they appear in a configured allow-list.
     *
     * @return {@code true} for secret entities
     */
    public boolean isSecret() {
        return this == API_KEY || this == JWT || this == PRIVATE_KEY
                || this == SECRET_ASSIGNMENT;
    }
}
