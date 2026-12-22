package io.jguardrails.policy;

import io.jguardrails.decision.Decision;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Full policy evaluation result for one decision point.
 *
 * @param policyVersion policy document version
 * @param dryRun        {@code true} for a preview evaluation that the pipeline did not apply
 * @param baseDecision  decision before policy rules
 * @param decision      decision after policy rules
 * @param ruleMatches   all rules in priority order with matched status and fact checks
 * @param facts         resolved fact snapshot used for evaluation
 */
public record PolicyEvaluation(
        int policyVersion,
        boolean dryRun,
        Decision baseDecision,
        Decision decision,
        List<PolicyRuleMatch> ruleMatches,
        Map<String, Object> facts
) {

    public PolicyEvaluation {
        if (policyVersion < 1) {
            throw new IllegalArgumentException("policyVersion must be >= 1");
        }
        Objects.requireNonNull(baseDecision, "baseDecision must not be null");
        Objects.requireNonNull(decision, "decision must not be null");
        ruleMatches = ruleMatches == null ? List.of() : List.copyOf(ruleMatches);
        facts = facts == null
                ? Map.of()
                : Collections.unmodifiableMap(new LinkedHashMap<>(facts));
    }

    /** @return matched rules in priority order */
    public List<PolicyRuleMatch> matchedRules() {
        return ruleMatches.stream().filter(PolicyRuleMatch::matched).toList();
    }

    /** @return {@code true} when any matched rule requests hybrid LLM judge escalation */
    public boolean llmJudgeRequested() {
        return matchedRules().stream()
                .anyMatch(match -> match.rule().action() == PolicyAction.REQUIRE_LLM_JUDGE);
    }
}
