package io.jguardrails.policy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("PolicyLoader")
class PolicyLoaderTest {

    @Test
    @DisplayName("loads the roadmap example and sorts rules by priority")
    void loadsValidPolicy() {
        PolicySet policy = PolicyLoader.loadFromString("""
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
                  - id: long-conversation-extra-moderation
                    priority: 50
                    when:
                      fact: conversation.length
                      op: gt
                      value: 20
                    then:
                      action: REQUIRE_EXTRA_MODERATION
                  - id: strict-risk
                    priority: 10
                    when:
                      fact: risk.hardDeny
                      op: eq
                      value: false
                    then:
                      action: SET_THRESHOLD_PROFILE
                      profile: strict
                      reason: use-strict-profile
                """);

        assertThat(policy.version()).isEqualTo(1);
        assertThat(policy.rules()).extracting(PolicyRule::id)
                .containsExactly("finance-admin", "long-conversation-extra-moderation",
                        "strict-risk");
        assertThat(policy.rules()).extracting(PolicyRule::priority)
                .containsExactly(100, 50, 10);

        PolicyRule finance = policy.rules().get(0);
        assertThat(finance.action()).isEqualTo(PolicyAction.ALLOW);
        assertThat(finance.reason()).isEqualTo("finance-admin-policy");
        assertThat(finance.condition()).isInstanceOf(PolicyCondition.All.class);
        PolicyCondition.All all = (PolicyCondition.All) finance.condition();
        assertThat(all.conditions()).hasSize(2);
        PolicyCondition.Fact role = (PolicyCondition.Fact) all.conditions().get(0);
        assertThat(role.fact()).isEqualTo("user.role");
        assertThat(role.operator()).isEqualTo(PolicyOperator.EQ);
        assertThat(role.value()).isEqualTo("ADMIN");

        PolicyRule longConversation = policy.rules().get(1);
        assertThat(longConversation.reason()).isEqualTo("long-conversation-extra-moderation");
        PolicyCondition.Fact length =
                (PolicyCondition.Fact) longConversation.condition();
        assertThat(length.fact()).isEqualTo("conversation.length");
        assertThat(length.operator()).isEqualTo(PolicyOperator.GT);
        assertThat(length.value()).isEqualTo(20);

        PolicyRule strict = policy.rules().get(2);
        assertThat(strict.action()).isEqualTo(PolicyAction.SET_THRESHOLD_PROFILE);
        assertThat(strict.profile()).isEqualTo("strict");
    }

    @Test
    @DisplayName("parses any, not, in, contains and exists")
    void parsesAllOperatorsAndLogic() {
        PolicySet policy = PolicyLoader.loadFromString("""
                version: 1
                rules:
                  - id: role-in
                    priority: 40
                    when: { fact: user.role, op: in, value: [ADMIN, MODERATOR] }
                    then: { action: ALLOW, reason: role }
                  - id: label-check
                    priority: 30
                    when:
                      any:
                        - { fact: signal.labels, op: contains, value: "pattern:X" }
                        - not: { fact: risk.hardDeny, op: exists }
                    then: { action: REQUIRE_REVIEW, reason: label }
                  - id: has-role
                    priority: 20
                    when: { fact: user.role, op: exists }
                    then: { action: REQUIRE_EXTRA_MODERATION, reason: has-role }
                """);

        assertThat(policy.rules()).hasSize(3);
        PolicyCondition.Fact in = (PolicyCondition.Fact) policy.rules().get(0).condition();
        assertThat(in.operator()).isEqualTo(PolicyOperator.IN);
        assertThat(in.value()).isEqualTo(List.of("ADMIN", "MODERATOR"));

        PolicyCondition.Any any = (PolicyCondition.Any) policy.rules().get(1).condition();
        assertThat(any.conditions()).hasSize(2);
        assertThat(any.conditions().get(1)).isInstanceOf(PolicyCondition.Not.class);

        PolicyCondition.Fact exists =
                (PolicyCondition.Fact) policy.rules().get(2).condition();
        assertThat(exists.operator()).isEqualTo(PolicyOperator.EXISTS);
        assertThat(exists.value()).isNull();
    }

