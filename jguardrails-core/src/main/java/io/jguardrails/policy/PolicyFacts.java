package io.jguardrails.policy;

import io.jguardrails.context.ConversationContext;
import io.jguardrails.core.RailContext;

import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * Trusted application-supplied facts for policy evaluation.
 *
 * <p>Facts such as {@code user.role} and {@code tenant} must be placed here by trusted
 * application code, for example after authentication. The policy engine never parses these values
 * from user text. Attach an instance to a {@link RailContext} with {@link #attach}.</p>
 *
 * <p>{@code conversation.length} falls back to the size of the rail context history when not
 * explicitly supplied through {@link Builder#conversationLength(int)}.</p>
 */
public final class PolicyFacts {

    /** {@link RailContext} attribute key for the trusted facts object. */
    public static final String CONTEXT_KEY = "jg.policyFacts";

    private final String userRole;
    private final String tenant;
    private final String topic;
    private final String documentType;
    private final String channel;
    private final Integer conversationLength;
    private final String turnRole;

    private PolicyFacts(Builder builder) {
        this.userRole = builder.userRole;
        this.tenant = builder.tenant;
        this.topic = builder.topic;
        this.documentType = builder.documentType;
        this.channel = builder.channel;
        this.conversationLength = builder.conversationLength;
        this.turnRole = builder.turnRole;
    }

    /** @return empty facts */
    public static PolicyFacts empty() {
        return builder().build();
    }

    /** @return a new builder */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Attaches trusted facts to a rail context.
     *
     * @param context rail context
     * @param facts   trusted facts
     */
    public static void attach(RailContext context, PolicyFacts facts) {
        Objects.requireNonNull(context, "context must not be null");
        Objects.requireNonNull(facts, "facts must not be null");
        context.setAttribute(CONTEXT_KEY, facts);
    }

    /**
     * Reads trusted facts from the rail context, or returns empty facts when absent.
     *
     * @param context rail context
     * @return facts
     */
    public static PolicyFacts fromContext(RailContext context) {
        if (context == null) {
            return empty();
        }
        return context.getAttribute(CONTEXT_KEY, PolicyFacts.class).orElseGet(PolicyFacts::empty);
    }

    /** @return authenticated user role, if supplied by the application */
    public Optional<String> userRole() {
        return Optional.ofNullable(userRole);
    }

    /** @return tenant identifier, if supplied by the application */
    public Optional<String> tenant() {
        return Optional.ofNullable(tenant);
    }

    /** @return topic, if supplied by the application */
    public Optional<String> topic() {
        return Optional.ofNullable(topic);
    }

    /** @return document type, if supplied by the application */
    public Optional<String> documentType() {
        return Optional.ofNullable(documentType);
    }

    /** @return channel, if supplied by the application */
    public Optional<String> channel() {
        return Optional.ofNullable(channel);
    }

    /** @return explicit conversation length override, if supplied */
    public OptionalInt conversationLength() {
        return conversationLength == null
                ? OptionalInt.empty()
                : OptionalInt.of(conversationLength);
    }

    /** @return explicit role of the current turn, if supplied by the application */
    public Optional<String> turnRole() {
        return Optional.ofNullable(turnRole);
    }

    /**
     * Fills missing structured-context facts from the immutable conversation context.
     *
     * <p>Explicitly supplied trusted facts always win. When absent, {@code conversation.length}
     * is the number of retained messages, {@code turn.role} is the role of the latest message,
     * and {@code document.type} is the type of the latest document.</p>
     *
     * @param context optional conversation context
     * @return facts with context defaults applied
     */
    public PolicyFacts withContextDefaults(ConversationContext context) {
        if (context == null) {
            return this;
        }
        String resolvedDocumentType = documentType != null
                ? documentType : context.latestDocumentType().orElse(null);
        String resolvedTurnRole = turnRole != null
                ? turnRole : context.latestTurnRole().orElse(null);
        Integer resolvedConversationLength = conversationLength != null
                ? conversationLength : context.messageCount();
        if (Objects.equals(resolvedDocumentType, documentType)
                && Objects.equals(resolvedTurnRole, turnRole)
                && Objects.equals(resolvedConversationLength, conversationLength)) {
            return this;
        }
        return builder()
                .userRole(userRole)
                .tenant(tenant)
                .topic(topic)
                .documentType(resolvedDocumentType)
                .channel(channel)
                .conversationLength(resolvedConversationLength == null ? null : resolvedConversationLength)
                .turnRole(resolvedTurnRole)
                .build();
    }

    /** Builder for {@link PolicyFacts}. */
    public static final class Builder {
        private String userRole;
        private String tenant;
        private String topic;
        private String documentType;
        private String channel;
        private Integer conversationLength;
        private String turnRole;

        private Builder() {
        }

        public Builder userRole(String userRole) {
            this.userRole = userRole;
            return this;
        }

        public Builder tenant(String tenant) {
            this.tenant = tenant;
            return this;
        }

        public Builder topic(String topic) {
            this.topic = topic;
            return this;
        }

        public Builder documentType(String documentType) {
            this.documentType = documentType;
            return this;
        }

        public Builder channel(String channel) {
            this.channel = channel;
            return this;
        }

        public Builder conversationLength(int conversationLength) {
            if (conversationLength < 0) {
                throw new IllegalArgumentException("conversationLength must be >= 0");
            }
            this.conversationLength = conversationLength;
            return this;
        }

        /** Sets the role of the current turn, e.g. {@code user} or {@code assistant}. */
        public Builder turnRole(String turnRole) {
            this.turnRole = turnRole;
            return this;
        }

        private Builder conversationLength(Integer nullableLength) {
            this.conversationLength = nullableLength;
            return this;
        }

        public PolicyFacts build() {
            return new PolicyFacts(this);
        }
    }
}
