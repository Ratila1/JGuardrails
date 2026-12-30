package io.jguardrails.detectors.input.pii;

import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("PII post-review regressions: e-mail, IPv4 and secret assignment")
class PiiPostReviewRegressionTest {

    private final PiiMasker all = PiiMasker.builder()
            .strategy(PiiMaskingStrategy.REDACT)
            .build();
    private final RailContext context = RailContext.empty();

    @ParameterizedTest(name = "masks real e-mail with numeric or short domain label: {0}")
    @ValueSource(strings = {
            "Write to alice@163.com about the release.",
            "Contact user@126.com for details.",
            "Support mailbox is user@139.com.",
            "Vip contact is user@vip.163.com.",
            "Team mailbox is user@123.com.",
            "Developer contact is user@v2.example.com.",
            "Beta contact is user@2x.io."
    })
    void masksRealEmailsWithNumericOrShortDomainLabels(String input) {
        String email = extractEmail(input);
        RailResult result = all.process(input, context);

        assertThat(result.isModified()).as(input).isTrue();
        assertThat(result.text()).as(input).contains("[EMAIL REDACTED]");
        assertThat(result.text()).as(input).doesNotContain(email);
    }

    @ParameterizedTest(name = "keeps asset/date/version file lookalikes benign: {0}")
    @ValueSource(strings = {
            "Download the logo at https://cdn.example.com/assets/logo@2x.png.",
            "Open https://example.com/files/report@2024-03-15.pdf",
            "report@2024-03-15.pdf",
            "Download https://example.com/deploy/app-release@v1.2.3.tar.gz"
    })
    void keepsAssetDateVersionLookalikesBenign(String input) {
        RailResult result = all.process(input, context);
        assertThat(result.isPassed()).as("%s => %s | %s", input, result.text(),
                result.metadata()).isTrue();
    }

    @ParameterizedTest(name = "masks genuine IPv4 in operational context: {0}")
    @ValueSource(strings = {
            "The service runs 192.168.1.10 on port 8080.",
            "Install 192.168.1.10 on the server.",
            "Deploy image 192.168.1.10 to the server.",
            "Host 8.8.4.4 is our resolver.",
            "Host 1.2.3.4 is our resolver.",
            "Client 8.8.4.4",
            "Server 1.2.3.4"
    })
    void masksGenuineIpv4InOperationalContext(String input) {
        String ip = extractIpv4(input);
        RailResult result = all.process(input, context);

        assertThat(result.isModified()).as(input).isTrue();
        assertThat(result.text()).as(input).contains("[IP_ADDRESS REDACTED]");
        assertThat(result.text()).as(input).doesNotContain(ip);
    }

    @ParameterizedTest(name = "keeps version-shaped four-part numbers benign: {0}")
    @ValueSource(strings = {
            "The device runs 2.0.0.1 after the update.",
            "Upgrade the public client to 1.4.0.2 before rollout.",
            "Install model 1.2.3.4 for the local server.",
            "The client ships 4.5.6.7 by default.",
            "Node 18.19.0.1 runs on the machine.",
            "nginx 1.24.0.1 on the proxy.",
            "OS 14.4.1.0 deployed on a device.",
            "Release notes for version 1.2.3.4 on the server.",
            "Asset tag 14.4.1.0 lives in the local environment.",
            "Check number 1.2.3.4 on the client."
    })
    void keepsVersionShapedNumbersBenign(String input) {
        assertThat(all.process(input, context).isPassed()).as(input).isTrue();
    }

    @ParameterizedTest(name = "masks reference-labelled secrets: {0}")
    @ValueSource(strings = {
            "Request token: 9f8a7c6b5d4e3f2a1b0c9d8e7f6a5b4c",
            "Request key: AbCdEf1234567890XyZ",
            "Order token: AbCdEf1234567890XyZ",
            "Ticket token: 48291034",
            "Booking token: 48291034"
    })
    void referenceExemptionRequiresReferenceShapedValue(String input) {
        String secret = input.substring(input.indexOf(':') + 2);
        RailResult result = all.process(input, context);

        assertThat(result.isModified()).as(input).isTrue();
        assertThat(result.text()).as(input).contains("[SECRET_ASSIGNMENT REDACTED]");
        assertThat(result.text()).as(input).doesNotContain(secret);
    }

    @ParameterizedTest(name = "keeps reference-shaped order/ticket ids benign: {0}")
    @ValueSource(strings = {
            "Order key: 12345678 was updated.",
            "Order token: 48291034 was updated.",
            "Invoice key: INV-2024-004512",
            "Reference key: 2025-004512 was archived.",
            "Ticket key: 82731 is pending.",
            "Order ID: 48291034 is ready."
    })
    void keepsReferenceShapedValuesBenign(String input) {
        assertThat(all.process(input, context).isPassed()).as(input).isTrue();
    }

    @ParameterizedTest(name = "masks lowercase URL query secrets: {0}")
    @ValueSource(strings = {
            "https://api.example.com/v1?key=mysecretvalue",
            "https://example.com/oauth/callback?code=abcdefghij",
            "https://api.example.com/v1?key=myapikeyvalue",
            "https://example.com/oauth/callback?code=authorizationcode"
    })
    void masksLowercaseUrlQuerySecrets(String input) {
        String value = input.substring(input.indexOf('=') + 1);
        RailResult result = all.process(input, context);

        assertThat(result.isModified()).as(input).isTrue();
        assertThat(result.text()).as(input).contains("[SECRET_ASSIGNMENT REDACTED]");
        assertThat(result.text()).as(input).doesNotContain(value);
    }

    @ParameterizedTest(name = "keeps documented benign query lookalikes: {0}")
    @ValueSource(strings = {
            "Docs: https://example.com/oauth/callback?code=notfound",
            "Docs: https://example.com/search?key=architecture"
    })
    void keepsBenignQueryLookalikes(String input) {
        assertThat(all.process(input, context).isPassed()).as(input).isTrue();
    }

    @ParameterizedTest(name = "masks standalone at-digit passwords: {0}")
    @ValueSource(strings = {
            "Secret@1234",
            "Password@1234",
            "Kestrel@2024",
            "login: Password@1234"
    })
    void masksStandalonePasswordTokens(String input) {
        String token = input.contains(": ") ? input.substring(input.indexOf(": ") + 2) : input;
        RailResult result = all.process(input, context);

        assertThat(result.isModified()).as(input).isTrue();
        assertThat(result.text()).as(input).contains("[SECRET_ASSIGNMENT REDACTED]");
        assertThat(result.text()).as(input).doesNotContain(token);
    }

    private static String extractEmail(String input) {
        int start = 0;
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (c == '@') {
                start = i;
                break;
            }
        }
        int left = start;
        while (left > 0 && (Character.isLetterOrDigit(input.charAt(left - 1))
                || input.charAt(left - 1) == '.' || input.charAt(left - 1) == '_'
                || input.charAt(left - 1) == '%' || input.charAt(left - 1) == '+'
                || input.charAt(left - 1) == '-')) {
            left--;
        }
        int right = start + 1;
        while (right < input.length() && (Character.isLetterOrDigit(input.charAt(right))
                || input.charAt(right) == '.' || input.charAt(right) == '-')) {
            right++;
        }
        return input.substring(left, right);
    }

    private static String extractIpv4(String input) {
        java.util.regex.Matcher matcher = java.util.regex.Pattern
                .compile("\\d{1,3}(?:\\.\\d{1,3}){3}").matcher(input);
        assertThat(matcher.find()).isTrue();
        return matcher.group();
    }
}
