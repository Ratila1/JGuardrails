package io.jguardrails.detectors.input.pii;

import io.jguardrails.core.InputRail;
import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Masks Personally Identifiable Information (PII) in user input before forwarding to the LLM.
 *
 * <p>Supports multiple {@link PiiEntity} types and configurable {@link PiiMaskingStrategy}:</p>
 * <ul>
 *   <li>{@link PiiMaskingStrategy#REDACT} — replaces with {@code [TYPE REDACTED]}</li>
 *   <li>{@link PiiMaskingStrategy#MASK_PARTIAL} — partially hides the value</li>
 *   <li>{@link PiiMaskingStrategy#HASH} — replaces with a keyed HMAC-SHA256 token
 *       {@code [TYPE:hmac-sha256:KEY_VERSION:64-HEX]}</li>
 * </ul>
 *
 * <h2>Hashing privacy</h2>
 * <p>The HASH strategy uses HMAC-SHA256 with a secret supplied through
 * {@link Builder#hmacSecret(String)}, {@link Builder#hmacSecret(byte[])},
 * {@link Builder#hmacSecretAlias(String)}, the {@code JGUARDRAILS_PII_HMAC_SECRET} environment
 * variable, or the {@code jguardrails.pii.hmac.secret} system property (in that order). When no
 * secret is configured, a random 32-byte key is generated per masker instance and a warning is
 * logged; tokens are then stable within that instance/process lifetime but cannot be correlated
 * across restarts. The full 256-bit digest is emitted together with the configured
 * {@link Builder#keyVersion(String)} so key rotation does not silently collide tokens.</p>
 *
 * <h2>Why PiiMasker does NOT use {@link io.jguardrails.normalize.TextNormalizer}</h2>
 *
 * <p>{@code PiiMasker} always operates on the <em>original, unmodified</em> input for both
 * detection and replacement. This is an intentional design decision — see
 * {@link io.jguardrails.detectors.input.pii.PiiPattern} for the full rationale.
 * In short:</p>
 * <ul>
 *   <li>The normalizer maps {@code @→a}, breaking email detection.</li>
 *   <li>Leet-folding and whitespace collapse alter string length, making span-level replacement
 *       on the original text impossible without complex index remapping.</li>
 *   <li>Phone and credit-card patterns rely on original separators ({@code +-. ()}) that
 *       normalization destroys.</li>
 * </ul>
 *
 * <h2>Confidence classes and benign spans</h2>
 * <p>{@link PiiEntity#confidence()} distinguishes strong entities (validated checksum or
 * credential shape, masked wherever they appear) from weak entities that require a context or
 * anchor. Weak matches are not reported inside protected benign spans (URLs/URIs, e-mail tokens,
 * versions, unlabeled dates and order/invoice/ticket references); inside URLs only userinfo
 * credentials and strong entities/tokens remain detectable. The pinned IP-in-URL behavior is
 * documented in {@link PiiValidator}.</p>
 *
 * <p>Example usage:</p>
 * <pre>{@code
 * PiiMasker masker = PiiMasker.builder()
 *     .entities(PiiEntity.EMAIL, PiiEntity.PHONE, PiiEntity.CREDIT_CARD, PiiEntity.IP_ADDRESS)
 *     .strategy(PiiMaskingStrategy.REDACT)
 *     .build();
 * }</pre>
 */
public class PiiMasker implements InputRail {

    private static final Logger log = LoggerFactory.getLogger(PiiMasker.class);
    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final String DEFAULT_SECRET_ENV = "JGUARDRAILS_PII_HMAC_SECRET";
    private static final String DEFAULT_SECRET_PROPERTY = "jguardrails.pii.hmac.secret";
    private static final int MIN_SECRET_BYTES = 16;

    private final String name;
    private final boolean enabled;
    private final int priority;
    private final Set<PiiEntity> entities;
    private final PiiMaskingStrategy strategy;
    private final byte[] hmacSecret;
    private final String hashKeyVersion;
    private final PiiValidationOptions validationOptions;

    private PiiMasker(Builder builder) {
        this.name = builder.name;
        this.enabled = builder.enabled;
        this.priority = builder.priority;
        this.entities = EnumSet.copyOf(builder.entities.isEmpty()
                ? EnumSet.allOf(PiiEntity.class) : builder.entities);
        this.strategy = builder.strategy;
        this.hashKeyVersion = builder.keyVersion == null || builder.keyVersion.isBlank()
                ? "v1" : builder.keyVersion.trim();
        this.validationOptions = new PiiValidationOptions(
                builder.dateLikePhoneMasking,
                builder.trailingDelimiterIsolation,
                builder.russianCodeSecretContext);
        if (builder.strategy == PiiMaskingStrategy.HASH) {
            this.hmacSecret = resolveSecret(builder);
        } else {
            this.hmacSecret = null;
        }
    }

    private static byte[] resolveSecret(Builder builder) {
        if (builder.hmacSecret != null) {
            if (builder.hmacSecret.length < MIN_SECRET_BYTES) {
                throw new IllegalArgumentException(
                        "HMAC secret must be at least " + MIN_SECRET_BYTES + " bytes");
            }
            return builder.hmacSecret.clone();
        }
        if (builder.hmacSecretAlias != null && !builder.hmacSecretAlias.isBlank()) {
            String alias = builder.hmacSecretAlias.trim();
            String value = System.getProperty(alias);
            if (value == null || value.isBlank()) {
                value = System.getenv(alias);
            }
            if (value == null || value.isBlank()) {
                throw new IllegalArgumentException(
                        "HMAC secret alias '" + alias + "' is not set in system properties or environment");
            }
            return validateSecret(value.getBytes(StandardCharsets.UTF_8), alias);
        }
        String configured = System.getProperty(DEFAULT_SECRET_PROPERTY);
        if (configured == null || configured.isBlank()) {
            configured = System.getenv(DEFAULT_SECRET_ENV);
        }
        if (configured != null && !configured.isBlank()) {
            return validateSecret(configured.getBytes(StandardCharsets.UTF_8), DEFAULT_SECRET_ENV);
        }
        byte[] ephemeral = new byte[32];
        new SecureRandom().nextBytes(ephemeral);
        log.warn("PII HASH strategy has no configured HMAC secret; using an ephemeral "
                + "per-instance key. Configure {} or an explicit builder.hmacSecret(...) "
                + "for stable tokens across restarts.", DEFAULT_SECRET_ENV);
        return ephemeral;
    }

    private static byte[] validateSecret(byte[] secret, String source) {
        if (secret.length < MIN_SECRET_BYTES) {
            throw new IllegalArgumentException(
                    "HMAC secret from " + source + " must be at least " + MIN_SECRET_BYTES + " bytes");
        }
        return secret;
    }

    @Override
    public String name() { return name; }

    @Override
    public int priority() { return priority; }

    @Override
    public boolean isEnabled() { return enabled; }

    @Override
    public String signalCategory() { return "pii"; }

    @Override
    public RailResult process(String input, RailContext context) {
        Objects.requireNonNull(input, "input must not be null");

        String currentText = input;
        List<Map<String, String>> maskedEntities = new ArrayList<>();
        Map<String, PiiEntity> sensitiveValues = new HashMap<>();

        for (PiiEntity entity : entities) {
            Pattern pattern = PiiPattern.forEntity(entity);
            Matcher matcher = pattern.matcher(currentText);
            StringBuffer sb = new StringBuffer();
            boolean found = false;

            while (matcher.find()) {
                String original = matcher.group();
                if (!PiiValidator.isValid(entity, original, currentText,
                        matcher.start(), matcher.end(), validationOptions)) {
                    continue;
                }
                found = true;
                rememberSensitiveValue(entity, original, sensitiveValues, validationOptions);
                String masked = maskMatchedValue(original, entity);
                matcher.appendReplacement(sb, Matcher.quoteReplacement(masked));

                Map<String, String> entityInfo = new HashMap<>();
                entityInfo.put("type", entity.name());
                entityInfo.put("masked", masked);
                maskedEntities.add(entityInfo);

                log.debug("Masked PII entity {} in input", entity);
            }

            if (found) {
                matcher.appendTail(sb);
                currentText = sb.toString();
            }
        }

        if (!sensitiveValues.isEmpty()) {
            List<String> values = new ArrayList<>(sensitiveValues.keySet());
            values.sort((a, b) -> Integer.compare(b.length(), a.length()));
            for (String value : values) {
                String secret = trimPropagationPunctuation(value);
                if (secret.length() < 4) {
                    continue;
                }
                PiiEntity entity = sensitiveValues.get(value);
                Pattern pattern = Pattern.compile(
                        "(?<![A-Za-z0-9_])" + Pattern.quote(secret) + "(?![A-Za-z0-9_])");
                Matcher matcher = pattern.matcher(currentText);
                StringBuffer sb = new StringBuffer();
                boolean found = false;
                while (matcher.find()) {
                    found = true;
                    String masked = maskValue(secret, entity);
                    matcher.appendReplacement(sb, Matcher.quoteReplacement(masked));
                    Map<String, String> entityInfo = new HashMap<>();
                    entityInfo.put("type", entity.name());
                    entityInfo.put("masked", masked);
                    maskedEntities.add(entityInfo);
                }
                if (found) {
                    matcher.appendTail(sb);
                    currentText = sb.toString();
                }
            }
        }

        if (maskedEntities.isEmpty()) {
            return RailResult.pass(input, name());
        }

        Map<String, Object> metadata = new HashMap<>();
        metadata.put("maskedEntities", maskedEntities);
        metadata.put("maskedCount", maskedEntities.size());
        // PII rails intentionally operate on the original text, not on detection views.
        metadata.put("view", "original");
        if (strategy == PiiMaskingStrategy.HASH) {
            metadata.put("hashAlgorithm", "hmac-sha256");
            metadata.put("hashKeyVersion", hashKeyVersion);
        }

        return RailResult.modify(
                currentText,
                name(),
                "Masked " + maskedEntities.size() + " PII entities",
                metadata
        );
    }

    private static void rememberSensitiveValue(PiiEntity entity, String original,
                                               Map<String, PiiEntity> sensitiveValues,
                                               PiiValidationOptions options) {
        String secret;
        if (entity == PiiEntity.SECRET_ASSIGNMENT) {
            secret = PiiValidator.secretAssignmentValue(original, options);
            if (secret == null || secret.isBlank()) {
                secret = original.trim();
            }
        } else if (entity == PiiEntity.API_KEY || entity == PiiEntity.JWT
                || entity == PiiEntity.PRIVATE_KEY) {
            secret = original;
        } else {
            return;
        }
        if (secret != null && !secret.isBlank()) {
            sensitiveValues.putIfAbsent(secret, entity);
        }
    }

    private static String trimPropagationPunctuation(String value) {
        String trimmed = value;
        while (!trimmed.isEmpty()) {
            char last = trimmed.charAt(trimmed.length() - 1);
            if (last == '.' || last == ',' || last == ';' || last == ':') {
                trimmed = trimmed.substring(0, trimmed.length() - 1);
            } else {
                break;
            }
        }
        return trimmed;
    }

    private String maskMatchedValue(String matched, PiiEntity entity) {
        if (entity == PiiEntity.PHONE) {
            int offset = PiiValidator.phoneNumberOffset(matched);
            if (offset > 0 && offset < matched.length()) {
                return matched.substring(0, offset) + maskValue(matched.substring(offset), entity);
            }
        } else if (entity == PiiEntity.SECRET_ASSIGNMENT) {
            int start = PiiValidator.secretAssignmentValueOffset(matched);
            int end = PiiValidator.secretAssignmentValueEnd(matched, validationOptions);
            if (start > 0 && end > start && end <= matched.length()) {
                return matched.substring(0, start)
                        + maskValue(matched.substring(start, end), entity)
                        + matched.substring(end);
            }
        }
        return maskValue(matched, entity);
    }

    private String maskValue(String value, PiiEntity entity) {
        return switch (strategy) {
            case REDACT -> "[" + entity.name() + " REDACTED]";
            case MASK_PARTIAL -> maskPartial(value, entity);
            case HASH -> hashValue(value, entity);
        };
    }

    private String maskPartial(String value, PiiEntity entity) {
        return switch (entity) {
            case EMAIL -> {
                int at = value.indexOf('@');
                if (at <= 0) yield "[EMAIL REDACTED]";
                String local = value.substring(0, at);
                String domain = value.substring(at + 1);
                int dot = domain.lastIndexOf('.');
                String maskedLocal = local.charAt(0) + "***";
                String maskedDomain = dot > 0
                        ? domain.charAt(0) + "***" + domain.substring(dot)
                        : "***";
                yield maskedLocal + "@" + maskedDomain;
            }
            case PHONE -> {
                String digits = value.replaceAll("[^0-9+]", "");
                if (digits.length() <= 4) yield "****";
                yield digits.substring(0, digits.startsWith("+") ? 3 : 1) +
                      "***" + digits.substring(digits.length() - 4);
            }
            case CREDIT_CARD -> {
                String digits = value.replaceAll("[^0-9]", "");
                if (digits.length() < 4) yield "****";
                String last4 = digits.substring(digits.length() - 4);
                // For contextual "card ending XXXX" matches, preserve the natural phrasing
                if (value.toLowerCase(Locale.ROOT).startsWith("card")) {
                    yield "card ending " + last4;
                }
                yield "****-****-****-" + last4;
            }
            case IP_ADDRESS -> {
                // Show only the first octet for IPv4 (e.g. 192.xxx.xxx.xxx)
                int dot = value.indexOf('.');
                yield dot > 0 ? value.substring(0, dot) + ".xxx.xxx.xxx" : "[IP_ADDRESS REDACTED]";
            }
            default -> "[" + entity.name() + " REDACTED]";
        };
    }

    private String hashValue(String value, PiiEntity entity) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(hmacSecret, HMAC_ALGORITHM));
            byte[] hash = mac.doFinal(value.getBytes(StandardCharsets.UTF_8));
            return "[" + entity.name() + ":hmac-sha256:" + hashKeyVersion + ":"
                    + HexFormat.of().formatHex(hash) + "]";
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC-SHA256 is unavailable", e);
        }
    }

    /** @return a new builder */
    public static Builder builder() {
        return new Builder();
    }

    /** Builder for {@link PiiMasker}. */
    public static final class Builder {
        private String name = "pii-masker";
        private boolean enabled = true;
        private int priority = 20;
        private final Set<PiiEntity> entities = EnumSet.noneOf(PiiEntity.class);
        private PiiMaskingStrategy strategy = PiiMaskingStrategy.REDACT;
        private byte[] hmacSecret;
        private String hmacSecretAlias;
        private String keyVersion = "v1";
        private boolean dateLikePhoneMasking = true;
        private boolean trailingDelimiterIsolation = true;
        private boolean russianCodeSecretContext = true;

        private Builder() {}

        public Builder name(String name) { this.name = name; return this; }
        public Builder enabled(boolean enabled) { this.enabled = enabled; return this; }
        public Builder priority(int priority) { this.priority = priority; return this; }
        public Builder strategy(PiiMaskingStrategy strategy) { this.strategy = strategy; return this; }

        /**
         * Controls the post-2.1.2 phone/date rule. When {@code true} (default), a phone number
         * that merely contains a date-like substring is still masked; {@code false} restores the
         * 2.1.2 overlap suppression for conflicting date spans.
         */
        public Builder dateLikePhoneMasking(boolean enabled) {
            this.dateLikePhoneMasking = enabled;
            return this;
        }

        /**
         * Controls the post-2.1.2 delimiter rule. When {@code true} (default), trailing
         * delimiters such as {@code <|im_end|>} are excluded from secret-assignment bounds;
         * {@code false} restores the 2.1.2 behavior.
         */
        public Builder trailingDelimiterIsolation(boolean enabled) {
            this.trailingDelimiterIsolation = enabled;
            return this;
        }

        /**
         * Controls the post-2.1.2 Russian {@code код} rule. When {@code true} (default), a bare
         * {@code код} must have explicit/secret context to be masked; {@code false} restores the
         * 2.1.2 free-text matching.
         */
        public Builder russianCodeSecretContext(boolean required) {
            this.russianCodeSecretContext = required;
            return this;
        }

        public Builder entities(PiiEntity... entities) {
            this.entities.addAll(Arrays.asList(entities));
            return this;
        }

        public Builder entities(Set<PiiEntity> entities) {
            this.entities.addAll(entities);
            return this;
        }

        /** Supplies the HMAC secret as UTF-8 text (minimum 16 bytes). */
        public Builder hmacSecret(String secret) {
            Objects.requireNonNull(secret, "secret must not be null");
            this.hmacSecret = secret.getBytes(StandardCharsets.UTF_8);
            this.hmacSecretAlias = null;
            return this;
        }

        /** Supplies the raw HMAC secret (minimum 16 bytes). */
        public Builder hmacSecret(byte[] secret) {
            Objects.requireNonNull(secret, "secret must not be null");
            this.hmacSecret = secret.clone();
            this.hmacSecretAlias = null;
            return this;
        }

        /**
         * Resolves the HMAC secret from a system property or environment variable with this name.
         */
        public Builder hmacSecretAlias(String alias) {
            Objects.requireNonNull(alias, "alias must not be null");
            this.hmacSecretAlias = alias;
            this.hmacSecret = null;
            return this;
        }

        /** Version label embedded in hash tokens to support key rotation (default {@code v1}). */
        public Builder keyVersion(String keyVersion) {
            this.keyVersion = keyVersion;
            return this;
        }

        public PiiMasker build() {
            return new PiiMasker(this);
        }
    }
}
