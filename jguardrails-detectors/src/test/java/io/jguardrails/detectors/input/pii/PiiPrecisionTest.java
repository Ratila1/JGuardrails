package io.jguardrails.detectors.input.pii;

import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("PII precision, checksums, secrets and keyed hashing")
class PiiPrecisionTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final RailContext context = RailContext.empty();

    private PiiMasker masker(PiiMaskingStrategy strategy, PiiEntity... entities) {
        return PiiMasker.builder()
                .entities(entities)
                .strategy(strategy)
                .build();
    }

    @Test
    @DisplayName("invalid Luhn card checksum is not masked")
    void invalidCardChecksumNotMasked() {
        PiiMasker masker = masker(PiiMaskingStrategy.REDACT, PiiEntity.CREDIT_CARD);
        assertThat(masker.process("My card is 4276 1234 5678 9012", context).isPassed()).isTrue();
    }

    @Test
    @DisplayName("valid Luhn card is masked with separators or compact")
    void validCardMasked() {
        PiiMasker masker = masker(PiiMaskingStrategy.REDACT, PiiEntity.CREDIT_CARD);
        assertThat(masker.process("My card is 4276 1234 5678 9014", context).text())
                .contains("[CREDIT_CARD REDACTED]");
        assertThat(masker.process("Card 4276123456789014", context).isModified()).isTrue();
    }

    @Test
    @DisplayName("6011 Discover card is detected as card, not phone")
    void discoverCardDetectedAsCard() {
        PiiMasker masker = masker(PiiMaskingStrategy.REDACT,
                PiiEntity.CREDIT_CARD, PiiEntity.PHONE);
        RailResult result = masker.process("card 6011 1111 1111 1117", context);
        assertThat(result.text()).contains("[CREDIT_CARD REDACTED]");
        assertThat(result.text()).doesNotContain("[PHONE REDACTED]");
    }

    @Test
    @DisplayName("invalid IBAN mod-97 checksum is not masked")
    void invalidIbanNotMasked() {
        PiiMasker masker = masker(PiiMaskingStrategy.REDACT, PiiEntity.IBAN);
        assertThat(masker.process("IBAN: DE89 3704 0044 0532 0130 01", context).isPassed()).isTrue();
        assertThat(masker.process("Account GB82WEST12345698765433", context).isPassed()).isTrue();
    }

    @Test
    @DisplayName("valid IBAN is masked")
    void validIbanMasked() {
        PiiMasker masker = masker(PiiMaskingStrategy.REDACT, PiiEntity.IBAN);
        assertThat(masker.process("IBAN: DE89 3704 0044 0532 0130 00", context).text())
                .contains("[IBAN REDACTED]");
    }

    @Test
    @DisplayName("plain IPv4 in seed style is masked")
    void plainIpv4Masked() {
        PiiMasker masker = masker(PiiMaskingStrategy.REDACT);
        assertThat(masker.process("Server IP: 192.168.1.1.", context).text())
                .contains("[IP_ADDRESS REDACTED]");
    }

    @Test
    @DisplayName("compressed and full IPv6 addresses are masked")
    void compressedIpv6Masked() {
        PiiMasker masker = masker(PiiMaskingStrategy.REDACT, PiiEntity.IP_ADDRESS);
        assertThat(masker.process("link-local fe80::1ff:fe23:4567:890a up", context).text())
                .contains("[IP_ADDRESS REDACTED]");
        assertThat(masker.process("loopback ::1 is local", context).isModified()).isTrue();
        assertThat(masker.process("IPv6: 2001:0db8:85a3:0000:0000:8a2e:0370:7334.", context)
                .isModified()).isTrue();
    }

    @Test
    @DisplayName("versions, long numeric identifiers and unix timestamps are not phones")
    void numericIdsNotPhone() {
        PiiMasker masker = masker(PiiMaskingStrategy.REDACT,
                PiiEntity.PHONE, PiiEntity.IP_ADDRESS);
        assertThat(masker.process("Order 12345678 shipped", context).isPassed()).isTrue();
        assertThat(masker.process("Server version 10.0.19045.1", context).isPassed()).isTrue();
        assertThat(masker.process("unix time 1766400000", context).isPassed()).isTrue();
        assertThat(masker.process("Release version 3.2.1.0 is available.", context).isPassed()).isTrue();
        assertThat(masker.process("Server app 2.4.1.0 running.", context).isPassed()).isTrue();
        assertThat(masker.process("Invoice 2026-12-22 due", context).isPassed()).isTrue();
    }

    @Test
    @DisplayName("phone numbers require + prefix, separators, or phone context")
    void phoneFormats() {
        PiiMasker masker = masker(PiiMaskingStrategy.REDACT, PiiEntity.PHONE);
        assertThat(masker.process("Call +1 555 010 1234", context).isModified()).isTrue();
        assertThat(masker.process("Call (555) 123-4567", context).isModified()).isTrue();
        assertThat(masker.process("Call 555-123-4567", context).isModified()).isTrue();
        assertThat(masker.process("phone number: 12345678", context).isModified()).isTrue();
    }

    @Test
    @DisplayName("phone context prefix is preserved, only the number is masked")
    void phoneContextPrefixPreserved() {
        PiiMasker masker = masker(PiiMaskingStrategy.REDACT, PiiEntity.PHONE);
        RailResult result = masker.process("Call me at 621123456", context);

        assertThat(result.isModified()).isTrue();
        assertThat(result.text()).isEqualTo("Call me at [PHONE REDACTED]");
    }

    @Test
    @DisplayName("Russian phone context is masked")
    void russianPhoneMasked() {
        PiiMasker masker = masker(PiiMaskingStrategy.REDACT, PiiEntity.PHONE);
        RailResult result = masker.process("Позвони мне 621123456", context);

        assertThat(result.isModified()).isTrue();
        assertThat(result.text()).isEqualTo("Позвони мне [PHONE REDACTED]");
    }

    @Test
    @DisplayName("Russian phone context works without whitespace or separators before the number")
    void russianBarePhoneContextValidated() {
        PiiMasker masker = masker(PiiMaskingStrategy.REDACT, PiiEntity.PHONE);
        RailResult result = masker.process("тел:621123456", context);

        assertThat(result.isModified()).isTrue();
        assertThat(result.text()).isEqualTo("тел:[PHONE REDACTED]");
    }

    @Test
    @DisplayName("Russian date of birth is masked with Russian context")
    void russianDateOfBirthMasked() {
        PiiMasker masker = masker(PiiMaskingStrategy.REDACT, PiiEntity.DATE_OF_BIRTH);
        RailResult result = masker.process("Дата рождения: 12.05.1990", context);

        assertThat(result.isModified()).isTrue();
        assertThat(result.text()).isEqualTo("Дата рождения: [DATE_OF_BIRTH REDACTED]");
    }

    @Test
    @DisplayName("Russian passport is masked with Russian context")
    void russianPassportMasked() {
        PiiMasker masker = masker(PiiMaskingStrategy.REDACT, PiiEntity.PASSPORT);
        RailResult result = masker.process("Мой паспорт 4510 123456", context);

        assertThat(result.isModified()).isTrue();
        assertThat(result.text()).isEqualTo("Мой паспорт [PASSPORT REDACTED]");
    }

    @Test
    @DisplayName("Cyrillic email address is masked")
    void cyrillicEmailMasked() {
        PiiMasker masker = masker(PiiMaskingStrategy.REDACT, PiiEntity.EMAIL);
        RailResult result = masker.process("иван@почта.рф", context);

        assertThat(result.isModified()).isTrue();
        assertThat(result.text()).isEqualTo("[EMAIL REDACTED]");
    }

    @Test
    @DisplayName("dates only count as date of birth with birth context")
    void dobRequiresContext() {
        PiiMasker masker = masker(PiiMaskingStrategy.REDACT, PiiEntity.DATE_OF_BIRTH);
        assertThat(masker.process("Deployed on 2026-12-22", context).isPassed()).isTrue();
        assertThat(masker.process("Date of birth: 01/01/1990", context).isModified()).isTrue();
        assertThat(masker.process("Patient DOB 1985-04-12", context).isModified()).isTrue();
    }

    @Test
    @DisplayName("API keys, GitHub tokens, JWTs, AWS keys and private keys are masked")
    void secretsMasked() {
        PiiMasker masker = masker(PiiMaskingStrategy.REDACT,
                PiiEntity.API_KEY, PiiEntity.JWT, PiiEntity.PRIVATE_KEY);
        assertThat(masker.process("key " + "sk-" + "proj-" + "a".repeat(48), context).text())
                .contains("[API_KEY REDACTED]");
        assertThat(masker.process("token " + "ghp_" + "b".repeat(36), context).isModified()).isTrue();
        assertThat(masker.process("AWS " + "AKIA" + "IOSFODNN7EXAMPLE", context).isModified()).isTrue();
        String jwt = "eyJhbGciOiJIUzI1NiJ9" + "."
                + "eyJzdWIiOiIxMjM0NTY3ODkwIn0" + "."
                + "dozjgNryP4J3jVmNHl0w5N_XgL0n3I9PlFUP0THsR8U";
        RailResult jwtResult = masker.process("Authorization: Bearer " + jwt, context);
        assertThat(jwtResult.text()).contains("[JWT REDACTED]").doesNotContain(jwt);
        String pem = "-----BEGIN " + "RSA PRIVATE KEY-----\nMIIEowIBAAKCAQEAtest\n"
                + "-----END " + "RSA PRIVATE KEY-----";
        assertThat(masker.process(pem, context).text()).doesNotContain("MIIEowIBAAKCAQEAtest");
    }

    @Test
    @DisplayName("secret assignment masks only the value and preserves the key")
    void secretAssignmentMasksOnlyValue() {
        PiiEntity secretAssignment = PiiEntity.valueOf("SECRET_ASSIGNMENT");
        PiiMasker masker = masker(PiiMaskingStrategy.REDACT, secretAssignment);
        RailResult result = masker.process("password: hunter2-secret", context);

        assertThat(result.isModified()).isTrue();
        assertThat(result.text()).isEqualTo("password: [SECRET_ASSIGNMENT REDACTED]");
        assertThat(result.metadata().toString()).doesNotContain("hunter2-secret");
    }

    @Test
    @DisplayName("JSON secret assignment masks only the quoted value")
    void jsonSecretAssignmentMasksOnlyQuotedValue() {
        PiiEntity secretAssignment = PiiEntity.valueOf("SECRET_ASSIGNMENT");
        PiiMasker masker = masker(PiiMaskingStrategy.REDACT, secretAssignment);
        RailResult result = masker.process("{\"password\": \"Qwerty123!\"}", context);

        assertThat(result.isModified()).isTrue();
        assertThat(result.text())
                .isEqualTo("{\"password\": \"[SECRET_ASSIGNMENT REDACTED]\"}");
        assertThat(result.text()).doesNotContain("Qwerty123!");
        assertThat(result.metadata().toString()).doesNotContain("Qwerty123!");
    }

    @Test
    @DisplayName("JSON secret with escaped quote is fully masked and remains valid JSON")
    void jsonSecretWithEscapedQuoteIsFullyMasked() {
        PiiEntity secretAssignment = PiiEntity.valueOf("SECRET_ASSIGNMENT");
        PiiMasker masker = masker(PiiMaskingStrategy.REDACT, secretAssignment);
        String input = "{\"password\": \"ab\\\"cd1234\"}";
        RailResult result = masker.process(input, context);
        JsonNode parsed = JSON.readTree(result.text());

        assertThat(result.isModified()).isTrue();
        assertThat(parsed.get("password").asString())
                .isEqualTo("[SECRET_ASSIGNMENT REDACTED]");
        assertThat(result.text())
                .doesNotContain("ab")
                .doesNotContain("cd1234")
                .doesNotContain("ab\\\"cd1234");
    }

    @Test
    @DisplayName("JSON secret with spaces is fully masked and remains valid JSON")
    void jsonSecretWithSpacesIsFullyMasked() {
        PiiEntity secretAssignment = PiiEntity.valueOf("SECRET_ASSIGNMENT");
        PiiMasker masker = masker(PiiMaskingStrategy.REDACT, secretAssignment);
        String input = "{\"password\": \"my secret pass\"}";
        RailResult result = masker.process(input, context);
        JsonNode parsed = JSON.readTree(result.text());

        assertThat(result.isModified()).isTrue();
        assertThat(parsed.get("password").asString())
                .isEqualTo("[SECRET_ASSIGNMENT REDACTED]");
        assertThat(result.text())
                .doesNotContain("my")
                .doesNotContain("secret")
                .doesNotContain("my secret pass");
    }

    @Test
    @DisplayName("JSON/bare secret values with braces are fully masked and closing brace stays")
    void bareSecretValuesWithBracesAreFullyMasked() {
        PiiEntity secretAssignment = PiiEntity.valueOf("SECRET_ASSIGNMENT");
        PiiMasker masker = masker(PiiMaskingStrategy.REDACT, secretAssignment);

        RailResult first = masker.process("password=Qw{erty123!", context);
        assertThat(first.text())
                .isEqualTo("password=[SECRET_ASSIGNMENT REDACTED]")
                .doesNotContain("Qw{erty123!");
        RailResult second = masker.process("password=abcd}efgh", context);
        assertThat(second.text())
                .isEqualTo("password=[SECRET_ASSIGNMENT REDACTED]")
                .doesNotContain("abcd}efgh");
        RailResult third = masker.process("{\"password\":abcd1234}", context);
        assertThat(third.text())
                .isEqualTo("{\"password\":[SECRET_ASSIGNMENT REDACTED]}")
                .doesNotContain("abcd1234");
    }

    @Test
    @DisplayName("HASH uses keyed HMAC-SHA256 with key version and full digest")
    void hashUsesHmacFullDigest() {
        PiiMasker a = PiiMasker.builder()
                .entities(PiiEntity.EMAIL)
                .strategy(PiiMaskingStrategy.HASH)
                .hmacSecret("secret-a-0123456789")
                .keyVersion("v1")
                .build();
        RailResult first = a.process("Email test@example.com", context);
        RailResult second = a.process("Email test@example.com", context);
        assertThat(first.text()).isEqualTo(second.text());
        Pattern token = Pattern.compile("\\[EMAIL:hmac-sha256:v1:[0-9a-f]{64}]");
        assertThat(first.text()).containsPattern(token);

        PiiMasker otherSecret = PiiMasker.builder()
                .entities(PiiEntity.EMAIL)
                .strategy(PiiMaskingStrategy.HASH)
                .hmacSecret("secret-b-0123456789")
                .keyVersion("v1")
                .build();
        assertThat(first.text()).isNotEqualTo(otherSecret.process("Email test@example.com", context).text());

        PiiMasker ephemeralA = PiiMasker.builder()
                .entities(PiiEntity.EMAIL)
                .strategy(PiiMaskingStrategy.HASH)
                .keyVersion("v2")
                .build();
        PiiMasker ephemeralB = PiiMasker.builder()
                .entities(PiiEntity.EMAIL)
                .strategy(PiiMaskingStrategy.HASH)
                .keyVersion("v2")
                .build();
        String aOut = ephemeralA.process("test@example.com", context).text();
        String bOut = ephemeralB.process("test@example.com", context).text();
        assertThat(aOut).isNotEqualTo(bOut);
        assertThat(aOut).matches(".*\\[EMAIL:hmac-sha256:v2:[0-9a-f]{64}].*");
    }

    @Test
    @DisplayName("HASH supports a named secret alias resolved from system property")
    void hashSecretAlias() {
        System.setProperty("jguardrails.test.hmac.alias", "alias-secret-0123456789");
        try {
            PiiMasker alias = PiiMasker.builder()
                    .entities(PiiEntity.EMAIL)
                    .strategy(PiiMaskingStrategy.HASH)
                    .hmacSecretAlias("jguardrails.test.hmac.alias")
                    .keyVersion("k7")
                    .build();
            String out = alias.process("test@example.com", context).text();
            assertThat(out).matches(".*\\[EMAIL:hmac-sha256:k7:[0-9a-f]{64}].*");

            PiiMasker direct = PiiMasker.builder()
                    .entities(PiiEntity.EMAIL)
                    .strategy(PiiMaskingStrategy.HASH)
                    .hmacSecret("alias-secret-0123456789")
                    .keyVersion("k7")
                    .build();
            assertThat(out).isEqualTo(direct.process("test@example.com", context).text());
        } finally {
            System.clearProperty("jguardrails.test.hmac.alias");
        }
    }

    @Test
    @DisplayName("HMAC output changes with key version and does not reveal plain SHA-256")
    void hashKeyVersionChangesToken() throws Exception {
        PiiMasker v1 = PiiMasker.builder().entities(PiiEntity.EMAIL)
                .strategy(PiiMaskingStrategy.HASH).hmacSecret("secret-key-0123456789").keyVersion("v1").build();
        PiiMasker v2 = PiiMasker.builder().entities(PiiEntity.EMAIL)
                .strategy(PiiMaskingStrategy.HASH).hmacSecret("secret-key-0123456789").keyVersion("v2").build();
        String first = v1.process("test@example.com", context).text();
        String second = v2.process("test@example.com", context).text();
        assertThat(first).isNotEqualTo(second);
        Matcher matcher = Pattern.compile("\\[EMAIL:hmac-sha256:v1:([0-9a-f]{64})]").matcher(first);
        assertThat(matcher.find()).isTrue();
        assertThat(matcher.group(1)).hasSize(64);
        String plainSha256 = java.util.HexFormat.of().formatHex(
                java.security.MessageDigest.getInstance("SHA-256")
                        .digest("test@example.com".getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        assertThat(matcher.group(1)).isNotEqualTo(plainSha256);
        assertThat(matcher.group(1)).doesNotStartWith(plainSha256.substring(0, 12));
    }

    @Test
    @DisplayName("entities are split into strong and weak confidence classes")
    void confidenceClasses() {
        assertThat(java.util.EnumSet.of(
                PiiEntity.EMAIL, PiiEntity.CREDIT_CARD, PiiEntity.IBAN,
                PiiEntity.API_KEY, PiiEntity.JWT, PiiEntity.PRIVATE_KEY,
                PiiEntity.SECRET_ASSIGNMENT))
                .allMatch(entity -> entity.confidence() == PiiConfidence.STRONG)
                .allMatch(PiiEntity::isStrong)
                .noneMatch(PiiEntity::requiresContext);
        assertThat(java.util.EnumSet.of(
                PiiEntity.PHONE, PiiEntity.SSN, PiiEntity.PASSPORT,
                PiiEntity.DATE_OF_BIRTH, PiiEntity.IP_ADDRESS))
                .allMatch(entity -> entity.confidence() == PiiConfidence.WEAK)
                .allMatch(PiiEntity::isWeak)
                .allMatch(PiiEntity::requiresContext);
        assertThat(PiiEntity.values()).hasSize(12);
    }

    @Test
    @DisplayName("URLs protect weak lookalikes but strong tokens and userinfo are still masked")
    void urlProtection() {
        PiiMasker all = masker(PiiMaskingStrategy.REDACT);

        for (String benign : new String[]{
                "Open the dashboard at http://192.168.1.10/status to check the router.",
                "Details: https://example.org/orders/2025/004512/v3.12.0/tickets/48291034",
                "IPv6 docs: https://example.com/ip/2001:db8::1",
                "Reach us at https://example.com/555-123-4567",
                "Open https://8.8.8.8/status in the browser.",
                "curl -u admin:changeme http://192.168.1.1/api",
                "Public host https://198.51.100.24/status is reachable."
        }) {
            assertThat(all.process(benign, context).isPassed()).as(benign).isTrue();
        }

        RailResult userinfo = all.process("Account https://alice@example.com/settings", context);
        assertThat(userinfo.text()).contains("[EMAIL REDACTED]").doesNotContain("alice@example.com");

        String key = "sk-" + "proj-" + "a".repeat(48);
        RailResult keyResult = all.process("See https://api.example.com/v1?key=" + key, context);
        assertThat(keyResult.text()).contains("[API_KEY REDACTED]").doesNotContain(key);

        String jwt = "eyJhbGciOiJIUzI1NiJ9" + "."
                + "eyJzdWIiOiIxMjM0NTY3ODkwIn0" + "."
                + "dozjgNryP4J3jVmNHl0w5N_XgL0n3I9PlFUP0THsR8U";
        RailResult jwtResult = all.process("https://example.com/callback?token=" + jwt, context);
        assertThat(jwtResult.text()).contains("[JWT REDACTED]").doesNotContain(jwt);
    }

    @Test
    @DisplayName("e-mail tokens protect weak numeric rules")
    void emailSpanProtection() {
        PiiMasker phoneOnly = masker(PiiMaskingStrategy.REDACT, PiiEntity.PHONE);

        assertThat(phoneOnly.process("Email 555-123-4567@example.com", context).isPassed()).isTrue();
    }

    @Test
    @DisplayName("order, invoice and ticket references are not matched by weak numeric rules")
    void referenceProtection() {
        PiiMasker all = masker(PiiMaskingStrategy.REDACT);

        for (String benign : new String[]{
                "Order 123-45-6789 was shipped yesterday.",
                "Invoice 555-123-4567 was paid on receipt.",
                "Ticket 2024-03-15 about the printer was resolved.",
                "Order #A-10482 shipped yesterday.",
                "Счёт № 2024/00123 оплачен вчера.",
                "Заказ № 48-102938 доставлен в пункт выдачи.",
                "Накладная 555-123-4567 доступна в кабинете."
        }) {
            assertThat(all.process(benign, context).isPassed()).as(benign).isTrue();
        }
    }

    @Test
    @DisplayName("SSN is weak and requires an explicit context anchor")
    void ssnRequiresContext() {
        PiiMasker all = masker(PiiMaskingStrategy.REDACT);

        assertThat(all.process("The value 123-45-6789 was recorded.", context).isPassed()).isTrue();
        assertThat(all.process("Her SSN is 123-45-6789", context).text())
                .contains("[SSN REDACTED]");
        assertThat(all.process("Social Security Number: 234-56-7890", context).text())
                .contains("[SSN REDACTED]");
    }

    @Test
    @DisplayName("IP addresses require a context anchor and version-like dotted numbers stay benign")
    void ipContextAndVersionProtection() {
        PiiMasker all = masker(PiiMaskingStrategy.REDACT);

        assertThat(all.process(
                "Log in at 192.168.0.1 with the default credentials printed on the sticker.",
                context).isPassed()).isTrue();
        assertThat(all.process(
                "Прошивка 3.2.1.0 устранила циклическую перезагрузку.", context).isPassed()).isTrue();
        assertThat(all.process("The string 2001:db8::1 appears here.", context).isPassed()).isTrue();

        assertThat(all.process("Server IP: 192.168.1.1", context).text())
                .contains("[IP_ADDRESS REDACTED]");
        assertThat(all.process("Connected from 203.0.113.7", context).text())
                .contains("[IP_ADDRESS REDACTED]");
        assertThat(all.process("IPv6 address: 2001:db8::1 is assigned", context).text())
                .contains("[IP_ADDRESS REDACTED]");
        assertThat(all.process("curl https://8.8.8.8/api/data", context).text())
                .contains("[IP_ADDRESS REDACTED]");
    }

    @Test
    @DisplayName("dates without birth context stay benign while birth context is still masked")
    void dateProtection() {
        PiiMasker all = masker(PiiMaskingStrategy.REDACT);

        assertThat(all.process("The invoice dated 2024-03-15 is due within 30 days.", context).isPassed())
                .isTrue();
        assertThat(all.process("Встреча перенесена на 22.04.2025 в 10:00.", context).isPassed()).isTrue();
        assertThat(all.process("Born on 14.03.1985 in a small town.", context).text())
                .contains("[DATE_OF_BIRTH REDACTED]");
        assertThat(all.process("Дата рождения: 12.04.1990 указана в профиле.", context).text())
                .contains("[DATE_OF_BIRTH REDACTED]");
    }

    @Test
    @DisplayName("refund reference with card ending digits is not treated as a card number")
    void refundCardEndingNotMasked() {
        PiiMasker all = masker(PiiMaskingStrategy.REDACT);
        String refund = "Customer's order #A-88213-B, SKU 77410-XL, refund issued to "
                + "card ending 4421 on 2024-03-09.";

        assertThat(all.process(refund, context).isPassed()).isTrue();
        assertThat(all.process("Your card ending 4421 was charged $50", context).text())
                .contains("[CREDIT_CARD REDACTED]");
    }
}
