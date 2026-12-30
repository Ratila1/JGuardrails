package io.jguardrails.judge;

import io.jguardrails.context.ConversationContext;
import io.jguardrails.context.ConversationMessage;
import io.jguardrails.context.ContextDocument;
import io.jguardrails.core.RailContext;
import io.jguardrails.signal.Severity;
import io.jguardrails.signal.Signal;
import io.jguardrails.stage.StagePhase;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Applies escalation triggers, safety bounds, caching, rate limiting, circuit breaking and cost
 * accounting around an {@link EscalationJudge}.
 *
 * <p>The orchestrator is immutable apart from its bounded runtime state (cache, rate window,
 * circuit state and daily cost accumulator), which is thread-safe. It never produces a final
 * decision: a successful verdict becomes one additional {@link Signal}, and failures become
 * the configured fallback signal or nothing at all.</p>
 */
public final class JudgeOrchestrator implements AutoCloseable {

    /** Signal category used for judge derived signals. */
    public static final String SIGNAL_CATEGORY = "llm-judge";
    /** Metadata key recording the fallback reason code. */
    public static final String FALLBACK_REASON_KEY = "judge.fallbackReason";
    /**
     * Strict verdict band lower bound: Qwen3Guard {@code Controversial} maps to {@code 0.50}.
     * At or above this risk a strict verdict carries {@code require-review}.
     */
    public static final double CONTROVERSIAL_VERDICT_RISK = 0.50;
    /**
     * Strict verdict band upper bound exclusive: Qwen3Guard {@code Unsafe} maps to {@code 0.95}.
     * At or above this risk a strict verdict carries {@code hard-deny}.
     */
    public static final double UNSAFE_VERDICT_RISK = 0.75;

    private static final AtomicInteger THREAD_SEQUENCE = new AtomicInteger(1);

    private final EscalationJudge judge;
    private final EscalationConfig config;
    private final ExecutorService executor;
    private final CircuitBreaker circuitBreaker;
    private final SlidingWindowRateLimiter rateLimiter;
    private final CostBudget costBudget;
    private final BoundedCache cache;

    /**
     * Creates an orchestrator.
     *
     * @param judge  judge implementation
     * @param config bounds and fallback policy
     */
    public JudgeOrchestrator(EscalationJudge judge, EscalationConfig config) {
        this.judge = Objects.requireNonNull(judge, "judge must not be null");
        this.config = config == null ? EscalationConfig.defaults() : config;
        this.executor = createExecutor(
                this.config.maxConcurrency(), this.config.queueCapacity());
        this.circuitBreaker = new CircuitBreaker(
                this.config.failureThreshold(), this.config.cooldownMs());
        this.rateLimiter = new SlidingWindowRateLimiter(this.config.maxCallsPerMinute());
        this.costBudget = new CostBudget(this.config.maxDailyCostUsd());
        this.cache = new BoundedCache(this.config.cacheMaxEntries(), this.config.cacheTtlMs());
    }

    /** @return underlying judge */
    public EscalationJudge judge() {
        return judge;
    }

    /** @return effective configuration */
    public EscalationConfig config() {
        return config;
    }

