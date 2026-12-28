package io.jguardrails.detectors.input.pii;

import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("ReversiblePiiMasker and session vault")
class ReversiblePiiMaskerTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private static RailContext session(String id) {
        return RailContext.builder().sessionId(id).build();
    }

    @Test
    @DisplayName("phone context prefix stays outside reversible token")
    void phoneContextPrefixStaysOutsideToken() {
        ReversiblePiiMasker masker = ReversiblePiiMasker.builder()
                .entities(PiiEntity.PHONE)
                .build();
        RailContext context = session("phone-prefix");
        RailResult result = masker.process("Call me at 621123456", context);

        assertThat(result.isModified()).isTrue();
        assertThat(result.text()).isEqualTo("Call me at <PHONE_1>");
        assertThat(result.metadata().toString()).doesNotContain("621123456");
        assertThat(masker.reidentify(result.text(), context, PiiEntity.PHONE))
                .isEqualTo("Call me at 621123456");
    }

    @Test
    @DisplayName("secret assignment masks only the value and round-trips through the vault")
    void secretAssignmentPrefixStaysOutsideToken() {
        PiiEntity secretAssignment = PiiEntity.valueOf("SECRET_ASSIGNMENT");
        ReversiblePiiMasker masker = ReversiblePiiMasker.builder()
                .entities(secretAssignment)
                .build();
        RailContext context = session("secret-prefix");
        RailResult result = masker.process("password: hunter2-secret", context);

        assertThat(result.isModified()).isTrue();
        assertThat(result.text()).startsWith("password: <SECRET_ASSIGNMENT_");
        assertThat(result.text()).doesNotContain("hunter2-secret");
        assertThat(result.metadata().toString()).doesNotContain("hunter2-secret");
        assertThat(masker.reidentify(result.text(), context, secretAssignment))
                .isEqualTo("password: hunter2-secret");
    }

    @Test
    @DisplayName("JSON secret assignment preserves quotes and round-trips through the vault")
    void jsonSecretAssignmentPreservesQuotesAndRoundTrips() {
        PiiEntity secretAssignment = PiiEntity.valueOf("SECRET_ASSIGNMENT");
        ReversiblePiiMasker masker = ReversiblePiiMasker.builder()
                .entities(secretAssignment)
                .build();
        RailContext context = session("secret-json");
        RailResult result = masker.process("{\"password\": \"Qwerty123!\"}", context);

        assertThat(result.text())
                .startsWith("{\"password\": \"<SECRET_ASSIGNMENT_")
                .endsWith("\"}")
                .doesNotContain("Qwerty123!");
        assertThat(result.metadata().toString()).doesNotContain("Qwerty123!");
        assertThat(masker.reidentify(result.text(), context, secretAssignment))
                .isEqualTo("{\"password\": \"Qwerty123!\"}");
    }

    @Test
    @DisplayName("JSON secret with escaped quote is fully tokenized and remains valid JSON")
    void jsonSecretWithEscapedQuoteIsFullyTokenized() {
        PiiEntity secretAssignment = PiiEntity.valueOf("SECRET_ASSIGNMENT");
        ReversiblePiiMasker masker = ReversiblePiiMasker.builder()
                .entities(secretAssignment)
                .build();
        RailContext context = session("secret-json-escaped");
        String input = "{\"password\": \"ab\\\"cd1234\"}";
        RailResult result = masker.process(input, context);
        JsonNode parsed = JSON.readTree(result.text());

        assertThat(parsed.get("password").asString())
                .startsWith("<SECRET_ASSIGNMENT_")
                .endsWith(">");
        assertThat(result.text())
                .doesNotContain("ab")
                .doesNotContain("cd1234")
                .doesNotContain("ab\\\"cd1234");
        assertThat(masker.reidentify(result.text(), context, secretAssignment))
                .isEqualTo(input);
    }

    @Test
    @DisplayName("JSON secret with spaces is fully tokenized and remains valid JSON")
    void jsonSecretWithSpacesIsFullyTokenized() {
        PiiEntity secretAssignment = PiiEntity.valueOf("SECRET_ASSIGNMENT");
        ReversiblePiiMasker masker = ReversiblePiiMasker.builder()
                .entities(secretAssignment)
                .build();
        RailContext context = session("secret-json-spaces");
        String input = "{\"password\": \"my secret pass\"}";
        RailResult result = masker.process(input, context);
        JsonNode parsed = JSON.readTree(result.text());

        assertThat(parsed.get("password").asString())
                .startsWith("<SECRET_ASSIGNMENT_")
                .endsWith(">");
        assertThat(result.text())
                .doesNotContain("my")
                .doesNotContain("secret")
                .doesNotContain("my secret pass");
        assertThat(masker.reidentify(result.text(), context, secretAssignment))
                .isEqualTo(input);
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
        assertThat(vault.size(context)).isEqualTo(1);

        clock.advance(Duration.ofMinutes(6));
        assertThat(vault.size(context)).isZero();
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

        assertThat(vault.size(context)).isLessThanOrEqualTo(2);
        assertThat(masker.reidentify(first, context, PiiEntity.EMAIL)).isEqualTo(first);
    }

    @Test
    @DisplayName("missing sessionId blocks masking and cannot restore another session's token")
    void missingSessionIdDoesNotShareDefaultScope() {
        ReversiblePiiMasker masker = ReversiblePiiMasker.builder()
                .entities(PiiEntity.EMAIL).build();
        RailContext owner = session("owner-session");
        String tokenized = masker.process("alice@example.com", owner).text();

        RailContext firstNoSession = RailContext.builder().userId("u1").build();
        RailContext secondNoSession = RailContext.builder().userId("u2").build();

        RailResult result = masker.process("bob@example.com", firstNoSession);
        assertThat(result.isBlocked()).isTrue();
        assertThat(result.reason()).isEqualTo("Reversible PII masking requires a sessionId");
        assertThat(masker.reidentify(tokenized, firstNoSession, PiiEntity.EMAIL))
                .isEqualTo(tokenized);
        assertThat(masker.reidentify(tokenized, secondNoSession, PiiEntity.EMAIL))
                .isEqualTo(tokenized);
    }

    @Test
    @SuppressWarnings("deprecation")
    @DisplayName("blank or null session ids are rejected instead of using a shared default")
    void blankOrNullSessionIdIsRejected() {
        PiiVault vault = new PiiVault(10, Duration.ofMinutes(5), Clock.systemUTC());

        assertThatThrownBy(() -> vault.tokenize((String) null, PiiEntity.EMAIL, "a@example.com"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> vault.tokenize("", PiiEntity.EMAIL, "a@example.com"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> vault.tokenize("   ", PiiEntity.EMAIL, "a@example.com"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> vault.restoreAll((String) null, "x", Set.of(PiiEntity.EMAIL)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> vault.tokenize(
                RailContext.builder().userId("user-only").build(),
                PiiEntity.EMAIL, "a@example.com"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("same sessionId with different userIds is isolated")
    void sameSessionDifferentUsersAreIsolated() {
        ReversiblePiiMasker masker = ReversiblePiiMasker.builder()
                .entities(PiiEntity.EMAIL).build();
        RailContext alice = RailContext.builder().userId("alice").sessionId("shared").build();
        RailContext bob = RailContext.builder().userId("bob").sessionId("shared").build();

        String aliceToken = masker.process("alice@example.com", alice).text();
        assertThat(aliceToken).isEqualTo("<EMAIL_1>");
        assertThat(masker.reidentify(aliceToken, bob, PiiEntity.EMAIL))
                .isEqualTo(aliceToken);

        String bobToken = masker.process("bob@example.com", bob).text();
        assertThat(bobToken).isEqualTo("<EMAIL_1>");
        assertThat(masker.reidentify(aliceToken, bob, PiiEntity.EMAIL))
                .isEqualTo("bob@example.com");
        assertThat(masker.reidentify(bobToken, alice, PiiEntity.EMAIL))
                .isEqualTo("alice@example.com");
    }

    @Test
    @DisplayName("cleanupExpired removes empty sessions")
    void cleanupExpiredRemovesEmptySessions() {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-22T00:00:00Z"));
        PiiVault vault = new PiiVault(10, Duration.ofMinutes(5), clock);
        RailContext context = session("expired-session");
        vault.tokenize(context, PiiEntity.EMAIL, "expired@example.com");
        assertThat(vault.sessionCount()).isEqualTo(1);

        clock.advance(Duration.ofMinutes(6));
        vault.cleanupExpired();

        assertThat(vault.sessionCount()).isZero();
        assertThat(vault.size(context)).isZero();
    }

    @Test
    @DisplayName("tokenize triggers global cleanup at most once per minute")
    void tokenizeCleanupIsThrottled() {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-22T00:00:00Z"));
        PiiVault vault = new PiiVault(10, Duration.ofSeconds(10), clock);
        RailContext oldContext = session("old");
        vault.tokenize(oldContext, PiiEntity.EMAIL, "old@example.com");

        clock.advance(Duration.ofSeconds(11));
        vault.tokenize(session("new"), PiiEntity.EMAIL, "new@example.com");
        assertThat(vault.sessionCount()).isEqualTo(2);

        clock.advance(Duration.ofSeconds(61));
        vault.tokenize(session("survivor"), PiiEntity.EMAIL, "survivor@example.com");
        assertThat(vault.sessionCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("maxSessions evicts the oldest session")
    void maxSessionsEvictsOldestSession() {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-22T00:00:00Z"));
        PiiVault vault = new PiiVault(10, 2, Duration.ofMinutes(30), clock);
        RailContext first = session("first");
        RailContext second = session("second");
        RailContext third = session("third");

        String firstToken = vault.tokenize(first, PiiEntity.EMAIL, "first@example.com");
        String secondToken = vault.tokenize(second, PiiEntity.EMAIL, "second@example.com");
        String thirdToken = vault.tokenize(third, PiiEntity.EMAIL, "third@example.com");

        assertThat(vault.sessionCount()).isEqualTo(2);
        assertThat(vault.restore(first, firstToken, Set.of(PiiEntity.EMAIL))).isEmpty();
        assertThat(vault.restore(second, secondToken, Set.of(PiiEntity.EMAIL)))
                .contains("second@example.com");
        assertThat(vault.restore(third, thirdToken, Set.of(PiiEntity.EMAIL)))
                .contains("third@example.com");
    }

    @Test
    @DisplayName("100 threads x 100 tokenizations are safe and produce unique token numbers")
    void concurrentTokenizationIsSafeAndUnique() throws Exception {
        PiiVault vault = new PiiVault(20_000, Duration.ofMinutes(30), Clock.systemUTC());
        RailContext context = RailContext.builder()
                .userId("concurrent-user").sessionId("concurrent-session").build();
        ExecutorService pool = Executors.newFixedThreadPool(100);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<List<String>>> futures = new ArrayList<>();
        try {
            for (int thread = 0; thread < 100; thread++) {
                final int threadId = thread;
                futures.add(pool.submit(() -> {
                    start.await();
                    List<String> tokens = new ArrayList<>(100);
                    for (int i = 0; i < 100; i++) {
                        tokens.add(vault.tokenize(context, PiiEntity.EMAIL,
                                "user" + threadId + "-" + i + "@example.com"));
                    }
                    return tokens;
                }));
            }
            start.countDown();

            Pattern tokenPattern = Pattern.compile("<EMAIL_(\\d+)>");
            Set<Long> sequenceNumbers = new HashSet<>();
            int total = 0;
            for (Future<List<String>> future : futures) {
                for (String token : future.get(30, TimeUnit.SECONDS)) {
                    Matcher matcher = tokenPattern.matcher(token);
                    assertThat(matcher.matches()).as("token format: %s", token).isTrue();
                    assertThat(sequenceNumbers.add(Long.parseLong(matcher.group(1))))
                            .as("duplicate token number in %s", token).isTrue();
                    total++;
                }
            }
            assertThat(total).isEqualTo(10_000);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    @DisplayName("bare secret values with braces are fully tokenized and closing brace stays")
    void bareSecretValuesWithBracesAreFullyTokenized() {
        PiiEntity secretAssignment = PiiEntity.valueOf("SECRET_ASSIGNMENT");
        ReversiblePiiMasker masker = ReversiblePiiMasker.builder()
                .entities(secretAssignment)
                .build();
        RailContext context = session("secret-braces");

        String first = "password=Qw{erty123!";
        RailResult firstResult = masker.process(first, context);
        assertThat(firstResult.text())
                .startsWith("password=<SECRET_ASSIGNMENT_")
                .endsWith(">")
                .doesNotContain("Qw{erty123!");
        assertThat(masker.reidentify(firstResult.text(), context, secretAssignment))
                .isEqualTo(first);

        String second = "password=abcd}efgh";
        RailResult secondResult = masker.process(second, context);
        assertThat(secondResult.text())
                .startsWith("password=<SECRET_ASSIGNMENT_")
                .endsWith(">")
                .doesNotContain("abcd}efgh");
        assertThat(masker.reidentify(secondResult.text(), context, secretAssignment))
                .isEqualTo(second);

        String third = "{\"password\":abcd1234}";
        RailResult thirdResult = masker.process(third, context);
        assertThat(thirdResult.text())
                .startsWith("{\"password\":<SECRET_ASSIGNMENT_")
                .endsWith(">}")
                .doesNotContain("abcd1234");
        assertThat(masker.reidentify(thirdResult.text(), context, secretAssignment))
                .isEqualTo(third);
    }

    @Test
    @DisplayName("clearSession removes mappings")
    void clearSession() {
        ReversiblePiiMasker masker = ReversiblePiiMasker.builder()
                .entities(PiiEntity.EMAIL).build();
        RailContext context = session("clear");
        String tokenized = masker.process("x@example.com", context).text();
        masker.vault().clearSession(context);
        assertThat(masker.vault().size(context)).isZero();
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
