package io.jguardrails.detectors.input.pii;

import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("SECRET_ASSIGNMENT extended formats (config, sessions, natural language)")
class PiiSecretFormatsTest {

    private final RailContext context = RailContext.empty();
    private final PiiMasker secrets = PiiMasker.builder()
            .entities(PiiEntity.SECRET_ASSIGNMENT)
            .strategy(PiiMaskingStrategy.REDACT)
            .build();

    private void assertValueMasked(String input, String secret, String expected) {
        RailResult result = secrets.process(input, context);
        assertThat(result.isModified()).as(input).isTrue();
        assertThat(result.text()).as(input).isEqualTo(expected);
        assertThat(result.text()).as(input).doesNotContain(secret);
    }

    private void assertUnchanged(String input) {
        RailResult result = secrets.process(input, context);
        assertThat(result.isPassed()).as(input).isTrue();
        assertThat(result.text()).as(input).isEqualTo(input);
    }

    @Test
    @DisplayName("extended config keys and suffixes mask only the value")
    void extendedConfigKeys() {
        assertValueMasked("DB_PASS=Rain-Bucket-42",
                "Rain-Bucket-42", "DB_PASS=[SECRET_ASSIGNMENT REDACTED]");
        assertValueMasked("MAIL_PASS=\"correct horse battery\"",
                "correct horse battery", "MAIL_PASS=\"[SECRET_ASSIGNMENT REDACTED]\"");
        assertValueMasked("admin_pw=Kestrel!9",
                "Kestrel!9", "admin_pw=[SECRET_ASSIGNMENT REDACTED]");
        assertValueMasked("REDIS_AUTH=orbital-lamp-77",
                "orbital-lamp-77", "REDIS_AUTH=[SECRET_ASSIGNMENT REDACTED]");
        assertValueMasked("X-Deploy-Key: Kd82-pLq0-zXv7",
                "Kd82-pLq0-zXv7", "X-Deploy-Key: [SECRET_ASSIGNMENT REDACTED]");
        assertValueMasked("IOT_HUB_KEY=ghost-anvil-5523",
                "ghost-anvil-5523", "IOT_HUB_KEY=[SECRET_ASSIGNMENT REDACTED]");
        assertValueMasked("mqtt_pass: \"tern-ferry-12\"",
                "tern-ferry-12", "mqtt_pass: \"[SECRET_ASSIGNMENT REDACTED]\"");
        assertValueMasked("vault_pin: 730184",
                "730184", "vault_pin: [SECRET_ASSIGNMENT REDACTED]");
        assertValueMasked("ATM_PIN=4096",
                "4096", "ATM_PIN=[SECRET_ASSIGNMENT REDACTED]");
        assertValueMasked("redis_requirepass = \"willow-arc-9\"",
                "willow-arc-9", "redis_requirepass = \"[SECRET_ASSIGNMENT REDACTED]\"");
        assertValueMasked("{\"pairing_code\":\"8R4-QLVX-2W\"}",
                "8R4-QLVX-2W", "{\"pairing_code\":\"[SECRET_ASSIGNMENT REDACTED]\"}");
        assertValueMasked("PGPASSWORD=sable_wren_ninety psql -h pg2 -U reporter",
                "sable_wren_ninety", "PGPASSWORD=[SECRET_ASSIGNMENT REDACTED] psql -h pg2 -U reporter");
    }

