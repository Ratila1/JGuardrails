package io.jguardrails.detectors.input.pii;

import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailResult;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PiiRussianCodeAssignmentTest {

    private static PiiMasker masker() {
        return PiiMasker.builder()
                .name("pii-masker")
                .entities(PiiEntity.SECRET_ASSIGNMENT)
                .strategy(PiiMaskingStrategy.REDACT)
                .build();
    }

    @Test
    void russianKodWithoutExplicitAssignmentIsNotMasked() {
        RailResult result = masker().process("Создай код программы-калькулятора", RailContext.empty());
        assertThat(result.isModified()).isFalse();
        assertThat(result.text()).isEqualTo("Создай код программы-калькулятора");
    }

    @Test
    void russianKodExplicitAssignmentsAreMasked() {
        PiiMasker masker = masker();
        for (String text : new String[]{
                "код: 123456",
                "код доступа 778899",
                "код доступа: 778899",
                "код подтверждения 123456"
        }) {
            RailResult result = masker.process(text, RailContext.empty());
            assertThat(result.isModified()).as(text).isTrue();
            assertThat(result.text()).as(text).contains("[SECRET_ASSIGNMENT REDACTED]");
        }
    }
}