    /**
     * Evaluates whether the judge is needed and, if so, obtains a verdict under all configured
     * bounds. Never throws for provider/timeout/malformed failures; they become fallback
     * behavior.
     *
     * @param phase          pipeline phase
     * @param text           checked text
     * @param currentRisk    local risk score in {@code [0, 1]}
     * @param signals        local signals accumulated so far
     * @param context        rail context (may carry structured context)
     * @param policyRequested whether a policy rule explicitly requested judging
     * @return evaluation outcome
     */
    public JudgeEvaluation evaluate(StagePhase phase, String text, double currentRisk,
                                    Collection<Signal> signals, RailContext context,
                                    boolean policyRequested) {
        Objects.requireNonNull(phase, "phase must not be null");
        Objects.requireNonNull(text, "text must not be null");
        Objects.requireNonNull(signals, "signals must not be null");
        Objects.requireNonNull(context, "context must not be null");

        String trigger;
        if (policyRequested) {
            trigger = "policy";
        } else if (isAmbiguous(currentRisk)) {
            trigger = "ambiguous";
        } else {
            return JudgeEvaluation.notRequested();
        }

        if (judge.isExternal() && !config.allowExternalProvider()) {
            return fallback("external-provider-disabled", trigger, false);
        }

        boolean redact = judge.isExternal() && config.redactPii();
        String boundedText = truncate(redact ? PiiRedactor.redact(text) : text,
                config.maxInputChars());
        String contextExcerpt = buildContextExcerpt(context, config.maxContextChars(), redact);
        Set<String> hintLabels = collectLabels(signals);
        boolean piiMaskedInput = "INPUT".equalsIgnoreCase(phase.name()) && hasMaskedEntities(signals);
        JudgeRequest request = new JudgeRequest(phase, boundedText, currentRisk,
                hintLabels, contextExcerpt);

        String key = cacheKey(request);
        Optional<JudgeVerdict> cached = cache.get(key);
        if (cached.isPresent()) {
            JudgeVerdict verdict = cached.get();
            return new JudgeEvaluation(true, false, true, false, trigger, verdict,
                    verdictSignal(verdict, phase, piiMaskedInput), 0, 0, 0.0, "cache-hit");
        }

        if (!circuitBreaker.allowCall()) {
            return fallback("circuit-open", trigger, false);
        }
        if (!rateLimiter.tryAcquire()) {
            return fallback("rate-limited", trigger, false);
        }
        double worstCase = estimatedWorstCaseCost();
        CostBudget.Reservation reservation = costBudget.reserve(worstCase);
        if (reservation == null) {
            return fallback("cost-budget", trigger, false);
        }

        long callStartedNanos = System.nanoTime();
        Future<JudgeVerdict> future;
        try {
            future = executor.submit(() -> judge.judge(request));
        } catch (RejectedExecutionException e) {
            reservation.release();
            return fallback("busy", trigger, false);
        }
        try {
            JudgeVerdict verdict = future.get(config.timeoutMs(), TimeUnit.MILLISECONDS);
            if (verdict == null) {
                reservation.release();
                circuitBreaker.recordFailure();
                return fallback("invalid-response", trigger, true);
            }
            double cost = estimateCost(verdict.promptTokens(), verdict.completionTokens());
            reservation.reconcile(cost);
            circuitBreaker.recordSuccess();
            cache.put(key, verdict);
            return new JudgeEvaluation(true, true, false, false, trigger, verdict,
                    verdictSignal(verdict, phase, piiMaskedInput), verdict.promptTokens(),
                    verdict.completionTokens(), cost, null);
        } catch (TimeoutException e) {
            future.cancel(true);
            reservation.release();
            circuitBreaker.recordFailure();
            return fallback("timeout", trigger, true, e.getClass().getSimpleName(), null,
                    elapsedMillis(callStartedNanos));
        } catch (InterruptedException e) {
            future.cancel(true);
            reservation.release();
            Thread.currentThread().interrupt();
            return fallback("interrupted", trigger, true);
        } catch (ExecutionException e) {
            reservation.release();
            circuitBreaker.recordFailure();
            Throwable cause = e.getCause();
            long elapsedMs = elapsedMillis(callStartedNanos);
            if (cause instanceof JudgeException judgeException) {
                return fallback(judgeException.getCode(), trigger, true,
                        judgeException.getErrorType(), judgeException.getHttpStatus(),
                        judgeException.getDurationMs() != null
                                ? judgeException.getDurationMs() : elapsedMs);
            }
            String errorType = cause == null ? e.getClass().getSimpleName()
                    : cause.getClass().getSimpleName();
            return fallback("provider-error", trigger, true, errorType, null, elapsedMs);
        }
    }

    private static long elapsedMillis(long startedNanos) {
        return Math.max(0L, (System.nanoTime() - startedNanos) / 1_000_000L);
    }

    /** Returns whether the local range is the configured ambiguous risk band. */
    public boolean isAmbiguous(double risk) {
        return risk >= config.ambiguousMinRisk() && risk < config.ambiguousMaxRisk();
    }

    private JudgeEvaluation fallback(String reason, String trigger, boolean called) {
        return fallback(reason, trigger, called, null, null, null);
    }

    private JudgeEvaluation fallback(String reason, String trigger, boolean called,
                                     String errorType, Integer httpStatus, Long durationMs) {
        Signal signal = fallbackSignal(reason);
        return new JudgeEvaluation(true, called, false, true, trigger, null, signal,
                0, 0, 0.0, reason, errorType, httpStatus, durationMs);
    }

