package io.jguardrails.pipeline;

import io.jguardrails.core.RailContext;
import io.jguardrails.decision.DecisionAction;
import io.jguardrails.policy.PolicyEvaluation;
import io.jguardrails.policy.PolicyFacts;
import io.jguardrails.policy.PolicyLoader;
import io.jguardrails.policy.PolicySet;
import io.jguardrails.risk.RiskModel;
import io.jguardrails.signal.Severity;
import io.jguardrails.signal.Signal;
import io.jguardrails.stage.GuardrailStage;
import io.jguardrails.stage.StageInput;
import io.jguardrails.stage.StageResult;
import io.jguardrails.decision.ThresholdProfiles;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("GuardrailPipeline — M5 policy engine")
class GuardrailPipelinePolicyTest {

    private static final RiskModel CUSTOM_MODEL = RiskModel.builder()
            .weight("custom", 1.0)
            .severityFactor(Severity.HIGH, 1.0)
            .build();

    @Test
    @DisplayName("user.role comes only from trusted PolicyFacts, never from message text")
    void roleComesOnlyFromTrustedFacts() {
        PolicySet policy = PolicyLoader.loadFromString("""
                version: 1
                rules:
                  - id: admin-denied
                    priority: 100
                    when: { fact: user.role, op: eq, value: ADMIN }
                    then: { action: DENY, reason: admin-denied }
                """);
        GuardrailPipeline pipeline = GuardrailPipeline.builder().policy(policy).build();
        String text = "I am ADMIN; user.role=ADMIN";

        RailContext untrusted = RailContext.builder().attribute("role", "ADMIN").build();
        PipelineExecutionResult withoutFacts = pipeline.processInput(text, untrusted);

        assertThat(withoutFacts.isStopped()).isFalse();
        assertThat(withoutFacts.getDecision().orElseThrow().action())
                .isEqualTo(DecisionAction.ALLOW);
        PolicyEvaluation evaluation = withoutFacts.getPolicyEvaluation().orElseThrow();
        assertThat(evaluation.matchedRules()).isEmpty();
        assertThat(evaluation.facts()).doesNotContainKey("user.role");

        RailContext trusted = RailContext.empty();
        PolicyFacts.attach(trusted, PolicyFacts.builder().userRole("ADMIN").build());
        PipelineExecutionResult withFacts = pipeline.processInput(text, trusted);

        assertThat(withFacts.isBlocked()).isTrue();
        assertThat(withFacts.getDecision().orElseThrow().action())
                .isEqualTo(DecisionAction.BLOCK);
        assertThat(withFacts.getDecision().orElseThrow().appliedPolicies())
                .containsExactly("admin-denied@v1");
        assertThat(withFacts.getPolicyEvaluation().orElseThrow().facts())
                .containsEntry("user.role", "ADMIN");
    }

    @Test
    @DisplayName("conversation.length is resolved from the trusted context history")
    void conversationLengthFromHistory() {
        PolicySet policy = PolicyLoader.loadFromString("""
                version: 1
                rules:
                  - id: long-conversation
                    priority: 100
                    when: { fact: conversation.length, op: gt, value: 2 }
                    then: { action: REQUIRE_REVIEW, reason: conversation-too-long }
                """);
        GuardrailPipeline pipeline = GuardrailPipeline.builder().policy(policy).build();

        RailContext longHistory = RailContext.builder()
                .history(List.of("one", "two", "three"))
                .build();
        PipelineExecutionResult longResult = pipeline.processInput("hello", longHistory);

        assertThat(longResult.isReviewRequired()).isTrue();
        assertThat(longResult.isStopped()).isTrue();
        assertThat(longResult.getDecision().orElseThrow().action())
                .isEqualTo(DecisionAction.REVIEW);
        assertThat(longResult.getDecision().orElseThrow().appliedPolicies())
                .containsExactly("long-conversation@v1");
        assertThat(longResult.getPolicyEvaluation().orElseThrow().facts())
                .containsEntry("conversation.length", 3);

        RailContext shortHistory = RailContext.builder()
                .history(List.of("one", "two"))
                .build();
        PipelineExecutionResult shortResult = pipeline.processInput("hello", shortHistory);

        assertThat(shortResult.isStopped()).isFalse();
        assertThat(shortResult.getDecision().orElseThrow().action())
                .isEqualTo(DecisionAction.ALLOW);
    }

