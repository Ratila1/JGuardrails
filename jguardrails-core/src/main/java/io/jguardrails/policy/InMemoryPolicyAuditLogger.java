package io.jguardrails.policy;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Thread-safe in-memory policy audit log for tests and development. */
public final class InMemoryPolicyAuditLogger implements PolicyAuditLogger {

    private final List<PolicyAuditEvent> events = Collections.synchronizedList(new ArrayList<>());

    @Override
    public void log(PolicyAuditEvent event) {
        events.add(event);
    }

    /** @return immutable snapshot of recorded events in order */
    public List<PolicyAuditEvent> events() {
        synchronized (events) {
            return List.copyOf(events);
        }
    }

    /** Clears recorded events. */
    public void clear() {
        events.clear();
    }
}