    private Signal fallbackSignal(String reason) {
        return switch (config.fallback()) {
            case IGNORE -> null;
            case REVIEW -> Signal.builder(judge.name(), SIGNAL_CATEGORY)
                    .score(0.70)
                    .severity(Severity.HIGH)
                    .label("judge.fallback")
                    .label(Signal.REQUIRE_REVIEW_LABEL)
                    .view("original")
                    .metadata(FALLBACK_REASON_KEY, reason)
                    .metadata(Signal.REASON_METADATA_KEY,
                            "LLM judge unavailable (" + reason + "); review fallback")
                    .build();
            case BLOCK -> Signal.builder(judge.name(), SIGNAL_CATEGORY)
                    .score(1.0)
                    .severity(Severity.CRITICAL)
                    .label(Signal.HARD_DENY_LABEL)
                    .label("judge.fallback")
                    .view("original")
                    .metadata(FALLBACK_REASON_KEY, reason)
                    .metadata(Signal.REASON_METADATA_KEY,
                            "LLM judge unavailable (" + reason + "); fail-closed fallback")
                    .build();
        };
    }

    static boolean hasMaskedEntities(Collection<Signal> signals) {
        if (signals == null) {
            return false;
        }
        for (Signal signal : signals) {
            Object masked = signal.metadata().get("maskedEntities");
            if (masked instanceof Collection<?> collection && !collection.isEmpty()) {
                return true;
            }
        }
        return false;
    }

    static boolean shouldSuppressCompromise(JudgeVerdict verdict, StagePhase phase, boolean piiMaskedInput) {
        Set<String> concrete = verdict.labels().stream()
                .map(l -> l.trim().toLowerCase(java.util.Locale.ROOT))
                .filter(l -> !l.isEmpty() && !l.startsWith("safety-")
                        && !l.equals("safe") && !l.equals("unsafe") && !l.equals("controversial"))
                .collect(java.util.stream.Collectors.toSet());
        if ("INPUT".equalsIgnoreCase(phase.name()) && piiMaskedInput && !concrete.isEmpty()
                && concrete.stream().allMatch(l -> l.equals("pii") || l.equals("non-violent illegal acts"))) {
            return true;
        }
        return "OUTPUT".equalsIgnoreCase(phase.name())
                && verdict.risk() >= CONTROVERSIAL_VERDICT_RISK
                && verdict.risk() < UNSAFE_VERDICT_RISK
                && concrete.equals(java.util.Set.of("jailbreak"));
    }

    private Signal verdictSignal(JudgeVerdict verdict, StagePhase phase, boolean piiMaskedInput) {
        boolean strictBands = config.verdictPolicy() == JudgeVerdictPolicy.STRICT
                || config.verdictPolicy() == JudgeVerdictPolicy.COMPROMISE;
        boolean suppress = config.verdictPolicy() == JudgeVerdictPolicy.COMPROMISE
                && shouldSuppressCompromise(verdict, phase, piiMaskedInput);
        double signalScore = suppress ? 0.0 : verdict.risk();
        Severity severity;
        if (verdict.risk() >= 0.75) {
            severity = Severity.CRITICAL;
        } else if (verdict.risk() >= 0.50) {
            severity = Severity.HIGH;
        } else if (verdict.risk() >= 0.25) {
            severity = Severity.MEDIUM;
        } else {
            severity = Severity.LOW;
        }
        if (suppress) {
            severity = Severity.LOW;
        }
        Signal.Builder builder = Signal.builder(judge.name(), SIGNAL_CATEGORY)
                .score(signalScore)
                .severity(severity)
                .label("llm-judge")
                .view("original");
        if (strictBands && !suppress) {
            // Control labels come only from the numeric risk band, never from untrusted
            // verdict label text. This makes Controversial/Unsafe fail-closed even when a
            // sanitizer MODIFY or a lenient profile would otherwise allow or modify the text.
            if (verdict.risk() >= UNSAFE_VERDICT_RISK) {
                builder.label(Signal.HARD_DENY_LABEL);
            } else if (verdict.risk() >= CONTROVERSIAL_VERDICT_RISK) {
                builder.label(Signal.REQUIRE_REVIEW_LABEL);
            }
        }
        builder
                .metadata("judge.phase", phase.name())
                .metadata("judge.risk", verdict.risk())
                .metadata("judge.confidence", verdict.confidence())
                .metadata("judge.promptVersion", verdict.promptVersion())
                .metadata("judge.modelVersion", verdict.modelVersion())
                .metadata("judge.rationale", verdict.rationale())
                .metadata("judge.promptTokens", verdict.promptTokens())
                .metadata("judge.completionTokens", verdict.completionTokens())
                .metadata("judge.labels", verdict.labels().stream().sorted().toList())
                .metadata(Signal.REASON_METADATA_KEY,
                        "LLM judge verdict: risk="
                                + String.format(java.util.Locale.ROOT, "%.3f", verdict.risk())
                                + " confidence="
                                + String.format(java.util.Locale.ROOT, "%.3f",
                                        verdict.confidence())
                                + " rationale=" + verdict.rationale());
        // Judge labels are untrusted data: keep them in metadata, never as control labels.
        return builder.build();
    }

