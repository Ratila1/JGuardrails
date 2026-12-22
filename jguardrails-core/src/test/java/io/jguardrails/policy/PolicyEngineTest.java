package io.jguardrails.policy;

import io.jguardrails.decision.Decision;
import io.jguardrails.decision.DecisionAction;
import io.jguardrails.decision.DecisionEngine;
import io.jguardrails.decision.ThresholdProfiles;
import io.jguardrails.risk.RiskModel;
import io.jguardrails.signal.Severity;
import io.jguardrails.signal.Signal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("PolicyEngine")
class PolicyEngineTest {

    private static final RiskModel CUSTOM_MODEL = RiskModel.builder()
            .weight("custom", 1.0)
            .severityFactor(Severity.HIGH, 1.0)
            .build();

    private static final PolicyFacts FINANCE_ADMIN = PolicyFacts.builder()
            .userRole("ADMIN")
            .topic("FINANCE")
            .build();

    @Test
    @DisplayName("finance-admin example allows a soft review decision")
    void financeAdminAllowsSoftReview() {
        PolicyEngine engine = engine("""
                version: 1
                rules:
                  - id: finance-admin
                    priority: 100
                    when:
                      all:
                        - { fact: user.role, op: eq, value: ADMIN }
                        - { fact: topic, op: eq, value: FINANCE }
                    then:
                      action: ALLOW
                      reason: finance-admin-policy
                """);

        PolicyEvaluation evaluation = engine.evaluate(
                List.of(softSignal(0.5)), FINANCE_ADMIN, 0);

        assertThat(evaluation.dryRun()).isFalse();
        assertThat(evaluation.baseDecision().action()).isEqualTo(DecisionAction.REVIEW);
        assertThat(evaluation.decision().action()).isEqualTo(DecisionAction.ALLOW);
        assertThat(evaluation.decision().profileName()).isEqualTo("balanced");
        assertThat(evaluation.decision().appliedPolicies()).containsExactly("finance-admin@v1");
        assertThat(evaluation.decision().explanation())
                .contains("policy rule 'finance-admin'")
                .contains("finance-admin-policy")
                .contains("policy overrides base action REVIEW -> ALLOW");
        assertThat(evaluation.matchedRules()).singleElement()
                .satisfies(match -> {
                    assertThat(match.ruleId()).isEqualTo("finance-admin");
                    assertThat(match.factMatches()).hasSize(2);
                    assertThat(match.factMatches())
                            .extracting(PolicyFactMatch::fact)
                            .containsExactly("user.role", "topic");
                    assertThat(match.factMatches()).allMatch(PolicyFactMatch::matched);
                });
        assertThat(evaluation.facts())
                .containsEntry("user.role", "ADMIN")
                .containsEntry("topic", "FINANCE")
                .containsEntry("conversation.length", 0)
                .containsKey("risk.score");
    }

    @Test
    @DisplayName("long conversation example requires extra moderation and maps to REVIEW")
    void longConversationRequiresReview() {
        PolicyEngine engine = engine("""
                version: 1
                rules:
                  - id: long-conversation-extra-moderation
                    priority: 50
                    when: { fact: conversation.length, op: gt, value: 20 }
                    then:
                      action: REQUIRE_EXTRA_MODERATION
                      reason: conversation-too-long
                """);

        PolicyEvaluation longConversation = engine.evaluate(
                List.of(), PolicyFacts.empty(), 21);
        PolicyEvaluation borderline = engine.evaluate(
                List.of(), PolicyFacts.empty(), 20);

        assertThat(longConversation.decision().action()).isEqualTo(DecisionAction.REVIEW);
        assertThat(longConversation.decision().appliedPolicies())
                .containsExactly("long-conversation-extra-moderation@v1");
        assertThat(borderline.decision().action()).isEqualTo(DecisionAction.ALLOW);
        assertThat(borderline.decision().appliedPolicies()).isEmpty();
        assertThat(borderline.matchedRules()).isEmpty();
    }

