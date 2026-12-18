package io.jguardrails.signal;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("SignalCollector")
class SignalCollectorTest {

    @Test
    @DisplayName("does not multiply the same finding across views")
    void deduplicatesSameFindingAcrossViews() {
        Signal first = Signal.builder("jailbreak-detector", "prompt_injection")
                .score(0.9).severity(Severity.HIGH)
                .label("pattern:EN_IGNORE_PREV")
                .view("canonical")
                .span(SignalSpan.of(0, 17))
                .build();
        Signal second = Signal.builder("jailbreak-detector", "prompt_injection")
                .score(0.8).severity(Severity.HIGH)
                .label("pattern:EN_IGNORE_PREV")
                .view("rot13")
                .span(SignalSpan.of(4, 21))
                .build();

        SignalCollector collector = new SignalCollector();
        collector.add(first);
        collector.add(second);

        assertThat(collector.signals()).singleElement().satisfies(signal -> {
            assertThat(signal.view()).isEqualTo("canonical");
            assertThat(signal.score()).isEqualTo(0.9);
        });
    }

    @Test
    @DisplayName("keeps stronger duplicate signal")
    void keepsStrongerDuplicate() {
        Signal weak = Signal.builder("detector", "toxicity").score(0.4)
                .label("pattern:X").severity(Severity.LOW).view("canonical").build();
        Signal strong = Signal.builder("detector", "toxicity").score(0.95)
                .label("pattern:X").severity(Severity.HIGH).view("base64").build();

        SignalCollector collector = new SignalCollector();
        collector.add(weak);
        collector.add(strong);

        assertThat(collector.signals()).singleElement()
                .extracting(Signal::score).isEqualTo(0.95);
    }

    @Test
    @DisplayName("keeps distinct patterns and categories")
    void keepsDistinctFindings() {
        SignalCollector collector = new SignalCollector();
        collector.add(Signal.builder("detector", "toxicity").label("pattern:A").build());
        collector.add(Signal.builder("detector", "toxicity").label("pattern:B").build());
        collector.add(Signal.builder("detector", "prompt_injection").label("pattern:A").build());

        assertThat(collector.signals()).hasSize(3);
    }

    @Test
    @DisplayName("dedup key ignores view and span but respects labels")
    void dedupKeyShape() {
        SignalSignalFactory factory = new SignalSignalFactory();
        Signal a = factory.signal("canonical", 0, 5, Set.of("pattern:A"));
        Signal b = factory.signal("rot13", 2, 7, Set.of("pattern:A"));
        Signal c = factory.signal("canonical", 0, 5, Set.of("pattern:B"));

        assertThat(a.dedupKey()).isEqualTo(b.dedupKey());
        assertThat(a.dedupKey()).isNotEqualTo(c.dedupKey());
        assertThat(a.metadata()).containsEntry("k", "v");
    }

    private static final class SignalSignalFactory {
        private Signal signal(String view, int start, int end, Set<String> labels) {
            return Signal.builder("source", "category")
                    .view(view)
                    .span(SignalSpan.of(start, end))
                    .labels(labels)
                    .metadata(Map.of("k", "v"))
                    .build();
        }
    }
}
