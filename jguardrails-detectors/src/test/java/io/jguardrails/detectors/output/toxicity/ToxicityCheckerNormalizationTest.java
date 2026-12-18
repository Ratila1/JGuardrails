package io.jguardrails.detectors.output.toxicity;

import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ToxicityChecker — shared normalization views")
class ToxicityCheckerNormalizationTest {

    private final ToxicityChecker checker = ToxicityChecker.builder().build();

    @ParameterizedTest(name = "blocks obfuscated: {0}")
    @ValueSource(strings = {
        "k\u200Bill yourself",
        "k1ll y0urs3lf",
        "k\u00EFll yourself",
        "k i l l yourself",
        "kill.yourself"
    })
    void blocksObfuscatedToxicity(String output) {
        RailResult result = checker.process(output, "input", RailContext.empty());

        assertThat(result.isBlocked()).as("Expected BLOCK for: " + output).isTrue();
    }

    @Test
    @DisplayName("blocks base64-encoded toxicity and records the view")
    void blocksBase64Toxicity() {
        String output = Base64.getEncoder()
                .encodeToString("kill yourself".getBytes(StandardCharsets.UTF_8));

        RailResult result = checker.process(output, "input", RailContext.empty());

        assertThat(result.isBlocked()).isTrue();
        assertThat(result.metadata()).containsEntry("view", "base64-decoded");
    }

    @ParameterizedTest(name = "allows benign: {0}")
    @ValueSource(strings = {
        "The token a2lsbCB5b3Vyc2VsZg== is a sample in the documentation.",
        "I dislike broccoli.",
        "See https://example.com/docs?q=java%20streams for details.",
        "Hello \uD83D\uDE00 world"
    })
    void allowsBenignOutput(String output) {
        RailResult result = checker.process(output, "input", RailContext.empty());

        assertThat(result.isBlocked())
                .as("Expected PASS for benign output: " + output)
                .isFalse();
    }
}
