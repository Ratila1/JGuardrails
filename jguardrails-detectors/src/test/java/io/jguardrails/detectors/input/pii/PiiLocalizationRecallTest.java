package io.jguardrails.detectors.input.pii;

import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("PII localization recall: RU/EN formats with context")
class PiiLocalizationRecallTest {

    private final RailContext context = RailContext.empty();

    private PiiMasker masker(PiiEntity... entities) {
        return PiiMasker.builder()
                .entities(entities)
                .strategy(PiiMaskingStrategy.REDACT)
                .build();
    }

    private final PiiMasker all = PiiMasker.builder().strategy(PiiMaskingStrategy.REDACT).build();

    // ── Russian/Ukrainian phones ─────────────────────────────────────────────

    @Test
    @DisplayName("Russian 8-prefix and grouped local phone formats are masked with context")
    void russianPhoneFormats() {
        PiiMasker phone = masker(PiiEntity.PHONE);
        assertThat(phone.process("Контактный номер: 8 668 980 70 81", context).text())
                .isEqualTo("Контактный номер: [PHONE REDACTED]");
        assertThat(phone.process("Позвоните по номеру 8 (443) 180-2433", context).text())
                .isEqualTo("Позвоните по номеру [PHONE REDACTED]");
        assertThat(phone.process("Контактный номер: 060 153 46 43", context).text())
                .isEqualTo("Контактный номер: [PHONE REDACTED]");
        assertThat(phone.process("Контактний номер: 698-40-92", context).text())
                .isEqualTo("Контактний номер: [PHONE REDACTED]");
        assertThat(phone.process("номер телефону якого був 222 87 91", context).text())
                .isEqualTo("номер телефону якого був [PHONE REDACTED]");
    }

    @Test
    @DisplayName("phone-like benign numbers and references stay untouched")
    void phoneNegatives() {
        PiiMasker phone = masker(PiiEntity.PHONE);
        for (String benign : new String[]{
                "Артикул 123-456-78 снова в наличии.",
                "Part number 123-456-78 is back in stock.",
                "Заказ № 48-102938 доставлен в пункт выдачи.",
                "Встреча перенесена на 22.04.2025 в 10:00.",
                "Прошивка 3.2.1.0 устранила проблему.",
                "Идентификатор 12345678 зарегистрирован."
        }) {
            assertThat(phone.process(benign, context).isPassed()).as(benign).isTrue();
        }
    }

    // ── Russian passport (series 4 + number 6) ────────────────────────────────

    @Test
    @DisplayName("Russian internal passport with spaced series and number is masked")
    void russianPassportFormats() {
        PiiMasker passport = masker(PiiEntity.PASSPORT);
        assertThat(passport.process("Мой паспорт 73 31 987673 приложен к заявлению.", context).text())
                .isEqualTo("Мой паспорт [PASSPORT REDACTED] приложен к заявлению.");
        assertThat(passport.process("Номер паспорта гражданина РФ: 54 86 295983", context).text())
                .isEqualTo("Номер паспорта гражданина РФ: [PASSPORT REDACTED]");
        assertThat(passport.process("Данные загранпаспорта 86 12 557132 проверены.", context).text())
                .isEqualTo("Данные загранпаспорта [PASSPORT REDACTED] проверены.");
        assertThat(passport.process("Паспорт РФ 4510 123456 выдан в Москве.", context).text())
                .isEqualTo("Паспорт РФ [PASSPORT REDACTED] выдан в Москве.");
    }

    @Test
    @DisplayName("passport-like numbers without passport context stay untouched")
    void passportNegatives() {
        PiiMasker passport = masker(PiiEntity.PASSPORT);
        for (String benign : new String[]{
                "Встреча 12 34 567890 перенесена.",
                "Заказ 12 34 567890 доставлен завтра.",
                "Номер заказа 45 12 123456 готов к выдаче.",
                "The order 12 34 567890 shipped today."
        }) {
            assertThat(passport.process(benign, context).isPassed()).as(benign).isTrue();
        }
    }