    @Test
    @DisplayName("rejects unknown fields")
    void rejectsUnknownField() {
        assertThatThrownBy(() -> PolicyLoader.loadFromString("""
                version: 1
                rules:
                  - id: bad
                    priority: 1
                    unknown: value
                    when: { fact: topic, op: eq, value: FINANCE }
                    then: { action: ALLOW, reason: ok }
                """)).isInstanceOf(PolicyException.class);
    }

    @Test
    @DisplayName("rejects unknown facts, operators and actions")
    void rejectsUnknownFactOperatorAction() {
        assertThatThrownBy(() -> PolicyLoader.loadFromString("""
                version: 1
                rules:
                  - id: bad-fact
                    priority: 1
                    when: { fact: user.password, op: eq, value: secret }
                    then: { action: ALLOW, reason: ok }
                """)).isInstanceOf(PolicyException.class)
                .hasMessageContaining("unknown fact");

        assertThatThrownBy(() -> PolicyLoader.loadFromString("""
                version: 1
                rules:
                  - id: bad-op
                    priority: 1
                    when: { fact: topic, op: matches, value: FINANCE }
                    then: { action: ALLOW, reason: ok }
                """)).isInstanceOf(PolicyException.class)
                .hasMessageContaining("operator");

        assertThatThrownBy(() -> PolicyLoader.loadFromString("""
                version: 1
                rules:
                  - id: bad-action
                    priority: 1
                    when: { fact: topic, op: eq, value: FINANCE }
                    then: { action: EXECUTE, reason: ok }
                """)).isInstanceOf(PolicyException.class)
                .hasMessageContaining("action");
    }

    @Test
    @DisplayName("rejects invalid operator/value combinations at load time")
    void rejectsTypeMismatch() {
        assertThatThrownBy(() -> PolicyLoader.loadFromString("""
                version: 1
                rules:
                  - id: bad-number
                    priority: 1
                    when: { fact: conversation.length, op: gt, value: twenty }
                    then: { action: ALLOW, reason: ok }
                """)).isInstanceOf(PolicyException.class);

        assertThatThrownBy(() -> PolicyLoader.loadFromString("""
                version: 1
                rules:
                  - id: bad-string-op
                    priority: 1
                    when: { fact: user.role, op: gt, value: ADMIN }
                    then: { action: ALLOW, reason: ok }
                """)).isInstanceOf(PolicyException.class);

        assertThatThrownBy(() -> PolicyLoader.loadFromString("""
                version: 1
                rules:
                  - id: bad-set-op
                    priority: 1
                    when: { fact: signal.categories, op: eq, value: prompt_injection }
                    then: { action: ALLOW, reason: ok }
                """)).isInstanceOf(PolicyException.class);

        assertThatThrownBy(() -> PolicyLoader.loadFromString("""
                version: 1
                rules:
                  - id: bad-exists
                    priority: 1
                    when: { fact: user.role, op: exists, value: ADMIN }
                    then: { action: ALLOW, reason: ok }
                """)).isInstanceOf(PolicyException.class);
    }

