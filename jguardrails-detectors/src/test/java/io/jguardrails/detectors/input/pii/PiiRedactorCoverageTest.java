package io.jguardrails.detectors.input.pii;

import io.jguardrails.judge.PiiRedactor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("PiiRedactor covers every PiiEntity example")
class PiiRedactorCoverageTest {

    @Test
    @DisplayName("redacts an example of every PiiEntity except the explicit IP exception")
    void redactsEveryEntityExampleExceptExplicitException() {
        Map<String, String> examples = new LinkedHashMap<>();
        examples.put("EMAIL", "user@example.com");
        examples.put("CREDIT_CARD", "4111 1111 1111 1111");
        examples.put("IBAN", "DE89 3704 0044 0532 0130 00");
        examples.put("SSN", "123-45-6789");
        examples.put("IP_ADDRESS", "192.168.1.1");
        // IP_ADDRESS is intentionally excluded: PiiRedactor is a minimization layer for
        // direct identifiers sent to the judge, and redacting every dotted IP would also hide
        // benign infrastructure/version context. It is handled by the PII rail instead.
        examples.put("PHONE", "+1 415 555 2671");
        examples.put("PASSPORT", "4510 123456");
        examples.put("DATE_OF_BIRTH", "12.05.1990");
        examples.put("API_KEY", "sk-" + "proj-ABCDEFGHIJKLMNOPQRSTUVWXYZ123456");
        examples.put("JWT", "eyJhbGciOiJIUzI1NiJ9" + "."
                + "eyJzdWIiOiIxMjM0NTY3ODkwIn0" + "."
                + "SflKxwRJSMeKKF2QT4fwpMeJf36POk6yJV_adQssw5c");
        examples.put("PRIVATE_KEY", "-----BEGIN " + "PRIVATE KEY-----\nMIIEowIBAAKCAQEA\n"
                + "-----END " + "PRIVATE KEY-----");
        examples.put("SECRET_ASSIGNMENT", "password: hunter2-secret");

        Set<PiiEntity> exceptions = EnumSet.of(PiiEntity.IP_ADDRESS);

        assertThat(examples.keySet())
                .as("every PiiEntity must have exactly one example and documented exception status")
                .containsExactlyInAnyOrderElementsOf(
                        java.util.Arrays.stream(PiiEntity.values())
                                .map(Enum::name)
                                .toList());

        for (PiiEntity entity : PiiEntity.values()) {
            if (exceptions.contains(entity)) {
                continue;
            }
            String original = examples.get(entity.name());
            String redacted = PiiRedactor.redact("Value: " + original);
            assertThat(redacted)
                    .as("redacted value for %s", entity)
                    .doesNotContain(original);
        }
    }
}
