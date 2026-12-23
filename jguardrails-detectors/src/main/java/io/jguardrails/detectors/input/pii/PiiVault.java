package io.jguardrails.detectors.input.pii;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Bounded, session-scoped, TTL-based vault for reversible PII tokenization.
 *
 * <p>Tokens have the form {@code <EMAIL_1>} and are never logged with their raw values.
 * The vault is safe for concurrent use; per-session state is synchronized and bounded by
 * {@code maxEntriesPerSession} with oldest-entry eviction, plus TTL expiry on every access.</p>
 */
public final class PiiVault {

    private static final Logger log = LoggerFactory.getLogger(PiiVault.class);
    private static final Pattern TOKEN = Pattern.compile("<([A-Z_]+)_(\\d+)>");

    private final int maxEntriesPerSession;
    private final Duration ttl;
    private final Clock clock;
    private final ConcurrentHashMap<String, SessionState> sessions = new ConcurrentHashMap<>();

    /**
     * Creates a vault with default bounds (1000 entries per session, 30-minute TTL, system UTC clock).
     */
    public PiiVault() {
        this(1000, Duration.ofMinutes(30), Clock.systemUTC());
    }

    /**
     * Creates a bounded vault.
     *
     * @param maxEntriesPerSession maximum retained mappings per session
     * @param ttl                   mapping time-to-live
     * @param clock                 clock used for TTL checks
     */
    public PiiVault(int maxEntriesPerSession, Duration ttl, Clock clock) {
        if (maxEntriesPerSession <= 0) {
            throw new IllegalArgumentException("maxEntriesPerSession must be > 0");
        }
        if (ttl == null || ttl.isZero() || ttl.isNegative()) {
            throw new IllegalArgumentException("ttl must be positive");
        }
        this.maxEntriesPerSession = maxEntriesPerSession;
        this.ttl = ttl;
        this.clock = clock == null ? Clock.systemUTC() : clock;
    }

    /**
     * Returns a stable token for a value within a session, storing the reversible mapping.
     *
     * @param sessionId session scope
     * @param entity    PII entity type
     * @param value     raw value (never logged)
     * @return placeholder token such as {@code <EMAIL_1>}
     */
    public String tokenize(String sessionId, PiiEntity entity, String value) {
        String scope = scope(sessionId);
        SessionState state = sessions.computeIfAbsent(scope, ignored -> new SessionState());
        Instant now = clock.instant();
        synchronized (state) {
            cleanup(state, now);
            for (Map.Entry<String, Entry> existing : state.entries.entrySet()) {
                Entry entry = existing.getValue();
                if (entry.entity == entity && entry.original.equals(value)) {
                    entry.lastUsed = now;
                    return existing.getKey();
                }
            }
            while (state.entries.size() >= maxEntriesPerSession) {
                Iterator<Map.Entry<String, Entry>> iterator = state.entries.entrySet().iterator();
                if (!iterator.hasNext()) {
                    break;
                }
                iterator.next();
                iterator.remove();
                log.debug("PII vault entry evicted for session at size limit");
            }
            String token = "<" + entity.name() + "_" + (++state.sequence) + ">";
            state.entries.put(token, new Entry(entity, value, now));
            return token;
        }
    }

    /**
     * Restores a single token only when its entity type is in the allowed set.
     *
     * @param sessionId       session scope
     * @param token           placeholder token
     * @param allowedEntities entity types the caller may re-identify
     * @return restored value, or empty when not found, expired or not allowed
     */
    public Optional<String> restore(String sessionId, String token, Set<PiiEntity> allowedEntities) {
        if (token == null || allowedEntities == null || allowedEntities.isEmpty()) {
            return Optional.empty();
        }
        SessionState state = sessions.get(scope(sessionId));
        if (state == null) {
            return Optional.empty();
        }
        Instant now = clock.instant();
        synchronized (state) {
            cleanup(state, now);
            Entry entry = state.entries.get(token);
            if (entry == null || !allowedEntities.contains(entry.entity)) {
                return Optional.empty();
            }
            entry.lastUsed = now;
            return Optional.of(entry.original);
        }
    }

    /**
     * Restores all allowed tokens in text; disallowed or unknown tokens are left intact.
     *
     * @param sessionId       session scope
     * @param text            tokenized text
     * @param allowedEntities entity types the caller may re-identify
     * @return text with allowed tokens replaced
     */
    public String restoreAll(String sessionId, String text, Set<PiiEntity> allowedEntities) {
        if (text == null || text.isEmpty() || allowedEntities == null || allowedEntities.isEmpty()) {
            return text;
        }
        SessionState state = sessions.get(scope(sessionId));
        if (state == null) {
            return text;
        }
        Instant now = clock.instant();
        synchronized (state) {
            cleanup(state, now);
            Matcher matcher = TOKEN.matcher(text);
            StringBuilder out = new StringBuilder(text.length());
            int last = 0;
            boolean changed = false;
            while (matcher.find()) {
                String token = matcher.group();
                Entry entry = state.entries.get(token);
                if (entry == null || !allowedEntities.contains(entry.entity)) {
                    continue;
                }
                entry.lastUsed = now;
                out.append(text, last, matcher.start()).append(entry.original);
                last = matcher.end();
                changed = true;
            }
            if (!changed) {
                return text;
            }
            out.append(text, last, text.length());
            return out.toString();
        }
    }

    /**
     * Removes expired entries for all sessions.
     */
    public void cleanupExpired() {
        Instant now = clock.instant();
        sessions.forEach((ignored, state) -> {
            synchronized (state) {
                cleanup(state, now);
            }
        });
    }

    /**
     * Clears all mappings for one session.
     *
     * @param sessionId session scope
     */
    public void clearSession(String sessionId) {
        sessions.remove(scope(sessionId));
    }

    /**
     * Returns the number of live mappings for a session after TTL cleanup.
     *
     * @param sessionId session scope
     * @return entry count
     */
    public int size(String sessionId) {
        SessionState state = sessions.get(scope(sessionId));
        if (state == null) {
            return 0;
        }
        synchronized (state) {
            cleanup(state, clock.instant());
            return state.entries.size();
        }
    }

    /** @return maximum entries retained per session */
    public int maxEntriesPerSession() {
        return maxEntriesPerSession;
    }

    /** @return configured mapping TTL */
    public Duration ttl() {
        return ttl;
    }

    private void cleanup(SessionState state, Instant now) {
        Instant cutoff = now.minus(ttl);
        state.entries.entrySet().removeIf(entry -> entry.getValue().lastUsed.isBefore(cutoff));
    }

    private static String scope(String sessionId) {
        return sessionId == null || sessionId.isBlank() ? "default" : sessionId;
    }

    private static final class SessionState {
        private final LinkedHashMap<String, Entry> entries = new LinkedHashMap<>();
        private long sequence;
    }

    private static final class Entry {
        private final PiiEntity entity;
        private final String original;
        private Instant lastUsed;

        private Entry(PiiEntity entity, String original, Instant lastUsed) {
            this.entity = entity;
            this.original = original;
            this.lastUsed = lastUsed;
        }
    }
}
