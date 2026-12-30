package io.jguardrails.llm;

import io.jguardrails.config.GuardrailConfig;
import io.jguardrails.core.GuardrailException;
import io.jguardrails.judge.JudgeFallback;
import io.jguardrails.judge.JudgeVerdictPolicy;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("LlmJudgeFactory (M7)")
class LlmJudgeFactoryTest {

    @Test
    @DisplayName("defaults are local-first ollama with external providers disabled")
    void localFirstDefaults() {
        GuardrailConfig.LlmJudgeConfig config = new GuardrailConfig.LlmJudgeConfig();

        LlmJudgeFactory.Result result = LlmJudgeFactory.create(config);

        assertThat(result.judge()).isInstanceOf(LlmJudge.class);
        assertThat(result.judge().isExternal()).isFalse();
        assertThat(result.config().allowExternalProvider()).isFalse();
        assertThat(result.config().redactPii()).isTrue();
        assertThat(result.config().fallback()).isEqualTo(JudgeFallback.REVIEW);
        assertThat(result.config().verdictPolicy()).isEqualTo(JudgeVerdictPolicy.STRICT);
        assertThat(result.config().ambiguousMinRisk()).isEqualTo(0.30);
        assertThat(result.config().ambiguousMaxRisk()).isEqualTo(0.70);
    }

    @Test
    @DisplayName("verdict-policy is explicit and invalid values fail closed at startup")
    void verdictPolicyConfiguration() {
        GuardrailConfig.LlmJudgeConfig config = new GuardrailConfig.LlmJudgeConfig();
        config.setVerdictPolicy("score-only");
        assertThat(LlmJudgeFactory.create(config).config().verdictPolicy())
                .isEqualTo(JudgeVerdictPolicy.SCORE_ONLY);
        config.setVerdictPolicy("score_only");
        assertThat(LlmJudgeFactory.create(config).config().verdictPolicy())
                .isEqualTo(JudgeVerdictPolicy.SCORE_ONLY);

        GuardrailConfig.LlmJudgeConfig invalid = new GuardrailConfig.LlmJudgeConfig();
        invalid.setVerdictPolicy("maybe");
        assertThatThrownBy(() -> LlmJudgeFactory.create(invalid))
                .isInstanceOf(GuardrailException.class)
                .hasMessageContaining("Invalid llm-judge.verdict-policy");
    }

    @Test
    @DisplayName("external providers require explicit opt-in and API key")
    void externalProviderOptIn() {
        GuardrailConfig.LlmJudgeConfig config = new GuardrailConfig.LlmJudgeConfig();
        config.setProvider("openai");
        config.setModel("gpt-4o-mini");
        config.setApiKey("test-key");

        assertThatThrownBy(() -> LlmJudgeFactory.create(config))
                .isInstanceOf(GuardrailException.class)
                .hasMessageContaining("allow-external-provider");

        config.setAllowExternalProvider(true);
        LlmJudgeFactory.Result result = LlmJudgeFactory.create(config);
        assertThat(result.judge().isExternal()).isTrue();
        assertThat(result.config().allowExternalProvider()).isTrue();
    }

    @Test
    @DisplayName("remote ollama endpoint is also treated as external and needs opt-in")
    void remoteOllamaNeedsOptIn() {
        GuardrailConfig.LlmJudgeConfig config = new GuardrailConfig.LlmJudgeConfig();
        config.setProvider("ollama");
        config.setBaseUrl("https://ollama.example.com");
        assertThatThrownBy(() -> LlmJudgeFactory.create(config))
                .isInstanceOf(GuardrailException.class)
                .hasMessageContaining("allow-external-provider");

        config.setAllowExternalProvider(true);
        LlmJudgeFactory.Result result = LlmJudgeFactory.create(config);
        assertThat(result.judge().isExternal()).isTrue();
    }

    @Test
    @DisplayName("invalid provider, fallback and bounds fail closed at startup")
    void invalidConfigurationFails() {
        GuardrailConfig.LlmJudgeConfig unknownProvider = new GuardrailConfig.LlmJudgeConfig();
        unknownProvider.setProvider("unknown");
        assertThatThrownBy(() -> LlmJudgeFactory.create(unknownProvider))
                .isInstanceOf(GuardrailException.class)
                .hasMessageContaining("Unknown llm-judge provider");

        GuardrailConfig.LlmJudgeConfig badFallback = new GuardrailConfig.LlmJudgeConfig();
        badFallback.setFallback("maybe");
        assertThatThrownBy(() -> LlmJudgeFactory.create(badFallback))
                .isInstanceOf(GuardrailException.class)
                .hasMessageContaining("Invalid llm-judge.fallback");

        GuardrailConfig.LlmJudgeConfig badBand = new GuardrailConfig.LlmJudgeConfig();
        badBand.setAmbiguousMinRisk(0.8);
        badBand.setAmbiguousMaxRisk(0.2);
        assertThatThrownBy(() -> LlmJudgeFactory.create(badBand))
                .isInstanceOf(GuardrailException.class)
                .hasMessageContaining("Invalid llm-judge configuration");
    }
}
