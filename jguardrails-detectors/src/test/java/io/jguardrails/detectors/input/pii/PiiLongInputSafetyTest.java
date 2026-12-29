package io.jguardrails.detectors.input.pii;

import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("PII long-input regex safety")
class PiiLongInputSafetyTest {

    private final PiiMasker masker = PiiMasker.builder().build();
    private final RailContext context = RailContext.empty();

    @Test
    @Timeout(value = 15, unit = TimeUnit.SECONDS)
    @DisplayName("long input with PII at both ends is masked without catastrophic backtracking")
    void longInputWithPiiAtEnds() {
        String prefix = "Client contact: alice@example.com, phone +7 (495) 123-45-67. ";
        String filler = "The quarterly report summarizes regional progress and open follow-up items. ";
        StringBuilder text = new StringBuilder(prefix);
        while (text.length() < 40_000 - 120) {
            text.append(filler);
        }
        text.append(" Passport 73 31 987673 was checked by Ivan.");
        RailResult result = masker.process(text.toString(), context);

        assertThat(result.isModified()).isTrue();
        assertThat(result.text())
                .doesNotContain("alice@example.com")
                .doesNotContain("+7 (495) 123-45-67")
                .doesNotContain("73 31 987673")
                .contains("[EMAIL REDACTED]")
                .contains("[PHONE REDACTED]")
                .contains("[PASSPORT REDACTED]");
    }

    @Test
    @Timeout(value = 15, unit = TimeUnit.SECONDS)
    @DisplayName("long adversarial near-miss inputs complete without pathological backtracking")
    void adversarialNearMissInputs() {
        String[] inputs = {
                "password ".repeat(4_000),
                "key ".repeat(8_000),
                "http://".repeat(5_000),
                "word ".repeat(8_000),
                "1 ".repeat(16_000),
                "a".repeat(64_000),
                "123-45-67 ".repeat(4_000),
                "secret=\"".repeat(4_000),
                "Bearer ".repeat(5_000),
                "eyJAAAAAAAA.AAAAAAAAA.AAAAAAAAA ".repeat(1_200)
        };
        for (String input : inputs) {
            RailResult result = masker.process(input, context);
            assertThat(result).as("input prefix %s", input.substring(0, Math.min(20, input.length())))
                    .isNotNull();
        }
    }
}
