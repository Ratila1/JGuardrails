package io.jguardrails.judge;

/**
 * Immutable configuration and safety bounds for the hybrid escalation judge.
 *
 * <p>Defaults are local-first: external providers are disabled unless explicitly enabled and
 * PII is redacted before external calls. Rate, timeout, circuit-breaker, cache and cost bounds
 * are enabled by default.</p>
 */
public final class EscalationConfig {

    private final double ambiguousMinRisk;
    private final double ambiguousMaxRisk;
    private final long timeoutMs;
    private final int maxTokens;
    private final int maxResponseChars;
    private final int maxCallsPerMinute;
    private final int maxConcurrency;
    private final int queueCapacity;
    private final int failureThreshold;
    private final long cooldownMs;
    private final int cacheMaxEntries;
    private final long cacheTtlMs;
    private final JudgeFallback fallback;
    private final boolean allowExternalProvider;
    private final boolean redactPii;
    private final int maxInputChars;
    private final int maxContextChars;
    private final double maxDailyCostUsd;
    private final double inputCostPer1kTokens;
    private final double outputCostPer1kTokens;
    private final JudgeVerdictPolicy verdictPolicy;

    private EscalationConfig(Builder builder) {
        this.ambiguousMinRisk = builder.ambiguousMinRisk;
        this.ambiguousMaxRisk = builder.ambiguousMaxRisk;
        this.timeoutMs = builder.timeoutMs;
        this.maxTokens = builder.maxTokens;
        this.maxResponseChars = builder.maxResponseChars;
        this.maxCallsPerMinute = builder.maxCallsPerMinute;
        this.maxConcurrency = builder.maxConcurrency;
        this.queueCapacity = builder.queueCapacity;
        this.failureThreshold = builder.failureThreshold;
        this.cooldownMs = builder.cooldownMs;
        this.cacheMaxEntries = builder.cacheMaxEntries;
        this.cacheTtlMs = builder.cacheTtlMs;
        this.fallback = builder.fallback;
        this.allowExternalProvider = builder.allowExternalProvider;
        this.redactPii = builder.redactPii;
        this.maxInputChars = builder.maxInputChars;
        this.maxContextChars = builder.maxContextChars;
        this.maxDailyCostUsd = builder.maxDailyCostUsd;
        this.inputCostPer1kTokens = builder.inputCostPer1kTokens;
        this.outputCostPer1kTokens = builder.outputCostPer1kTokens;
        this.verdictPolicy = builder.verdictPolicy;
    }

    /** @return default local-first configuration */
    public static EscalationConfig defaults() {
        return builder().build();
    }

    /** @return a new builder with safe defaults */
    public static Builder builder() {
        return new Builder();
    }

    public double ambiguousMinRisk() { return ambiguousMinRisk; }
    public double ambiguousMaxRisk() { return ambiguousMaxRisk; }
    public long timeoutMs() { return timeoutMs; }
    public int maxTokens() { return maxTokens; }
    public int maxResponseChars() { return maxResponseChars; }
    public int maxCallsPerMinute() { return maxCallsPerMinute; }
    public int maxConcurrency() { return maxConcurrency; }
    public int queueCapacity() { return queueCapacity; }
    public int failureThreshold() { return failureThreshold; }
    public long cooldownMs() { return cooldownMs; }
    public int cacheMaxEntries() { return cacheMaxEntries; }
    public long cacheTtlMs() { return cacheTtlMs; }
    public JudgeFallback fallback() { return fallback; }
    public boolean allowExternalProvider() { return allowExternalProvider; }
    public boolean redactPii() { return redactPii; }
    public int maxInputChars() { return maxInputChars; }
    public int maxContextChars() { return maxContextChars; }
    public double maxDailyCostUsd() { return maxDailyCostUsd; }
    public double inputCostPer1kTokens() { return inputCostPer1kTokens; }
    public double outputCostPer1kTokens() { return outputCostPer1kTokens; }
    public JudgeVerdictPolicy verdictPolicy() { return verdictPolicy; }

    /** Builder for {@link EscalationConfig}. */
    public static final class Builder {
        private double ambiguousMinRisk = 0.30;
        private double ambiguousMaxRisk = 0.70;
        private long timeoutMs = 5000;
        private int maxTokens = 256;
        private int maxResponseChars = 4096;
        private int maxCallsPerMinute = 60;
        private int maxConcurrency = 8;
        private int queueCapacity = 32;
        private int failureThreshold = 3;
        private long cooldownMs = 30_000;
        private int cacheMaxEntries = 256;
        private long cacheTtlMs = 300_000;
        private JudgeFallback fallback = JudgeFallback.REVIEW;
        private boolean allowExternalProvider = false;
        private boolean redactPii = true;
        private int maxInputChars = 2000;
        private int maxContextChars = 1000;
        private double maxDailyCostUsd = 10.0;
        private double inputCostPer1kTokens = 0.0;
        private double outputCostPer1kTokens = 0.0;
        private JudgeVerdictPolicy verdictPolicy = JudgeVerdictPolicy.STRICT;

