package io.jguardrails.policy;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * Audit event for a loaded or updated policy bundle.
 *
 * @param type          {@code LOADED}, {@code UPDATED} or {@code UNCHANGED}
 * @param bundleKey     tenant key or {@code default}
 * @param bundleId      application bundle identifier
 * @param policyVersion policy document version
 * @param fingerprint   SHA-256 policy fingerprint
 * @param addedRules    added rule ids (empty when unchanged)
 * @param removedRules  removed rule ids (empty when unchanged)
 * @param changedRules  changed rule ids (empty when unchanged)
 * @param timestamp     event timestamp
 */
public record PolicyAuditEvent(
        String type,
        String bundleKey,
        String bundleId,
        int policyVersion,
        String fingerprint,
        List<String> addedRules,
        List<String> removedRules,
        List<String> changedRules,
        Instant timestamp
) {

    public PolicyAuditEvent {
        if (type == null || type.isBlank() || bundleKey == null || bundleKey.isBlank()
                || bundleId == null || bundleId.isBlank() || fingerprint == null
                || fingerprint.isBlank()) {
            throw new IllegalArgumentException("policy audit event identifiers must not be blank");
        }
        addedRules = addedRules == null ? List.of() : List.copyOf(addedRules);
        removedRules = removedRules == null ? List.of() : List.copyOf(removedRules);
        changedRules = changedRules == null ? List.of() : List.copyOf(changedRules);
        Objects.requireNonNull(timestamp, "timestamp must not be null");
    }
}
