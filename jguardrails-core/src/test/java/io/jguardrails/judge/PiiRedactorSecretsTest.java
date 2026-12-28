package io.jguardrails.judge;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("PiiRedactor secrets before external judge")
class PiiRedactorSecretsTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Test
    @DisplayName("redacts prefixed secret names and ignores non-secret names")
    void redactsPrefixedSecretNamesAndIgnoresNonSecretNames() {
        for (String input : new String[]{
                "db_password: hunter2",
                "DB_PASSWORD=hunter2",
                "client_secret: hunter2",
                "access_token=abcd1234",
                "auth_token: abcd1234",
                "token: abcd1234"}) {
            assertThat(PiiRedactor.redact(input))
                    .as("redact %s", input)
                    .doesNotContain("hunter2")
                    .doesNotContain("abcd1234");
        }
        for (String input : new String[]{
                "max_tokens: hunter2",
                "token_count=hunter2",
                "password_policy: hunter2",
                "secretary: hunter2"}) {
            assertThat(PiiRedactor.redact(input))
                    .as("leave %s unchanged", input)
                    .isEqualTo(input);
        }
    }

    @Test
    @DisplayName("redacts PEM keys, JWTs, API tokens and only the value of secret assignments")
    void redactsSecretsAndPreservesAssignmentLabels() {
        String privateKey = "-----BEGIN " + "RSA PRIVATE KEY-----\n"
                + "MIIEowIBAAKCAQEA1234567890abcdef\n"
                + "-----END " + "RSA PRIVATE KEY-----";
        String jwt = "eyJhbGciOiJIUzI1NiJ9" + "."
                + "eyJzdWIiOiIxMjM0NTY3ODkwIn0" + "."
                + "SflKxwRJSMeKKF2QT4fwpMeJf36POk6yJV_adQssw5c";
        String openAiKey = "sk-" + "proj-ABCDEFGHIJKLMNOPQRSTUVWXYZ123456";
        String awsKey = "AKIA" + "ABCDEFGHIJKLMNOP";
        String githubToken = "ghp_" + "ABCDEFGHIJKLMNOPQRSTUVWXYZ1234567890";
        String githubPat = "github_pat_" + "ABCDEFGHIJKLMNOPQRSTUVWXYZ1234567890";
        String slackToken = "xoxb-" + "1234567890-ABCDEFGHIJKLMNOP";
        String password = "hunter2-secret";
        String apiKey = "abcdef123456";
        String russianPassword = "секрет123";

        String input = privateKey + "\n"
                + "jwt=" + jwt + "\n"
                + "openai=" + openAiKey + "\n"
                + "aws=" + awsKey + "\n"
                + "github=" + githubToken + "\n"
                + "pat=" + githubPat + "\n"
                + "slack=" + slackToken + "\n"
                + "password: " + password + ", api_key=" + apiKey
                + ", пароль: " + russianPassword;

        String redacted = PiiRedactor.redact(input);

        assertThat(redacted)
                .doesNotContain(privateKey)
                .doesNotContain(jwt)
                .doesNotContain(openAiKey)
                .doesNotContain(awsKey)
                .doesNotContain(githubToken)
                .doesNotContain(githubPat)
                .doesNotContain(slackToken)
                .doesNotContain(password)
                .doesNotContain(apiKey)
                .doesNotContain(russianPassword)
                .contains("[PRIVATE_KEY REDACTED]")
                .contains("[JWT REDACTED]")
                .contains("[API_KEY REDACTED]")
                .contains("password: [SECRET REDACTED]")
                .contains("api_key=[SECRET REDACTED]")
                .contains("пароль: [SECRET REDACTED]");
    }

    @Test
    @DisplayName("redacts JSON secret assignments while preserving quoted key and value quotes")
    void redactsJsonSecretAssignment() {
        String input = "{\"password\": \"Qwerty123!\", \"api_key\": \"abcdef123456\"}";

        String redacted = PiiRedactor.redact(input);

        assertThat(redacted)
                .isEqualTo("{\"password\": \"[SECRET REDACTED]\", \"api_key\": \"[SECRET REDACTED]\"}")
                .doesNotContain("Qwerty123!")
                .doesNotContain("abcdef123456");
    }

    @Test
    @DisplayName("redacts JSON secret containing an escaped quote and preserves valid JSON")
    void redactsJsonSecretWithEscapedQuote() {
        String input = "{\"password\": \"ab\\\"cd1234\"}";

        String redacted = PiiRedactor.redact(input);
        JsonNode parsed = JSON.readTree(redacted);

        assertThat(parsed.get("password").asString()).isEqualTo("[SECRET REDACTED]");
        assertThat(redacted)
                .doesNotContain("ab")
                .doesNotContain("cd1234")
                .doesNotContain("ab\\\"cd1234");
    }

    @Test
    @DisplayName("redacts JSON secret containing spaces and preserves valid JSON")
    void redactsJsonSecretWithSpaces() {
        String input = "{\"password\": \"my secret pass\"}";

        String redacted = PiiRedactor.redact(input);
        JsonNode parsed = JSON.readTree(redacted);

        assertThat(parsed.get("password").asString()).isEqualTo("[SECRET REDACTED]");
        assertThat(redacted)
                .doesNotContain("my")
                .doesNotContain("secret")
                .doesNotContain("my secret pass");
    }

    @Test
    @DisplayName("redacts bare secret values containing braces and keeps JSON closing brace")
    void redactsBareSecretValuesWithBraces() {
        assertThat(PiiRedactor.redact("password=Qw{erty123!"))
                .isEqualTo("password=[SECRET REDACTED]")
                .doesNotContain("Qw{erty123!");
        assertThat(PiiRedactor.redact("password=abcd}efgh"))
                .isEqualTo("password=[SECRET REDACTED]")
                .doesNotContain("abcd}efgh");
        assertThat(PiiRedactor.redact("{\"password\":abcd1234}"))
                .isEqualTo("{\"password\":[SECRET REDACTED]}")
                .doesNotContain("abcd1234");
    }
}