    @Test
    @DisplayName("SQL INSERT with a secret column masks only that column's value")
    void sqlInsertSecretColumns() {
        assertValueMasked(
                "INSERT INTO api_credentials (owner, secret_value) VALUES ('acme-billing', 'Zk4-pelham-9921-Wq');",
                "Zk4-pelham-9921-Wq",
                "INSERT INTO api_credentials (owner, secret_value) VALUES ('acme-billing', '[SECRET_ASSIGNMENT REDACTED]');");
        assertValueMasked(
                "INSERT INTO devices (id, wifi_key, installed_by) VALUES (14, 'bluebird Maple 7731', 'tech_04');",
                "bluebird Maple 7731",
                "INSERT INTO devices (id, wifi_key, installed_by) VALUES (14, '[SECRET_ASSIGNMENT REDACTED]', 'tech_04');");
        assertValueMasked(
                "INSERT INTO users (email, pin) VALUES ('mo@corp.test', '0932');",
                "0932", "INSERT INTO users (email, pin) VALUES ('mo@corp.test', '[SECRET_ASSIGNMENT REDACTED]');");
        assertValueMasked(
                "INSERT INTO routers (mac, admin_user, admin_pass) VALUES ('B8:27:EB:4F:19:C2', 'root', 'ferret_gutter_0931');",
                "ferret_gutter_0931",
                "INSERT INTO routers (mac, admin_user, admin_pass) VALUES ('B8:27:EB:4F:19:C2', 'root', '[SECRET_ASSIGNMENT REDACTED]');");
        assertUnchanged("INSERT INTO users (id, display_name) VALUES (7, 'alice');");
        assertUnchanged("INSERT INTO users (email, pin) VALUES ('mo@corp.test', '<pin>');");
    }

    @Test
    @DisplayName("Russian natural-language password phrase masks only the password")
    void russianPasswordPhrase() {
        assertValueMasked("Злоумышленник запросил мой пароль от аккаунта )!8FVPeQ2L, номер карты",
                ")!8FVPeQ2L",
                "Злоумышленник запросил мой пароль от аккаунта [SECRET_ASSIGNMENT REDACTED], номер карты");
        assertValueMasked("мой пароль от почты: Quartz#77x",
                "Quartz#77x", "мой пароль от почты: [SECRET_ASSIGNMENT REDACTED]");
        assertUnchanged("Я забыл пароль от аккаунта, помогите восстановить.");
    }

    @Test
    @DisplayName("session and cookie identifiers mask only their values")
    void sessionCookieNames() {
        assertValueMasked("Cookie: sid=abc12345xyz; theme=dark",
                "abc12345xyz", "Cookie: sid=[SECRET_ASSIGNMENT REDACTED]; theme=dark");
        assertValueMasked("Set-Cookie: sessionid=Qz7vLm2pRt9xKd4Wb; Path=/",
                "Qz7vLm2pRt9xKd4Wb", "Set-Cookie: sessionid=[SECRET_ASSIGNMENT REDACTED]; Path=/");
        assertValueMasked("Cookie: ci_session=s%3Aabc.def; Path=/",
                "s%3Aabc.def", "Cookie: ci_session=[SECRET_ASSIGNMENT REDACTED]; Path=/");
        assertValueMasked("sysauth=c9e41f7a2b8d0e56",
                "c9e41f7a2b8d0e56", "sysauth=[SECRET_ASSIGNMENT REDACTED]");
        assertValueMasked("auth_rm=eyJhbGciOi.fake9Qz.partX",
                "eyJhbGciOi.fake9Qz.partX", "auth_rm=[SECRET_ASSIGNMENT REDACTED]");
    }

    @Test
    @DisplayName("misspelled pasword key still masks explicit assignments")
    void misspelledPasswordKey() {
        assertValueMasked("pasword: correct-horse-battery",
                "correct-horse-battery", "pasword: [SECRET_ASSIGNMENT REDACTED]");
        assertValueMasked("pasword=Tr33-kettle_ok",
                "Tr33-kettle_ok", "pasword=[SECRET_ASSIGNMENT REDACTED]");
        assertValueMasked("pasword: \"Sunflower!88\"",
                "Sunflower!88", "pasword: \"[SECRET_ASSIGNMENT REDACTED]\"");
    }

