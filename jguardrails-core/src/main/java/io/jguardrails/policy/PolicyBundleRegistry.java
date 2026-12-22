package io.jguardrails.policy;

import java.time.Instant;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Immutable registry of versioned policy bundles selected by trusted tenant key.
 *
 * <p>The {@code default} bundle is required. Lookup normalizes tenant keys (trim + lower-case)
 * and is case-insensitive. Loading or replacing a bundle emits a {@link PolicyAuditEvent}
 * containing a deterministic fingerprint and rule-level diff.</p>
 */
public final class PolicyBundleRegistry {

    /** Reserved key for the default bundle. */
    public static final String DEFAULT_KEY = "default";

    private final Map<String, PolicyBundle> bundles;

    private PolicyBundleRegistry(Map<String, PolicyBundle> bundles) {
        this.bundles = Collections.unmodifiableMap(new LinkedHashMap<>(bundles));
    }

    /** @return a new builder */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Finds a bundle by key.
     *
     * @param key tenant key or {@code default}
     * @return optional bundle
     */
    public Optional<PolicyBundle> find(String key) {
        if (key == null || key.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(bundles.get(normalize(key)));
    }

    /**
     * Selects a bundle for a trusted tenant, or the default bundle when tenant is absent.
     *
     * @param tenant tenant fact, or {@code null}/blank for default
     * @return bundle; unknown explicitly supplied tenant throws rather than falling back silently
     */
    public PolicyBundle requireForTenant(String tenant) {
        if (tenant == null || tenant.isBlank()) {
            return require(DEFAULT_KEY);
        }
        return find(tenant).orElseThrow(() -> new PolicyException(
                "No policy bundle configured for tenant '" + tenant + "'"));
    }

    /**
     * Requires a bundle by key.
     *
     * @param key bundle key
     * @return bundle
     */
    public PolicyBundle require(String key) {
        return find(key).orElseThrow(() -> new PolicyException(
                "No policy bundle configured for key '" + key + "'"));
    }

    /** @return all bundles in registration order */
    public Collection<PolicyBundle> bundles() {
        return bundles.values();
    }

    /**
     * Replaces one bundle and returns a new registry, emitting a load/update audit event.
     *
     * @param bundle      new bundle
     * @param auditLogger audit sink
     * @return new registry with the bundle replaced/added
     */
    public PolicyBundleRegistry withBundle(PolicyBundle bundle, PolicyAuditLogger auditLogger) {
        Objects.requireNonNull(bundle, "bundle must not be null");
        Map<String, PolicyBundle> updated = new LinkedHashMap<>(bundles);
        PolicyBundle previous = updated.put(normalize(bundle.key()), bundle);
        emitAudit(previous, bundle, auditLogger);
        return new PolicyBundleRegistry(updated);
    }

    private static PolicyAuditEvent auditEvent(PolicyBundle previous, PolicyBundle current) {
        PolicyFingerprint.PolicyDiff diff = PolicyFingerprint.diff(
                previous == null ? null : previous.policySet(), current.policySet());
        String type;
        if (previous == null) {
            type = "LOADED";
        } else if (!previous.bundleId().equals(current.bundleId())
                || !previous.fingerprint().equals(current.fingerprint())) {
            type = "UPDATED";
        } else {
            type = "UNCHANGED";
        }
        return new PolicyAuditEvent(
                type,
                normalize(current.key()),
                current.bundleId(),
                current.policyVersion(),
                current.fingerprint(),
                diff.added().stream().sorted().toList(),
                diff.removed().stream().sorted().toList(),
                diff.changed().stream().sorted().toList(),
                Instant.now());
    }

    private static void emitAudit(PolicyBundle previous, PolicyBundle current,
                                   PolicyAuditLogger auditLogger) {
        if (auditLogger != null) {
            auditLogger.log(auditEvent(previous, current));
        }
    }

    private static String normalize(String key) {
        return key.trim().toLowerCase(Locale.ROOT);
    }

    /** Builder for {@link PolicyBundleRegistry}. */
    public static final class Builder {
        private final Map<String, PolicyBundle> bundles = new LinkedHashMap<>();
        private final java.util.List<PolicyAuditEvent> pendingEvents = new java.util.ArrayList<>();
        private PolicyAuditLogger auditLogger = PolicyAuditLogger.noop();

        private Builder() {
        }

        public Builder auditLogger(PolicyAuditLogger auditLogger) {
            this.auditLogger = Objects.requireNonNull(auditLogger,
                    "auditLogger must not be null");
            return this;
        }

        public Builder defaultBundle(String bundleId, PolicySet policySet) {
            return bundle(DEFAULT_KEY, bundleId, policySet);
        }

        public Builder defaultBundle(PolicySet policySet) {
            return defaultBundle("default", policySet);
        }

        public Builder tenantBundle(String tenant, String bundleId, PolicySet policySet) {
            if (tenant == null || tenant.isBlank()) {
                throw new IllegalArgumentException("tenant must not be blank");
            }
            return bundle(tenant, bundleId, policySet);
        }

        public Builder tenantBundle(String tenant, PolicySet policySet) {
            return tenantBundle(tenant, tenant, policySet);
        }

        public Builder bundle(String key, String bundleId, PolicySet policySet) {
            PolicyBundle bundle = new PolicyBundle(key, bundleId, policySet);
            String normalized = normalize(key);
            PolicyBundle previous = bundles.put(normalized, bundle);
            pendingEvents.add(auditEvent(previous, bundle));
            return this;
        }

        /**
         * Builds the registry and requires a default bundle.
         *
         * @return immutable registry
         */
        public PolicyBundleRegistry build() {
            if (!bundles.containsKey(DEFAULT_KEY)) {
                throw new PolicyException(
                        "Policy bundle registry requires a default bundle");
            }
            for (PolicyAuditEvent event : pendingEvents) {
                auditLogger.log(event);
            }
            return new PolicyBundleRegistry(bundles);
        }
    }
}
