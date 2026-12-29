package io.jguardrails.detectors.input.pii;

import io.jguardrails.core.InputRail;
import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailResult;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Session-scoped reversible PII masker. The model sees placeholders such as
 * {@code <EMAIL_1>} and {@code <PHONE_2>}; raw values remain only in a bounded, TTL-expiring
 * server-side {@link PiiVault}.
 *
 * <p>Re-identification is explicit and field-controlled through
 * {@link #reidentify(String, RailContext, PiiEntity...)}: only entity types named by the caller
 * are restored. Token metadata contains no raw values, and logs contain only entity counts.
 * A non-blank session id is required for masking; missing context session ids are blocked,
 * while re-identification leaves the text unchanged.</p>
 *
 * <p>The Spring AI and LangChain4j adapters use {@link ReversiblePiiAdapterSupport} for
 * automatic post-output-rail restoration: their allow-list is empty by default, must contain
 * only non-secret entities, and secret entities ({@link PiiEntity#API_KEY},
 * {@link PiiEntity#JWT}, {@link PiiEntity#PRIVATE_KEY}, {@link PiiEntity#SECRET_ASSIGNMENT})
 * are never restored automatically. Calling {@link #reidentify(String, RailContext, PiiEntity...)}
 * directly is an explicit caller-controlled API and retains its existing behavior for all
 * entity types, including {@code SECRET_ASSIGNMENT}.</p>
 */
public class ReversiblePiiMasker implements InputRail {

    private final String name;
    private final boolean enabled;
    private final int priority;
    private final Set<PiiEntity> entities;
    private final PiiVault vault;
    private final PiiValidationOptions validationOptions;

    private ReversiblePiiMasker(Builder builder) {
        this.name = builder.name;
        this.enabled = builder.enabled;
        this.priority = builder.priority;
        this.entities = EnumSet.copyOf(builder.entities.isEmpty()
                ? EnumSet.allOf(PiiEntity.class) : builder.entities);
        this.vault = builder.vault != null ? builder.vault
                : new PiiVault(builder.maxEntriesPerSession, builder.maxSessions,
                        builder.ttl, builder.clock == null ? Clock.systemUTC() : builder.clock);
        this.validationOptions = new PiiValidationOptions(
                builder.dateLikePhoneMasking,
                builder.trailingDelimiterIsolation,
                builder.russianCodeSecretContext);
    }

    @Override
    public String name() {
        return name;
    }

    @Override
    public int priority() {
        return priority;
    }

    @Override
    public boolean isEnabled() {
        return enabled;
    }

    @Override
    public String signalCategory() {
        return "pii";
    }

    @Override
    public RailResult process(String input, RailContext context) {
        Objects.requireNonNull(input, "input must not be null");
        Objects.requireNonNull(context, "context must not be null");
        if (context.getSessionId().filter(id -> !id.isBlank()).isEmpty()) {
            return RailResult.block(name, "Reversible PII masking requires a sessionId");
        }
        String currentText = input;
        List<Map<String, String>> masked = new ArrayList<>();
        for (PiiEntity entity : entities) {
            Pattern pattern = PiiPattern.forEntity(entity);
            Matcher matcher = pattern.matcher(currentText);
            StringBuilder out = new StringBuilder();
            int last = 0;
            boolean changed = false;
            while (matcher.find()) {
                String original = matcher.group();
                if (!PiiValidator.isValid(entity, original, currentText,
                        matcher.start(), matcher.end(), validationOptions)) {
                    continue;
                }
                String prefix = "";
                String suffix = "";
                String valueToTokenize = original;
                if (entity == PiiEntity.PHONE) {
                    int offset = PiiValidator.phoneNumberOffset(original);
                    if (offset > 0) {
                        prefix = original.substring(0, offset);
                        valueToTokenize = original.substring(offset);
                    }
                } else if (entity == PiiEntity.SECRET_ASSIGNMENT) {
                    int start = PiiValidator.secretAssignmentValueOffset(original);
                    int end = PiiValidator.secretAssignmentValueEnd(original, validationOptions);
                    if (start > 0 && end > start && end <= original.length()) {
                        prefix = original.substring(0, start);
                        valueToTokenize = original.substring(start, end);
                        suffix = original.substring(end);
                    }
                }
                String token = vault.tokenize(context, entity, valueToTokenize);
                out.append(currentText, last, matcher.start())
                        .append(prefix).append(token).append(suffix);
                last = matcher.end();
                changed = true;
                Map<String, String> info = new HashMap<>();
                info.put("type", entity.name());
                info.put("token", token);
                masked.add(info);
            }
            if (changed) {
                out.append(currentText, last, currentText.length());
                currentText = out.toString();
            }
        }
        if (masked.isEmpty()) {
            return RailResult.pass(input, name);
        }
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("maskedEntities", masked);
        metadata.put("maskedCount", masked.size());
        metadata.put("view", "original");
        metadata.put("reversible", true);
        return RailResult.modify(currentText, name,
                "Reversibly masked " + masked.size() + " PII entities", metadata);
    }

    /**
     * Re-identifies only the explicitly allowed entity types for the context session.
     *
     * <p>This is the explicit caller-controlled API: it can restore any entity type named by
     * the caller, including {@code SECRET_ASSIGNMENT}; callers own the resulting exposure.
     * Adapter automatic restoration instead goes through {@link ReversiblePiiAdapterSupport}
     * and never restores secret entities.</p>
     *
     * @param text    tokenized text
     * @param context execution context containing the session id
     * @param allowed entity types that may be restored
     * @return text with allowed placeholders restored; other placeholders remain
     */
    public String reidentify(String text, RailContext context, PiiEntity... allowed) {
        Objects.requireNonNull(context, "context must not be null");
        if (context.getSessionId().filter(id -> !id.isBlank()).isEmpty()) {
            return text;
        }
        Set<PiiEntity> allowedSet = allowed == null || allowed.length == 0
                ? Set.of() : EnumSet.copyOf(Arrays.asList(allowed));
        return vault.restoreAll(context, text, allowedSet);
    }

    /** @return bounded vault used by this masker */
    public PiiVault vault() {
        return vault;
    }

    /** @return a new builder */
    public static Builder builder() {
        return new Builder();
    }

    /** Builder for {@link ReversiblePiiMasker}. */
    public static final class Builder {
        private String name = "reversible-pii-masker";
        private boolean enabled = true;
        private int priority = 20;
        private final Set<PiiEntity> entities = EnumSet.noneOf(PiiEntity.class);
        private PiiVault vault;
        private int maxEntriesPerSession = 1000;
        private int maxSessions = PiiVault.DEFAULT_MAX_SESSIONS;
        private Duration ttl = Duration.ofMinutes(30);
        private Clock clock;
        private boolean dateLikePhoneMasking = true;
        private boolean trailingDelimiterIsolation = true;
        private boolean russianCodeSecretContext = true;

        private Builder() {}

        public Builder name(String name) { this.name = name; return this; }
        public Builder enabled(boolean enabled) { this.enabled = enabled; return this; }
        public Builder priority(int priority) { this.priority = priority; return this; }
        public Builder vault(PiiVault vault) { this.vault = vault; return this; }
        public Builder maxEntriesPerSession(int max) { this.maxEntriesPerSession = max; return this; }
        public Builder maxSessions(int max) { this.maxSessions = max; return this; }
        public Builder ttl(Duration ttl) { this.ttl = ttl; return this; }
        public Builder clock(Clock clock) { this.clock = clock; return this; }

        public Builder entities(PiiEntity... entities) {
            this.entities.addAll(Arrays.asList(entities));
            return this;
        }

        /** Controls the post-2.1.2 phone/date rule; default {@code true}. */
        public Builder dateLikePhoneMasking(boolean enabled) {
            this.dateLikePhoneMasking = enabled;
            return this;
        }

        /** Controls the post-2.1.2 trailing-delimiter rule; default {@code true}. */
        public Builder trailingDelimiterIsolation(boolean enabled) {
            this.trailingDelimiterIsolation = enabled;
            return this;
        }

        /** Controls the post-2.1.2 Russian {@code код} context rule; default {@code true}. */
        public Builder russianCodeSecretContext(boolean required) {
            this.russianCodeSecretContext = required;
            return this;
        }

        public ReversiblePiiMasker build() {
            return new ReversiblePiiMasker(this);
        }
    }
}