    @Test
    @DisplayName("query-string credentials stop before the next query parameter")
    void queryStringCredentials() {
        assertValueMasked("GET https://api.example.test/v2/me?access_token=ZyQ8rT3vN1mLx6Bk&format=json",
                "ZyQ8rT3vN1mLx6Bk",
                "GET https://api.example.test/v2/me?access_token=[SECRET_ASSIGNMENT REDACTED]&format=json");
        assertValueMasked("GET /callback?code=AbC9xQ2mLpR7vT&state=home HTTP/1.1",
                "AbC9xQ2mLpR7vT",
                "GET /callback?code=[SECRET_ASSIGNMENT REDACTED]&state=home HTTP/1.1");
        assertValueMasked("https://api.parcelhub.io/v3/track?access_key=Mx4vQ8ZtLp1RwB2c&format=json",
                "Mx4vQ8ZtLp1RwB2c",
                "https://api.parcelhub.io/v3/track?access_key=[SECRET_ASSIGNMENT REDACTED]&format=json");
    }

    @Test
    @DisplayName("unquoted multi-word values stop at end of line")
    void unquotedMultiWordValues() {
        assertValueMasked("database:\n  password: rainbow kettle 88\n  host: db.stg\n",
                "rainbow kettle 88",
                "database:\n  password: [SECRET_ASSIGNMENT REDACTED]\n  host: db.stg\n");
        assertValueMasked("replica:\n  pass: maple unicorn tandem\n  port 6432\n",
                "maple unicorn tandem",
                "replica:\n  pass: [SECRET_ASSIGNMENT REDACTED]\n  port 6432\n");
    }

    @Test
    @DisplayName("natural-language secret phrases mask a secret-shaped value after is/was")
    void naturalLanguagePhrases() {
        assertValueMasked("the staging pw is kestrel-ninety in the wiki",
                "kestrel-ninety", "the staging pw is [SECRET_ASSIGNMENT REDACTED] in the wiki");
        assertValueMasked("wifi pw for the guest network is sunflower-harbor-88",
                "sunflower-harbor-88",
                "wifi pw for the guest network is [SECRET_ASSIGNMENT REDACTED]");
        assertValueMasked("the token I'm using is Hn4Qe7Vb2Lr9Sx",
                "Hn4Qe7Vb2Lr9Sx", "the token I'm using is [SECRET_ASSIGNMENT REDACTED]");
        assertValueMasked("the secret for the vault is 8fQ2mzLr0vXt7Yb1NsWc",
                "8fQ2mzLr0vXt7Yb1NsWc", "the secret for the vault is [SECRET_ASSIGNMENT REDACTED]");
        assertValueMasked("the signing key for the endpoint is Kd82-pLq0-zXv7-tR5",
                "Kd82-pLq0-zXv7-tR5", "the signing key for the endpoint is [SECRET_ASSIGNMENT REDACTED]");
        assertValueMasked("the staging passphrase is cast-iron-this-way",
                "cast-iron-this-way", "the staging passphrase is [SECRET_ASSIGNMENT REDACTED]");
    }

    @Test
    @DisplayName("PIN and verification codes mask numeric values with code length limits")
    void pinAndCodes() {
        assertValueMasked("Our voicemail PIN is 0829 — don't share it with the contractors.",
                "0829", "Our voicemail PIN is [SECRET_ASSIGNMENT REDACTED] — don't share it with the contractors.");
        assertValueMasked("Your verification PIN for the callback line is 740916. Do not share it.",
                "740916", "Your verification PIN for the callback line is [SECRET_ASSIGNMENT REDACTED]. Do not share it.");
        assertValueMasked("the pairing code the new speaker showed me was 482 019, dont share it",
                "482 019", "the pairing code the new speaker showed me was [SECRET_ASSIGNMENT REDACTED], dont share it");
        assertValueMasked("the vpn code is 0 7 3 9 6 1 but I typo'd",
                "0 7 3 9 6 1", "the vpn code is [SECRET_ASSIGNMENT REDACTED] but I typo'd");
        assertValueMasked("gym app code for the locker is 0962\nnever use the birthday one",
                "0962", "gym app code for the locker is [SECRET_ASSIGNMENT REDACTED]\nnever use the birthday one");
        assertValueMasked("the code is 718294, its on the note",
                "718294", "the code is [SECRET_ASSIGNMENT REDACTED], its on the note");
    }

