package io.jguardrails.policy;

import io.jguardrails.core.RailContext;
import io.jguardrails.decision.Decision;
import io.jguardrails.decision.DecisionAction;
import io.jguardrails.decision.DecisionEngine;
import io.jguardrails.decision.ThresholdProfile;
import io.jguardrails.decision.ThresholdProfileRegistry;
import io.jguardrails.risk.RiskAssessment;
import io.jguardrails.risk.RiskBuckets;
import io.jguardrails.signal.Signal;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import io.jguardrails.signal.Signal;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Evaluates declarative policy rules over a risk assessment and the trusted application facts.
 *
 * <p>Resolution rules:</p>
 * <ul>
 *   <li>hard-deny signals always yield BLOCK and cannot be overridden by a policy ALLOW;</li>
 *   <li>a matching policy DENY yields BLOCK and cannot be overridden by an ALLOW rule;</li>
 *   <li>a sanitizer signal yields MODIFY; a restrictive policy rule may escalate it to REVIEW,
 *       but an ALLOW rule cannot bypass the sanitizer.</li>
 * </ul>
 *
 * <p>Priorities must be unique, so matching rules are evaluated deterministically in descending
 * order. A matching {@code SET_THRESHOLD_PROFILE} rule is applied before the risk decision is
 * recomputed; the highest-priority matching ALLOW/REVIEW rule then determines the final action
 * for soft decisions.</p>
 *
 * <p>The engine is pure and immutable. The only difference between {@link #evaluate} and
 * {@link #dryRun} is the {@link PolicyEvaluation#dryRun()} marker; dry-run lets a caller preview
 * rules without letting the pipeline apply the result.</p>
 */
public final class PolicyEngine {

    private final PolicySet policySet;
    private final DecisionEngine decisionEngine;
    private final PolicyBundleRegistry bundleRegistry;
    private final ThresholdProfileRegistry profileRegistry;

    /**
     * Creates a policy engine.
     *
     * @param policySet      validated policy rules
     * @param decisionEngine base decision engine
     */
    public PolicyEngine(PolicySet policySet, DecisionEngine decisionEngine) {
        this(policySet, decisionEngine, ThresholdProfileRegistry.defaults());
    }

    /**
     * Creates a policy engine with custom threshold profiles.
     *
     * @param policySet       validated policy rules
     * @param decisionEngine  base decision engine
     * @param profileRegistry threshold profile registry
     */
    public PolicyEngine(PolicySet policySet, DecisionEngine decisionEngine,
                        ThresholdProfileRegistry profileRegistry) {
        this.policySet = Objects.requireNonNull(policySet, "policySet must not be null");
        this.decisionEngine = Objects.requireNonNull(decisionEngine, "decisionEngine must not be null");
        this.bundleRegistry = null;
        this.profileRegistry = profileRegistry == null
                ? ThresholdProfileRegistry.defaults() : profileRegistry;
    }

    /**
     * Creates a multi-tenant policy engine backed by policy bundles selected by the trusted
     * {@code tenant} fact.
     *
     * @param bundleRegistry  registry containing at least a default bundle
     * @param decisionEngine  base decision engine
     */
    public PolicyEngine(PolicyBundleRegistry bundleRegistry, DecisionEngine decisionEngine) {
        this(bundleRegistry, decisionEngine, ThresholdProfileRegistry.defaults());
    }

    /**
     * Creates a multi-tenant policy engine with custom threshold profiles.
     *
     * @param bundleRegistry  registry containing at least a default bundle
     * @param decisionEngine  base decision engine
     * @param profileRegistry threshold profile registry
     */
    public PolicyEngine(PolicyBundleRegistry bundleRegistry, DecisionEngine decisionEngine,
                        ThresholdProfileRegistry profileRegistry) {
        this.bundleRegistry = Objects.requireNonNull(bundleRegistry,
                "bundleRegistry must not be null");
        this.decisionEngine = Objects.requireNonNull(decisionEngine,
                "decisionEngine must not be null");
        this.policySet = bundleRegistry.require(PolicyBundleRegistry.DEFAULT_KEY).policySet();
        this.profileRegistry = profileRegistry == null
                ? ThresholdProfileRegistry.defaults() : profileRegistry;
    }

    /** @return default policy set */
    public PolicySet policySet() {
        return policySet;
    }

    /** @return policy bundle registry, or {@code null} for a single-bundle engine */
    public PolicyBundleRegistry bundleRegistry() {
        return bundleRegistry;
    }

    /** @return threshold profile registry */
    public ThresholdProfileRegistry profileRegistry() {
        return profileRegistry;
    }

    /** @return base decision engine */
    public DecisionEngine decisionEngine() {
        return decisionEngine;
    }

    /**
     * Evaluates policy for a pipeline phase, reading trusted facts from the rail context.
     *
     * @param signals current signals
     * @param context rail context containing optional {@link PolicyFacts}
     * @return applied policy evaluation
     */
    public PolicyEvaluation evaluate(Collection<Signal> signals, RailContext context) {
        Objects.requireNonNull(context, "context must not be null");
        PolicyFacts facts = PolicyFacts.fromContext(context)
                .withContextDefaults(context.getConversationContext().orElse(null));
        int conversationLength = facts.conversationLength()
                .orElse(context.getConversationHistory().size());
        return evaluate(signals, facts, conversationLength, false);
    }

    /**
     * Evaluates policy with explicit trusted facts.
     *
     * @param signals            current signals
     * @param facts              trusted application facts
     * @param conversationLength conversation length used by {@code conversation.length}
     * @return applied policy evaluation
     */
    public PolicyEvaluation evaluate(Collection<Signal> signals, PolicyFacts facts,
                                     int conversationLength) {
        return evaluate(signals, facts, conversationLength, false);
    }

    /**
     * Previews a policy evaluation without applying it (no pipeline side effects).
     *
     * @param signals            current signals
     * @param facts              trusted application facts
     * @param conversationLength conversation length used by {@code conversation.length}
     * @return dry-run evaluation
     */
    public PolicyEvaluation dryRun(Collection<Signal> signals, PolicyFacts facts,
                                   int conversationLength) {
        return evaluate(signals, facts, conversationLength, true);
    }

    /**
     * Previews a policy evaluation using facts from a rail context.
     *
     * @param signals current signals
     * @param context rail context
     * @return dry-run evaluation
     */
    public PolicyEvaluation dryRun(Collection<Signal> signals, RailContext context) {
        Objects.requireNonNull(context, "context must not be null");
        PolicyFacts facts = PolicyFacts.fromContext(context)
                .withContextDefaults(context.getConversationContext().orElse(null));
        int conversationLength = facts.conversationLength()
                .orElse(context.getConversationHistory().size());
        return evaluate(signals, facts, conversationLength, true);
    }

    /**
     * Explain-mode alias for {@link #dryRun(Collection, RailContext)}: returns the matched rules,
     * fact checks and the decision without applying it in a pipeline.
     *
     * @param signals current signals
     * @param context rail context
     * @return dry-run evaluation with explanation details
     */
    public PolicyEvaluation explain(Collection<Signal> signals, RailContext context) {
        return dryRun(signals, context);
    }

    /**
     * Explain-mode alias for {@link #dryRun(Collection, PolicyFacts, int)}.
     *
     * @param signals            current signals
     * @param facts              trusted application facts
     * @param conversationLength conversation length
     * @return dry-run evaluation with explanation details
     */
    public PolicyEvaluation explain(Collection<Signal> signals, PolicyFacts facts,
                                    int conversationLength) {
        return dryRun(signals, facts, conversationLength);
    }

    private PolicyEvaluation evaluate(Collection<Signal> signals, PolicyFacts facts,
                                      int conversationLength, boolean dryRun) {
        Objects.requireNonNull(signals, "signals must not be null");
        Objects.requireNonNull(facts, "facts must not be null");
        if (conversationLength < 0) {
            throw new PolicyException("conversationLength must be >= 0");
        }

        PolicySet activePolicy = selectPolicy(facts);
        RiskAssessment risk = decisionEngine.assess(signals);
        Map<String, Object> factValues = buildFacts(facts, risk, conversationLength);

        List<PolicyRule> matchedRules = new ArrayList<>();
        List<PolicyRuleMatch> matches = new ArrayList<>();
        for (PolicyRule rule : activePolicy.rules()) {
            PolicyConditionEvaluator.Result result =
                    PolicyConditionEvaluator.evaluate(rule.condition(), factValues);
            matches.add(new PolicyRuleMatch(rule, result.matched(), result.factMatches()));
            if (result.matched()) {
                matchedRules.add(rule);
            }
        }

        Decision baseDecision = decisionEngine.decide(risk);
        Decision finalDecision = applyPolicy(baseDecision, risk, matchedRules, activePolicy);
        return new PolicyEvaluation(
                activePolicy.version(),
                dryRun,
                baseDecision,
                finalDecision,
                matches,
                factValues);
    }

    private PolicySet selectPolicy(PolicyFacts facts) {
        if (bundleRegistry == null) {
            return policySet;
        }
        String tenant = facts.tenant().orElse(null);
        return bundleRegistry.requireForTenant(tenant).policySet();
    }

    private Decision applyPolicy(Decision baseDecision, RiskAssessment risk,
                                 List<PolicyRule> matchedRules, PolicySet activePolicy) {
        int version = activePolicy.version();
        List<PolicyRule> denyRules = matchedRules.stream()
                .filter(rule -> rule.action() == PolicyAction.DENY)
                .toList();

        if (risk.hardDeny() || !denyRules.isEmpty()) {
            List<String> reasons = new ArrayList<>(baseDecision.reasons());
            List<String> applied = new ArrayList<>();
            for (PolicyRule rule : denyRules) {
                reasons.add(policyReason(rule, version, "DENY"));
                applied.add(rule.reference(version));
            }
            if (risk.hardDeny()) {
                List<PolicyRule> ignored = matchedRules.stream()
                        .filter(rule -> rule.action() != PolicyAction.DENY)
                        .toList();
                if (!ignored.isEmpty()) {
                    reasons.add("hard-deny has priority over matched policy rules: "
                            + references(ignored, version));
                }
            }
            return new Decision(DecisionAction.BLOCK, risk, baseDecision.profileName(),
                    reasons, applied);
        }

        List<PolicyRule> judgeRules = matchedRules.stream()
                .filter(rule -> rule.action() == PolicyAction.REQUIRE_LLM_JUDGE)
                .toList();
        if (hasRequireReview(risk)) {
            List<String> reasons = new ArrayList<>(baseDecision.reasons());
            reasons.add("require-review signal prevents soft ALLOW override");
            List<String> applied = new ArrayList<>();
            for (PolicyRule rule : matchedRules) {
                if (rule.action() != PolicyAction.REQUIRE_REVIEW
                        && rule.action() != PolicyAction.REQUIRE_EXTRA_MODERATION) {
                    reasons.add("policy rule ignored because review is mandatory: "
                            + rule.reference(version));
                }
            }
            return new Decision(DecisionAction.REVIEW, risk, baseDecision.profileName(),
                    reasons, applied);
        }

        if (risk.sanitizer()) {
            Optional<PolicyRule> restrictive = highestPriority(matchedRules,
                    PolicyAction.REQUIRE_REVIEW, PolicyAction.REQUIRE_EXTRA_MODERATION);
            if (restrictive.isPresent()) {
                PolicyRule rule = restrictive.get();
                List<String> reasons = new ArrayList<>(baseDecision.reasons());
                reasons.add(policyReason(rule, version, rule.action().name()));
                List<String> applied = new ArrayList<>();
                applied.add(rule.reference(version));
                for (PolicyRule judgeRule : judgeRules) {
                    reasons.add(policyReason(judgeRule, version, "REQUIRE_LLM_JUDGE"));
                    applied.add(judgeRule.reference(version));
                }
                return new Decision(DecisionAction.REVIEW, risk, baseDecision.profileName(),
                        reasons, applied);
            }
            List<String> reasons = new ArrayList<>(baseDecision.reasons());
            List<String> applied = new ArrayList<>();
            for (PolicyRule judgeRule : judgeRules) {
                reasons.add(policyReason(judgeRule, version, "REQUIRE_LLM_JUDGE"));
                applied.add(judgeRule.reference(version));
            }
            List<PolicyRule> ignored = matchedRules.stream()
                    .filter(rule -> rule.action() == PolicyAction.ALLOW
                            || rule.action() == PolicyAction.SET_THRESHOLD_PROFILE)
                    .toList();
            if (!ignored.isEmpty()) {
                reasons.add("policy rules ignored because sanitizer is mandatory: "
                        + references(ignored, version));
            }
            return new Decision(DecisionAction.MODIFY, risk, baseDecision.profileName(),
                    reasons, applied);
        }

        ThresholdProfile effectiveProfile = decisionEngine.profile();
        PolicyRule profileRule = highestPriority(matchedRules,
                PolicyAction.SET_THRESHOLD_PROFILE).orElse(null);
        if (profileRule != null) {
            effectiveProfile = profileRegistry.byName(profileRule.profile())
                    .orElseThrow(() -> new PolicyException(
                            "Unknown threshold profile '" + profileRule.profile()
                                    + "' in policy rule '" + profileRule.id() + "'"));
        }
        Decision base = decisionEngine.decide(risk, effectiveProfile);

        List<String> reasons = new ArrayList<>(base.reasons());
        List<String> applied = new ArrayList<>();
        if (profileRule != null) {
            reasons.add(policyReason(profileRule, version,
                    "SET_THRESHOLD_PROFILE " + effectiveProfile.name()));
            applied.add(profileRule.reference(version));
        }
        for (PolicyRule judgeRule : judgeRules) {
            reasons.add(policyReason(judgeRule, version, "REQUIRE_LLM_JUDGE"));
            applied.add(judgeRule.reference(version));
        }

        PolicyRule actionRule = highestPriority(matchedRules,
                PolicyAction.ALLOW,
                PolicyAction.REQUIRE_REVIEW,
                PolicyAction.REQUIRE_EXTRA_MODERATION).orElse(null);
        if (actionRule == null) {
            if (applied.isEmpty()) {
                return baseDecision;
            }
            return new Decision(base.action(), risk, effectiveProfile.name(), reasons, applied);
        }

        DecisionAction action = switch (actionRule.action()) {
            case ALLOW -> DecisionAction.ALLOW;
            case REQUIRE_REVIEW, REQUIRE_EXTRA_MODERATION -> DecisionAction.REVIEW;
            default -> throw new PolicyException(
                    "Unexpected action in policy rule '" + actionRule.id() + "'");
        };
        reasons.add(policyReason(actionRule, version, actionRule.action().name()));
        if (base.action() != action) {
            reasons.add("policy overrides base action " + base.action() + " -> " + action);
        }
        applied.add(actionRule.reference(version));
        return new Decision(action, risk, effectiveProfile.name(), reasons, applied);
    }

    private static boolean hasRequireReview(RiskAssessment risk) {
        return risk.contributingSignals().stream()
                .anyMatch(signal -> signal.hasLabel(Signal.REQUIRE_REVIEW_LABEL));
    }

    private static Optional<PolicyRule> highestPriority(List<PolicyRule> matchedRules,
                                                        PolicyAction... actions) {
        Set<PolicyAction> wanted = Set.of(actions);
        return matchedRules.stream()
                .filter(rule -> wanted.contains(rule.action()))
                .findFirst();
    }

    private static String references(List<PolicyRule> rules, int version) {
        return rules.stream()
                .map(rule -> rule.reference(version))
                .reduce((first, second) -> first + "," + second)
                .orElse("");
    }

    private static String policyReason(PolicyRule rule, int version, String outcome) {
        return String.format(Locale.ROOT,
                "policy rule '%s' (v%d, priority %d) -> %s: %s",
                rule.id(), version, rule.priority(), outcome, rule.reason());
    }

    private Map<String, Object> buildFacts(PolicyFacts facts, RiskAssessment risk,
                                           int conversationLength) {
        Map<String, Object> values = new LinkedHashMap<>();
        facts.userRole().ifPresent(value -> values.put(PolicyFactNames.USER_ROLE, value));
        facts.tenant().ifPresent(value -> values.put(PolicyFactNames.TENANT, value));
        facts.topic().ifPresent(value -> values.put(PolicyFactNames.TOPIC, value));
        facts.documentType().ifPresent(value -> values.put(PolicyFactNames.DOCUMENT_TYPE, value));
        facts.channel().ifPresent(value -> values.put(PolicyFactNames.CHANNEL, value));
        facts.turnRole().ifPresent(value -> values.put(PolicyFactNames.TURN_ROLE, value));
        values.put(PolicyFactNames.CONVERSATION_LENGTH, conversationLength);

        values.put(PolicyFactNames.RISK_SCORE, risk.effectiveScore());
        values.put(PolicyFactNames.RISK_RAW_SCORE, risk.rawScore());
        if (risk.calibratedScore() != null) {
            values.put(PolicyFactNames.RISK_CALIBRATED_SCORE, risk.calibratedScore());
        }
        values.put(PolicyFactNames.RISK_HARD_DENY, risk.hardDeny());
        values.put(PolicyFactNames.RISK_SANITIZER, risk.sanitizer());
        values.put(PolicyFactNames.RISK_MODEL_VERSION, risk.modelVersion());
        values.put(PolicyFactNames.RISK_BUCKET, RiskBuckets.bucket(risk.effectiveScore()));
        values.put(PolicyFactNames.RISK_GROUP_COUNT, risk.groups().size());

        List<Signal> signals = risk.contributingSignals();
        Set<String> categories = new LinkedHashSet<>();
        Set<String> sources = new LinkedHashSet<>();
        Set<String> labels = new LinkedHashSet<>();
        for (Signal signal : signals) {
            categories.add(signal.category());
            sources.add(signal.source());
            labels.addAll(signal.labels());
        }
        values.put(PolicyFactNames.SIGNAL_COUNT, signals.size());
        values.put(PolicyFactNames.SIGNAL_HARD_DENY, risk.hardDeny());
        values.put(PolicyFactNames.SIGNAL_SANITIZER, risk.sanitizer());
        values.put(PolicyFactNames.SIGNAL_CATEGORIES,
                Collections.unmodifiableSet(categories));
        values.put(PolicyFactNames.SIGNAL_SOURCES,
                Collections.unmodifiableSet(sources));
        values.put(PolicyFactNames.SIGNAL_LABELS,
                Collections.unmodifiableSet(labels));
        return values;
    }
}
