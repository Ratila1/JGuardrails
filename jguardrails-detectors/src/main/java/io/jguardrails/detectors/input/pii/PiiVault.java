package io.jguardrails.detectors.input.pii;

import io.jguardrails.core.RailContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Bounded, user/session-scoped, TTL-based vault for reversible PII tokenization.
 *
 * <p>Tokens have the form {@code <EMAIL_1>} and are never logged with their raw values.
 * Every scope is keyed by {@code userId + '\u0000' + sessionId}; a missing or blank session id is
 * rejected instead of falling back to a shared scope. The vault is safe for concurrent use;
 * session state is mutated only inside {@link ConcurrentHashMap#compute} /
 * {@link ConcurrentHashMap#computeIfPresent}, retained per session up to
 * {@code maxEntriesPerSession}, and bounded globally by {@code maxSessions} with oldest-session
 * eviction.</p>
 */
public final class PiiVault {

    private static final Logger log = LoggerFactory.getLogger(PiiVault.class);
    private static final Pattern TOKEN = Pattern.compile("<([A-Z_]+)_(\\d+)>");
    private static final long CLEANUP_INTERVAL_MILLIS = 60_000L;

    /** Default maximum number of concurrent user/session scopes. */
    public static final int DEFAULT_MAX_SESSIONS = 10_000;

    private final int maxEntriesPerSession;
    private final int maxSessions;
    private final Duration ttl;
    private final Clock clock;
    private final ConcurrentHashMap<String, SessionState> sessions = new ConcurrentHashMap<>();
    private final AtomicLong sessionOrder = new AtomicLong();
    private final AtomicLong lastCleanupMillis = new AtomicLong(Long.MIN_VALUE);

    /**
     * Creates a vault with default bounds (1000 entries per session, 10,000 sessions,
     * 30-minute TTL, system UTC clock).
     */
    public PiiVault() {
        this(1000, DEFAULT_MAX_SESSIONS, Duration.ofMinutes(30), Clock.systemUTC());
    }

    /**
     * Creates a bounded vault with the default global session limit.
     *
     * @param maxEntriesPerSession maximum retained mappings per session
     * @param ttl                   mapping time-to-live
     * @param clock                 clock used for TTL checks
     */
    public PiiVault(int maxEntriesPerSession, Duration ttl, Clock clock) {
        this(maxEntriesPerSession, DEFAULT_MAX_SESSIONS, ttl, clock);
    }

    /**
     * Creates a bounded vault.
     *
     * @param maxEntriesPerSession maximum retained mappings per session
     * @param maxSessions           maximum number of user/session scopes
     * @param ttl                   mapping time-to-live
     * @param clock                 clock used for TTL checks
     */
    public PiiVault(int maxEntriesPerSession, int maxSessions, Duration ttl, Clock clock) {
        if (maxEntriesPerSession <= 0) {
            throw new IllegalArgumentException("maxEntriesPerSession must be > 0");
        }
        if (maxSessions <= 0) {
            throw new IllegalArgumentException("maxSessions must be > 0");
        }
        if (ttl == null || ttl.isZero() || ttl.isNegative()) {
            throw new IllegalArgumentException("ttl must be positive");
        }
        this.maxEntriesPerSession = maxEntriesPerSession;
        this.maxSessions = maxSessions;
        this.ttl = ttl;
        this.clock = clock == null ? Clock.systemUTC() : clock;
    }

    /**
     * Returns a stable token for a value within a user/session scope, storing the reversible
     * mapping.
     *
     * @param context execution context carrying optional userId and required sessionId
     * @param entity  PII entity type
     * @param value   raw value (never logged)
     * @return placeholder token such as {@code <EMAIL_1>}
     */
    public String tokenize(RailContext context, PiiEntity entity, String value) {
        return tokenizeInternal(scope(context), entity, value);
    }

    /**
     * Returns a stable token for a value within a session scope with an empty user id.
     *
     * @param sessionId session scope
     * @param entity    PII entity type
     * @param value     raw value (never logged)
     * @return placeholder token such as {@code <EMAIL_1>}
     * @deprecated pass a {@link RailContext} so values are isolated by both user and session id
     */
    @Deprecated(since = "1.2.0", forRemoval = false)
    public String tokenize(String sessionId, PiiEntity entity, String value) {
        return tokenizeInternal(scope("", sessionId), entity, value);
    }

    private String tokenizeInternal(String scopeKey, PiiEntity entity, String value) {
        Objects.requireNonNull(entity, "entity must not be null");
        Objects.requireNonNull(value, "value must not be null");
        Instant now = clock.instant();
        maybeCleanupExpired(now);
        AtomicReference<String> resolvedToken = new AtomicReference<>();
        sessions.compute(scopeKey, (ignored, existing) -> {
            SessionState state = existing == null ? new SessionState() : existing;
            state.lastAccessOrder = sessionOrder.incrementAndGet();
            cleanup(state, now);
            for (Map.Entry<String, Entry> existingEntry : state.entries.entrySet()) {
                Entry entry = existingEntry.getValue();
                if (entry.entity == entity && entry.original.equals(value)) {
                    entry.lastUsed = now;
                    resolvedToken.set(existingEntry.getKey());
                    return state;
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
            resolvedToken.set(token);
            return state;
        });
        evictOldestSessionsIfNeeded(scopeKey);
        return resolvedToken.get();
    }

    /**
     * Restores a single token only when its entity type is in the allowed set.
     *
     * @param context         execution context carrying optional userId and required sessionId
     * @param token           placeholder token
     * @param allowedEntities entity types the caller may re-identify
     * @return restored value, or empty when not found, expired or not allowed
     */
    public Optional<String> restore(RailContext context, String token,
                                    Set<PiiEntity> allowedEntities) {
        return restoreInternal(scope(context), token, allowedEntities);
    }

    /**
     * Restores a single token within a session scope with an empty user id.
     *
     * @deprecated pass a {@link RailContext} so lookups are isolated by user and session id
     */
    @Deprecated(since = "1.2.0", forRemoval = false)
    public Optional<String> restore(String sessionId, String token,
                                    Set<PiiEntity> allowedEntities) {
        return restoreInternal(scope("", sessionId), token, allowedEntities);
    }

    private Optional<String> restoreInternal(String scopeKey, String token,
                                             Set<PiiEntity> allowedEntities) {
        if (token == null || allowedEntities == null || allowedEntities.isEmpty()) {
            return Optional.empty();
        }
        Instant now = clock.instant();
        AtomicReference<Optional<String>> restored = new AtomicReference<>(Optional.empty());
        sessions.computeIfPresent(scopeKey, (ignored, state) -> {
            state.lastAccessOrder = sessionOrder.incrementAndGet();
            cleanup(state, now);
            Entry entry = state.entries.get(token);
            if (entry != null && allowedEntities.contains(entry.entity)) {
                entry.lastUsed = now;
                restored.set(Optional.of(entry.original));
            }
            return state.entries.isEmpty() ? null : state;
        });
        return restored.get();
    }

    /**
     * Restores all allowed tokens in text; disallowed or unknown tokens are left intact.
     *
     * @param context         execution context carrying optional userId and required sessionId
     * @param text            tokenized text
     * @param allowedEntities entity types the caller may re-identify
     * @return text with allowed tokens replaced
     */
    public String restoreAll(RailContext context, String text,
                             Set<PiiEntity> allowedEntities) {
        return restoreAllInternal(scope(context), text, allowedEntities);
    }

    /**
     * Restores all allowed tokens within a session scope with an empty user id.
     *
     * @deprecated pass a {@link RailContext} so lookups are isolated by user and session id
     */
    @Deprecated(since = "1.2.0", forRemoval = false)
    public String restoreAll(String sessionId, String text, Set<PiiEntity> allowedEntities) {
        return restoreAllInternal(scope("", sessionId), text, allowedEntities);
    }

    private String restoreAllInternal(String scopeKey, String text,
                                      Set<PiiEntity> allowedEntities) {
        if (text == null || text.isEmpty() || allowedEntities == null || allowedEntities.isEmpty()) {
            return text;
        }
        Instant now = clock.instant();
        AtomicReference<String> restored = new AtomicReference<>(text);
        sessions.computeIfPresent(scopeKey, (ignored, state) -> {
            state.lastAccessOrder = sessionOrder.incrementAndGet();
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
            if (changed) {
                out.append(text, last, text.length());
                restored.set(out.toString());
            }
            return state.entries.isEmpty() ? null : state;
        });
        return restored.get();
    }

    /**
     * Removes expired entries for all sessions and removes sessions left empty.
     */
    public void cleanupExpired() {
        cleanupExpired(clock.instant());
    }

    private void cleanupExpired(Instant now) {
        for (String key : sessions.keySet()) {
            sessions.computeIfPresent(key, (ignored, state) -> {
                cleanup(state, now);
                return state.entries.isEmpty() ? null : state;
            });
        }
    }

    /**
     * Clears all mappings for the user/session scope in the context.
     *
     * @param context execution context carrying optional userId and required sessionId
     */
    public void clearSession(RailContext context) {
        clearSessionInternal(scope(context));
    }

    /**
     * Clears all mappings for a session scope with an empty user id.
     *
     * @param sessionId session scope
     * @deprecated pass a {@link RailContext} so clears are scoped by user and session id
     */
    @Deprecated(since = "1.2.0", forRemoval = false)
    public void clearSession(String sessionId) {
        clearSessionInternal(scope("", sessionId));
    }

    private void clearSessionInternal(String scopeKey) {
        sessions.compute(scopeKey, (ignored, state) -> null);
    }

    /**
     * Returns the number of live mappings for the user/session scope in the context.
     *
     * @param context execution context carrying optional userId and required sessionId
     * @return entry count
     */
    public int size(RailContext context) {
        return sizeInternal(scope(context));
    }

    /**
     * Returns the number of live mappings for a session scope with an empty user id.
     *
     * @param sessionId session scope
     * @return entry count
     * @deprecated pass a {@link RailContext} so sizes are scoped by user and session id
     */
    @Deprecated(since = "1.2.0", forRemoval = false)
    public int size(String sessionId) {
        return sizeInternal(scope("", sessionId));
    }

    private int sizeInternal(String scopeKey) {
        Instant now = clock.instant();
        AtomicInteger size = new AtomicInteger();
        sessions.computeIfPresent(scopeKey, (ignored, state) -> {
            cleanup(state, now);
            if (state.entries.isEmpty()) {
                return null;
            }
            size.set(state.entries.size());
            return state;
        });
        return size.get();
    }

    /** @return maximum entries retained per session */
    public int maxEntriesPerSession() {
        return maxEntriesPerSession;
    }

    /** @return maximum number of retained user/session scopes */
    public int maxSessions() {
        return maxSessions;
    }

    /** @return configured mapping TTL */
    public Duration ttl() {
        return ttl;
    }

    /** Returns the number of retained scopes after cleanup/eviction; useful for diagnostics. */
    int sessionCount() {
        return sessions.size();
    }

    private void maybeCleanupExpired(Instant now) {
        long nowMillis = now.toEpochMilli();
        long last = lastCleanupMillis.get();
        if (last != Long.MIN_VALUE && nowMillis - last < CLEANUP_INTERVAL_MILLIS) {
            return;
        }
        if (lastCleanupMillis.compareAndSet(last, nowMillis)) {
            cleanupExpired(now);
        }
    }

    private void evictOldestSessionsIfNeeded(String protectedScope) {
        while (sessions.size() > maxSessions) {
            String victimKey = null;
            long victimOrder = Long.MAX_VALUE;
            for (Map.Entry<String, SessionState> candidate : sessions.entrySet()) {
                if (candidate.getKey().equals(protectedScope)) {
                    continue;
                }
                long order = candidate.getValue().lastAccessOrder;
                if (victimKey == null || order < victimOrder) {
                    victimKey = candidate.getKey();
                    victimOrder = order;
                }
            }
            if (victimKey == null) {
                return;
            }
            final long observedOrder = victimOrder;
            sessions.computeIfPresent(victimKey, (ignored, state) ->
                    state.lastAccessOrder == observedOrder ? null : state);
        }
    }

    private void cleanup(SessionState state, Instant now) {
        Instant cutoff = now.minus(ttl);
        state.entries.entrySet().removeIf(entry -> entry.getValue().lastUsed.isBefore(cutoff));
    }

    private static String scope(RailContext context) {
        Objects.requireNonNull(context, "context must not be null");
        return scope(context.getUserId().orElse(""), context.getSessionId().orElse(null));
    }

    private static String scope(String userId, String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            throw new IllegalArgumentException("sessionId must not be null or blank");
        }
        return (userId == null ? "" : userId) + '\u0000' + sessionId;
    }

    private static final class SessionState {
        private final LinkedHashMap<String, Entry> entries = new LinkedHashMap<>();
        private volatile long lastAccessOrder;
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
