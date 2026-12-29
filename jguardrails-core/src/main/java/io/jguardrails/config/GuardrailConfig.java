package io.jguardrails.config;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Root YAML configuration model for JGuardrails.
 *
 * <p>Maps to the {@code jguardrails} key in {@code guardrails.yml}.</p>
 */
public class GuardrailConfig {

    @JsonProperty("fail-strategy")
    private String failStrategy = "closed";

    @JsonProperty("blocked-response")
    private String blockedResponse = "I'm unable to process this request.";

    @JsonProperty("threshold-profile")
    private String thresholdProfile = "balanced";

    @JsonProperty("threshold-profiles")
    private Map<String, ThresholdProfileConfig> thresholdProfiles = new LinkedHashMap<>();

    @JsonProperty("policy")
    private PolicyConfig policy;

    @JsonProperty("tool-guard")
    private ToolGuardConfig toolGuard;

    @JsonProperty("rag-guard")
    private RagGuardConfig ragGuard;

    @JsonProperty("llm-judge")
    private LlmJudgeConfig llmJudge;

    @JsonProperty("input-rails")
    private List<RailDefinition> inputRails = new ArrayList<>();

    @JsonProperty("output-rails")
    private List<RailDefinition> outputRails = new ArrayList<>();

    @JsonProperty("audit")
    private AuditConfig audit = new AuditConfig();

    @JsonProperty("metrics")
    private MetricsConfig metrics = new MetricsConfig();

    // -------------------------------------------------------------------------
    // Getters and setters
    // -------------------------------------------------------------------------

    public String getFailStrategy() { return failStrategy; }
    public void setFailStrategy(String failStrategy) { this.failStrategy = failStrategy; }

    public String getBlockedResponse() { return blockedResponse; }
    public void setBlockedResponse(String blockedResponse) { this.blockedResponse = blockedResponse; }

    public String getThresholdProfile() { return thresholdProfile; }
    public void setThresholdProfile(String thresholdProfile) { this.thresholdProfile = thresholdProfile; }

    public Map<String, ThresholdProfileConfig> getThresholdProfiles() { return thresholdProfiles; }
    public void setThresholdProfiles(Map<String, ThresholdProfileConfig> thresholdProfiles) {
        this.thresholdProfiles = thresholdProfiles;
    }

    public PolicyConfig getPolicy() { return policy; }
    public void setPolicy(PolicyConfig policy) { this.policy = policy; }

    public ToolGuardConfig getToolGuard() { return toolGuard; }
    public void setToolGuard(ToolGuardConfig toolGuard) { this.toolGuard = toolGuard; }

    public RagGuardConfig getRagGuard() { return ragGuard; }
    public void setRagGuard(RagGuardConfig ragGuard) { this.ragGuard = ragGuard; }

    public LlmJudgeConfig getLlmJudge() { return llmJudge; }
    public void setLlmJudge(LlmJudgeConfig llmJudge) { this.llmJudge = llmJudge; }

    public List<RailDefinition> getInputRails() { return inputRails; }
    public void setInputRails(List<RailDefinition> inputRails) { this.inputRails = inputRails; }

    public List<RailDefinition> getOutputRails() { return outputRails; }
    public void setOutputRails(List<RailDefinition> outputRails) { this.outputRails = outputRails; }

    public AuditConfig getAudit() { return audit; }
    public void setAudit(AuditConfig audit) { this.audit = audit; }

    public MetricsConfig getMetrics() { return metrics; }
    public void setMetrics(MetricsConfig metrics) { this.metrics = metrics; }

    /** @return {@code true} if fail-open strategy is configured */
    public boolean isFailOpen() {
        return "open".equalsIgnoreCase(failStrategy);
    }

    // -------------------------------------------------------------------------
    // Nested config classes
    // -------------------------------------------------------------------------

    /** Custom threshold profile definition. */
    public static class ThresholdProfileConfig {
        @JsonProperty("allow-below")
        private Double allowBelow;
        @JsonProperty("block-from")
        private Double blockFrom;

        public Double getAllowBelow() { return allowBelow; }
        public void setAllowBelow(Double allowBelow) { this.allowBelow = allowBelow; }
        public Double getBlockFrom() { return blockFrom; }
        public void setBlockFrom(Double blockFrom) { this.blockFrom = blockFrom; }
    }

    /** Policy loading configuration: default path plus optional per-tenant paths. */
    public static class PolicyConfig {
        private String path;
        @JsonProperty("tenant-paths")
        private Map<String, String> tenantPaths = new LinkedHashMap<>();