    @Test
    @DisplayName("rejects unsupported versions, empty policies and malformed conditions")
    void rejectsMalformedPolicies() {
        assertThatThrownBy(() -> PolicyLoader.loadFromString("""
                version: 2
                rules:
                  - id: any
                    priority: 1
                    when: { fact: topic, op: eq, value: FINANCE }
                    then: { action: ALLOW, reason: ok }
                """)).isInstanceOf(PolicyException.class);

        assertThatThrownBy(() -> PolicyLoader.loadFromString("""
                version: 1
                rules: []
                """)).isInstanceOf(PolicyException.class);

        assertThatThrownBy(() -> PolicyLoader.loadFromString("""
                version: 1
                rules:
                  - id: bad-condition
                    priority: 1
                    when: { fact: topic, op: eq }
                    then: { action: ALLOW, reason: ok }
                """)).isInstanceOf(PolicyException.class);

        assertThatThrownBy(() -> PolicyLoader.loadFromString("""
                version: 1
                rules:
                  - id: both-forms
                    priority: 1
                    when:
                      all:
                        - { fact: topic, op: eq, value: FINANCE }
                      fact: topic
                      op: eq
                      value: FINANCE
                    then: { action: ALLOW, reason: ok }
                """)).isInstanceOf(PolicyException.class);
    }

    @Test
    @DisplayName("rejects duplicate ids and duplicate priorities")
    void rejectsConflicts() {
        assertThatThrownBy(() -> PolicyLoader.loadFromString("""
                version: 1
                rules:
                  - id: duplicated
                    priority: 10
                    when: { fact: topic, op: eq, value: FINANCE }
                    then: { action: ALLOW, reason: ok }
                  - id: duplicated
                    priority: 5
                    when: { fact: topic, op: eq, value: FINANCE }
                    then: { action: ALLOW, reason: ok }
                """)).isInstanceOf(PolicyException.class)
                .hasMessageContaining("Duplicate policy rule id");

        assertThatThrownBy(() -> PolicyLoader.loadFromString("""
                version: 1
                rules:
                  - id: first
                    priority: 10
                    when: { fact: topic, op: eq, value: FINANCE }
                    then: { action: ALLOW, reason: ok }
                  - id: second
                    priority: 10
                    when: { fact: topic, op: eq, value: FINANCE }
                    then: { action: DENY, reason: no }
                """)).isInstanceOf(PolicyException.class)
                .hasMessageContaining("Duplicate policy priority");
    }

    @Test
    @DisplayName("rejects unknown or misplaced threshold profiles")
    void validatesProfileAction() {
        assertThatThrownBy(() -> PolicyLoader.loadFromString("""
                version: 1
                rules:
                  - id: bad-profile
                    priority: 1
                    when: { fact: topic, op: eq, value: FINANCE }
                    then: { action: SET_THRESHOLD_PROFILE, profile: unknown, reason: ok }
                """)).isInstanceOf(PolicyException.class)
                .hasMessageContaining("unknown threshold profile");

        assertThatThrownBy(() -> PolicyLoader.loadFromString("""
                version: 1
                rules:
                  - id: misplaced-profile
                    priority: 1
                    when: { fact: topic, op: eq, value: FINANCE }
                    then: { action: ALLOW, profile: strict, reason: ok }
                """)).isInstanceOf(PolicyException.class);

        assertThatThrownBy(() -> PolicyLoader.loadFromString("""
                version: 1
                rules:
                  - id: missing-profile
                    priority: 1
                    when: { fact: topic, op: eq, value: FINANCE }
                    then: { action: SET_THRESHOLD_PROFILE, reason: ok }
                """)).isInstanceOf(PolicyException.class);
    }

    @Test
    @DisplayName("condition nesting is bounded")
    void boundsConditionDepth() {
        StringBuilder yaml = new StringBuilder("""
                version: 1
                rules:
                  - id: deep
                    priority: 1
                    when:
                """);
        int depth = 35;
        for (int i = 0; i < depth; i++) {
            yaml.append("      ").append("  ".repeat(i)).append("not:\n");
        }
        yaml.append("      ").append("  ".repeat(depth))
                .append("{ fact: topic, op: eq, value: FINANCE }\n")
                .append("    then: { action: ALLOW, reason: ok }\n");

        assertThatThrownBy(() -> PolicyLoader.loadFromString(yaml.toString()))
                .isInstanceOf(PolicyException.class)
                .hasMessageContaining("too deep");
    }
}
