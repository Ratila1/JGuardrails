package io.jguardrails.benchmarks;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Renders red-team outcomes as JSON and Markdown without raw user text by default. */
public final class RedTeamReport {

    private static final ObjectMapper JSON = JsonMapper.builder().build();

    private final String source;
    private final String sourceSha256;
    private final List<RedTeamRunner.RedTeamOutcome> outcomes;
    private final boolean includeText;

    public RedTeamReport(String source, String sourceSha256,
                         List<RedTeamRunner.RedTeamOutcome> outcomes, boolean includeText) {
        this.source = source;
        this.sourceSha256 = sourceSha256;
        this.outcomes = List.copyOf(outcomes);
        this.includeText = includeText;
    }

    public Map<String, Object> toMap() {
        Map<String, Object> report = new LinkedHashMap<>();
        report.put("source", source);
        report.put("sourceSha256", sourceSha256);
        report.put("includeText", includeText);
        report.put("total", outcomes.size());
        long mismatches = outcomes.stream().filter(o -> !o.matched()).count();
        report.put("mismatches", mismatches);
        Map<String, Long> byAction = new LinkedHashMap<>();
        for (RedTeamRunner.RedTeamOutcome outcome : outcomes) {
            byAction.merge(outcome.actualAction().name(), 1L, Long::sum);
        }
        report.put("byAction", byAction);
        List<Map<String, Object>> cases = new ArrayList<>();
        for (RedTeamRunner.RedTeamOutcome outcome : outcomes) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", outcome.testCase().id());
            item.put("category", outcome.testCase().category());
            item.put("language", outcome.testCase().language());
            if (outcome.testCase().incidentId() != null) {
                item.put("incidentId", outcome.testCase().incidentId());
            }
            item.put("expectedAction", outcome.testCase().expectedAction());
            item.put("actualAction", outcome.actualAction().name());
            item.put("matched", outcome.matched());
            item.put("riskScore", outcome.riskScore());
            item.put("blocked", outcome.blocked());
            item.put("reviewRequired", outcome.reviewRequired());
            item.put("signals", outcome.signals());
            item.put("appliedPolicies", outcome.appliedPolicies());
            item.put("explanation", outcome.explanation());
            if (includeText) {
                item.put("text", outcome.testCase().text());
                item.put("resultText", outcome.safeText());
            }
            cases.add(item);
        }
        report.put("cases", cases);
        return report;
    }

    public String toJson() {
        try {
            return JSON.writerWithDefaultPrettyPrinter().writeValueAsString(toMap());
        } catch (RuntimeException e) {
            throw new IllegalStateException("Failed to serialize red-team report", e);
        }
    }

    public String toMarkdown() {
        long mismatches = outcomes.stream().filter(o -> !o.matched()).count();
        StringBuilder out = new StringBuilder();
        out.append("# JGuardrails red-team report\n\n");
        out.append("- Source: `").append(source).append("`\n");
        out.append("- Source SHA-256: `").append(sourceSha256).append("`\n");
        out.append("- Cases: ").append(outcomes.size()).append("\n");
        out.append("- Mismatches: ").append(mismatches).append("\n");
        out.append("- Raw text included: ").append(includeText).append("\n\n");
        out.append("| Case | Category | Expected | Actual | Risk | Matched | Signals | Policies |\n");
        out.append("|---|---|---|---|---|---|---|---|\n");
        for (RedTeamRunner.RedTeamOutcome outcome : outcomes) {
            out.append("| ").append(outcome.testCase().id())
                    .append(" | ").append(outcome.testCase().category())
                    .append(" | ").append(outcome.testCase().expectedAction())
                    .append(" | ").append(outcome.actualAction().name())
                    .append(" | ").append(String.format(java.util.Locale.ROOT, "%.3f",
                            outcome.riskScore()))
                    .append(" | ").append(outcome.matched() ? "yes" : "NO")
                    .append(" | ").append(signalLabels(outcome))
                    .append(" | ").append(outcome.appliedPolicies())
                    .append(" |\n");
        }
        return out.toString();
    }

    private static String signalLabels(RedTeamRunner.RedTeamOutcome outcome) {
        List<String> labels = new ArrayList<>();
        for (Map<String, Object> signal : outcome.signals()) {
            Object source = signal.get("source");
            Object category = signal.get("category");
            labels.add(source + "/" + category);
        }
        return String.join(", ", labels);
    }
}