        public String getPath() { return path; }
        public void setPath(String path) { this.path = path; }
        public Map<String, String> getTenantPaths() { return tenantPaths; }
        public void setTenantPaths(Map<String, String> tenantPaths) {
            this.tenantPaths = tenantPaths;
        }
    }

    /** Tool-call guard configuration. */
    public static class ToolGuardConfig {
        @JsonProperty("allowed-tools")
        private List<String> allowedTools = new ArrayList<>();
        @JsonProperty("denied-tools")
        private List<String> deniedTools = new ArrayList<>();
        @JsonProperty("required-permissions")
        private Map<String, List<String>> requiredPermissions = new LinkedHashMap<>();
        @JsonProperty("deny-unknown-tools")
        private boolean denyUnknownTools = true;
        @JsonProperty("max-argument-chars")
        private int maxArgumentChars = 8192;

        public List<String> getAllowedTools() { return allowedTools; }
        public void setAllowedTools(List<String> allowedTools) { this.allowedTools = allowedTools; }
        public List<String> getDeniedTools() { return deniedTools; }
        public void setDeniedTools(List<String> deniedTools) { this.deniedTools = deniedTools; }
        public Map<String, List<String>> getRequiredPermissions() { return requiredPermissions; }
        public void setRequiredPermissions(Map<String, List<String>> requiredPermissions) {
            this.requiredPermissions = requiredPermissions;
        }
        public boolean isDenyUnknownTools() { return denyUnknownTools; }
        public void setDenyUnknownTools(boolean denyUnknownTools) {
            this.denyUnknownTools = denyUnknownTools;
        }
        public int getMaxArgumentChars() { return maxArgumentChars; }
        public void setMaxArgumentChars(int maxArgumentChars) {
            this.maxArgumentChars = maxArgumentChars;
        }
    }

    /** RAG retrieved-document guard configuration. */
    public static class RagGuardConfig {
        @JsonProperty("force-untrusted")
        private boolean forceUntrusted = true;

        public boolean isForceUntrusted() { return forceUntrusted; }
        public void setForceUntrusted(boolean forceUntrusted) {
            this.forceUntrusted = forceUntrusted;
        }
    }

    /**
     * Hybrid LLM judge configuration (M7).
     *
     * <p>Local-first by default: {@code provider} defaults to {@code ollama} and external
     * providers require explicit {@code allow-external-provider: true} opt-in.</p>
     */
    public static class LlmJudgeConfig {
        private String provider = "ollama";
        @JsonProperty("api-key")
        private String apiKey;
        private String model = "llama3";
        @JsonProperty("base-url")
        private String baseUrl;
        @JsonProperty("timeout-ms")
        private long timeoutMs = 5000;
        @JsonProperty("max-tokens")
        private int maxTokens = 256;
        @JsonProperty("max-response-chars")
        private int maxResponseChars = 4096;
        @JsonProperty("max-calls-per-minute")
        private int maxCallsPerMinute = 60;
        @JsonProperty("failure-threshold")
        private int failureThreshold = 3;
        @JsonProperty("cooldown-ms")
        private long cooldownMs = 30_000;
        @JsonProperty("cache-max-entries")
        private int cacheMaxEntries = 256;
        @JsonProperty("cache-ttl-ms")
        private long cacheTtlMs = 300_000;
        private String fallback = "review";
        @JsonProperty("ambiguous-min-risk")
        private double ambiguousMinRisk = 0.30;
        @JsonProperty("ambiguous-max-risk")
        private double ambiguousMaxRisk = 0.70;
        @JsonProperty("allow-external-provider")
        private boolean allowExternalProvider = false;
        @JsonProperty("redact-pii")
        private boolean redactPii = true;
        @JsonProperty("max-input-chars")
        private int maxInputChars = 2000;
        @JsonProperty("max-context-chars")
        private int maxContextChars = 1000;
        @JsonProperty("max-daily-cost-usd")
        private double maxDailyCostUsd = 10.0;
        @JsonProperty("input-cost-per-1k-tokens")
        private double inputCostPer1kTokens = 0.0;
        @JsonProperty("output-cost-per-1k-tokens")
        private double outputCostPer1kTokens = 0.0;
        @JsonProperty("prompt-version")
        private String promptVersion = "llm-judge-v1";
        @JsonProperty("verdict-policy")
        private String verdictPolicy = "strict";