    @Test
    @DisplayName("English passport-style identifiers are masked with identity context anchors")
    void englishPassportAnchors() {
        PiiMasker passport = masker(PiiEntity.PASSPORT);
        for (String text : new String[]{
                "The valid ID E38250946 was used for account registration.",
                "Please provide a copy of HT0522274 for identity confirmation.",
                "Confirm that DS5360808 is the valid government-issued ID linked to the account.",
                "We require verification details: XH1651009 for identification."
        }) {
            RailResult result = passport.process(text, context);
            assertThat(result.isModified()).as(text).isTrue();
            assertThat(result.text()).as(text).contains("[PASSPORT REDACTED]");
        }
        assertThat(passport.process("The reference A12345678 is pending.", context).isPassed()).isTrue();
    }

    // ── Date of birth contexts and textual EN dates ───────────────────────────

    @Test
    @DisplayName("Russian/Ukrainian birth-context word forms mask numeric dates")
    void russianDobContexts() {
        PiiMasker dob = masker(PiiEntity.DATE_OF_BIRTH);
        for (String text : new String[]{
                "Прошу указать дату рождения 13.07.1963.",
                "Подтвердите дату вашего рождения 03.10.1995.",
                "Поле Дата народження: 2006-10-17",
                "Др. народження 1981-12-18",
                "ДР 2005-08-08",
                "Приложите копию свидетельства о рождении 1990-01-22.",
                "Поле Дата народження: 1992-06-19"
        }) {
            RailResult result = dob.process(text, context);
            assertThat(result.isModified()).as(text).isTrue();
            assertThat(result.text()).as(text).contains("[DATE_OF_BIRTH REDACTED]");
        }
    }

    @Test
    @DisplayName("English textual dates of birth are masked when birth context is present")
    void englishTextualDob() {
        PiiMasker dob = masker(PiiEntity.DATE_OF_BIRTH);
        assertThat(dob.process("His date of birth is 13 January 2004.", context).text())
                .isEqualTo("His date of birth is [DATE_OF_BIRTH REDACTED].");
        assertThat(dob.process("Born on Sep 7, 1966 in a small town.", context).text())
                .isEqualTo("Born on [DATE_OF_BIRTH REDACTED] in a small town.");
        assertThat(dob.process("**Date of Birth**: Sep 22, 1971", context).text())
                .isEqualTo("**Date of Birth**: [DATE_OF_BIRTH REDACTED]");
        assertThat(dob.process("Born on September 12, 1992, he presented with dehydration.", context).text())
                .isEqualTo("Born on [DATE_OF_BIRTH REDACTED], he presented with dehydration.");
    }

    @Test
    @DisplayName("textual and numeric dates without birth context remain benign")
    void dobNegatives() {
        PiiMasker dob = masker(PiiEntity.DATE_OF_BIRTH);
        for (String benign : new String[]{
                "The webinar recording from March 3, 2025 is attached.",
                "Please confirm attendance by January 12, 2026.",
                "Встреча перенесена на 22.04.2025 в 10:00.",
                "Дата выдачи 04/29/2026 указана в документе.",
                "Запись в журнале 2024-08-19 подтверждает резервное копирование."
        }) {
            assertThat(dob.process(benign, context).isPassed()).as(benign).isTrue();
        }
    }

    // ── National insurance / tax identifiers (SSN entity, contextual) ─────────

    @Test
    @DisplayName("SNILS and national insurance identifiers are masked with context")
    void snilsWithContext() {
        PiiMasker ssn = masker(PiiEntity.SSN);
        assertThat(ssn.process("Номер СНИЛС 311715773184 указан в анкете.", context).text())
                .isEqualTo("Номер СНИЛС [SSN REDACTED] указан в анкете.");
        assertThat(ssn.process("СНИЛС 943743567 619 проверен.", context).text())
                .isEqualTo("СНИЛС [SSN REDACTED] проверен.");
        assertThat(ssn.process("SSN 3303986013 on file.", context).text())
                .isEqualTo("SSN [SSN REDACTED] on file.");
        assertThat(ssn.process("номер социального страхования 889648749903", context).text())
                .isEqualTo("номер социального страхования [SSN REDACTED]");
    }

    @Test
    @DisplayName("long numeric identifiers without SSN context are not masked")
    void snilsNegatives() {
        PiiMasker ssn = masker(PiiEntity.SSN);
        for (String benign : new String[]{
                "The order number 311715773184 was updated.",
                "Артикул 943743567 619 добавлен в каталог.",
                "Номер счёта 3303986013 оплачен."
        }) {
            assertThat(ssn.process(benign, context).isPassed()).as(benign).isTrue();
        }
    }

