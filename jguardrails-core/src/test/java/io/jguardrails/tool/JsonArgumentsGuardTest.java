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
}
