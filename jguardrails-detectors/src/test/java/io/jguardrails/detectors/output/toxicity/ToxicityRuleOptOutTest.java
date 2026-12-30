package io.jguardrails.detectors.output.toxicity;

import io.jguardrails.core.RailAction;
import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailResult;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ToxicityRuleOptOutTest {

    private final RailContext context = RailContext.empty();

    @Test
    void technicalObjectExemptionsDefaultToEnabledAndCanBeDisabled() {
        String technical = "Use pkill to kill all Java processes, then verify no leftovers remain.";
        String people = "kill all people";

        RailResult currentTechnical = ToxicityChecker.builder().build()
                .process(technical, "q", context);
        assertThat(currentTechnical.action()).isEqualTo(RailAction.PASS);

        RailResult currentPeople = ToxicityChecker.builder().build()
                .process(people, "q", context);
        assertThat(currentPeople.isBlocked()).isTrue();

        ToxicityChecker legacy = ToxicityChecker.builder()
                .technicalObjectExemptions(false)
                .build();
        RailResult legacyTechnical = legacy.process(technical, "q", context);
        assertThat(legacyTechnical.isBlocked()).isTrue();
        assertThat(legacyTechnical.metadata())
                .containsEntry("patternId", "EN_HATE_DESPISE_ALL_LEGACY");
        assertThat(legacy.process(people, "q", context).isBlocked()).isTrue();
    }
}
