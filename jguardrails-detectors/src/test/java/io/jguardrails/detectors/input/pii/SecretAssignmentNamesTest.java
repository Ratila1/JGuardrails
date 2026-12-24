package io.jguardrails.detectors.input.pii;

import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailResult;
import io.jguardrails.judge.PiiRedactor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("SECRET_ASSIGNMENT prefixed and suffixed names")
class SecretAssignmentNamesTest {

    private final RailContext context = RailContext.empty();
    private final PiiMasker masker = PiiMasker.builder()
            .entities(PiiEntity.SECRET_ASSIGNMENT)
            .strategy(PiiMaskingStrategy.REDACT)
            .build();

    @Test
    @DisplayName("masks values assigned to prefixed and suffixed secret names")
    void masksPrefixedSecretNames() {
        String[] inputs = {
                "db_password: hunter2",
                "DB_PASSWORD=hunter2",
                "client_secret: hunter2",
                "access_token=abcd1234",
                "auth_token: abcd1234",
                "token: abcd1234",
                "{\"access_token\": \"abcd1234\"}"
        };

        for (String input : inputs) {
            RailResult masked = masker.process(input, context);

            assertThat(masked.isModified())
                    .as("PiiMasker should mask %s", input)
                    .isTrue();
            assertThat(masked.text())
                    .as("PiiMasker output for %s", input)
                    .doesNotContain("hunter2")
                    .doesNotContain("abcd1234");
            assertThat(PiiRedactor.containsPii(input))
                    .as("PiiRedactor should detect %s", input)
                    .isTrue();
        }
    }

    @Test
    @DisplayName("does not mask non-secret names containing password, token, secret or policy")
    void doesNotMaskNonSecretNames() {
        String[] inputs = {
                "max_tokens: hunter2",
                "token_count=hunter2",
                "password_policy: hunter2",
                "secretary: hunter2",
                "{\"max_tokens\": \"hunter2\"}"
        };

        for (String input : inputs) {
            RailResult masked = masker.process(input, context);

            assertThat(masked.isPassed())
                    .as("PiiMasker should pass %s", input)
                    .isTrue();
            assertThat(masked.text()).isEqualTo(input);
            assertThat(PiiRedactor.containsPii(input))
                    .as("PiiRedactor should pass %s", input)
                    .isFalse();
        }
    }
}
