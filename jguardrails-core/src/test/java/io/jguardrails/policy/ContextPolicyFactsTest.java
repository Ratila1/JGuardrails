package io.jguardrails.policy;

import io.jguardrails.context.ContextDocument;
import io.jguardrails.context.ConversationContext;
import io.jguardrails.context.ConversationMessage;
import io.jguardrails.context.MessageRole;
import io.jguardrails.context.TrustLevel;
import io.jguardrails.core.RailContext;
import io.jguardrails.decision.DecisionAction;
import io.jguardrails.decision.DecisionEngine;
import io.jguardrails.decision.ThresholdProfiles;
import io.jguardrails.risk.RiskModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Policy facts from structured context (M6)")
class ContextPolicyFactsTest {

    @Test
    @DisplayName("turn.role, document.type and conversation.length flow from context to policy")
    void derivesFactsFromStructuredContext() {
        ConversationContext context = ConversationContext.builder()
                .message(new ConversationMessage("m1", MessageRole.USER, "question",
                        TrustLevel.UNTRUSTED, "chat", null))
                .message(new ConversationMessage("m2", MessageRole.ASSISTANT, "answer",
                        TrustLevel.UNTRUSTED, "chat", null))
                .document(new ContextDocument("d1", "example", "sample", TrustLevel.UNTRUSTED,
                        "kb", null))
                .build();

        PolicyFacts facts = PolicyFacts.empty().withContextDefaults(context);
        assertThat(facts.conversationLength()).hasValue(2);
        assertThat(facts.turnRole()).contains("assistant");
        assertThat(facts.documentType()).contains("example");

        PolicyFacts explicit = PolicyFacts.builder()
                .turnRole("user")
                .documentType("contract")
                .conversationLength(9)
                .build()
                .withContextDefaults(context);
        assertThat(explicit.turnRole()).contains("user");
        assertThat(explicit.documentType()).contains("contract");
        assertThat(explicit.conversationLength()).hasValue(9);

        PolicySet policy = PolicyLoader.loadFromString("""
                version: 1
                rules:
                  - id: contextual-assistant
                    priority: 10
                    when:
                      all:
                        - { fact: turn.role, op: eq, value: assistant }
                        - { fact: document.type, op: eq, value: example }
                        - { fact: conversation.length, op: gte, value: 2 }
                    then:
                      action: REQUIRE_REVIEW
                      reason: structured-context-rule
                """);
        PolicyEngine engine = new PolicyEngine(policy,
                new DecisionEngine(RiskModel.defaults(), ThresholdProfiles.balanced()));
        RailContext railContext = RailContext.builder().conversationContext(context).build();
        PolicyEvaluation evaluation = engine.evaluate(List.of(), railContext);

        assertThat(evaluation.decision().action()).isEqualTo(DecisionAction.REVIEW);
        assertThat(evaluation.facts())
                .containsEntry(PolicyFactNames.TURN_ROLE, "assistant")
                .containsEntry(PolicyFactNames.DOCUMENT_TYPE, "example")
                .containsEntry(PolicyFactNames.CONVERSATION_LENGTH, 2);
        assertThat(evaluation.matchedRules()).extracting(PolicyRuleMatch::ruleId)
                .containsExactly("contextual-assistant");
    }
}
