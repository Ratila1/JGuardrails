package io.jguardrails.detectors.input.pii;

import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("PII secrets recall and precision improvements")
class PiiSecretsRecallTest {

    private final PiiMasker masker = PiiMasker.builder().build();
    private final RailContext context = RailContext.builder().build();

    @Test
    @DisplayName("masks additional API key formats")
    void masksAdditionalApiKeyFormats() {
        String google = "AI" + "zaSyD1234567890abcdefghijklmnopqrstuv";
        String sendgrid = "SG." + "abcdefghijklmnopqrstuv.ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopq";
        String stripe = "sk_" + "live_1234567890abcdefghijklmn";
        String huggingFace = "hf_" + "abcdefghijklmnopqrstuvwxyz1234567890";

        for (String key : new String[]{google, sendgrid, stripe, huggingFace}) {
            RailResult result = masker.process("key " + key + " end", context);
            assertThat(result.text()).doesNotContain(key);
            assertThat(result.text()).contains("[API_KEY REDACTED]");
        }
    }

    @Test
    @DisplayName("masks passwords in free-text contexts while preserving the prefix")
    void masksFreeTextPasswords() {
        assertPreservedPrefix("password Kestrel@099som", "password ", "Kestrel@099som");
        assertPreservedPrefix("Password - Kestrel$596qti", "Password - ", "Kestrel$596qti");
        assertPreservedPrefix("credentials: Fjord#825jtm", "credentials: ", "Fjord#825jtm");
        assertPreservedPrefix("пароль Nebula$765rbv", "пароль ", "Nebula$765rbv");
    }

    @Test
    @DisplayName("propagates a detected password to other occurrences in the same text")
    void propagatesDetectedPasswordToOtherOccurrences() {
        String secret = "Quartz#222ypp";
        String input = "Authentication failed with " + secret + ". Password: " + secret + ".";

        RailResult result = masker.process(input, context);

        assertThat(result.text()).doesNotContain(secret);
        assertThat(result.text()).contains("[SECRET_ASSIGNMENT REDACTED]");
    }

    @Test
    @DisplayName("masks standalone password-shaped tokens in free text")
    void masksStandalonePasswordShapedTokens() {
        for (String input : new String[]{
                "The compromised credentials included Nebula!212aot and nothing else",
                "along with the Fjord@169pcz for a critical database connection",
                "Password mismatch detected. Verify Nebula$765rbv.",
        }) {
            RailResult result = masker.process(input, context);
            assertThat(result.text())
                    .as("input %s", input)
                    .doesNotContain("Nebula!212aot", "Fjord@169pcz", "Nebula$765rbv")
                    .contains("[SECRET_ASSIGNMENT REDACTED]");
        }
    }

    @Test
    @DisplayName("masks valid Luhn cards beyond common BIN prefixes")
    void masksValidCardsBeyondCommonBinPrefixes() {
        for (String card : new String[]{
                "5762181965148443",
                "6762786121011489",
                "9890151084578702",
                "345113118141097",
                "8182490029236797",
        }) {
            RailResult result = masker.process("card " + card, context);
            assertThat(result.text())
                    .as("card %s", card)
                    .doesNotContain(card)
                    .contains("[CREDIT_CARD REDACTED]");
        }
    }

    @Test
    @DisplayName("does not mask placeholder secret assignments")
    void ignoresPlaceholderSecretAssignments() {
        String[] inputs = {
                "set PASSWORD=<your-password-here> in .env",
                "export API_KEY=your-key-here",
                "# .env.example\nDB_PASSWORD=changeme\nAPI_KEY=<your-api-key-here>\nSESSION_SECRET=replace-me",
                "env:\n  API_TOKEN: ${API_TOKEN}",
                "set password=changeme locally",
        };
        for (String input : inputs) {
            assertThat(masker.process(input, context).text()).isEqualTo(input);
        }
    }

    @Test
    @DisplayName("still masks real secret assignments and valid Luhn cards")
    void stillMasksRealSecretsAndValidCards() {
        RailResult secret = masker.process("password=Tr0ub4dor&3", context);
        assertThat(secret.text()).doesNotContain("Tr0ub4dor&3").contains("password=");

        RailResult validCard = masker.process("card 4532 0151 1283 0366", context);
        assertThat(validCard.text()).doesNotContain("4532 0151 1283 0366");

        RailResult invalidCard = masker.process("card 4532 0151 1283 0367", context);
        assertThat(invalidCard.text()).isEqualTo("card 4532 0151 1283 0367");
    }

    private void assertPreservedPrefix(String input, String prefix, String secret) {
        RailResult result = masker.process(input, context);
        assertThat(result.text())
                .as("input %s", input)
                .doesNotContain(secret)
                .startsWith(prefix)
                .contains("[SECRET_ASSIGNMENT REDACTED]");
    }
}