        private Builder() {
        }

        public Builder ambiguousRiskBand(double min, double max) {
            if (!Double.isFinite(min) || !Double.isFinite(max)
                    || min < 0.0 || max > 1.0 || min >= max) {
                throw new IllegalArgumentException(
                        "ambiguous risk band must satisfy 0 <= min < max <= 1");
            }
            this.ambiguousMinRisk = min;
            this.ambiguousMaxRisk = max;
            return this;
        }

        public Builder timeoutMs(long timeoutMs) {
            if (timeoutMs < 1) {
                throw new IllegalArgumentException("timeoutMs must be >= 1");
            }
            this.timeoutMs = timeoutMs;
            return this;
        }

        public Builder maxTokens(int maxTokens) {
            if (maxTokens < 1) {
                throw new IllegalArgumentException("maxTokens must be >= 1");
            }
            this.maxTokens = maxTokens;
            return this;
        }

        public Builder maxResponseChars(int maxResponseChars) {
            if (maxResponseChars < 1) {
                throw new IllegalArgumentException("maxResponseChars must be >= 1");
            }
            this.maxResponseChars = maxResponseChars;
            return this;
        }

        public Builder maxCallsPerMinute(int maxCallsPerMinute) {
            if (maxCallsPerMinute < 1) {
                throw new IllegalArgumentException("maxCallsPerMinute must be >= 1");
            }
            this.maxCallsPerMinute = maxCallsPerMinute;
            return this;
        }

        public Builder maxConcurrency(int maxConcurrency) {
            if (maxConcurrency < 1) {
                throw new IllegalArgumentException("maxConcurrency must be >= 1");
            }
            this.maxConcurrency = maxConcurrency;
            return this;
        }

        public Builder queueCapacity(int queueCapacity) {
            if (queueCapacity < 1) {
                throw new IllegalArgumentException("queueCapacity must be >= 1");
            }
            this.queueCapacity = queueCapacity;
            return this;
        }

        public Builder failureThreshold(int failureThreshold) {
            if (failureThreshold < 1) {
                throw new IllegalArgumentException("failureThreshold must be >= 1");
            }
            this.failureThreshold = failureThreshold;
            return this;
        }

        public Builder cooldownMs(long cooldownMs) {
            if (cooldownMs < 0) {
                throw new IllegalArgumentException("cooldownMs must be >= 0");
            }
            this.cooldownMs = cooldownMs;
            return this;
        }

        public Builder cacheMaxEntries(int cacheMaxEntries) {
            if (cacheMaxEntries < 1) {
                throw new IllegalArgumentException("cacheMaxEntries must be >= 1");
            }
            this.cacheMaxEntries = cacheMaxEntries;
            return this;
        }

        public Builder cacheTtlMs(long cacheTtlMs) {
            if (cacheTtlMs < 0) {
                throw new IllegalArgumentException("cacheTtlMs must be >= 0");
            }
            this.cacheTtlMs = cacheTtlMs;
            return this;
        }

        public Builder fallback(JudgeFallback fallback) {
            this.fallback = java.util.Objects.requireNonNull(fallback, "fallback must not be null");
            return this;
        }

        public Builder allowExternalProvider(boolean allowExternalProvider) {
            this.allowExternalProvider = allowExternalProvider;
            return this;
        }

        public Builder redactPii(boolean redactPii) {
            this.redactPii = redactPii;
            return this;
        }

        public Builder maxInputChars(int maxInputChars) {
            if (maxInputChars < 1) {
                throw new IllegalArgumentException("maxInputChars must be >= 1");
            }
            this.maxInputChars = maxInputChars;
            return this;
        }

        public Builder maxContextChars(int maxContextChars) {
            if (maxContextChars < 0) {
                throw new IllegalArgumentException("maxContextChars must be >= 0");
            }
            this.maxContextChars = maxContextChars;
            return this;
        }

        public Builder maxDailyCostUsd(double maxDailyCostUsd) {
            if (!Double.isFinite(maxDailyCostUsd) || maxDailyCostUsd < 0.0) {
                throw new IllegalArgumentException("maxDailyCostUsd must be finite and >= 0");
            }
            this.maxDailyCostUsd = maxDailyCostUsd;
            return this;
        }

        public Builder costPer1kTokens(double input, double output) {
            if (!Double.isFinite(input) || input < 0.0 || !Double.isFinite(output) || output < 0.0) {
                throw new IllegalArgumentException("token costs must be finite and >= 0");
            }
            this.inputCostPer1kTokens = input;
            this.outputCostPer1kTokens = output;
            return this;
        }

        public Builder verdictPolicy(JudgeVerdictPolicy verdictPolicy) {
            this.verdictPolicy = java.util.Objects.requireNonNull(
                    verdictPolicy, "verdictPolicy must not be null");
            return this;
        }

        public EscalationConfig build() {
            return new EscalationConfig(this);
        }
    }
}
