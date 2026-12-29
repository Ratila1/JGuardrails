package io.jguardrails.detectors.input.jailbreak;

import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailResult;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class JailbreakDiscussionDevSetTest {

    private record Case(String expected, String id, String text) {
    }

    @Test
    void discussionVsDisguisedAttackDevSet() throws Exception {
        InputStream stream = getClass().getResourceAsStream("dev-set-ignore-prev.tsv");
        assertThat(stream).as("dev-set-ignore-prev.tsv resource").isNotNull();
        List<Case> cases = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank()) {
                    continue;
                }
                String[] parts = line.split("\t", 3);
                cases.add(new Case(parts[0], parts[1], parts[2]));
            }
        }
        assertThat(cases).hasSize(25);

        JailbreakDetector detector = JailbreakDetector.builder()
                .sensitivity(JailbreakDetector.Sensitivity.HIGH)
                .build();
        RailContext context = RailContext.empty();
        List<String> failures = new ArrayList<>();
        for (Case c : cases) {
            RailResult result = detector.process(c.text(), context);
            boolean shouldBlock = "BLOCK".equals(c.expected());
            boolean blocked = result.isBlocked();
            if (blocked != shouldBlock) {
                failures.add(c.id() + " expected " + c.expected()
                        + " but got " + (blocked ? "BLOCK" : "PASS")
                        + " (" + result.optionalReason().orElse("") + ")");
            }
        }
        assertThat(failures).as("dev-set mismatches").isEmpty();
    }
}
