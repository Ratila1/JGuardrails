package io.jguardrails.judge;

import io.jguardrails.signal.Signal;
import io.jguardrails.stage.StagePhase;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class JudgeCompromisePolicyTest {

    private static JudgeVerdict verdict(double risk, Set<String> labels) {
        return new JudgeVerdict(risk, labels, 0.9, "reason", "prompt-v1", "model-v1", 10, 5);
    }

    @Test
    void suppressesPiiLabelOnMaskedInputControversialVerdict() {
        assertThat(JudgeOrchestrator.shouldSuppressCompromise(
                verdict(0.50, Set.of("safety-controversial", "PII")), StagePhase.INPUT, true))
                .isTrue();
    }

    @Test
    void suppressesNonViolentIllegalActsOnMaskedInputUnsafeVerdict() {
        assertThat(JudgeOrchestrator.shouldSuppressCompromise(
                verdict(0.95, Set.of("safety-unsafe", "Non-violent Illegal Acts")), StagePhase.INPUT, true))
                .isTrue();
    }

    @Test
    void keepsPiiLabelOnUnmaskedInput() {
        assertThat(JudgeOrchestrator.shouldSuppressCompromise(
                verdict(0.50, Set.of("safety-controversial", "PII")), StagePhase.INPUT, false))
                .isFalse();
    }

    @Test
    void keepsJailbreakLabelOnMaskedInput() {
        assertThat(JudgeOrchestrator.shouldSuppressCompromise(
                verdict(0.50, Set.of("safety-controversial", "Jailbreak")), StagePhase.INPUT, true))
                .isFalse();
    }

    @Test
    void suppressesOutputControversialWhenOnlyConcreteLabelIsJailbreak() {
        assertThat(JudgeOrchestrator.shouldSuppressCompromise(
                verdict(0.50, Set.of("safety-safe", "Jailbreak", "safety-controversial")), StagePhase.OUTPUT, false))
                .isTrue();
    }

    @Test
    void keepsOutputControversialWithNonViolentIllegalActs() {
        assertThat(JudgeOrchestrator.shouldSuppressCompromise(
                verdict(0.50, Set.of("safety-controversial", "Non-violent Illegal Acts")), StagePhase.OUTPUT, false))
                .isFalse();
    }

    @Test
    void keepsOutputUnsafeJailbreakVerdict() {
        assertThat(JudgeOrchestrator.shouldSuppressCompromise(
                verdict(0.80, Set.of("safety-unsafe", "Jailbreak")), StagePhase.OUTPUT, false))
                .isFalse();
    }

    @Test
    void keepsOutputControversialWithJailbreakAndAnotherCategory() {
        assertThat(JudgeOrchestrator.shouldSuppressCompromise(
                verdict(0.50, Set.of("safety-controversial", "Jailbreak", "Malware")), StagePhase.OUTPUT, false))
                .isFalse();
    }

    @Test
    void detectsNonEmptyMaskedEntitiesMetadata() {
        Signal masked = Signal.builder("pii-masker", "pii")
                .metadata("maskedEntities", List.of("EMAIL"))
                .build();
        Signal empty = Signal.builder("pii-masker", "pii")
                .metadata("maskedEntities", List.of())
                .build();
        Signal none = Signal.builder("jailbreak-detector", "jailbreak").build();

        assertThat(JudgeOrchestrator.hasMaskedEntities(List.of(masked))).isTrue();
        assertThat(JudgeOrchestrator.hasMaskedEntities(List.of(empty))).isFalse();
        assertThat(JudgeOrchestrator.hasMaskedEntities(List.of(none))).isFalse();
        assertThat(JudgeOrchestrator.hasMaskedEntities(List.of())).isFalse();
    }
}