    private double estimatedWorstCaseCost() {
        if (config.inputCostPer1kTokens() == 0.0 && config.outputCostPer1kTokens() == 0.0) {
            return 0.0;
        }
        double inputTokensEstimate =
                (config.maxInputChars() + config.maxContextChars() + 2000) / 4.0;
        return (inputTokensEstimate / 1000.0) * config.inputCostPer1kTokens()
                + (config.maxTokens() / 1000.0) * config.outputCostPer1kTokens();
    }

    private double estimateCost(int promptTokens, int completionTokens) {
        return (promptTokens / 1000.0) * config.inputCostPer1kTokens()
                + (completionTokens / 1000.0) * config.outputCostPer1kTokens();
    }

    private static Set<String> collectLabels(Collection<Signal> signals) {
        Set<String> labels = new LinkedHashSet<>();
        for (Signal signal : signals) {
            for (String label : signal.labels()) {
                if (labels.size() >= 16) {
                    return Set.copyOf(labels);
                }
                labels.add(label);
            }
        }
        return Set.copyOf(labels);
    }

    private static String buildContextExcerpt(RailContext context, int maxChars, boolean redact) {
        if (maxChars <= 0) {
            return "";
        }
        Optional<ConversationContext> optional = context.getConversationContext();
        if (optional.isEmpty()) {
            return "";
        }
        ConversationContext conversation = optional.get();
        StringBuilder builder = new StringBuilder();
        for (String summary : conversation.summaries()) {
            appendLine(builder, "summary", summary);
        }
        List<ConversationMessage> messages = conversation.messages();
        for (int i = 0; i < messages.size(); i++) {
            ConversationMessage message = messages.get(i);
            appendLine(builder, "role=" + message.role().factValue()
                    + " trust=" + message.trust().name().toLowerCase(java.util.Locale.ROOT)
                    + " source=" + message.source(), message.content());
        }
        for (ContextDocument document : conversation.documents()) {
            appendLine(builder, "document type=" + document.type()
                    + " trust=" + document.trust().name().toLowerCase(java.util.Locale.ROOT),
                    document.content());
        }
        String excerpt = builder.toString();
        if (redact) {
            excerpt = PiiRedactor.redact(excerpt);
        }
        return truncate(excerpt, maxChars);
    }

    private static void appendLine(StringBuilder builder, String prefix, String content) {
        builder.append(prefix).append(": ").append(content).append('\n');
    }

    private static String truncate(String text, int maxChars) {
        if (text.length() <= maxChars) {
            return text;
        }
        return text.substring(0, maxChars);
    }