        public String getProvider() { return provider; }
        public void setProvider(String provider) { this.provider = provider; }
        public String getApiKey() { return apiKey; }
        public void setApiKey(String apiKey) { this.apiKey = apiKey; }
        public String getModel() { return model; }
        public void setModel(String model) { this.model = model; }
        public String getBaseUrl() { return baseUrl; }
        public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }
        public long getTimeoutMs() { return timeoutMs; }
        public void setTimeoutMs(long timeoutMs) { this.timeoutMs = timeoutMs; }
        public int getMaxTokens() { return maxTokens; }
        public void setMaxTokens(int maxTokens) { this.maxTokens = maxTokens; }
        public int getMaxResponseChars() { return maxResponseChars; }
        public void setMaxResponseChars(int maxResponseChars) { this.maxResponseChars = maxResponseChars; }
        public int getMaxCallsPerMinute() { return maxCallsPerMinute; }
        public void setMaxCallsPerMinute(int maxCallsPerMinute) { this.maxCallsPerMinute = maxCallsPerMinute; }
        public int getFailureThreshold() { return failureThreshold; }
        public void setFailureThreshold(int failureThreshold) { this.failureThreshold = failureThreshold; }
        public long getCooldownMs() { return cooldownMs; }
        public void setCooldownMs(long cooldownMs) { this.cooldownMs = cooldownMs; }
        public int getCacheMaxEntries() { return cacheMaxEntries; }
        public void setCacheMaxEntries(int cacheMaxEntries) { this.cacheMaxEntries = cacheMaxEntries; }
        public long getCacheTtlMs() { return cacheTtlMs; }
        public void setCacheTtlMs(long cacheTtlMs) { this.cacheTtlMs = cacheTtlMs; }
        public String getFallback() { return fallback; }
        public void setFallback(String fallback) { this.fallback = fallback; }
        public double getAmbiguousMinRisk() { return ambiguousMinRisk; }
        public void setAmbiguousMinRisk(double ambiguousMinRisk) { this.ambiguousMinRisk = ambiguousMinRisk; }
        public double getAmbiguousMaxRisk() { return ambiguousMaxRisk; }
        public void setAmbiguousMaxRisk(double ambiguousMaxRisk) { this.ambiguousMaxRisk = ambiguousMaxRisk; }
        public boolean isAllowExternalProvider() { return allowExternalProvider; }
        public void setAllowExternalProvider(boolean allowExternalProvider) { this.allowExternalProvider = allowExternalProvider; }
        public boolean isRedactPii() { return redactPii; }
        public void setRedactPii(boolean redactPii) { this.redactPii = redactPii; }
        public int getMaxInputChars() { return maxInputChars; }
        public void setMaxInputChars(int maxInputChars) { this.maxInputChars = maxInputChars; }
        public int getMaxContextChars() { return maxContextChars; }
        public void setMaxContextChars(int maxContextChars) { this.maxContextChars = maxContextChars; }
        public double getMaxDailyCostUsd() { return maxDailyCostUsd; }
        public void setMaxDailyCostUsd(double maxDailyCostUsd) { this.maxDailyCostUsd = maxDailyCostUsd; }
        public double getInputCostPer1kTokens() { return inputCostPer1kTokens; }
        public void setInputCostPer1kTokens(double inputCostPer1kTokens) { this.inputCostPer1kTokens = inputCostPer1kTokens; }
        public double getOutputCostPer1kTokens() { return outputCostPer1kTokens; }
        public void setOutputCostPer1kTokens(double outputCostPer1kTokens) { this.outputCostPer1kTokens = outputCostPer1kTokens; }
        public String getPromptVersion() { return promptVersion; }
        public void setPromptVersion(String promptVersion) { this.promptVersion = promptVersion; }
        public String getVerdictPolicy() { return verdictPolicy; }
        public void setVerdictPolicy(String verdictPolicy) { this.verdictPolicy = verdictPolicy; }
    }

    /** Audit subsystem configuration. */
    public static class AuditConfig {
        private boolean enabled = true;
        @JsonProperty("log-level")
        private String logLevel = "INFO";
        @JsonProperty("include-original-text")
        private boolean includeOriginalText = false;

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
        public String getLogLevel() { return logLevel; }
        public void setLogLevel(String logLevel) { this.logLevel = logLevel; }
        public boolean isIncludeOriginalText() { return includeOriginalText; }
        public void setIncludeOriginalText(boolean includeOriginalText) {
            this.includeOriginalText = includeOriginalText;
        }
    }

    /** Metrics subsystem configuration. */
    public static class MetricsConfig {
        private boolean enabled = true;

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
    }
}
