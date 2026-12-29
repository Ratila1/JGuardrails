package io.jguardrails.detectors.input.pii;

import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("PII benign-span hardening: EN benign categories and strong entities")
class PiiBenignSpanHardeningTest {

    private final RailContext context = RailContext.empty();
    private final PiiMasker all = PiiMasker.builder()
            .strategy(PiiMaskingStrategy.REDACT)
            .build();

    @Test
    @DisplayName("benign URLs with asset sizes, dated files, release archives and slugs stay untouched")
    void benignUrlLookalikesStayUntouched() {
        String[] benign = {
                "Download the logo at https://cdn.example.com/assets/logo@2x.png.",
                "Icons: https://static.example.com/img/sprite@3x.svg",
                "Open https://example.com/files/report@2024-03-15.pdf",
                "Download https://example.com/deploy/app-release@v1.2.3.tar.gz",
                "See https://example.com/catalog/sk-hynix-announces-new-memory-chips for details.",
                "Docs: https://example.com/oauth/callback?code=notfound",
                "Docs: https://example.com/search?key=architecture",
                "Read https://example.com/blog/how-to-set-a-password for tips.",
                "See https://example.com/api/reference#authentication"
        };
        for (String text : benign) {
            RailResult result = all.process(text, context);
            assertThat(result.isPassed()).as("%s => %s | %s", text, result.text(),
                    result.metadata()).isTrue();
        }
    }

    @Test
    @DisplayName("four-part versions near generic device/client/server words stay untouched")
    void dottedVersionLookalikesStayUntouched() {
        String[] benign = {
                "The device runs 2.0.0.1 after the update.",
                "Upgrade the public client to 1.4.0.2 before rollout.",
                "Install model 1.2.3.4 for the local server.",
                "The client ships 4.5.6.7 by default.",
                "Node 18.19.0.1 runs on the machine.",
                "nginx 1.24.0.1 on the proxy.",
                "OS 14.4.1.0 deployed on a device.",
                "Release notes for version 1.2.3.4 on the server.",
                "Asset tag 14.4.1.0 lives in the local environment."
        };
        for (String text : benign) {
            assertThat(all.process(text, context).isPassed()).as(text).isTrue();
        }
    }

    @Test
    @DisplayName("benign number and order references stay untouched")
    void numberAndOrderReferenceLookalikesStayUntouched() {
        String[] benign = {
                "Device serial 1.2.3.4 registered",
                "Check number 1.2.3.4 on the client.",
                "Part 1.2.3.4 ships with the device.",
                "Model 2.0.0.1 is installed on the node.",
                "Order key: 12345678 was updated.",
                "Order token: 48291034 was updated.",
                "Invoice key: INV-2024-004512",
                "Reference key: 2025-004512 was archived.",
                "Ticket token: 82731 is pending.",
                "Order ID: 48291034 is ready.",
                "Backup completed 2024-03-15 on the server."
        };
        for (String text : benign) {
            assertThat(all.process(text, context).isPassed()).as(text).isTrue();
        }
    }

    @Test
    @DisplayName("strong entities in URLs, benign spans and reference contexts remain masked")
    void strongEntitiesRemainMasked() {
        String key = "sk-" + "proj-" + "a".repeat(48);
        String lowerMixedKey = "sk-live-abc123-def456-ghi789";
        String jwt = "eyJhbGciOiJIUzI1NiJ9"
                + ".eyJzdWIiOiIxMjM0NTY3ODkwIn0"
                + ".dozjgNryP4J3jVmNHl0w5N_XgL0n3I9PlFUP0THsR8U";

        assertMasked("Account https://alice@example.com/settings", "alice@example.com", "EMAIL");
        assertMasked("Write to alice@example.com about the release.", "alice@example.com", "EMAIL");
        assertMasked("See https://api.example.com/v1?key=" + key, key, "API_KEY");
        assertMasked("Token " + lowerMixedKey + " stays secret", lowerMixedKey, "API_KEY");
        assertMasked("Open https://example.com/callback?token=" + jwt, jwt, "JWT");
        assertMasked("GET https://api.example.com/v2/me?access_token=ZyQ8rT3vN1mLx6Bk&format=json",
                "ZyQ8rT3vN1mLx6Bk", "SECRET_ASSIGNMENT");
        assertMasked("GET /callback?code=AbC9xQ2mLpR7vT&state=home",
                "AbC9xQ2mLpR7vT", "SECRET_ASSIGNMENT");
        assertMasked("Order password: Quartz#42 for the portal", "Quartz#42",
                "SECRET_ASSIGNMENT");
        assertMasked("Invoice api_key: Kd82-pLq0-zXv7 is rotated", "Kd82-pLq0-zXv7",
                "SECRET_ASSIGNMENT");
        assertMasked("Server IP: 192.168.1.1", "192.168.1.1", "IP_ADDRESS");
        assertMasked("Connected from 203.0.113.7", "203.0.113.7", "IP_ADDRESS");
        assertMasked("IPv6 address: 2001:db8::1 is assigned", "2001:db8::1", "IP_ADDRESS");
        assertMasked("curl https://8.8.8.8/api/data", "8.8.8.8", "IP_ADDRESS");
        assertMasked("{\"client_ip\": \"10.0.0.1\"}", "10.0.0.1", "IP_ADDRESS");
        assertMasked("Card 4276 1234 5678 9014 was charged", "4276 1234 5678 9014",
                "CREDIT_CARD");
        assertMasked("IBAN: DE89 3704 0044 0532 0130 00", "DE89 3704 0044 0532 0130 00", "IBAN");
    }

    private void assertMasked(String input, String value, String entity) {
        RailResult result = all.process(input, context);
        assertThat(result.isModified()).as(input).isTrue();
        assertThat(result.text()).as(input).doesNotContain(value);
        assertThat(result.metadata().toString()).as(input).contains("type=" + entity);
    }
}
