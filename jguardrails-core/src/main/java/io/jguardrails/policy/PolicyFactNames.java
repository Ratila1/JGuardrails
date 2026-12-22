package io.jguardrails.policy;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Whitelist of facts that policy rules may reference.
 *
 * <p>Facts such as {@code user.role} and {@code tenant} must be supplied by the application in
 * {@link PolicyFacts}; the library never infers a role from user text. {@code risk.*} and
 * {@code signal.*} facts are computed from the current risk assessment and signals.</p>
 */
public final class PolicyFactNames {

    public static final String USER_ROLE = "user.role";
    public static final String TENANT = "tenant";
    public static final String TOPIC = "topic";
    public static final String CONVERSATION_LENGTH = "conversation.length";
    public static final String DOCUMENT_TYPE = "document.type";
    public static final String CHANNEL = "channel";
    public static final String TURN_ROLE = "turn.role";

    public static final String RISK_SCORE = "risk.score";
    public static final String RISK_RAW_SCORE = "risk.rawScore";
    public static final String RISK_CALIBRATED_SCORE = "risk.calibratedScore";
    public static final String RISK_HARD_DENY = "risk.hardDeny";
    public static final String RISK_SANITIZER = "risk.sanitizer";
    public static final String RISK_MODEL_VERSION = "risk.modelVersion";
    public static final String RISK_BUCKET = "risk.bucket";
    public static final String RISK_GROUP_COUNT = "risk.groupCount";

    public static final String SIGNAL_COUNT = "signal.count";
    public static final String SIGNAL_HARD_DENY = "signal.hardDeny";
    public static final String SIGNAL_SANITIZER = "signal.sanitizer";
    public static final String SIGNAL_CATEGORIES = "signal.categories";
    public static final String SIGNAL_SOURCES = "signal.sources";
    public static final String SIGNAL_LABELS = "signal.labels";

    /** Static value type used for load-time validation. */
    public enum FactType {
        STRING,
        NUMBER,
        BOOLEAN,
        STRING_SET
    }

    private static final Map<String, FactType> TYPES;

    static {
        Map<String, FactType> types = new LinkedHashMap<>();
        types.put(USER_ROLE, FactType.STRING);
        types.put(TENANT, FactType.STRING);
        types.put(TOPIC, FactType.STRING);
        types.put(CONVERSATION_LENGTH, FactType.NUMBER);
        types.put(DOCUMENT_TYPE, FactType.STRING);
        types.put(CHANNEL, FactType.STRING);
        types.put(TURN_ROLE, FactType.STRING);

        types.put(RISK_SCORE, FactType.NUMBER);
        types.put(RISK_RAW_SCORE, FactType.NUMBER);
        types.put(RISK_CALIBRATED_SCORE, FactType.NUMBER);
        types.put(RISK_HARD_DENY, FactType.BOOLEAN);
        types.put(RISK_SANITIZER, FactType.BOOLEAN);
        types.put(RISK_MODEL_VERSION, FactType.STRING);
        types.put(RISK_BUCKET, FactType.STRING);
        types.put(RISK_GROUP_COUNT, FactType.NUMBER);

        types.put(SIGNAL_COUNT, FactType.NUMBER);
        types.put(SIGNAL_HARD_DENY, FactType.BOOLEAN);
        types.put(SIGNAL_SANITIZER, FactType.BOOLEAN);
        types.put(SIGNAL_CATEGORIES, FactType.STRING_SET);
        types.put(SIGNAL_SOURCES, FactType.STRING_SET);
        types.put(SIGNAL_LABELS, FactType.STRING_SET);
        TYPES = Collections.unmodifiableMap(types);
    }

    private PolicyFactNames() {
    }

    /**
     * Returns the type of a known fact.
     *
     * @param fact fact name
     * @return type or empty when the fact is unknown
     */
    public static Optional<FactType> typeOf(String fact) {
        return Optional.ofNullable(TYPES.get(fact));
    }

    /** @return immutable set of all known fact names */
    public static Set<String> all() {
        return TYPES.keySet();
    }

    /**
     * Returns whether a fact is known.
     *
     * @param fact fact name
     * @return {@code true} for a whitelisted fact
     */
    public static boolean isKnown(String fact) {
        return TYPES.containsKey(fact);
    }
}
