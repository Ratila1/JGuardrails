package io.jguardrails.llm;

import io.jguardrails.config.GuardrailConfig;
import io.jguardrails.core.GuardrailException;
import io.jguardrails.judge.EscalationConfig;
import io.jguardrails.judge.EscalationJudge;
import io.jguardrails.judge.JudgeFallback;
import io.jguardrails.judge.JudgeVerdictPolicy;

import java.net.URI;
import java.util.Locale;

/**
 * Builds a configured {@link LlmJudge} and its {@link EscalationConfig} from YAML/Spring
 * configuration with fail-closed validation.
 */
public final class LlmJudgeFactory {

    private LlmJudgeFactory() {
    }

    /**
     * Creates the judge and bounds from configuration.
     *
     * @param config llm-judge configuration
     * @return configured judge and escalation bounds
     * @throws GuardrailException when configuration is invalid or external use is not opted in
     */
    public static Result create(GuardrailConfig.LlmJudgeConfig config) {
        if (config == null) {
            throw new GuardrailException("llm-judge configuration must not be null");
        }
        String provider = trimOrDefault(config.getProvider(), "ollama")
                .toLowerCase(Locale.ROOT);
        long timeoutMs = config.getTimeoutMs();
        if (timeoutMs < 1 || timeoutMs > Integer.MAX_VALUE) {
            throw new GuardrailException(
                    "llm-judge.timeout-ms must be between 1 and " + Integer.MAX_VALUE);
        }
        if (config.getPromptVersion() == null || config.getPromptVersion().isBlank()) {
            throw new GuardrailException("llm-judge.prompt-version must not be blank");
        }

        String defaultBaseUrl;
        String defaultModel;
        switch (provider) {
            case "ollama" -> {
                defaultBaseUrl = "http://localhost:11434";
                defaultModel = "llama3";
            }
            case "openai" -> {
                defaultBaseUrl = "https://api.openai.com/v1";
                defaultModel = "gpt-4o-mini";
            }
            default -> throw new GuardrailException(
                    "Unknown llm-judge provider '" + provider
                            + "'. Supported providers: ollama, openai");
        }

        String baseUrl = trimOrDefault(config.getBaseUrl(), defaultBaseUrl);
        String model = trimOrDefault(config.getModel(), defaultModel);
        boolean localEndpoint = isLocalEndpoint(baseUrl);
        boolean external = !"ollama".equals(provider) || !localEndpoint;
        if (external && !config.isAllowExternalProvider()) {
            throw new GuardrailException(
                    "llm-judge provider '" + provider + "' uses an external endpoint; "
                            + "set jguardrails.llm-judge.allow-external-provider=true explicitly "
                            + "to opt in");
        }

        LlmClient client;
        if ("openai".equals(provider)) {
            if (config.getApiKey() == null || config.getApiKey().isBlank()) {
                throw new GuardrailException(
                        "llm-judge.api-key is required for provider 'openai'");
            }
            client = OpenAiClient.builder()
                    .apiKey(config.getApiKey())
                    .baseUrl(baseUrl)
                    .model(model)
                    .timeoutMs((int) timeoutMs)
                    .requestTimeoutMs((int) timeoutMs)
                    .build();
        } else {
            client = OllamaClient.builder()
                    .baseUrl(baseUrl)
                    .model(model)
                    .timeoutMs((int) timeoutMs)
                    .build();
        }

        LlmJudge judge = LlmJudge.builder(client)
                .model(model)
                .promptVersion(config.getPromptVersion())
                .maxTokens(config.getMaxTokens())
                .maxResponseChars(config.getMaxResponseChars())
                .maxInputChars(config.getMaxInputChars())
                .maxContextChars(config.getMaxContextChars())
                .external(external)
                .build();

        EscalationConfig bounds;
        try {
            bounds = EscalationConfig.builder()
                    .ambiguousRiskBand(config.getAmbiguousMinRisk(), config.getAmbiguousMaxRisk())
                    .timeoutMs(timeoutMs)
                    .maxTokens(config.getMaxTokens())
                    .maxResponseChars(config.getMaxResponseChars())
                    .maxCallsPerMinute(config.getMaxCallsPerMinute())
                    .failureThreshold(config.getFailureThreshold())
                    .cooldownMs(config.getCooldownMs())
                    .cacheMaxEntries(config.getCacheMaxEntries())
                    .cacheTtlMs(config.getCacheTtlMs())
                    .fallback(parseFallback(config.getFallback()))
                    .allowExternalProvider(config.isAllowExternalProvider())
                    .redactPii(config.isRedactPii())
                    .maxInputChars(config.getMaxInputChars())
                    .maxContextChars(config.getMaxContextChars())
                    .maxDailyCostUsd(config.getMaxDailyCostUsd())
                    .costPer1kTokens(config.getInputCostPer1kTokens(),
                            config.getOutputCostPer1kTokens())
                    .verdictPolicy(parseVerdictPolicy(config.getVerdictPolicy()))
                    .build();
        } catch (IllegalArgumentException e) {
            throw new GuardrailException(
                    "Invalid llm-judge configuration: " + e.getMessage(), e);
        }
        return new Result(judge, bounds);
    }

    private static JudgeFallback parseFallback(String value) {
        if (value == null || value.isBlank()) {
            return JudgeFallback.REVIEW;
        }
        try {
            return JudgeFallback.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new GuardrailException(
                    "Invalid llm-judge.fallback '" + value
                            + "'. Supported values: ignore, review, block");
        }
    }

    private static JudgeVerdictPolicy parseVerdictPolicy(String value) {
        if (value == null || value.isBlank()) {
            return JudgeVerdictPolicy.STRICT;
        }
        String normalized = value.trim().toLowerCase(Locale.ROOT).replace('_', '-');
        return switch (normalized) {
            case "strict" -> JudgeVerdictPolicy.STRICT;
            case "compromise" -> JudgeVerdictPolicy.COMPROMISE;
                case "score-only" -> JudgeVerdictPolicy.SCORE_ONLY;
            default -> throw new GuardrailException(
                    "Invalid llm-judge.verdict-policy '" + value
                            + "'. Supported values: strict, compromise, score-only");
        };
    }

    private static boolean isLocalEndpoint(String baseUrl) {
        try {
            URI uri = URI.create(baseUrl);
            String host = uri.getHost();
            if (host == null) {
                return false;
            }
            String normalized = host.toLowerCase(Locale.ROOT);
            return "localhost".equals(normalized)
                    || "127.0.0.1".equals(normalized)
                    || "::1".equals(normalized)
                    || "[::1]".equals(normalized);
        } catch (IllegalArgumentException e) {
            throw new GuardrailException("Invalid llm-judge.base-url '" + baseUrl + "'", e);
        }
    }

    private static String trimOrDefault(String value, String defaultValue) {
        return value == null || value.isBlank() ? defaultValue : value.trim();
    }

    /**
     * Configured judge and bounds.
     *
     * @param judge escalation judge
     * @param config escalation bounds and fallback behavior
     */
    public record Result(EscalationJudge judge, EscalationConfig config) {
    }
}