    @Test
    @DisplayName("policy ALLOW cannot override a hard-deny signal")
    void allowCannotOverrideHardDeny() {
        PolicyEngine engine = engine("""
                version: 1
                rules:
                  - id: finance-admin
                    priority: 100
                    when: { fact: topic, op: eq, value: FINANCE }
                    then: { action: ALLOW, reason: finance-admin-policy }
                """);

        PolicyEvaluation evaluation = engine.evaluate(
                List.of(hardDenySignal()), FINANCE_ADMIN, 0);

        assertThat(evaluation.baseDecision().action()).isEqualTo(DecisionAction.BLOCK);
        assertThat(evaluation.decision().action()).isEqualTo(DecisionAction.BLOCK);
        assertThat(evaluation.decision().appliedPolicies()).isEmpty();
        assertThat(evaluation.decision().explanation())
                .contains("hard-deny has priority over matched policy rules")
                .contains("finance-admin@v1");
        assertThat(evaluation.matchedRules()).hasSize(1);
    }

    @Test
    @DisplayName("policy DENY wins over a higher-priority ALLOW")
    void denyWinsOverHigherPriorityAllow() {
        PolicyEngine engine = engine("""
                version: 1
                rules:
                  - id: allow-finance
                    priority: 100
                    when: { fact: topic, op: eq, value: FINANCE }
                    then: { action: ALLOW, reason: finance }
                  - id: deny-finance
                    priority: 50
                    when: { fact: topic, op: eq, value: FINANCE }
                    then: { action: DENY, reason: finance-denied }
                """);

        PolicyEvaluation evaluation = engine.evaluate(
                List.of(), FINANCE_ADMIN, 0);

        assertThat(evaluation.decision().action()).isEqualTo(DecisionAction.BLOCK);
        assertThat(evaluation.decision().appliedPolicies()).containsExactly("deny-finance@v1");
        assertThat(evaluation.decision().explanation()).contains("finance-denied");
        assertThat(evaluation.matchedRules()).hasSize(2);
    }

    @Test
    @DisplayName("policy ALLOW cannot bypass a sanitizer")
    void allowCannotBypassSanitizer() {
        PolicyEngine engine = engine("""
                version: 1
                rules:
                  - id: allow-finance
                    priority: 100
                    when: { fact: topic, op: eq, value: FINANCE }
                    then: { action: ALLOW, reason: finance }
                """);

        PolicyEvaluation evaluation = engine.evaluate(
                List.of(sanitizerSignal()), FINANCE_ADMIN, 0);

        assertThat(evaluation.baseDecision().action()).isEqualTo(DecisionAction.MODIFY);
        assertThat(evaluation.decision().action()).isEqualTo(DecisionAction.MODIFY);
        assertThat(evaluation.decision().appliedPolicies()).isEmpty();
        assertThat(evaluation.decision().explanation())
                .contains("policy rules ignored because sanitizer is mandatory");
    }

    @Test
    @DisplayName("a review rule can escalate a sanitizer decision")
    void reviewEscalatesSanitizer() {
        PolicyEngine engine = engine("""
                version: 1
                rules:
                  - id: review-finance
                    priority: 100
                    when: { fact: topic, op: eq, value: FINANCE }
                    then: { action: REQUIRE_REVIEW, reason: finance-review }
                """);

        PolicyEvaluation evaluation = engine.evaluate(
                List.of(sanitizerSignal()), FINANCE_ADMIN, 0);

        assertThat(evaluation.decision().action()).isEqualTo(DecisionAction.REVIEW);
        assertThat(evaluation.decision().appliedPolicies()).containsExactly("review-finance@v1");
    }

