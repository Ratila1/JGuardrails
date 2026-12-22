package io.jguardrails.policy;

import io.jguardrails.decision.DecisionAction;
import io.jguardrails.decision.DecisionEngine;
import io.jguardrails.decision.ThresholdProfileRegistry;
import io.jguardrails.decision.ThresholdProfiles;
import io.jguardrails.risk.RiskModel;
import io.jguardrails.signal.Severity;
import io.jguardrails.signal.Signal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("M8 policy extensibility: custom profiles, bundles, audit")
class PolicyVersioningAndTenantsTest {

    @Test
    @DisplayName("custom threshold profile is validated, selected and applied")
    void customThresholdProfile() {
        ThresholdProfileRegistry profiles = ThresholdProfileRegistry.builder()
                .register("paranoid", 0.05, 0.20)
                .build();
        String yaml = """
                version: 1
                rules:
                  - id: use-paranoid
                    priority: 10
                    when:
                      fact: conversation.length
                      op: gte
                      value: 0
                    then:
                      action: SET_THRESHOLD_PROFILE
                      profile: paranoid
                      reason: strict-tenant-profile
                """;
        assertThatThrownBy(() -> PolicyLoader.loadFromString(yaml))
                .isInstanceOf(PolicyException.class)
                .hasMessageContaining("unknown threshold profile");

        PolicySet policy = PolicyLoader.loadFromString(yaml, profiles);
        DecisionEngine decisionEngine = new DecisionEngine(RiskModel.defaults(),
                ThresholdProfiles.balanced());
        PolicyEngine engine = new PolicyEngine(policy, decisionEngine, profiles);
        Signal signal = Signal.builder("stage", "topic")
                .score(0.5).severity(Severity.HIGH).label("topic").build();

        PolicyEvaluation evaluation = engine.evaluate(List.of(signal), PolicyFacts.empty(), 0);

        assertThat(evaluation.decision().action()).isEqualTo(DecisionAction.BLOCK);
        assertThat(evaluation.decision().profileName()).isEqualTo("paranoid");
        assertThat(evaluation.decision().appliedPolicies()).containsExactly("use-paranoid@v1");
        assertThat(engine.profileRegistry().names()).contains("paranoid", "balanced");
    }

    @Test
    @DisplayName("tenant fact routes to tenant bundle; unknown tenants fail closed")
    void multiTenantBundles() {
        PolicySet defaultPolicy = PolicyLoader.loadFromString("""
                version: 1
                rules:
                  - id: default-web-review
                    priority: 10
                    when: { fact: channel, op: eq, value: web }
                    then: { action: REQUIRE_REVIEW, reason: default-review }
                """);
        PolicySet acmePolicy = PolicyLoader.loadFromString("""
                version: 1
                rules:
                  - id: acme-web-deny
                    priority: 10
                    when: { fact: channel, op: eq, value: web }
                    then: { action: DENY, reason: acme-deny }
                """);
        InMemoryPolicyAuditLogger audit = new InMemoryPolicyAuditLogger();
        PolicyBundleRegistry bundles = PolicyBundleRegistry.builder()
                .auditLogger(audit)
                .defaultBundle("default", defaultPolicy)
                .tenantBundle("acme", "acme-v1", acmePolicy)
                .build();

        assertThat(audit.events()).hasSize(2);
        assertThat(audit.events()).extracting(PolicyAuditEvent::type)
                .containsOnly("LOADED");
        assertThat(audit.events()).extracting(PolicyAuditEvent::bundleKey)
                .containsExactlyInAnyOrder("default", "acme");

        PolicyEngine engine = new PolicyEngine(bundles,
                new DecisionEngine(RiskModel.defaults(), ThresholdProfiles.balanced()));
        assertThat(engine.evaluate(List.of(),
                PolicyFacts.builder().tenant("ACME").channel("web").build(), 0)
                .decision().action()).isEqualTo(DecisionAction.BLOCK);
        assertThat(engine.evaluate(List.of(),
                PolicyFacts.builder().channel("web").build(), 0)
                .decision().action()).isEqualTo(DecisionAction.REVIEW);
        assertThatThrownBy(() -> engine.evaluate(List.of(),
                PolicyFacts.builder().tenant("unknown").build(), 0))
                .isInstanceOf(PolicyException.class)
                .hasMessageContaining("No policy bundle configured for tenant");
    }

    @Test
    @DisplayName("policy fingerprints, rule diffs and bundle updates are audited")
    void fingerprintDiffAndUpdateAudit() {
        PolicySet v1 = PolicyLoader.loadFromString("""
                version: 1
                rules:
                  - id: a
                    priority: 20
                    when: { fact: channel, op: eq, value: web }
                    then: { action: ALLOW, reason: first }
                  - id: b
                    priority: 10
                    when: { fact: conversation.length, op: gt, value: 5 }
                    then: { action: REQUIRE_REVIEW, reason: old }
                """);
        PolicyRule changedA = new PolicyRule("a", 20,
                new PolicyCondition.Fact("channel", PolicyOperator.EQ, "web"),
                PolicyAction.DENY, "changed", null);
        PolicyRule addedC = new PolicyRule("c", 5,
                new PolicyCondition.Fact("tenant", PolicyOperator.EQ, "acme"),
                PolicyAction.ALLOW, "new", null);
        PolicySet v2 = new PolicySet(2, List.of(changedA, addedC));

        PolicyFingerprint.PolicyDiff diff = PolicyFingerprint.diff(v1, v2);
        assertThat(diff.added()).containsExactly("c");
        assertThat(diff.removed()).containsExactly("b");
        assertThat(diff.changed()).containsExactly("a");
        assertThat(PolicyFingerprint.sha256(v1)).hasSize(64)
                .isNotEqualTo(PolicyFingerprint.sha256(v2));

        InMemoryPolicyAuditLogger audit = new InMemoryPolicyAuditLogger();
        PolicyBundleRegistry registry = PolicyBundleRegistry.builder()
                .auditLogger(audit)
                .defaultBundle("bundle", v1)
                .build();
        PolicyAuditEvent loaded = audit.events().get(0);
        assertThat(loaded.type()).isEqualTo("LOADED");
        assertThat(loaded.fingerprint()).isEqualTo(PolicyFingerprint.sha256(v1));
        assertThat(loaded.addedRules()).containsExactly("a", "b");

        PolicyBundleRegistry updated = registry.withBundle(
                new PolicyBundle("default", "bundle", v2), audit);
        PolicyAuditEvent event = audit.events().get(1);
        assertThat(event.type()).isEqualTo("UPDATED");
        assertThat(event.policyVersion()).isEqualTo(2);
        assertThat(event.addedRules()).containsExactly("c");
        assertThat(event.removedRules()).containsExactly("b");
        assertThat(event.changedRules()).containsExactly("a");
        assertThat(updated.require("default").policySet().version()).isEqualTo(2);
        assertThat(registry.require("default").policySet().version()).isEqualTo(1);
    }
}
