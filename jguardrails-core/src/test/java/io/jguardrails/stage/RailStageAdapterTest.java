package io.jguardrails.stage;

import io.jguardrails.core.InputRail;
import io.jguardrails.core.OutputRail;
import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailResult;
import io.jguardrails.normalize.DetectionViewGenerator;
import io.jguardrails.signal.Severity;
import io.jguardrails.signal.Signal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("RailStageAdapter")
class RailStageAdapterTest {

    private static final RailContext CONTEXT = RailContext.empty();

    @Test
    @DisplayName("maps BLOCK to a hard-deny signal and preserves metadata")
    void mapsBlockToSignal() {
        InputRail rail = new InputRail() {
            public String name() { return "blocker"; }
            public int priority() { return 42; }
            public RailResult process(String input, RailContext ctx) {
                return RailResult.block("blocker", "Bad input", 0.75, Map.of(
                        "patternId", "TEST_PATTERN",
                        "view", "base64-decoded",
                        "matchedStart", 1,
                        "matchedEnd", 5));
            }
        };
        RailStageAdapter adapter = RailStageAdapter.forInput(rail);

        StageResult result = adapter.evaluate(stageInput("bad", "bad", StagePhase.INPUT), CONTEXT);

        assertThat(adapter.name()).isEqualTo("blocker");
        assertThat(adapter.priority()).isEqualTo(42);
        assertThat(adapter.isEnabled()).isTrue();
        assertThat(result.modifiedText()).isNull();
        assertThat(result.reason()).isEqualTo("Bad input");
        assertThat(result.signals()).singleElement().satisfies(signal -> {
            assertThat(signal.source()).isEqualTo("blocker");
            assertThat(signal.category()).isEqualTo("guardrail");
            assertThat(signal.score()).isEqualTo(0.75);
            assertThat(signal.severity()).isEqualTo(Severity.HIGH);
            assertThat(signal.isHardDeny()).isTrue();
            assertThat(signal.labels()).contains(
                    Signal.HARD_DENY_LABEL, Signal.LEGACY_BLOCK_LABEL, "pattern:TEST_PATTERN");
            assertThat(signal.view()).isEqualTo("base64-decoded");
            assertThat(signal.span().start()).isEqualTo(1);
            assertThat(signal.span().end()).isEqualTo(5);
            assertThat(signal.metadata()).containsEntry(Signal.REASON_METADATA_KEY, "Bad input");
        });
    }

    @Test
    @DisplayName("maps PASS to an empty result")
    void mapsPassToEmpty() {
        InputRail rail = new InputRail() {
            public String name() { return "passing"; }
            public RailResult process(String input, RailContext ctx) {
                return RailResult.pass(input, name());
            }
        };

        StageResult result = RailStageAdapter.forInput(rail)
                .evaluate(stageInput("ok", "ok", StagePhase.INPUT), CONTEXT);

        assertThat(result.signals()).isEmpty();
        assertThat(result.modifiedText()).isNull();
        assertThat(result.isModifying()).isFalse();
    }

    @Test
    @DisplayName("maps MODIFY to a sanitizer signal and proposed text")
    void mapsModifyToSanitizer() {
        InputRail rail = new InputRail() {
            public String name() { return "masker"; }
            public RailResult process(String input, RailContext ctx) {
                return RailResult.modify("masked", name(), "masked one entity");
            }
        };

        StageResult result = RailStageAdapter.forInput(rail)
                .evaluate(stageInput("secret", "secret", StagePhase.INPUT), CONTEXT);

        assertThat(result.isModifying()).isTrue();
        assertThat(result.modifiedText()).isEqualTo("masked");
        assertThat(result.reason()).isEqualTo("masked one entity");
        assertThat(result.signals()).singleElement().satisfies(signal -> {
            assertThat(signal.severity()).isEqualTo(Severity.LOW);
            assertThat(signal.labels()).contains(Signal.SANITIZER_LABEL,
                    Signal.LEGACY_MODIFY_LABEL);
            assertThat(signal.score()).isEqualTo(1.0);
        });
    }

    @Test
    @DisplayName("passes the original input to output rails")
    void passesOriginalInputToOutputRail() {
        AtomicReference<String> seenOriginal = new AtomicReference<>();
        OutputRail rail = new OutputRail() {
            public String name() { return "output-rail"; }
            public RailResult process(String output, String originalInput, RailContext ctx) {
                seenOriginal.set(originalInput);
                return RailResult.pass(output, name());
            }
        };

        StageResult result = RailStageAdapter.forOutput(rail).evaluate(
                new StageInput(StagePhase.OUTPUT, "model output", "user question",
                        DetectionViewGenerator.identity().generate("model output")),
                CONTEXT);

        assertThat(seenOriginal.get()).isEqualTo("user question");
        assertThat(result.signals()).isEmpty();
    }

    @Test
    @DisplayName("rejects mismatched phase")
    void rejectsMismatchedPhase() {
        InputRail rail = new InputRail() {
            public String name() { return "input-only"; }
            public RailResult process(String input, RailContext ctx) {
                return RailResult.pass(input, name());
            }
        };

        assertThatThrownBy(() -> RailStageAdapter.forInput(rail).evaluate(
                new StageInput(StagePhase.OUTPUT, "out", "in",
                        DetectionViewGenerator.identity().generate("out")), CONTEXT))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("OUTPUT");
    }

    private static StageInput stageInput(String text, String original, StagePhase phase) {
        return new StageInput(phase, text, original,
                DetectionViewGenerator.identity().generate(text));
    }
}