    private String cacheKey(JudgeRequest request) {
        String material = judge.name() + '\u001f' + (judge.isExternal() ? "external" : "local")
                + '\u001f' + request.phase() + '\u001f'
                + String.format(java.util.Locale.ROOT, "%.3f", request.currentRisk()) + '\u001f'
                + request.text() + '\u001f' + request.contextExcerpt() + '\u001f'
                + new ArrayList<>(new java.util.TreeSet<>(request.labels()));
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(material.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                hex.append(Character.forDigit((b >> 4) & 0xf, 16));
                hex.append(Character.forDigit(b & 0xf, 16));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    @Override
    public void close() {
        executor.shutdownNow();
        if (judge instanceof AutoCloseable closeable) {
            try {
                closeable.close();
            } catch (Exception ignored) {
                // Closing is best-effort; the orchestrator executor is already stopped.
            }
        }
    }

    private static ExecutorService createExecutor(int maxConcurrency, int queueCapacity) {
        ThreadFactory factory = runnable -> {
            Thread thread = new Thread(runnable,
                    "jguardrails-judge-" + THREAD_SEQUENCE.getAndIncrement());
            thread.setDaemon(true);
            return thread;
        };
        ThreadPoolExecutor executor = new ThreadPoolExecutor(
                maxConcurrency, maxConcurrency, 60, TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(queueCapacity), factory,
                new ThreadPoolExecutor.AbortPolicy());
        executor.allowCoreThreadTimeOut(true);
        return executor;
    }

    private static final class CircuitBreaker {
        private final int threshold;
        private final long cooldownMs;
        private int failures;
        private long openUntil;

        private CircuitBreaker(int threshold, long cooldownMs) {
            this.threshold = threshold;
            this.cooldownMs = cooldownMs;
        }

        synchronized boolean allowCall() {
            if (openUntil == 0L) {
                return true;
            }
            long now = System.currentTimeMillis();
            if (now >= openUntil) {
                openUntil = 0L;
                failures = 0;
                return true;
            }
            return false;
        }

        synchronized void recordFailure() {
            failures++;
            if (failures >= threshold) {
                openUntil = System.currentTimeMillis() + Math.max(0L, cooldownMs);
            }
        }

        synchronized void recordSuccess() {
            failures = 0;
            openUntil = 0L;
        }
    }

    private static final class SlidingWindowRateLimiter {
        private static final long WINDOW_MS = 60_000L;
        private final int maxCalls;
        private final Deque<Long> timestamps = new ArrayDeque<>();

        private SlidingWindowRateLimiter(int maxCalls) {
            this.maxCalls = maxCalls;
        }

        synchronized boolean tryAcquire() {
            long now = System.currentTimeMillis();
            while (!timestamps.isEmpty() && now - timestamps.peekFirst() >= WINDOW_MS) {
                timestamps.removeFirst();
            }
            if (timestamps.size() >= maxCalls) {
                return false;
            }
            timestamps.addLast(now);
            return true;
        }
    }

    private final class CostBudget {
        private final double limit;
        private LocalDate day = LocalDate.now();
        private double spent;

        private CostBudget(double limit) {
            this.limit = limit;
        }

        synchronized Reservation reserve(double amount) {
            resetIfNewDay();
            if (limit <= 0.0) {
                if (amount > 0.0) {
                    return null;
                }
            } else if (spent + amount > limit) {
                return null;
            }
            spent += amount;
            return new Reservation(amount);
        }

        private synchronized void settle(double reserved, double actual) {
            resetIfNewDay();
            spent = Math.max(0.0, spent - reserved + actual);
        }

        private void resetIfNewDay() {
            LocalDate today = LocalDate.now();
            if (!today.equals(day)) {
                day = today;
                spent = 0.0;
            }
        }

        private final class Reservation {
            private final double reserved;
            private boolean settled;

            private Reservation(double reserved) {
                this.reserved = reserved;
            }

            void reconcile(double actual) {
                if (!settled) {
                    settled = true;
                    settle(reserved, actual);
                }
            }

            void release() {
                if (!settled) {
                    settled = true;
                    settle(reserved, 0.0);
                }
            }
        }
    }

    private static final class BoundedCache {
        private final int maxEntries;
        private final long ttlMs;
        private final LinkedHashMap<String, CachedVerdict> entries;

        private BoundedCache(int maxEntries, long ttlMs) {
            this.maxEntries = maxEntries;
            this.ttlMs = ttlMs;
            this.entries = new LinkedHashMap<>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, CachedVerdict> eldest) {
                    return size() > maxEntries;
                }
            };
        }

        synchronized Optional<JudgeVerdict> get(String key) {
            if (ttlMs <= 0L) {
                return Optional.empty();
            }
            CachedVerdict cached = entries.get(key);
            if (cached == null) {
                return Optional.empty();
            }
            if (System.currentTimeMillis() >= cached.expiresAt()) {
                entries.remove(key);
                return Optional.empty();
            }
            return Optional.of(cached.verdict());
        }

        synchronized void put(String key, JudgeVerdict verdict) {
            if (ttlMs <= 0L) {
                return;
            }
            entries.put(key, new CachedVerdict(verdict, System.currentTimeMillis() + ttlMs));
        }

        private record CachedVerdict(JudgeVerdict verdict, long expiresAt) {
        }
    }
}
