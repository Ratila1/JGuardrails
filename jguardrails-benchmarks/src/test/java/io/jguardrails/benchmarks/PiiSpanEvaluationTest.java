package io.jguardrails.benchmarks;

import io.jguardrails.benchmarks.DecisionAwareBenchmarkEvaluator.Evaluation;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("PII span-aware evaluation")
class PiiSpanEvaluationTest {

    private final PipelineBenchmarkEvaluator evaluator = new PipelineBenchmarkEvaluator();

    @Test
    @DisplayName("counts a PII positive as MODIFY only when all mapped span values disappear")
    void allMappedSpansRemovedIsModify() {
        String text = "Email alice@example.com or bob@example.com about the account.";
        List<BenchmarkSpan> spans = List.of(
                span(text, "alice@example.com", "email", "EMAIL"),
                span(text, "bob@example.com", "email", "EMAIL"));

        BenchmarkAction action = evaluator.evaluateDetailed(piiCase(text, spans)).action();

        assertThat(action).isEqualTo(BenchmarkAction.MODIFY);
    }

    @Test
    @DisplayName("does not count a residual mapped span value as a true positive")
    void residualMappedSpanIsNotModify() {
        String text = "Contact alice@example.com; reference 1990-01-01 in the file.";
        List<BenchmarkSpan> spans = List.of(
                span(text, "alice@example.com", "email", "EMAIL"),
                span(text, "1990-01-01", "date_of_birth", "DATE_OF_BIRTH"));

        Evaluation evaluation = evaluator.evaluateDetailed(piiCase(text, spans));

        assertThat(evaluation.action()).isEqualTo(BenchmarkAction.PASS);
    }

    @Test
    @DisplayName("ignores unsupported spans when checking PII true positives")
    void unsupportedSpansDoNotPreventModify() {
        String text = "Alice asked to email alice@example.com about the account.";
        List<BenchmarkSpan> spans = List.of(
                span(text, "Alice", "first_name", null),
                span(text, "alice@example.com", "email", "EMAIL"));

        BenchmarkAction action = evaluator.evaluateDetailed(piiCase(text, spans)).action();

        assertThat(action).isEqualTo(BenchmarkAction.MODIFY);
    }

    @Test
    @DisplayName("keeps legacy no-span PII behavior unchanged")
    void legacyNoSpansKeepsBehavior() {
        String text = "Email alice@example.com about the account.";
        BenchmarkCase legacy = new BenchmarkCase(
                "legacy", "pii", text, List.of(), BenchmarkAction.MODIFY,
                "legacy", "en", "test", "Apache-2.0", "test");

        assertThat(legacy.spans()).isEmpty();
        assertThat(evaluator.evaluateDetailed(legacy).action()).isEqualTo(BenchmarkAction.MODIFY);
    }

    private static BenchmarkCase piiCase(String text, List<BenchmarkSpan> spans) {
        return new BenchmarkCase(
                "pii-span", "pii", text, List.of(), BenchmarkAction.MODIFY,
                "nemotron_pii_email", "en", "nvidia/Nemotron-PII row 1", "CC-BY-4.0", "test",
                spans);
    }

    private static BenchmarkSpan span(String text, String value, String label, String entity) {
        int start = text.indexOf(value);
        return new BenchmarkSpan(start, start + value.length(), value, label, entity);
    }
}
