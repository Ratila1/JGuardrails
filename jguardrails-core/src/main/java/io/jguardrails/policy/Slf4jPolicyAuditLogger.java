package io.jguardrails.policy;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** SLF4J-backed policy audit logger (logs ids/versions/fingerprints, never raw user text). */
public final class Slf4jPolicyAuditLogger implements PolicyAuditLogger {

    private static final Logger log = LoggerFactory.getLogger("io.jguardrails.policy.audit");

    @Override
    public void log(PolicyAuditEvent event) {
        log.info("[POLICY AUDIT] {} key='{}' bundle='{}' version={} fingerprint={} "
                        + "added={} removed={} changed={} at {}",
                event.type(), event.bundleKey(), event.bundleId(), event.policyVersion(),
                event.fingerprint(), event.addedRules(), event.removedRules(),
                event.changedRules(), event.timestamp());
    }
}
