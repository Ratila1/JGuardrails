package io.jguardrails.policy;

import java.util.List;
import java.util.Objects;

/**
 * One versioned policy bundle for a tenant or the default key.
 *
 * @param key       tenant key or {@code default}
 * @param bundleId  application bundle identifier
 * @param policySet validated policy set
 */
public record PolicyBundle(String key, String bundleId, PolicySet policySet) {

    public PolicyBundle {
        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException("bundle key must not be blank");
        }
        if (bundleId == null || bundleId.isBlank()) {
            throw new IllegalArgumentException("bundleId must not be blank");
        }
        Objects.requireNonNull(policySet, "policySet must not be null");
    }

    /** @return policy document version */
    public int policyVersion() {
        return policySet.version();
    }

    /** @return deterministic SHA-256 fingerprint */
    public String fingerprint() {
        return PolicyFingerprint.sha256(policySet);
    }

    /** @return rule ids in this bundle */
    public List<String> ruleIds() {
        return policySet.rules().stream().map(PolicyRule::id).toList();
    }
}