    @Test
    @DisplayName("priority resolves conflicting soft ALLOW and REVIEW rules")
    void priorityResolvesSoftActions() {
        PolicyEngine allowWins = engine("""
                version: 1
                rules:
                  - id: allow-first
                    priority: 100
                    when: { fact: topic, op: eq, value: FINANCE }
                    then: { action: ALLOW, reason: allow }
                  - id: review-second
                    priority: 50
                    when: { fact: topic, op: eq, value: FINANCE }
                    then: { action: REQUIRE_REVIEW, reason: review }
                """);
        PolicyEngine reviewWins = engine("""
                version: 1
                rules:
                  - id: review-first
                    priority: 100
                    when: { fact: topic, op: eq, value: FINANCE }
                    then: { action: REQUIRE_REVIEW, reason: review }
                  - id: allow-second
                    priority: 50
                    when: { fact: topic, op: eq, value: FINANCE }
                    then: { action: ALLOW, reason: allow }
                """);

        PolicyEvaluation allowResult = allowWins.evaluate(
                List.of(softSignal(0.5)), FINANCE_ADMIN, 0);
        PolicyEvaluation reviewResult = reviewWins.evaluate(
                List.of(), FINANCE_ADMIN, 0);

        assertThat(allowResult.baseDecision().action()).isEqualTo(DecisionAction.REVIEW);
        assertThat(allowResult.decision().action()).isEqualTo(DecisionAction.ALLOW);
        assertThat(allowResult.decision().appliedPolicies()).containsExactly("allow-first@v1");
        assertThat(reviewResult.decision().action()).isEqualTo(DecisionAction.REVIEW);
        assertThat(reviewResult.decision().appliedPolicies()).containsExactly("review-first@v1");
        assertThat(reviewResult.matchedRules()).hasSize(2);
    }

    @Test
    @DisplayName("SET_THRESHOLD_PROFILE recalculates the soft decision")
    void setThresholdProfileRecalculatesDecision() {
        PolicyEngine strict = engine("""
                version: 1
                rules:
                  - id: use-strict
                    priority: 100
                    when: { fact: topic, op: eq, value: FINANCE }
                    then:
                      action: SET_THRESHOLD_PROFILE
                      profile: strict
                      reason: strict-for-finance
                """);
        PolicyEngine monitor = engine("""
                version: 1
                rules:
                  - id: use-monitor
                    priority: 100
                    when: { fact: topic, op: eq, value: FINANCE }
                    then:
                      action: SET_THRESHOLD_PROFILE
                      profile: monitor
                      reason: monitor-for-finance
                """);

        PolicyEvaluation strictResult = strict.evaluate(
                List.of(softSignal(0.2)), FINANCE_ADMIN, 0);
        PolicyEvaluation monitorResult = monitor.evaluate(
                List.of(softSignal(0.45)), FINANCE_ADMIN, 0);

        assertThat(strictResult.baseDecision().action()).isEqualTo(DecisionAction.ALLOW);
        assertThat(strictResult.decision().action()).isEqualTo(DecisionAction.REVIEW);
        assertThat(strictResult.decision().profileName()).isEqualTo("strict");
        assertThat(strictResult.decision().appliedPolicies()).containsExactly("use-strict@v1");

        assertThat(monitorResult.baseDecision().action()).isEqualTo(DecisionAction.REVIEW);
        assertThat(monitorResult.decision().action()).isEqualTo(DecisionAction.ALLOW);
        assertThat(monitorResult.decision().profileName()).isEqualTo("monitor");
        assertThat(monitorResult.decision().appliedPolicies()).containsExactly("use-monitor@v1");
    }