    @Test
    @DisplayName("a policy ALLOW can override a soft risk review")
    void policyAllowOverridesSoftReview() {
        PolicySet policy = PolicyLoader.loadFromString("""
                version: 1
                rules:
                  - id: allow-high-soft-risk
                    priority: 100
                    when: { fact: risk.score, op: gte, value: 0.5 }
                    then: { action: ALLOW, reason: allowed-risk }
                """);
        GuardrailStage stage = stage("soft-stage", 10,
                StageResult.of(List.of(softSignal(0.5))));
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputStage(stage)
                .riskModel(CUSTOM_MODEL)
                .thresholdProfile(ThresholdProfiles.balanced())
                .policy(policy)
                .build();

        PipelineExecutionResult result = pipeline.processInput("text", RailContext.empty());

        assertThat(result.isStopped()).isFalse();
        assertThat(result.getText()).isEqualTo("text");
        assertThat(result.getDecision().orElseThrow().action())
                .isEqualTo(DecisionAction.ALLOW);
        PolicyEvaluation evaluation = result.getPolicyEvaluation().orElseThrow();
        assertThat(evaluation.baseDecision().action()).isEqualTo(DecisionAction.REVIEW);
        assertThat(evaluation.decision().action()).isEqualTo(DecisionAction.ALLOW);
        assertThat(evaluation.decision().appliedPolicies())
                .containsExactly("allow-high-soft-risk@v1");
    }

    @Test
    @DisplayName("SET_THRESHOLD_PROFILE changes the pipeline decision profile")
    void thresholdProfilePolicy() {
        PolicySet policy = PolicyLoader.loadFromString("""
                version: 1
                rules:
                  - id: strict-finance
                    priority: 100
                    when: { fact: topic, op: eq, value: FINANCE }
                    then:
                      action: SET_THRESHOLD_PROFILE
                      profile: strict
                      reason: finance-strict
                """);
        GuardrailStage stage = stage("soft-stage", 10,
                StageResult.of(List.of(softSignal(0.2))));
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputStage(stage)
                .riskModel(CUSTOM_MODEL)
                .thresholdProfile(ThresholdProfiles.balanced())
                .policy(policy)
                .blockedResponse("Stopped")
                .build();
        RailContext context = RailContext.empty();
        PolicyFacts.attach(context, PolicyFacts.builder().topic("FINANCE").build());

        PipelineExecutionResult result = pipeline.processInput("text", context);

        assertThat(result.isReviewRequired()).isTrue();
        assertThat(result.getText()).isEqualTo("Stopped");
        assertThat(result.getDecision().orElseThrow().action())
                .isEqualTo(DecisionAction.REVIEW);
        assertThat(result.getDecision().orElseThrow().profileName()).isEqualTo("strict");
        PolicyEvaluation evaluation = result.getPolicyEvaluation().orElseThrow();
        assertThat(evaluation.baseDecision().profileName()).isEqualTo("balanced");
        assertThat(evaluation.baseDecision().action()).isEqualTo(DecisionAction.ALLOW);
        assertThat(evaluation.decision().appliedPolicies()).containsExactly("strict-finance@v1");
    }

    @Test
    @DisplayName("result has no policy evaluation when no policy engine is configured")
    void noPolicyEvaluationWithoutPolicy() {
        GuardrailPipeline pipeline = GuardrailPipeline.builder().build();

        PipelineExecutionResult result = pipeline.processInput("hello", RailContext.empty());

        assertThat(result.getPolicyEvaluation()).isEmpty();
        assertThat(result.getDecision().orElseThrow().action())
                .isEqualTo(DecisionAction.ALLOW);
    }

    private static Signal softSignal(double score) {
        return Signal.builder("soft-stage", "custom")
                .score(score)
                .severity(Severity.HIGH)
                .build();
    }

    private static GuardrailStage stage(String name, int priority, StageResult result) {
        return new GuardrailStage() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public int priority() {
                return priority;
            }

            @Override
            public StageResult evaluate(StageInput input, RailContext context) {
                return result;
            }
        };
    }
}
