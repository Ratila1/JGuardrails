package io.jguardrails.detectors.input.pii;

import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ReversiblePiiMasker and session vault")
class ReversiblePiiMaskerTest {

    private static RailContext session(String id) {
        return RailContext.builder().sessionId(id).build();
    }

    @Test
    @DisplayName("round-trips email and phone via session-scoped tokens without raw PII in output")
    void roundTripAndNoRawPii() {
        ReversiblePiiMasker masker = ReversiblePiiMasker.builder()
                .entities(PiiEntity.EMAIL, PiiEntity.PHONE)
                .build();
        RailContext context = session("s-1");
        RailResult result = masker.process(
                "Email john@example.com or call +1 555 010 1234", context);

        assertThat(result.isModified()).isTrue();
        assertThat(result.text()).doesNotContain("john@example.com")
                .doesNotContain("555 010 1234")
                .contains("<EMAIL_1>")
                .contains("<PHONE_2>");
        assertThat(result.metadata().toString()).doesNotContain("john@example.com");
        assertThat(result.reason()).doesNotContain("john@example.com");
        assertThat(masker.reidentify(result.text(), context, PiiEntity.EMAIL, PiiEntity.PHONE))
                .isEqualTo("Email john@example.com or call +1 555 010 1234");
    }

    @Test
    @DisplayName("re-identification is limited to allowed entity fields")
    void fieldControlledReidentification() {
        ReversiblePiiMasker masker = ReversiblePiiMasker.builder()
                .entities(PiiEntity.EMAIL, PiiEntity.PHONE)
                .build();
        RailContext context = session("s-2");
        String tokenized = masker.process(
                "john@example.com +1 555 010 1234", context).text();

        String emailOnly = masker.reidentify(tokenized, context, PiiEntity.EMAIL);
        assertThat(emailOnly).contains("john@example.com").contains("<PHONE_2>");
        assertThat(emailOnly).doesNotContain("555 010 1234");

        assertThat(masker.reidentify(tokenized, context)).isEqualTo(tokenized);
    }

    @Test
    @DisplayName("sessions are isolated")
    void sessionsIsolated() {
        ReversiblePiiMasker masker = ReversiblePiiMasker.builder()
                .entities(PiiEntity.EMAIL).build();
        RailContext first = session("s-a");
        RailContext second = session("s-b");
        String tokenized = masker.process("alice@example.com", first).text();

        assertThat(masker.reidentify(tokenized, second, PiiEntity.EMAIL)).isEqualTo(tokenized);
        assertThat(masker.reidentify(tokenized, first, PiiEntity.EMAIL))
                .isEqualTo("alice@example.com");
    }

    @Test
    @DisplayName("entries expire after TTL")
    void ttlExpiry() {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-22T00:00:00Z"));
        PiiVault vault = new PiiVault(10, Duration.ofMinutes(5), clock);
        ReversiblePiiMasker masker = ReversiblePiiMasker.builder()
                .entities(PiiEntity.EMAIL).vault(vault).build();
        RailContext context = session("ttl");
        String tokenized = masker.process("test@example.com", context).text();
        assertThat(vault.size("ttl")).isEqualTo(1);

        clock.advance(Duration.ofMinutes(6));
        assertThat(vault.size("ttl")).isZero();
        assertThat(masker.reidentify(tokenized, context, PiiEntity.EMAIL)).isEqualTo(tokenized);
    }

    @Test
    @DisplayName("vault size is bounded per session and evicts the oldest mapping")
    void vaultSizeBounded() {
        PiiVault vault = new PiiVault(2, Duration.ofMinutes(30), Clock.systemUTC());
        ReversiblePiiMasker masker = ReversiblePiiMasker.builder()
                .entities(PiiEntity.EMAIL).vault(vault).build();
        RailContext context = session("bounded");
        String first = masker.process("a@example.com", context).text();
        masker.process("b@example.com", context);
        masker.process("c@example.com", context);

        assertThat(vault.size("bounded")).isLessThanOrEqualTo(2);
        assertThat(masker.reidentify(first, context, PiiEntity.EMAIL)).isEqualTo(first);
    }

    @Test
    @DisplayName("clearSession removes mappings")
    void clearSession() {
        ReversiblePiiMasker masker = ReversiblePiiMasker.builder()
                .entities(PiiEntity.EMAIL).build();
        RailContext context = session("clear");
        String tokenized = masker.process("x@example.com", context).text();
        masker.vault().clearSession("clear");
        assertThat(masker.vault().size("clear")).isZero();
        assertThat(masker.reidentify(tokenized, context, PiiEntity.EMAIL)).isEqualTo(tokenized);
    }

    private static final class MutableClock extends Clock {
        private Instant now;

        private MutableClock(Instant now) {
            this.now = now;
        }

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
