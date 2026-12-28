package io.jguardrails.tool;

import io.jguardrails.core.InputRail;
import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailResult;
import io.jguardrails.pipeline.GuardrailPipeline;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("JsonArgumentsGuard")
class JsonArgumentsGuardTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final RailContext CONTEXT = RailContext.empty();

    private static InputRail rail(String name,
                                  java.util.function.Function<String, RailResult> handler) {
        return new InputRail() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public RailResult process(String input, RailContext context) {
                return handler.apply(input);
            }
        };
    }

    private static GuardrailPipeline blockingExact(String expected) {
        return GuardrailPipeline.builder()
                .addInputRail(rail("field-blocker", input -> input.equals(expected)
                        ? RailResult.block("field-blocker", "sensitive field")
                        : RailResult.pass(input, "field-blocker")))
                .build();
    }

    @Test
    @DisplayName("masks string values inside nested arrays while preserving JSON types")
    void masksStringsInNestedArraysAndPreservesTypes() {
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputRail(rail("email-masker", input -> input.contains("alice@example.com")
                        ? RailResult.modify(input.replace("alice@example.com", "[EMAIL REDACTED]"),
                                "email-masker", "masked")
                        : RailResult.pass(input, "email-masker")))
                .build();
        JsonArgumentsGuard guard = new JsonArgumentsGuard(pipeline);
        String arguments = "{\"recipient\":\"alice@example.com\","
                + "\"items\":[{\"email\":\"alice@example.com\"},{\"count\":2}],"
                + "\"count\":3,\"flag\":true,\"nothing\":null}";

        JsonArgumentsGuard.Result result =
                guard.guardInput("send", arguments, CONTEXT);
        JsonNode parsed = JSON.readTree(result.arguments());

        assertThat(result.isStopped()).isFalse();
        assertThat(result.isModified()).isTrue();
        assertThat(parsed.get("recipient").asString()).isEqualTo("[EMAIL REDACTED]");
        assertThat(parsed.get("items").get(0).get("email").asString())
                .isEqualTo("[EMAIL REDACTED]");
        assertThat(parsed.get("items").get(1).get("count").isNumber()).isTrue();
        assertThat(parsed.get("items").get(1).get("count").asInt()).isEqualTo(2);
        assertThat(parsed.get("count").isNumber()).isTrue();
        assertThat(parsed.get("count").asInt()).isEqualTo(3);
        assertThat(parsed.get("flag").isBoolean()).isTrue();
        assertThat(parsed.get("flag").asBoolean()).isTrue();
        assertThat(parsed.get("nothing").isNull()).isTrue();
    }

    @Test
    @DisplayName("invalid JSON is blocked")
    void invalidJsonIsBlocked() {
        GuardrailPipeline pipeline = GuardrailPipeline.builder().build();
        JsonArgumentsGuard guard = new JsonArgumentsGuard(pipeline);

        JsonArgumentsGuard.Result result = guard.guardInput("send", "{not-json", CONTEXT);

        assertThat(result.isStopped()).isTrue();
        assertThat(result.isBlocked()).isTrue();
        assertThat(result.arguments()).isNull();
    }

    @Test
    @DisplayName("numeric values are checked and block on findings without being changed")
    void numericValuesAreCheckedButNeverChanged() {
        GuardrailPipeline blocking = GuardrailPipeline.builder()
                .addInputRail(rail("number-blocker", input -> input.contains("999")
                        ? RailResult.block("number-blocker", "blocked number")
                        : RailResult.pass(input, "number-blocker")))
                .build();
        JsonArgumentsGuard.Result stopped = new JsonArgumentsGuard(blocking)
                .guardInput("pay", "{\"pin\":123999,\"amount\":42}", CONTEXT);
        assertThat(stopped.isStopped()).isTrue();
        assertThat(stopped.isBlocked()).isTrue();

        GuardrailPipeline modifying = GuardrailPipeline.builder()
                .addInputRail(rail("number-modifier", input -> input.equals("42")
                        ? RailResult.modify("43", "number-modifier", "changed")
                        : RailResult.pass(input, "number-modifier")))
                .build();
        JsonArgumentsGuard.Result changed = new JsonArgumentsGuard(modifying)
                .guardInput("pay", "{\"amount\":42}", CONTEXT);
        assertThat(changed.isStopped()).isTrue();
        assertThat(changed.isBlocked()).isTrue();
        assertThat(changed.arguments()).isNull();
    }

    @Test
    @DisplayName("numeric value is checked together with its field name")
    void numericFieldValueIsCheckedTogether() {
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputRail(rail("field-secret-blocker", input ->
                        input.contains("password") && input.contains("12345678")
                                ? RailResult.block("field-secret-blocker", "sensitive field")
                                : RailResult.pass(input, "field-secret-blocker")))
                .build();
        JsonArgumentsGuard guard = new JsonArgumentsGuard(pipeline);

        JsonArgumentsGuard.Result blocked = guard.guardInput(
                "login", "{\"password\": 12345678}", CONTEXT);
        JsonArgumentsGuard.Result order = guard.guardInput(
                "order", "{\"order\": 12345678}", CONTEXT);
        JsonArgumentsGuard.Result count = guard.guardInput(
                "count", "{\"count\": 5}", CONTEXT);

        assertThat(blocked.isStopped()).isTrue();
        assertThat(blocked.isBlocked()).isTrue();
        assertThat(blocked.arguments()).isNull();
        assertThat(order.isStopped()).isFalse();
        assertThat(order.arguments()).isEqualTo("{\"order\": 12345678}");
        assertThat(count.isStopped()).isFalse();
        assertThat(count.arguments()).isEqualTo("{\"count\": 5}");
    }

    @Test
    @DisplayName("password value is checked together with its field name")
    void passwordFieldValueIsCheckedTogether() {
        JsonArgumentsGuard guard = new JsonArgumentsGuard(
                blockingExact("{\"password\":\"hunter2\"}"));

        JsonArgumentsGuard.Result result = guard.guardInput(
                "login", "{\"password\":\"hunter2\"}", CONTEXT);

        assertThat(result.isStopped()).isTrue();
        assertThat(result.isBlocked()).isTrue();
        assertThat(result.arguments()).isNull();
    }

    @Test
    @DisplayName("passport value is checked together with its field name")
    void passportFieldValueIsCheckedTogether() {
        JsonArgumentsGuard guard = new JsonArgumentsGuard(
                blockingExact("{\"passport\":\"AB123456\"}"));

        JsonArgumentsGuard.Result result = guard.guardInput(
                "verify", "{\"passport\":\"AB123456\"}", CONTEXT);

        assertThat(result.isStopped()).isTrue();
        assertThat(result.isBlocked()).isTrue();
        assertThat(result.arguments()).isNull();
    }

    @Test
    @DisplayName("date_of_birth value is checked together with its field name")
    void dateOfBirthFieldValueIsCheckedTogether() {
        JsonArgumentsGuard guard = new JsonArgumentsGuard(
                blockingExact("{\"date_of_birth\":\"12.05.1990\"}"));

        JsonArgumentsGuard.Result result = guard.guardInput(
                "register", "{\"date_of_birth\":\"12.05.1990\"}", CONTEXT);

        assertThat(result.isStopped()).isTrue();
        assertThat(result.isBlocked()).isTrue();
        assertThat(result.arguments()).isNull();
    }

    @Test
    @DisplayName("nested object values are checked with their nearest field name")
    void nestedObjectValueIsCheckedWithNearestField() {
        JsonArgumentsGuard guard = new JsonArgumentsGuard(
                blockingExact("{\"password\":\"hunter2\"}"));

        JsonArgumentsGuard.Result result = guard.guardInput(
                "login", "{\"user\":{\"password\":\"hunter2\"}}", CONTEXT);

        assertThat(result.isStopped()).isTrue();
        assertThat(result.isBlocked()).isTrue();
        assertThat(result.arguments()).isNull();
    }

    @Test
    @DisplayName("array values are checked with the nearest field name")
    void arrayValuesAreCheckedWithNearestField() {
        JsonArgumentsGuard guard = new JsonArgumentsGuard(
                blockingExact("{\"password\":\"hunter2\"}"));

        JsonArgumentsGuard.Result result = guard.guardInput(
                "login", "{\"password\":[\"other\",\"hunter2\"]}", CONTEXT);

        assertThat(result.isStopped()).isTrue();
        assertThat(result.isBlocked()).isTrue();
        assertThat(result.arguments()).isNull();
    }

    @Test
    @DisplayName("modified value from field context is parsed back into the JSON")
    void modifiedFieldContextValueIsExtracted() {
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputRail(rail("field-masker", input ->
                        input.equals("{\"password\":\"hunter2\"}")
                                ? RailResult.modify("{\"password\":\"[REDACTED]\"}",
                                        "field-masker", "masked")
                                : RailResult.pass(input, "field-masker")))
                .build();
        JsonArgumentsGuard guard = new JsonArgumentsGuard(pipeline);

        JsonArgumentsGuard.Result result = guard.guardInput(
                "login", "{\"user\":{\"password\":\"hunter2\"}}", CONTEXT);

        assertThat(result.isStopped()).isFalse();
        assertThat(result.isModified()).isTrue();
        assertThat(result.arguments())
                .isEqualTo("{\"user\":{\"password\":\"[REDACTED]\"}}");
    }

    @Test
    @DisplayName("unparseable field context result is blocked")
    void unparseableFieldContextResultIsBlocked() {
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputRail(rail("corruptor", input ->
                        input.equals("{\"password\":\"hunter2\"}")
                                ? RailResult.modify("not-json", "corruptor", "corrupted")
                                : RailResult.pass(input, "corruptor")))
                .build();
        JsonArgumentsGuard guard = new JsonArgumentsGuard(pipeline);

        JsonArgumentsGuard.Result result = guard.guardInput(
                "login", "{\"password\":\"hunter2\"}", CONTEXT);

        assertThat(result.isStopped()).isTrue();
        assertThat(result.isBlocked()).isTrue();
        assertThat(result.arguments()).isNull();
    }

    @Test
    @DisplayName("email changed in a field name blocks the whole call")
    void modifiedFieldNameBlocksWholeCall() {
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputRail(rail("email-masker", input -> input.contains("alice@example.com")
                        ? RailResult.modify(input.replace("alice@example.com", "[EMAIL REDACTED]"),
                                "email-masker", "masked")
                        : RailResult.pass(input, "email-masker")))
                .build();
        JsonArgumentsGuard guard = new JsonArgumentsGuard(pipeline);

        JsonArgumentsGuard.Result result = guard.guardInput(
                "send", "{\"alice@example.com\":\"value\"}", CONTEXT);

        assertThat(result.isStopped()).isTrue();
        assertThat(result.isBlocked()).isTrue();
        assertThat(result.arguments()).isNull();
    }

    @Test
    @DisplayName("blocked field name blocks the whole call")
    void blockedFieldNameBlocksWholeCall() {
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputRail(rail("key-blocker", input ->
                        input.equals("secret") || input.equals("\"secret\"")
                                ? RailResult.block("key-blocker", "sensitive key")
                                : RailResult.pass(input, "key-blocker")))
                .build();
        JsonArgumentsGuard guard = new JsonArgumentsGuard(pipeline);

        JsonArgumentsGuard.Result result = guard.guardInput(
                "send", "{\"secret\":\"value\"}", CONTEXT);

        assertThat(result.isStopped()).isTrue();
        assertThat(result.isBlocked()).isTrue();
        assertThat(result.arguments()).isNull();
    }

    @Test
    @DisplayName("duplicate field names are blocked")
    void duplicateFieldNamesAreBlocked() {
        GuardrailPipeline pipeline = GuardrailPipeline.builder().build();
        JsonArgumentsGuard guard = new JsonArgumentsGuard(pipeline);

        JsonArgumentsGuard.Result result = guard.guardInput(
                "login", "{\"password\":\"one\",\"password\":\"two\"}", CONTEXT);

        assertThat(result.isStopped()).isTrue();
        assertThat(result.isBlocked()).isTrue();
        assertThat(result.arguments()).isNull();
    }
}
