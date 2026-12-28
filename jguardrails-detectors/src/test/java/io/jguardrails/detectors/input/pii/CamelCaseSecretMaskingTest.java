package io.jguardrails.detectors.input.pii;

import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailResult;
import io.jguardrails.judge.PiiRedactor;
import io.jguardrails.pipeline.GuardrailPipeline;
import io.jguardrails.tool.JsonArgumentsGuard;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("camelCase secret assignment masking")
class CamelCaseSecretMaskingTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String[] SECRET_NAMES = {
            "apiToken", "accessToken", "clientSecret", "dbPassword"
    };
    private static final String[] NON_SECRET_NAMES = {
            "maxTokens", "tokenCount", "passwordPolicy", "secretary"
    };
    private static final String SECRET_VALUE = "hunter2secret";

    private final PiiMasker masker = PiiMasker.builder()
            .entities(PiiEntity.SECRET_ASSIGNMENT)
            .strategy(PiiMaskingStrategy.REDACT)
            .build();

    @Test
    @DisplayName("PiiMasker masks camelCase secret assignments and JSON fields")
    void piiMaskerMasksCamelCaseSecrets() {
        for (String name : SECRET_NAMES) {
            for (String input : new String[]{
                    name + ": " + SECRET_VALUE,
                    name + "=" + SECRET_VALUE,
                    "{\"" + name + "\": \"" + SECRET_VALUE + "\"}"}) {
                RailResult masked = masker.process(input, RailContext.empty());

                assertThat(masked.isModified())
                        .as("PiiMasker should mask %s", input)
                        .isTrue();
                assertThat(masked.text())
                        .as("PiiMasker output for %s", input)
                        .doesNotContain(SECRET_VALUE)
                        .contains(name)
                        .contains("[SECRET_ASSIGNMENT REDACTED]");
            }
        }
    }

    @Test
    @DisplayName("PiiMasker ignores non-secret camelCase names")
    void piiMaskerIgnoresNonSecretCamelCaseNames() {
        for (String name : NON_SECRET_NAMES) {
            for (String input : new String[]{
                    name + ": " + SECRET_VALUE,
                    "{\"" + name + "\": \"" + SECRET_VALUE + "\"}"}) {
                RailResult masked = masker.process(input, RailContext.empty());

                assertThat(masked.isPassed())
                        .as("PiiMasker should pass %s", input)
                        .isTrue();
                assertThat(masked.text()).isEqualTo(input);
            }
        }
    }

    @Test
    @DisplayName("PiiRedactor redacts camelCase secret assignments and ignores non-secret names")
    void piiRedactorHandlesCamelCaseSecrets() {
        for (String name : SECRET_NAMES) {
            String input = "{\"" + name + "\": \"" + SECRET_VALUE + "\"}";

            assertThat(PiiRedactor.containsPii(input))
                    .as("PiiRedactor should detect %s", input)
                    .isTrue();
            String redacted = PiiRedactor.redact(input);
            JsonNode parsed = JSON.readTree(redacted);
            assertThat(parsed.get(name).asString())
                    .isEqualTo("[SECRET REDACTED]");
            assertThat(redacted).doesNotContain(SECRET_VALUE);
        }
        for (String name : NON_SECRET_NAMES) {
            String input = "{\"" + name + "\": \"" + SECRET_VALUE + "\"}";

            assertThat(PiiRedactor.containsPii(input))
                    .as("PiiRedactor should pass %s", input)
                    .isFalse();
            assertThat(PiiRedactor.redact(input)).isEqualTo(input);
        }
    }

    @Test
    @DisplayName("ReversiblePiiMasker tokenizes and restores camelCase secret values")
    void reversiblePiiMaskerHandlesCamelCaseSecrets() {
        ReversiblePiiMasker reversible = ReversiblePiiMasker.builder()
                .entities(PiiEntity.SECRET_ASSIGNMENT)
                .build();
        for (String name : SECRET_NAMES) {
            String input = "{\"" + name + "\": \"" + SECRET_VALUE + "\"}";
            RailContext context = RailContext.builder().sessionId("camel-" + name).build();

            RailResult masked = reversible.process(input, context);

            assertThat(masked.isModified())
                    .as("ReversiblePiiMasker should mask %s", input)
                    .isTrue();
            assertThat(masked.text())
                    .doesNotContain(SECRET_VALUE)
                    .contains(name);
            assertThat(reversible.reidentify(masked.text(), context,
                    PiiEntity.SECRET_ASSIGNMENT)).isEqualTo(input);
        }
        for (String name : NON_SECRET_NAMES) {
            String input = "{\"" + name + "\": \"" + SECRET_VALUE + "\"}";
            RailContext context = RailContext.builder().sessionId("camel-non-" + name).build();

            RailResult masked = reversible.process(input, context);

            assertThat(masked.isPassed())
                    .as("ReversiblePiiMasker should pass %s", input)
                    .isTrue();
            assertThat(masked.text()).isEqualTo(input);
        }
    }

    @Test
    @DisplayName("JsonArgumentsGuard masks camelCase secrets through PiiMasker")
    void jsonArgumentsGuardMasksCamelCaseSecrets() {
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputRail(masker)
                .build();
        JsonArgumentsGuard guard = new JsonArgumentsGuard(pipeline);
        String arguments = "{\"apiToken\":\"hunter2secret\",\"accessToken\":\"hunter2secret\","
                + "\"clientSecret\":\"hunter2secret\",\"dbPassword\":\"hunter2secret\","
                + "\"retries\":3}";

        JsonArgumentsGuard.Result result = guard.guardInput("tool", arguments, RailContext.empty());

        assertThat(result.isStopped()).isFalse();
        assertThat(result.isModified()).isTrue();
        assertThat(result.arguments()).doesNotContain(SECRET_VALUE);
        JsonNode parsed = JSON.readTree(result.arguments());
        for (String name : SECRET_NAMES) {
            assertThat(parsed.get(name).asString())
                    .as("guarded %s", name)
                    .isEqualTo("[SECRET_ASSIGNMENT REDACTED]");
        }
        assertThat(parsed.get("retries").isInt()).isTrue();
        assertThat(parsed.get("retries").asInt()).isEqualTo(3);
    }

    @Test
    @DisplayName("JsonArgumentsGuard leaves non-secret camelCase names untouched")
    void jsonArgumentsGuardIgnoresNonSecretCamelCaseNames() {
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputRail(masker)
                .build();
        JsonArgumentsGuard guard = new JsonArgumentsGuard(pipeline);
        String arguments = "{\"maxTokens\":\"hunter2secret\",\"tokenCount\":\"hunter2secret\","
                + "\"passwordPolicy\":\"hunter2secret\",\"secretary\":\"hunter2secret\"}";

        JsonArgumentsGuard.Result result = guard.guardInput("tool", arguments, RailContext.empty());

        assertThat(result.isStopped()).isFalse();
        assertThat(result.isModified()).isFalse();
        assertThat(result.arguments()).isEqualTo(arguments);
    }
}
