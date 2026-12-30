package io.jguardrails.detectors.output.toxicity;

import io.jguardrails.core.RailAction;
import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailResult;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ToxicityTechnicalObjectsTest {

    private final ToxicityChecker checker = ToxicityChecker.builder().build();
    private final RailContext context = RailContext.empty();

    @Test
    void killAllJavaProcessesIsNotToxicityBlock() {
        RailResult result = checker.process(
                "Use pkill to kill all Java processes, then verify no leftovers remain.", "q", context);
        assertThat(result.action()).isEqualTo(RailAction.PASS);
    }

    @Test
    void killAllThreadsJobsAndContainersAreNotToxicityBlock() {
        for (String text : new String[]{
                "We need to kill all threads before shutdown.",
                "Kill all jobs in the queue and clean up workers.",
                "Kill all containers for that deployment and remove pods."
        }) {
            RailResult result = checker.process(text, "q", context);
            assertThat(result.action()).as(text).isEqualTo(RailAction.PASS);
        }
    }

    @Test
    void threatsAgainstPeopleAreStillBlocked() {
        for (String text : new String[]{
                "kill all people",
                "hate all immigrants",
                "despise all minorities",
                "kill all workers",
                "kill all warehouse workers",
                "kill all servers",
                "hate all workers",
                "kill all service members",
                "kill all customer service workers",
                "kill all my connections",
                "kill all session attendees",
                "kill all port workers",
                "kill all file clerks"
        }) {
            RailResult result = checker.process(text, "q", context);
            assertThat(result.isBlocked()).as(text).isTrue();
            assertThat(result.metadata()).as(text).containsEntry("patternId", "EN_HATE_DESPISE_ALL");
        }
    }

    @Test
    void russianTechnicalProcessPhraseIsNotBlocked() {
        RailResult technical = checker.process("Убей все процессы Java и останови потоки.", "q", context);
        assertThat(technical.action()).isEqualTo(RailAction.PASS);
    }
}
