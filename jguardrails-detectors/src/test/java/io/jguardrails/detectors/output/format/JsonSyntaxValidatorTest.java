package io.jguardrails.detectors.output.format;

import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("JsonSyntaxValidator")
class JsonSyntaxValidatorTest {

    private final JsonSyntaxValidator validator = JsonSyntaxValidator.builder().build();
    private final RailContext context = RailContext.empty();

    @Test
    @DisplayName("valid JSON object passes")
    void validObject_passes() {
        RailResult result = validator.process("{\"answer\": 42}", "question", context);

        assertThat(result.isPassed()).isTrue();
    }

    @Test
    @DisplayName("valid JSON scalar passes — this validator checks syntax, not shape")
    void validScalar_passes() {
        RailResult result = validator.process("null", "question", context);

        assertThat(result.isPassed()).isTrue();
    }

    @Test
    @DisplayName("malformed JSON is blocked without echoing the response")
    void malformedJson_blocksWithSafeReason() {
        String output = "{\"secret\": \"should-not-appear\"";

        RailResult result = validator.process(output, "question", context);

        assertThat(result.isBlocked()).isTrue();
        assertThat(result.reason()).isEqualTo("LLM response is not valid JSON");
        assertThat(result.reason()).doesNotContain("secret");
    }

    @Test
    @DisplayName("trailing content after a JSON value is blocked")
    void trailingContent_blocks() {
        RailResult result = validator.process("{\"a\": 1} trailing", "question", context);

        assertThat(result.isBlocked()).isTrue();
    }

    @Test
    @DisplayName("oversized JSON strings are blocked by shared read constraints")
    void oversizedString_blocks() {
        String output = "{\"answer\": \"" + "x".repeat(100_001) + "\"}";

        RailResult result = validator.process(output, "question", context);

        assertThat(result.isBlocked()).isTrue();
        assertThat(result.reason()).isEqualTo("LLM response is not valid JSON");
    }

    @Test
    @DisplayName("oversized JSON documents are blocked by shared read constraints")
    void oversizedDocument_blocks() {
        String output = "[" + "1,".repeat(600_000) + "1]";

        RailResult result = validator.process(output, "question", context);

        assertThat(result.isBlocked()).isTrue();
        assertThat(result.reason()).isEqualTo("LLM response is not valid JSON");
    }

    @Test
    @DisplayName("disabled validation passes malformed JSON")
    void disabled_passes() {
        JsonSyntaxValidator disabled = JsonSyntaxValidator.builder()
                .requireValidJson(false)
                .build();

        assertThat(disabled.process("not json", "question", context).isPassed()).isTrue();
    }
}
