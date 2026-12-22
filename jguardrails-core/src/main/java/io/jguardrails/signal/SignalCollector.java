package io.jguardrails.signal;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Collects signals for one pipeline request and removes duplicate findings.
 *
 * <p>Signals are keyed by {@link Signal#dedupKey()}, which excludes the view and span.
 * If two views produce the same finding, only the strongest signal is kept: higher score
 * first, then higher severity, then first-seen order. This prevents one obfuscated match
 * from being counted many times by the future risk model.</p>
 *
 * <p>This collector is intentionally not thread-safe: each pipeline invocation owns one
 * instance.</p>
 */
public final class SignalCollector {

    private final Map<String, Signal> byKey = new LinkedHashMap<>();

    /**
     * Adds a signal, merging it with an existing duplicate if present.
     *
     * @param signal signal to add; must not be {@code null}
     */
    public void add(Signal signal) {
        java.util.Objects.requireNonNull(signal, "signal must not be null");
        String key = signal.dedupKey();
        Signal existing = byKey.get(key);
        if (existing == null || isStronger(signal, existing)) {
            byKey.put(key, signal);
        }
    }

    /**
     * Adds all signals from the given collection.
     *
     * @param signals signals to add
     */
    public void addAll(Collection<Signal> signals) {
        java.util.Objects.requireNonNull(signals, "signals must not be null");
        signals.forEach(this::add);
    }

    /**
     * Returns the collected signals in first-seen order.
     *
     * @return immutable list of de-duplicated signals
     */
    public List<Signal> signals() {
        return List.copyOf(new ArrayList<>(byKey.values()));
    }

    /** @return number of distinct findings collected so far */
    public int size() {
        return byKey.size();
    }

    private static boolean isStronger(Signal candidate, Signal existing) {
        int scoreComparison = Double.compare(candidate.score(), existing.score());
        if (scoreComparison != 0) {
            return scoreComparison > 0;
        }
        return candidate.severity().ordinal() > existing.severity().ordinal();
    }
}
