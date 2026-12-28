package io.jguardrails.detectors.input.pii;

import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailResult;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PiiSecretsPrecisionRegressionTest {
    @Test
    void doesNotMaskConfigKeyValueAsStandalonePassword() {
        PiiMasker masker = PiiMasker.builder().build();
        String text = "service started port=8260 retries=3 timeout=5510ms build=2.8.1260";

        RailResult result = masker.process(text, RailContext.builder().build());

        assertThat(result.text()).isEqualTo(text);
        assertThat(result.isPassed()).isTrue();
    }

    @Test
    void invalidIbanNotMaskedAsCreditCard() {
        PiiMasker masker = PiiMasker.builder().build();
        String text = "IBAN: DE89 3704 0044 0532 0130 01";
        RailResult result = masker.process(text, RailContext.builder().build());
        assertThat(result.text()).isEqualTo(text);
        assertThat(result.isPassed()).isTrue();
    }

    @Test
    void countryPrefixWithoutIbanWordDoesNotSuppressCreditCard() {
        PiiMasker masker = PiiMasker.builder().build();
        RailContext context = RailContext.builder().build();

        assertThat(masker.process("Ref AB12 4111 1111 1111 1111", context).text())
                .isEqualTo("Ref AB12 [CREDIT_CARD REDACTED]");
        assertThat(masker.process("user id42 4111111111111111", context).text())
                .isEqualTo("user id42 [CREDIT_CARD REDACTED]");
        assertThat(masker.process("seat CA12 4532015112830366", context).text())
                .isEqualTo("seat CA12 [CREDIT_CARD REDACTED]");
    }
}