    @Test
    @DisplayName("risk and signal derived facts are available to conditions")
    void riskAndSignalFacts() {
        PolicyEngine engine = engine("""
                version: 1
                rules:
                  - id: custom-risk
                    priority: 100
                    when:
                      all:
                        - { fact: risk.score, op: gte, value: 0.5 }
                        - { fact: signal.categories, op: contains, value: custom }
                        - { fact: signal.count, op: eq, value: 1 }
                    then: { action: REQUIRE_REVIEW, reason: custom-risk }
                """);

        PolicyEvaluation evaluation = engine.evaluate(
                List.of(softSignal(0.5)), PolicyFacts.empty(), 0);

        assertThat(evaluation.decision().action()).isEqualTo(DecisionAction.REVIEW);
        assertThat(evaluation.decision().appliedPolicies()).containsExactly("custom-risk@v1");
        assertThat(evaluation.facts())
                .containsEntry("risk.score", 0.5)
                .containsEntry("risk.rawScore", 0.5)
                .containsEntry("risk.hardDeny", false)
                .containsEntry("signal.count", 1);
        assertThat(evaluation.facts().get("signal.categories"))
                .isEqualTo(java.util.Set.of("custom"));
        assertThat(evaluation.ruleMatches()).singleElement()
                .satisfies(match -> assertThat(match.factMatches())
                        .extracting(PolicyFactMatch::fact)
                        .containsExactly("risk.score", "signal.categories", "signal.count"));
    }

    @Test
    @DisplayName("string values are literals, not evaluated expressions")
    void valuesAreNotEvaluated() {
        PolicyEngine engine = engine("""
                version: 1
                rules:
                  - id: expression-literal
                    priority: 100
                    when: { fact: user.role, op: eq, value: "#{7*7}" }
                    then: { action: ALLOW, reason: literal }
                """);

        PolicyEvaluation arithmetic = engine.evaluate(List.of(),
                PolicyFacts.builder().userRole("49").build(), 0);
        PolicyEvaluation literal = engine.evaluate(List.of(),
                PolicyFacts.builder().userRole("#{7*7}").build(), 0);

        assertThat(arithmetic.matchedRules()).isEmpty();
        assertThat(arithmetic.decision().appliedPolicies()).isEmpty();
        assertThat(literal.matchedRules()).hasSize(1);
        assertThat(literal.decision().appliedPolicies()).containsExactly("expression-literal@v1");
    }

    @Test
    @DisplayName("dry-run returns the same decision with a dryRun marker")
    void dryRun() {
        PolicyEngine engine = engine("""
                version: 1
                rules:
                  - id: review
                    priority: 100
                    when: { fact: topic, op: eq, value: FINANCE }
                    then: { action: REQUIRE_REVIEW, reason: review }
                """);

        PolicyEvaluation dryRun = engine.dryRun(List.of(), FINANCE_ADMIN, 0);
        PolicyEvaluation applied = engine.evaluate(List.of(), FINANCE_ADMIN, 0);
        PolicyEvaluation explained = engine.explain(List.of(), FINANCE_ADMIN, 0);

        assertThat(dryRun.dryRun()).isTrue();
        assertThat(explained.dryRun()).isTrue();
        assertThat(applied.dryRun()).isFalse();
        assertThat(dryRun.decision().action()).isEqualTo(DecisionAction.REVIEW);
        assertThat(explained.decision().action()).isEqualTo(DecisionAction.REVIEW);
        assertThat(dryRun.decision().action()).isEqualTo(applied.decision().action());
        assertThat(dryRun.decision().appliedPolicies())
                .containsExactly("review@v1");
    }

    private static PolicyEngine engine(String yaml) {
        DecisionEngine decisionEngine = new DecisionEngine(
                CUSTOM_MODEL, ThresholdProfiles.balanced());
        return new PolicyEngine(PolicyLoader.loadFromString(yaml), decisionEngine);
    }

    private static Signal softSignal(double score) {
        return Signal.builder("stage", "custom")
                .score(score)
                .severity(Severity.HIGH)
                .build();
    }

    private static Signal hardDenySignal() {
        return Signal.builder("detector", "custom")
                .score(0.01)
                .severity(Severity.LOW)
                .label(Signal.HARD_DENY_LABEL)
                .build();
    }

    private static Signal sanitizerSignal() {
        return Signal.builder("pii", "custom")
                .score(1.0)
                .severity(Severity.LOW)
                .label(Signal.SANITIZER_LABEL)
                .build();
    }
}