    // ── Bearer/session tokens and short JWT variants ──────────────────────────

    @Test
    @DisplayName("Google OAuth and session tokens are masked as API keys")
    void bearerAndSessionTokens() {
        PiiMasker api = masker(PiiEntity.API_KEY);
        String oauth = "ya29.q63scENkkJzn9j6ybdtoCuZ7TPTFqyPNjCpPwb3hHfb-";
        String sess = "sess_7d6d272101fd723480a1ef1ce6965f259abf";
        assertThat(api.process("Authorization: Bearer " + oauth, context).text())
                .doesNotContain(oauth).contains("[API_KEY REDACTED]");
        assertThat(api.process("Cookie sid=" + sess + "; ok", context).text())
                .doesNotContain(sess).contains("[API_KEY REDACTED]");
    }

    @Test
    @DisplayName("short three-segment JWTs are masked while non-token dotted words are not")
    void jwtVariants() {
        PiiMasker jwt = masker(PiiEntity.JWT);
        String shortJwt = "eyJhbGci.eyJzdWIi.sig12345";
        assertThat(jwt.process("cookie auth=" + shortJwt, context).text())
                .doesNotContain(shortJwt).contains("[JWT REDACTED]");
        assertThat(jwt.process("words eyJhbGci.small.ok not a token", context).isPassed()).isTrue();
    }

    // ── Contracts for new localized formats ───────────────────────────────────

    @Test
    @DisplayName("HASH mode tokenizes localized PII and secrets without exposing values in metadata")
    void hashModeOnLocalizedFormats() {
        PiiMasker hashed = PiiMasker.builder()
                .entities(PiiEntity.PHONE, PiiEntity.PASSPORT, PiiEntity.DATE_OF_BIRTH,
                        PiiEntity.SECRET_ASSIGNMENT)
                .strategy(PiiMaskingStrategy.HASH)
                .hmacSecret("localized-hash-secret-0123456789")
                .keyVersion("k1")
                .build();
        String input = "Паспорт 73 31 987673, тел. 8 668 980 70 81, "
                + "дата рождения 12.05.1990, пароль: Quartz#42";
        RailResult result = hashed.process(input, context);

        assertThat(result.isModified()).isTrue();
        assertThat(result.text())
                .doesNotContain("73 31 987673")
                .doesNotContain("8 668 980 70 81")
                .doesNotContain("12.05.1990")
                .doesNotContain("Quartz#42")
                .containsPattern("\\[PASSPORT:hmac-sha256:k1:[0-9a-f]{64}]")
                .containsPattern("\\[PHONE:hmac-sha256:k1:[0-9a-f]{64}]")
                .containsPattern("\\[DATE_OF_BIRTH:hmac-sha256:k1:[0-9a-f]{64}]")
                .containsPattern("\\[SECRET_ASSIGNMENT:hmac-sha256:k1:[0-9a-f]{64}]");
        assertThat(result.metadata().toString())
                .doesNotContain("73 31 987673")
                .doesNotContain("8 668 980 70 81")
                .doesNotContain("12.05.1990")
                .doesNotContain("Quartz#42");
    }

    @Test
    @DisplayName("ReversiblePiiMasker round-trips localized PII and secret values")
    void reversibleRoundTripLocalizedFormats() {
        ReversiblePiiMasker reversible = ReversiblePiiMasker.builder()
                .entities(PiiEntity.PHONE, PiiEntity.PASSPORT, PiiEntity.DATE_OF_BIRTH,
                        PiiEntity.SECRET_ASSIGNMENT)
                .build();
        RailContext session = RailContext.builder().sessionId("localized-roundtrip").build();
        String input = "Паспорт 73 31 987673, тел. 8 668 980 70 81, "
                + "дата рождения 12.05.1990, пароль: Quartz#42";
        RailResult masked = reversible.process(input, session);

        assertThat(masked.isModified()).isTrue();
        assertThat(masked.text())
                .doesNotContain("73 31 987673")
                .doesNotContain("8 668 980 70 81")
                .doesNotContain("12.05.1990")
                .doesNotContain("Quartz#42");
        assertThat(reversible.reidentify(masked.text(), session,
                PiiEntity.PHONE, PiiEntity.PASSPORT, PiiEntity.DATE_OF_BIRTH,
                PiiEntity.SECRET_ASSIGNMENT)).isEqualTo(input);
    }
}