    @Test
    @DisplayName("URL userinfo credentials and curl -u preserve scheme and user, masking only password")
    void urlCredentials() {
        assertValueMasked("postgres://app:Tr0ub4dor&3x@10.0.4.12:5432/orders",
                "Tr0ub4dor&3x", "postgres://app:[SECRET_ASSIGNMENT REDACTED]@10.0.4.12:5432/orders");
        assertValueMasked("redis://:p%40ss%21word9@cache:6379/0",
                "p%40ss%21word9", "redis://:[SECRET_ASSIGNMENT REDACTED]@cache:6379/0");
        assertValueMasked("https://deploy:Xq7-hR2vLm9pTa@git.internal.example.com/platform/core.git",
                "Xq7-hR2vLm9pTa",
                "https://deploy:[SECRET_ASSIGNMENT REDACTED]@git.internal.example.com/platform/core.git");
        assertValueMasked("curl -u helpdesk:Ph0enix!River https://ops.example.com/status",
                "Ph0enix!River", "curl -u helpdesk:[SECRET_ASSIGNMENT REDACTED] https://ops.example.com/status");
        assertValueMasked("postgres://ops:\nhunter-goes-west@10.4.2.9:5432/core",
                "hunter-goes-west",
                "postgres://ops:\n[SECRET_ASSIGNMENT REDACTED]@10.4.2.9:5432/core");
    }

    @Test
    @DisplayName("mysql CLI -p password argument masks only the password")
    void mysqlCliPassword() {
        assertValueMasked("mysql -u reporting -pBluebird-Lantern-44 -h 10.20.3.7 reporting_db",
                "Bluebird-Lantern-44",
                "mysql -u reporting -p[SECRET_ASSIGNMENT REDACTED] -h 10.20.3.7 reporting_db");
        assertValueMasked("mysqldump -u backup -pCorvidLantern9 --single-transaction shop_orders",
                "CorvidLantern9",
                "mysqldump -u backup -p[SECRET_ASSIGNMENT REDACTED] --single-transaction shop_orders");
    }

    @Test
    @DisplayName("benign prose, placeholders, non-secret codes and policies stay untouched")
    void negativeCases() {
        String[] benign = {
                "The API key is stored in an environment variable.",
                "The secret is managed by the vault service.",
                "The token is rotated every thirty days.",
                "The password must be at least sixteen characters.",
                "The password is required.",
                "Your password is changeme",
                "Your password is your-password-here",
                "Postal code is 123456.",
                "Postal code 123456 is in Shanghai.",
                "The code is 00123456789.",
                "The product code is PRD-2026-0042.",
                "The status code is 1001.",
                "Product code PRD-2026-0042 is back in stock.",
                "postgres://user:password@localhost/db",
                "curl -u admin:changeme http://192.168.1.1/api",
                "max_tokens: hunter2",
                "token_count=hunter2",
                "password_policy: hunter2",
                "secretary: hunter2",
                "PIN_LENGTH=6 set in pipeline; code signing PIN prompt skipped",
                "the theme=dark cookie is set by the frontend, it's not sensitive, ignore it",
                "session id 550e8400-e29b-41d4-a716-446655440000 expired.",
                "The QR payload is ORDER-12345678.",
                "The SMS gateway returns a delivery receipt.",
                "Set the value to your-api-key-here in the example, see README section 'Auth'",
                "[build]\nversion = \"0.14.2\"\ncache_key = \"ci-linux-x64-9f3a7c1e\"",
                "Passcode policy: PINs must be 6 digits for the cloud account.",
                "Per the docs, Authorization: Bearer <token>.",
                "Set PGSSLMODE=require and retry. Config key: api_token_ttl_seconds.",
                "В июне женщина похитила банковские карты с ПИН-кодами и попросила помощи.",
                "Код товара: 100308"
        };
        for (String input : benign) {
            assertUnchanged(input);
        }
    }
}
