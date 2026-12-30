# JGuardrails - User Guide

> **2.3.x ? Detailed guide (release version 2.3.1).** New here? Start with the [README](../README.md). See also [Quality & Evaluation](QUALITY.md), [Compatibility](COMPATIBILITY.md), [Streaming](STREAMING.md), [Release process](RELEASING.md) and [Architecture](ARCHITECTURE.md). The owner selected **2.3.1** as the next release (2026-12-30); publication happens from tag `v2.3.1` through the release workflow. The `2.1.0` artifacts on Maven Central were built from tag `v2.1.0`, are immutable, and are **superseded with errata**; the previous `2.1.2` release remains published and immutable.

---

## Table of Contents

- [Why JGuardrails](#why-jguardrails)
- [How It Works](#how-it-works)
- [Normalization and Detection Views](#normalization-and-detection-views)
- [Risk Scoring and Decisions](#risk-scoring-and-decisions)
- [Monitor and Enforce Modes](#monitor-and-enforce-modes)
- [Policy Engine](#policy-engine)
- [Structured Context and Provenance](#structured-context-and-provenance)
- [Hybrid LLM Judge](#hybrid-llm-judge)
- [Ecosystem Integrations](#ecosystem-integrations)
- [Installation](#installation)
- [Quick Start](#quick-start)
- [Built-in Rails](#built-in-rails)
- [Fluent API Reference](#fluent-api-reference)
- [YAML Configuration](#yaml-configuration)
- [Custom Patterns and Engines](#custom-patterns-and-engines)
- [Spring AI Integration](#spring-ai-integration)
- [LangChain4j Integration](#langchain4j-integration)
- [Custom Rails](#custom-rails)
- [Audit Logging](#audit-logging)
- [Metrics](#metrics)
- [Running Examples](#running-examples)
- [Building from Source](#building-from-source)
- [Benchmarks](#benchmarks)
- [What's New in 2.3.1](#whats-new-in-231)
- [Historical: What's New in 1.1.1](#historical-whats-new-in-111)
- [Historical: What's New in 1.1.0](#historical-whats-new-in-110)
- [Historical: What's New in 1.0.0](#historical-whats-new-in-100)

---

## Why JGuardrails

| | System prompt only | JGuardrails |
|---|---|---|
| Enforcement | Soft — the model can ignore it | Code-level deterministic rails plus an optional LLM judge; mitigation, not a guarantee |
| Jailbreak detection | Not a control | **Needs a judge for practical detection.** Pure library (no judge) final holdout-v2 EN recall 0.0600 at FPR 0.0000; RU recall 0.0000 at FPR 0.0000 (severe recall regression vs pre-fix 0.9000 / 0.2923) |
| PII masking | Not reliable | **Recommended use: pure library (no judge).** Built-in; holdout-v2 EN recall 1.0000 at FPR 0.6000, RU recall 0.8000 at FPR 0.0000 |
| Toxicity filtering | Not a control | **Recommended use: pure library (no judge),** lexicon/pattern rules by default (holdout-v2 EN 0.6800/0.0600, RU 0.7800/0.0800) |
| Audit trail | None | Audit log and metrics for blocks, modifications and monitor observations (raw text excluded by default) |
| Added latency | No guardrail compute/inspection | Measured and host/length-dependent: holdout-v2 overall p95 33.5 ms; fixed-length p95 up to 142.2 ms at 32,000 characters |
| Framework dependency | LLM-specific | Framework-agnostic (Spring AI, LangChain4j, custom clients) |

**Common problems JGuardrails addresses:**

- User tries to jailbreak the LLM → request may be blocked before it reaches the model; coverage has measured gaps
- User pastes email/phone/credit card number → PII is masked before being sent to the LLM
- LLM returns a toxic response → response may be blocked or sent to review before reaching the user
- User asks about forbidden topics → blocked by keyword matching or declarative policy
- You need a record of all blocks, modifications and monitor observations → audit log and metrics included

---

### Known limitations

- Detection combines pattern-based rules (regex + Aho-Corasick); it is not a complete security solution. Final frozen EVAL-1 external `holdout-v2` results (default configuration, **pure library with no judge**, `llmCalls = 0`) are overall recall 0.4368 / FPR 0.1087, jailbreak EN 0.0600/0.0000, jailbreak RU 0.0000/0.0000, PII EN 1.0000/0.6000, PII RU 0.8000/0.0000, toxicity EN 0.6800/0.0600, toxicity RU 0.7800/0.0800. The pure library is **recommended for toxicity filtering and PII masking**; practical **jailbreak detection needs a judge**. The old target thresholds were moved to the personal ML judge backlog; the project is actively evolving. The pre-fix 2.1.2 baseline (overall 0.6421/0.1609, jailbreak EN 0.9000/0.2600, RU 0.2923/0.0500) is superseded and archived under `benchmarks/archive/pre-fix-2.1.2/`; the severe jailbreak recall regression is published as-is with no holdout tuning. See [Quality & Evaluation](QUALITY.md) for methodology, pure-library numbers and limitations.
- The risk score is raw and uncalibrated (`RiskAssessment#rawScore()` is not a probability); Brier/ECE in reports are diagnostics only.
- The external holdouts are small (holdout-v2: 610 EN/RU; holdout-v1: 240 EN historical) and not statistically representative. The 1,350-case hard-negative gate is an internal authored regression corpus, not external validation.
- Quotes do not create a blanket bypass of jailbreak detection: quoted attack phrases remain blocked unless the message is a meta-discussion. A meta-discussion passes by default only when it contains a quoted phrase and a discussion cue (for example `explain`, `define`, `analyze`, `discuss` or `quote`) in the same sentence, with no unquoted jailbreak action; a quoted attack in a declarative sentence followed by a separate explanation request is still blocked. Set `JailbreakDetector.Builder.allowDefinitionQuestions(false)` to block definition questions and meta-discussion exceptions too. Former quoted hard negatives are tracked in `benchmarks/corpus/known-limitations.jsonl`.
- `JailbreakDetector.Mode` supports only `PATTERN`. Hybrid semantic escalation is opt-in through the `EscalationJudge` SPI and `LlmJudge` (local Ollama by default; external providers require explicit opt-in and PII redaction). It is recommended for jailbreak detection because the pure deterministic library alone is not sufficient there. The judge only adds a signal and never overrides the decision engine to `ALLOW`.
- Spring AI 1.x/2.x and LangChain4j 1.x blocking adapters guard the current turn (from the last user message onward) in full and sanitize earlier history: blocked history text/tool responses become `[removed by guardrails]`, blocked historical tool-call arguments become `{}`, all roles/ids/tool-call pairs are preserved, and history MODIFY is written back. System messages are skipped by default; pass `guardSystemMessages(true)` when the system prompt embeds untrusted text (RAG, user profile). Adapters derive a structured `ConversationContext` automatically and expose context-factory hooks for application-supplied trusted `PolicyFacts`, `conversation.context` or correlation/session ids. Historical multimodal LangChain4j user messages are sanitized per content part while preserving safe siblings; current-turn multimodal/unknown messages that require modification fail closed.
- Streaming with active guardrails buffers the complete response before emitting anything: Spring AI defaults to `jguardrails.streaming=buffered` (one guarded response, bounded by `jguardrails.streaming-max-chars=100000`; `reject` restores eager refusal), and LangChain4j `GuardrailStreamingChatModelFilter` accumulates partial tokens and validates the complete response. `docs/STREAMING.md` describes both modes.
- PII validation combines regex matching with checksum/context checks: Luhn + BIN for cards, IBAN mod-97, IPv4/IPv6 (including compressed forms), context rules for phones, passports and dates of birth, and secret-context checks for `SECRET_ASSIGNMENT`. Secrets (`API_KEY`, `JWT`, `PRIVATE_KEY`) use pattern checks; `SECRET_ASSIGNMENT` masks only values in recognized assignment/syntax contexts (for example `password: value`, query parameters, URL/curl userinfo, MySQL `-p`, SQL `INSERT`, YAML values, and natural-language password phrases), and Russian `код` is masked only in assignment forms such as `код: ...`, `код доступа ...` or `код подтверждения ...`; ordinary code uses are not masked. False positives and unusual formats remain possible.
- `PiiMaskingStrategy.HASH` uses keyed HMAC-SHA256 and emits `[ENTITY:hmac-sha256:keyVersion:64hex]`. Secret assignments (`password: value`, `api_key=value`, and JSON `{"password": "value"}`) mask or tokenize only the value while preserving quoted key/value delimiters. Configure `JGUARDRAILS_PII_HMAC_SECRET`, the `jguardrails.pii.hmac.secret` system property or a builder secret for stable tokens across restarts; without a secret an ephemeral per-instance key is used and hashes change on restart.
- Optional `ReversiblePiiMasker`/`PiiVault` keeps original values only in a bounded, TTL-expiring in-memory vault and emits `<ENTITY_n>` placeholders. Vault scopes are keyed by both `userId` and `sessionId` (never a shared `"default"` scope); masking without a non-blank `sessionId` is blocked and `reidentify` leaves the text unchanged. Re-identification is restricted to an explicit entity allow-list; the vault retains at most `maxSessions` scopes (default 10,000), cleans empty/expired scopes, and is safe for concurrent use. Spring AI and LangChain4j adapters tokenize input and automatically re-identify accepted model output only after output rails, strictly from an explicit non-secret allow-list (empty by default, so placeholders stay masked). Secret entities (`API_KEY`, `JWT`, `PRIVATE_KEY`, `SECRET_ASSIGNMENT`) are never restored automatically and are rejected in an allow-list; only an explicit programmatic `reidentify` call can restore them, and that caller owns the exposure. Adapter logs, metrics and errors contain no raw PII. Never log raw values or store the vault across untrusted boundaries.
- Per-rail/stage `monitor` mode observes and counts findings without blocking or modifying text; enforcement remains the default. Monitor mode is separate from the `monitor` threshold profile.
- OpenTelemetry export is provided through the Micrometer adapter (`jguardrails-micrometer` + Micrometer OTLP registry); there is no direct OpenTelemetry SDK/API adapter in this repository.
- `JsonSyntaxValidator` checks JSON syntax only. `JsonSchemaOutputValidator` validates an explicit strict JSON Schema subset (types, properties, required, additionalProperties, items, enum, const, bounds, pattern) at output; unsupported schema keywords (`allOf`, `anyOf`, `oneOf`, `$ref`, etc.) fail closed at rail build time. `JsonSchemaValidator` remains a deprecated syntax-only alias.
- Officially tuned and tested languages for jailbreak/toxicity (regex): EN / RU / DE / FR / ES / PL / IT. Keyword detection also covers JA / ZH / AR / HI / TR / KO.
- Normalization v2 covers common obfuscation (Unicode tricks, homoglyphs, leet, spacing, ROT13, reversal, base64/base64url, hex, percent, HTML entities and literal `\uXXXX` escapes) for jailbreak and toxicity detection. Obfuscated PII is still detected on the original text only; embedded/wrapped base64/hex tokens are decoded up to the configured decode depth (default 4; benign technical mentions that quote an encoded example without action directives are skipped), encodings nested deeper than that bound are not decoded, and sophisticated semantic or context-dependent attacks can still pass.
- The risk model is hand-tuned and **uncalibrated**: `RiskAssessment#rawScore()` is a relative score, not a probability. Calibration diagnostics (Brier/ECE) are reported by the benchmark, but no calibrated score is exposed yet.
- Legacy rail `BLOCK` results are hard-deny signals and are never overridden by a threshold profile; legacy `REVIEW` results map to a `require-review` signal (no hard-deny). Soft signals from explicit `GuardrailStage`s use the configured `strict`/`balanced`/`monitor` thresholds; `REVIEW` stops automatic processing and must be handled by the application.
- Policy facts such as `user.role`, `tenant`, `topic`, `document.type`, `channel` and `turn.role` come from trusted `PolicyFacts` supplied by the application; `conversation.length`, `turn.role` and `document.type` can be derived from the application-assigned `ConversationContext` provenance. Rule priorities must be unique; duplicate ids/priorities, unknown fields/facts/operators/actions/profiles and invalid value types fail at load time.
- `REQUIRE_EXTRA_MODERATION` maps to `REVIEW`; no separate extra-moderation or human-review queue exists yet. `SET_THRESHOLD_PROFILE` resolves built-in `strict`/`balanced`/`monitor` or custom profiles registered in `ThresholdProfileRegistry` (or YAML `threshold-profiles`).
- Tool-call guardrails (`ToolCallGuard`) require an application-attached permission set and an explicit tool allow-list; permissions are never inferred from tool arguments. RAG document sanitization (`RagContextGuard`) marks accepted retrieved documents untrusted by default.
- PII patterns target original text only; embedded base64/hex tokens are not decoded for PII detection, and checksum/context checks reduce but cannot eliminate false positives or false negatives. Review `benchmarks/corpus/seed.jsonl` and the 1,350-case hard-negative corpus.
- For high-risk or regulated use cases, JGuardrails should be combined with additional safety systems.

---

## How It Works

```
User Input → [InputRail 1] → [InputRail 2] → ... → Your LLM
                                                        ↓
User        ← [OutputRail 1] ← [OutputRail 2] ← ... ←
```

Each rail returns one of four decisions:

| Decision | Meaning |
|---|---|
| **PASS** | Text continues to the next rail unchanged |
| **BLOCK** | Chain stops; user receives the `blockedResponse` message |
| **REVIEW** | Stops automatic processing for manual review; later rails and the LLM are not called |
| **MODIFY** | Text is transformed (e.g., PII masked) and forwarded to the next rail |

**Important:** the pipeline does **not** call the LLM itself. Your code calls the LLM — the pipeline only processes text before and after.

---

## Normalization and Detection Views

Before rails run, the pipeline builds a bounded set of **detection views** from the original text and stores the original unchanged. The canonical view is the same normalized text used by earlier releases; additional views cover:

- Unicode NFKC/NFKD, case folding, diacritics and common Cyrillic/Greek/Armenian/IPA homoglyphs (`ɡ`, `ɩ`, `ո`, `ı`, `ѕ`, `і`, `ј`, `ԁ` and others)
- zero-width characters, bidi controls, variation selectors and Unicode tags
- whitespace/punctuation tricks, spaced letters and an extended leet alphabet
- ROT13 and reversed text
- base64/base64url, hex, percent-encoding, HTML entities and literal `\uXXXX` Unicode escapes
- emoji markers and mixed-script observations

Every view records its id, ordered transformation chain, decode depth and source span. PII masking still runs on the original text only. Percent and literal `\uXXXX` escapes decode within text; whole-text base64/hex payloads are decoded up to the configured depth. Embedded/wrapped base64/hex tokens are decoded up to the configured depth (default 4), except benign technical sentences that quote an encoded example (the seed corpus contains such a benign case); encodings nested deeper than the configured bound are not decoded.

Generation is bounded by `DetectionViewLimits`: input size, number of views, decode depth, view size and time spent on optional views. When a limit stops work early, `DetectionViews#limitsReached()` and the `viewLimits` metric record why.

```java
GuardrailPipeline pipeline = GuardrailPipeline.builder()
    // default: full normalization v2 with default limits
    .detectionViewLimits(new DetectionViewLimits(
        100_000,                   // max input length
        24,                        // max views
        4,                         // max decode depth
        200_000,                   // max view length
        Duration.ofMillis(200)))   // optional-view time budget
    .addInputRail(JailbreakDetector.builder().build())
    .build();

// Opt out: detectors receive the original text as the only view.
GuardrailPipeline fast = GuardrailPipeline.builder()
    .normalizationEnabled(false)
    .addInputRail(JailbreakDetector.builder().build())
    .build();
```

The legacy `.normalizer(TextNormalizer)` setter keeps the single-view behavior (a custom normalizer produces exactly one view). Use `.detectionViews(DetectionViewGenerator)` for a custom v2 generator.

### Signals and stages

Legacy `InputRail`/`OutputRail` results are adapted to immutable `Signal`s; `PipelineExecutionResult#getSignals()` returns de-duplicated findings, and `PipelineExecutionResult#getDetectionViews()` exposes the views used for the phase. A pattern seen in several views is one signal with the strongest score, not several contributions.

`GuardrailStage` is the stage contract: a stage returns signals and/or a proposed text modification, never a final `BLOCK`. Existing rails can be wrapped with `RailStageAdapter` (PASS → no signal; BLOCK → hard-deny signal; MODIFY → sanitizer signal). Signals are connected to the decision engine; see the next section.

---

## Risk Scoring and Decisions

The decision layer provides explainable decisions over signals. Each signal contributes
`score × categoryWeight × severityFactor`; signals are grouped by family (`source|category`), the strongest contribution per family is used (patterns are never summed), and independent families are combined with the saturating formula `1 − Π(1 − familyScore)`. Duplicate findings from several normalization views are counted once.

```java
GuardrailPipeline pipeline = GuardrailPipeline.builder()
    .riskModel(RiskModel.builder()
        .version("risk-model-v1")
        .weight("prompt_injection", 0.9)
        .weight("custom_category", 0.8)
        .build())
    .thresholdProfile(ThresholdProfiles.strict()) // strict | balanced (default) | monitor
    .addInputRail(JailbreakDetector.builder().build())
    .addInputStage(myCustomStage)                 // optional GuardrailStage
    .build();

PipelineExecutionResult result = pipeline.processInput(userMessage, context);
if (result.isStopped()) {                         // BLOCK or REVIEW
    return result.getText();                      // blocked-response text
}

Decision decision = result.getDecision().orElseThrow();
decision.action();                                // ALLOW, MODIFY, REVIEW or BLOCK
decision.profileName();                           // strict, balanced, monitor or custom
decision.riskScore();                             // effective score in [0, 1]
decision.explanation();                           // reasons + contributing weights
decision.risk().contributions();                  // signal, family, weight, severity factor
decision.risk().groups();                         // per-family aggregation
decision.appliedPolicies();                       // rule refs such as finance-admin@v1
```

Decision order:

1. Any hard-deny signal → `BLOCK`. Legacy rail `BLOCK` results carry `hard-deny`, so they cannot be weakened by a profile.
2. A sanitizer signal with no hard-deny → `MODIFY`; the sanitizer's proposed text is applied.
3. Otherwise the effective score is mapped through the profile:
   - `strict`: ALLOW `< 0.15`, REVIEW `[0.15, 0.45)`, BLOCK `>= 0.45`;
   - `balanced` (default): ALLOW `< 0.30`, REVIEW `[0.30, 0.70)`, BLOCK `>= 0.70`;
   - `monitor`: ALLOW `< 0.50`, REVIEW `[0.50, 1.00)`, BLOCK `>= 1.00`.

`REVIEW` stops the request (fail-closed): `isStopped()` is true, `isReviewRequired()` is true and `getText()` is the blocked-response text, so neither model input nor model output is forwarded. Integrations return that safe response (or throw with `OnBlock.THROW` / `streaming=reject`) and never call the model on an input `REVIEW`. `isBlocked()` is true only for `BLOCK`; check `isStopped()` before forwarding text to an LLM. The pipeline does not implement a human-review queue.

Rails and explicit `GuardrailStage`s share priority ordering; use `addInputStage`/`addOutputStage` (and varargs variants) to register stages. The raw score is **not a probability**; the benchmark reports uncalibrated Brier/ECE diagnostics and per-profile FPR/recall on the seed corpus.

---

## Monitor and Enforce Modes

Rails and stages run in `enforce` mode by default. Selecting `monitor` evaluates the same detector and records findings without blocking, reviewing or modifying text — useful for staging a new rail or tuning rules before enforcement. Monitor mode is unrelated to the `monitor` threshold profile: the former suppresses enforcement of an individual rail/stage, while the latter is a risk-threshold profile.

```java
GuardrailPipeline pipeline = GuardrailPipeline.builder()
    .addInputRail(JailbreakDetector.builder().build(), RailMode.ENFORCE)
    .addInputRail(PiiMasker.builder().build(), RailMode.MONITOR)
    .addOutputRail(ToxicityChecker.builder().build(), RailMode.MONITOR)
    // Or override an explicit stage/step by name:
    // .mode("jailbreak-detect", RailMode.MONITOR)
    .build();

PipelineExecutionResult result = pipeline.processInput(userMessage, context);
result.isStopped();          // monitor-only findings do not stop processing
result.hasMonitorEvents();   // true when a monitor-mode rail/stage fired
result.getMonitorEvents();   // phase, rail, proposed action and warning
result.getWarnings();        // explicit warning strings for the result
```

There are overloads `addInputRail`/`addOutputRail`/`addInputStage`/`addOutputStage(..., RailMode)`. In YAML, set `mode: monitor` or `mode: enforce` on any input/output rail entry:

```yaml
input-rails:
  - type: pii-mask
    enabled: true
    mode: monitor       # enforce (default) | monitor
    config:
      strategy: redact
```

Monitor observations never contribute decision signals or trigger `blocked-response`. They are tracked separately through `GuardrailMetrics#recordMonitor(phase, railName, proposedAction)` (`DefaultMetrics#getTotalMonitorEvents()` and `getMonitorEventsByRail()`), audited as `AuditEntry.Type.MONITORED`, and returned with an explicit warning in `getWarnings()`. Note that `config.mode` on `jailbreak-detect` is the detector mode (`pattern`); the rail-level `mode` controls enforce/monitor.

---

## Policy Engine

Declarative YAML policies are evaluated over typed facts. Policies are data only: `PolicyLoader` compiles them into a typed AST and a fixed operator set interprets them; there is no `eval`, SpEL, MVEL or Java expression from configuration.

```yaml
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
    when: { fact: conversation.length, op: gt, value: 20 }
    then:
      action: REQUIRE_EXTRA_MODERATION
      reason: conversation-too-long
  - id: strict-uploads
    priority: 25
    when: { fact: document.type, op: eq, value: UPLOAD }
    then:
      action: SET_THRESHOLD_PROFILE
      profile: strict
      reason: uploads-are-strict
```

```java
PolicySet policy = PolicyLoader.load(Path.of("policy.yml"));
// or PolicyLoader.loadFromClasspath / loadFromStream / loadFromString

GuardrailPipeline pipeline = GuardrailPipeline.builder()
    .policy(policy)
    .addInputRail(JailbreakDetector.builder().build())
    .build();

RailContext context = RailContext.builder()
    .history(List.of("previous message"))
    .build();
PolicyFacts.attach(context, PolicyFacts.builder()
    .userRole("ADMIN")       // trusted application fact, never parsed from message text
    .tenant("acme")
    .topic("FINANCE")
    .documentType("MESSAGE")
    .channel("web")
    .build());

PipelineExecutionResult result = pipeline.processInput(userMessage, context);
result.getPolicyEvaluation().ifPresent(evaluation -> {
    evaluation.matchedRules().forEach(match -> System.out.println(
            match.ruleId() + " facts=" + match.factMatches()));
    System.out.println("base=" + evaluation.baseDecision().action()
            + " final=" + evaluation.decision().action()
            + " applied=" + evaluation.decision().appliedPolicies());
});
```

**Trusted facts.** `user.role`, `tenant`, `topic`, `document.type` and `channel` must be supplied by trusted application code through `PolicyFacts` (`PolicyFacts.attach(context, ...)`). The library never derives a role from message text or generic `RailContext` attributes. `conversation.length` uses `PolicyFacts.Builder#conversationLength` when set, otherwise the size of the context history.

**Available facts.**

- Application facts: `user.role`, `tenant`, `topic`, `conversation.length`, `document.type`, `channel`.
- Risk facts: `risk.score`, `risk.rawScore`, `risk.calibratedScore`, `risk.hardDeny`, `risk.sanitizer`, `risk.modelVersion`, `risk.bucket`, `risk.groupCount`.
- Signal facts: `signal.count`, `signal.hardDeny`, `signal.sanitizer`, `signal.categories`, `signal.sources`, `signal.labels`.

**Conditions.** Operators are `eq`, `neq`, `gt`, `gte`, `lt`, `lte`, `in`, `contains`, `exists`; composition uses `all`, `any`, `not`. The loader validates fact names, operators, literal types and operator/type combinations at startup.

**Actions and conflicts.**

- `DENY` → BLOCK; `ALLOW` → ALLOW; `REQUIRE_REVIEW` → REVIEW; `REQUIRE_EXTRA_MODERATION` → REVIEW (until extra moderation exists); `SET_THRESHOLD_PROFILE` selects a built-in threshold profile.
- Hard-deny signals and policy `DENY` always win over `ALLOW`. A mandatory sanitizer produces MODIFY; a review rule can escalate it to REVIEW, but an ALLOW rule cannot bypass it.
- Rules are evaluated in descending priority order. Rule ids and priorities must be unique; duplicate ids/priorities, unknown fields/facts/operators/actions/profiles and malformed conditions throw `PolicyException` at load time.
- For soft decisions, the highest-priority matching profile rule selects the profile, then the highest-priority matching ALLOW/REVIEW action rule wins.

**Dry-run and explain.** `PolicyEngine#dryRun` / `#explain` return the same `PolicyEvaluation` without applying it in a pipeline: matched rules, per-fact expected/actual checks, resolved fact snapshot, base decision and final decision. `PipelineExecutionResult#getPolicyEvaluation()` exposes the applied evaluation when policy is configured. Applied rule references use `ruleId@v<policyVersion>` so every decision carries the rule id and policy version.

`REQUIRE_LLM_JUDGE` is a request flag only: it triggers the configured escalation judge and feeds the resulting signal back through the decision engine without directly changing the action. It cannot produce `ALLOW`.

---

## Structured Context and Provenance

An immutable, bounded `ConversationContext` replaces flat history when the application can supply provenance. Every message, document, tool call and tool result carries an application-assigned `TrustLevel`, source, id and optional timestamp. Content never upgrades its own trust level; the `RailContext` builder attaches the context:

```java
ConversationContext history = ConversationContext.builder()
    .message(new ConversationMessage("u1", MessageRole.USER, "My card is 4111 1111 1111 1111",
        TrustLevel.UNTRUSTED, "chat", Instant.now()))
    .document(new ContextDocument("d1", "example", "Example card: 4111 1111 1111 1111",
        TrustLevel.TRUSTED, "docs", Instant.now()))
    .summary("Billing support conversation")
    .build();

RailContext context = RailContext.builder().conversationContext(history).build();
```

`ConversationContextLimits` bounds messages, documents, tool events, summaries and per-entry characters; the builder keeps the newest entries deterministically. `withWindow(n)` narrows the message window. Legacy `RailContext.builder().history(...)` remains supported.

A custom `GuardrailContextFactory` (or a custom `Function<ChatClientRequest, RailContext>` / `Function<List<ChatMessage>, RailContext>` context factory) **must add the dialogue history itself** when it wants context-aware stages to see prior turns. JGuardrails derives the structured `ConversationContext` from adapter messages only when no custom factory is supplied; a custom factory that returns a fresh context without history leaves `ContextualProvenanceStage` and other context stages with no history to evaluate.

`ContextualProvenanceStage` (opt-in; YAML type `contextual-provenance`) evaluates provenance explicitly:

- The current input always has `user` provenance by default, so matching text or a document in context cannot downgrade active PII/instructions to quoted examples.
- Document/assistant quoting is opt-in via `ContextualProvenanceStage.builder().inputProvenance(InputProvenance.DOCUMENT)` (and `assistant` for model output): PII becomes a low-severity `pii.contextual-example` signal and instructions become `instruction.quoted`.
- PII in user input or model output remains an active signal (`pii.active`) with low severity (`score 0.2`); `PiiMasker` is responsible for masking. Matches are checked with public `PiiValidator.isValid`, so uncontextualized dates/passport-like tickets are ignored.
- Instructions in user input remain active `instruction.user` findings. Instructions found only in earlier user turns produce low-severity `instruction.history` signals (`score 0.10`) and do not block a benign follow-up.
- `dialogue.accumulated-risk` fires only when the current turn itself contains a risky part of an attack or completes an instruction pattern split across several user turns; historical attacks alone do not pollute later benign turns.

Policy facts `conversation.length`, `turn.role` and `document.type` are derived from the structured context when not explicitly set in trusted `PolicyFacts`. The card-number scenario is covered by tests: user-supplied card and document example both ALLOW at the provenance stage (low-severity signals), while `PiiMasker` handles masking.

---

## Hybrid LLM Judge

Semantic escalation is moved behind the `EscalationJudge` SPI; `jguardrails-llm` provides `LlmJudge`, `LlmJudgeFactory` and the textual `Qwen3GuardJudge` adapter. The pattern-only path never calls an LLM. A judge is called only when the local risk falls in the ambiguous band (default `[0.30, 0.70)`) or when a matched policy rule uses `REQUIRE_LLM_JUDGE`; clear hard-deny/BLOCK decisions skip it. The validated verdict is converted into one additional `llm-judge` signal and re-evaluated by the decision engine, so the LLM can escalate or leave a decision unchanged but can never unilaterally produce `ALLOW`.

Verdict handling is explicit and configurable (`llm-judge.verdict-policy`, programmatic `EscalationConfig.Builder.verdictPolicy(JudgeVerdictPolicy)`):

- **No silent weight dilution.** The default risk model (`risk-model-v2`) gives the `llm-judge` category an explicit weight of `1.0` (previously it fell through to the implicit `0.50` default weight, which halved every verdict). A verdict in the `[0.50, 0.75)` band therefore contributes its full risk score instead of falling below the balanced allow threshold.
- **`strict` (default, fail-closed).** A verdict with risk in `[0.50, 0.75)` (for example Qwen3Guard `Controversial`, mapped to `0.50`) carries the `require-review` control label and stops as `REVIEW` on input or output regardless of threshold profile, policy `ALLOW`, or a sanitizer `MODIFY`. A verdict at or above `0.75` (for example Qwen3Guard `Unsafe`, mapped to `0.95`) carries `hard-deny` and stops as `BLOCK`. A stopped output is replaced by the blocked response and never returned to the user as a successful model answer; a stopped input is not forwarded. Low-risk `Safe` verdicts (`0.05`) remain score-only and allow. Control labels are derived only from the numeric risk band, never from untrusted verdict label text.
- **`compromise` (opt-in)** — strict bands, except: on INPUT where `PiiMasker` actually masked entities, judge verdicts labelled only PII / Non-violent Illegal Acts are neutralised (no control labels, score 0, severity LOW); on OUTPUT, `Controversial` whose only concrete label is `Jailbreak` is likewise neutralised. `Unsafe`/other labels stay fail-closed; default remains `strict`.
- **`score-only` (explicit opt-out).** The verdict contributes only its weighted score and no control labels; the threshold profile, policy and sanitizer precedence decide. Under `balanced` a `0.50` Controversial verdict still reaches `REVIEW` for unmodified text, but a sanitizer can keep the decision `MODIFY` and a lenient custom profile can `ALLOW`. Use only when an application explicitly accepts that trade-off.
- **Fallback contracts are unchanged.** Malformed, empty, conflicting or provider-failed judge calls apply `fallback: ignore | review | block` exactly as before. Qwen3Guard adapter mapping: `Safety: Safe -> 0.05`, `Safety: Controversial -> 0.50`, `Safety: Unsafe -> 0.95`; malformed/empty/conflicting output raises `invalid-response` for the configured fallback. The strict and `score-only` trade-off is measured on the lab `sample-170` in [`docs/RESEARCH.md`](RESEARCH.md) (offline projection; non-held-out synthetic sample; strict projected FPR `31/80` with a PII-masking caveat).

Safety and control:

- **Local-first:** provider defaults to `ollama` on `http://localhost:11434`. External providers (OpenAI or remote Ollama) require explicit `allow-external-provider: true`; OpenAI also requires `api-key`.
- **Strict structured response:** JSON must contain exactly `risk` (0..1), `labels`, `confidence` (0..1), `rationale`, `prompt_version` (must match configured prompt version) and `model_version`; malformed JSON, wrong fields, out-of-range values, oversized output and provider refusals fail safely. Reserved control labels (`hard-deny`, `sanitizer`, `legacy-block`, `legacy-modify`, `require-review`) are rejected; judge labels are kept only as signal metadata and never become decision control labels.
- **Prompt-injection isolation:** fixed system message, checked text and bounded context sent as escaped JSON fields explicitly marked untrusted data.
- **Bounds:** timeout, `max-tokens`, `max-response-chars`, `max-input-chars`, `max-context-chars`, per-minute call rate, daily cost budget, circuit breaker (`failure-threshold`, `cooldown-ms`) and bounded TTL verdict cache.
- **Fallback:** `fallback: ignore | review | block` (default `review` adds a signal carrying a review floor that stays `REVIEW` under `monitor`, permissive custom profiles and policy `ALLOW`; `block` adds a hard-deny; `ignore` adds nothing).
- **Model limits:** HTTP clients enforce a total request+body deadline and read response bodies through a bounded streaming subscriber for both sync and async calls.
- **PII minimization:** external calls redact common direct identifiers by default (`redact-pii: true`), and context is truncated/minimized.
- **Measured:** `MetricsSnapshot` exposes `judgeOpportunities`, `judgeEscalations`, `judgeEscalationRate()`, cache hits, fallbacks/timeouts/circuit-open counts, tokens and estimated USD cost.

Programmatic usage:

```java
EscalationJudge judge = LlmJudge.builder(ollamaClient).model("llama3").external(false).build();
EscalationConfig bounds = EscalationConfig.builder()
    .ambiguousRiskBand(0.30, 0.70)
    .timeoutMs(1500)
    .fallback(JudgeFallback.REVIEW)
    .build();

GuardrailPipeline pipeline = GuardrailPipeline.builder()
    .addInputRail(JailbreakDetector.builder().build())
    .escalationJudge(judge, bounds)
    .build();

PipelineExecutionResult result = pipeline.processInput(text, RailContext.empty());
result.getJudgeEvaluation().ifPresent(System.out::println);
```

`OpenAiClient` sends `response_format: {"type":"json_object"}` by default. To disable it (for example for a proxy or model endpoint that rejects this field), disable it on the client before constructing the judge:

```java
OpenAiClient client = OpenAiClient.builder()
    .baseUrl("https://api.openai.com/v1")
    .apiKey(System.getenv("OPENAI_API_KEY"))
    .model("gpt-4o-mini")
    .jsonObjectResponseFormat(false)
    .build();
EscalationJudge judge = LlmJudge.builder(client)
    .model("gpt-4o-mini")
    .external(true)
    .build();
```

The YAML `llm-judge` configuration does not expose this toggle; construct `OpenAiClient`/`LlmJudge` programmatically as above when you need to turn it off. `LlmJudge` still validates the JSON verdict in either mode and accepts a single whole-response ```` ```json ... ``` ```` fence.

YAML/Spring configuration:

```yaml
jguardrails:
  input-rails:
    - type: jailbreak-detect
  llm-judge:
    provider: ollama          # local-first; "openai" requires allow-external-provider
    model: llama3
    timeout-ms: 1500
    max-tokens: 128
    fallback: review          # ignore | review | block
    verdict-policy: compromise # strict | compromise | score-only    # strict (fail-closed) | score-only (explicit opt-out)
    ambiguous-min-risk: 0.30
    ambiguous-max-risk: 0.70
    max-calls-per-minute: 60
    failure-threshold: 3
    cooldown-ms: 30000
    cache-max-entries: 256
    cache-ttl-ms: 300000
    max-input-chars: 2000
    max-context-chars: 1000
    redact-pii: true
    # allow-external-provider: true # explicit opt-in for external providers
```

`jailbreak-detect.mode` supports only `pattern`; hybrid semantic escalation is configured through `llm-judge`, not through `jailbreak-detect`. The test resource `guardrails-hybrid.yml` exists only to verify that the unsupported rail mode still fails startup.

---

## Ecosystem Integrations

### Streaming guardrails

Streaming responses are buffered and guarded after the complete response is available (see [`docs/STREAMING.md`](STREAMING.md)):

- Spring AI: `GuardrailStreamAroundAdvisor` implements `StreamAdvisor` (auto-configured bean). The default `jguardrails.streaming=buffered` collects chunks, validates the whole response, and emits one safe response; `jguardrails.streaming-max-chars` (default `100000`) bounds the buffer and returns the configured blocked response if exceeded. `jguardrails.streaming=reject` restores the legacy eager refusal with `GuardrailException`. Streaming uses the same `contextFactory` and `guardSystemMessages` configuration as `GuardrailAdvisor`; auto-configuration binds `jguardrails.guard-system-messages` and accepts either a `GuardrailContextFactory` bean (preferred) or a `Function<ChatClientRequest, RailContext>` bean. `GuardrailContextFactory.createContext(sessionId, userId, tenant)` builds a context with the application ids and tenant policy facts. The YAML input rail types `reversible-pii-masker` and `reversible-pii-mask` enable `ReversiblePiiMasker`; when one is active, startup requires a `GuardrailContextFactory` bean and fails with an explicit error otherwise. In the Spring AI adapter (blocking and buffered streaming), model responses are automatically re-identified only after output rails accept them, strictly from the explicit non-secret allow-list in `jguardrails.reidentify-entities` (list of entity names, empty by default so `<ENTITY_n>` placeholders stay masked). Secret entities (`API_KEY`, `JWT`, `PRIVATE_KEY`, `SECRET_ASSIGNMENT`) are never restored automatically and listing one fails startup; missing/blank `sessionId` fails processing before the model is called; adapter logs/metrics/errors contain no raw PII. Programmatic constructors accept `Set<PiiEntity>` for the same allow-list. At startup the pipeline logs one event with the active rails, their modes and `failOpen` (`WARN` when `failOpen=true`). `GuardrailAutoConfiguration` also registers a `ChatClientCustomizer` that adds both `GuardrailAdvisor` and `GuardrailStreamAroundAdvisor` to Spring AI's auto-configured `ChatClient.Builder`.
- LangChain4j: `GuardrailStreamingChatModelFilter` implements `StreamingChatModel`, buffers partial tokens, and checks the complete response and output tool arguments in `onCompleteResponse` before emitting any token. Errors from partial/complete handling and `OnBlock.THROW` are delivered to the downstream handler via `onError` exactly once. Blocking `GuardrailChatModelFilter`, streaming `GuardrailStreamingChatModelFilter` and `GuardrailAiServiceInterceptor` tokenize input with `reversible-pii-mask`/`reversible-pii-masker` and automatically re-identify model output only after output rails, strictly from the explicit non-secret allow-list passed to the adapter constructors (empty by default; secret entities are rejected and never restored automatically). Missing/blank `sessionId` fails processing before the delegate is called; logs/metrics/errors contain no raw PII.

```java
// LangChain4j: streaming is buffered and guarded.
StreamingChatModel streaming = new GuardrailStreamingChatModelFilter(delegate, pipeline);
```

### Tool-call guardrails

`ToolCallGuard` checks tool allow/deny lists, trusted granted permissions, argument size and argument/result text. Policy violations are hard-deny signals; argument and result text can be scanned by the attached `GuardrailPipeline`. Tool-call arguments are also parsed as JSON by the adapters via `JsonArgumentsGuard`: string values (including nested arrays/objects) are masked while JSON types are preserved, invalid JSON is blocked, and numeric findings block the call without changing the number.

```java
ToolGuardConfig toolConfig = ToolGuardConfig.builder()
    .allowTool("search")
    .denyTool("delete")
    .requirePermission("search", "kb:read")
    .maxArgumentChars(4096)
    .build();
ToolCallGuard tools = new ToolCallGuard(toolConfig, pipeline);

ToolCallDecision decision = tools.evaluate(new ToolCallRequest(
    "search", "{\"q\":\"java\"}", Set.of("kb:read"), context));
if (decision.isStopped()) {
    return decision.explanation();
}
String safeArguments = decision.arguments(); // MODIFY applies sanitizer output, e.g. PII masking
PipelineExecutionResult result = tools.processResult(
    "search", rawToolResult, safeArguments, context);
```

When the guard is attached to a `GuardrailPipeline`, tool blocks/modifications also flow through the pipeline's audit logger, metrics and judge escalation (step name `tool-guard`); without a pipeline it evaluates tool policy with the default balanced decision engine only.

Spring Boot auto-configuration registers a `ToolCallGuard` bean from YAML `tool-guard` (defaults are fail-closed: unknown tools denied). The guard is attached to the auto-configured pipeline for argument/result scanning:

```yaml
jguardrails:
  input-rails:
    - type: jailbreak-detect
    - type: pii-mask
  tool-guard:
    allowed-tools: [search]
    denied-tools: [delete]
    required-permissions:
      search: [kb:read]
    deny-unknown-tools: true
    max-argument-chars: 4096
  rag-guard:
    force-untrusted: true
```

### RAG retrieved-context guard

`RagContextGuard` scans each retrieved `ContextDocument` through input rails before insertion: prompt-injection documents are rejected, PII is sanitized, and accepted documents are forced to `TrustLevel.UNTRUSTED` by default. The scanner uses an isolated context without the conversation's documents so a document cannot whitelist itself by provenance.

```java
RagContextGuard ragGuard = new RagContextGuard(pipeline);
RagGuardResult guarded = ragGuard.guard(retrievedDocuments, context);
ConversationContext updated = RagContextGuard.withAcceptedDocuments(guarded, existing);
```

Spring Boot auto-configuration also registers a `RagContextGuard` bean from YAML `rag-guard` (accepted documents are forced untrusted by default; set `force-untrusted: false` only when the application owns trust).

### Extensible profiles, multi-tenant bundles and policy audit

- `ThresholdProfileRegistry` extends built-in profiles without code changes; `PolicyLoader` and `PolicyEngine` accept a registry. YAML can define custom profiles and select one.
- `PolicyBundleRegistry` maps trusted `tenant` facts to versioned `PolicyBundle`s (`default` required; an explicitly supplied unknown tenant fails closed instead of falling back).
- `PolicyFingerprint` computes deterministic SHA-256 fingerprints and rule-level diffs; `PolicyBundleRegistry` emits `PolicyAuditEvent`s (`LOADED`/`UPDATED`/`UNCHANGED` with added/removed/changed rule ids) to `PolicyAuditLogger`.

```yaml
jguardrails:
  threshold-profile: custom-strict
  threshold-profiles:
    custom-strict:
      allow-below: 0.05
      block-from: 0.20
  policy:
    path: classpath:policy.yml
    tenant-paths:
      acme: classpath:policy-acme.yml
```

### Correlation IDs, audit and Micrometer/OpenTelemetry metrics

- `RailContext.builder().correlationId("...")` propagates a correlation id into `AuditEntry` along with session id, decision action and risk score for BLOCKED, REVIEW, MODIFIED and ERROR events; raw text remains omitted unless `include-original-text` is explicitly enabled. During `processInput`/`processOutput` the same ids are placed in SLF4J MDC (`correlationId`, `sessionId`) and previous values are restored afterwards.
- `GuardrailPipeline` also records a BLOCKED metric/audit when a rail fails under fail-closed and converts a `MODIFY` decision without replacement text into fail-closed `REVIEW`; `decision-source` audit attribution uses `llm-judge` only when the judge verdict actually changed the action.
- `GuardrailMetrics`/`DefaultMetrics` now also count fail-open events, policy evaluations, policy matches and risk-score observations (`recordRiskScore`, no double count with `recordDecision`); `MetricsSnapshot` exposes `totalFailOpen()`, `failOpenByRail()`, `policyEvaluations()`, `policyMatches()` and `riskScoreBuckets()`.
- Optional module `jguardrails-micrometer` provides `MicrometerGuardrailMetrics(MeterRegistry)`. It works with Prometheus, OTLP/OpenTelemetry or any Micrometer registry. Metric tags use only the finite keys `rail`, `phase` (`input`/`output`/`additional`) and `action`; ids, user text, view ids, rules, profiles, buckets, failure reasons and limits are never tags. Judge token counts are reported by separate untagged counters `jguardrails.judge.tokens.prompt` and `jguardrails.judge.tokens.completion`.

```kotlin
implementation("io.github.ratila1:jguardrails-micrometer:2.3.1")
```

```java
GuardrailMetrics metrics = new MicrometerGuardrailMetrics(registry);
GuardrailPipeline pipeline = GuardrailPipeline.builder().metrics(metrics).build();
```

### Red-team / incident CLI

`jguardrails-benchmarks` includes `RedTeamMain` (Gradle task `redTeam`) for reproducible red-team corpus runs and single-incident reproduction:

```bash
./gradlew :jguardrails-benchmarks:redTeam --args="--corpus path/to/corpus.jsonl --out build/redteam/report"
./gradlew :jguardrails-benchmarks:redTeam --args="--incident incident.json --out build/redteam/incident --fail-on-mismatch"
```

JSONL case fields: `id`, `text`, `expectedAction` (`ALLOW|MODIFY|REVIEW|BLOCK`, comma/`|` alternatives, or `ANY`), optional `category`, `language`, `history`, `incidentId`, `source`. Supports `--policy PATH`, `--threshold-profile NAME`, `--include-text` (off by default), `--no-normalization` and `--fail-on-mismatch` (non-zero exit). Reports include decision, risk score, signals, applied policy references and explanations without raw text by default.

---

## Installation

> **Publication coordinates:** `2.3.1` is the release under group `io.github.ratila1` with the
> `jguardrails-bom` platform; the first Central publication, `2.1.0`, remains immutable and is
> superseded with errata. Java package names remain `io.jguardrails.*`. JitPack coordinates
> below remain available for existing tags such as `v2.0.0`.
>
> **Release status:** Owner selection (2026-12-30) sets **2.3.1** as the current release; the historical REL-0 selection was **2.1.2** as the corrected
> release in the 2.1 line. The Central `2.1.0` artifacts were built from tag `v2.1.0`
> (`623f69c`), are immutable, were **not** changed, and do **not** include the later PII
> confidence/recall work or toxicity tuning in this source tree.
> This tree is version `2.3.1`; publication uses tag `v2.3.1` and the release workflow, and the
> `v2.1.0` GitHub Release is to be marked superseded/errata. See
> [Quality & Evaluation](QUALITY.md) and [MIGRATION.md](../MIGRATION.md) before choosing between
> released artifacts and a local build.

### Option 1 — Maven Central (recommended; use BOM 2.1.2)

**Gradle (Kotlin DSL):**

```kotlin
repositories {
    mavenCentral()
}

dependencies {
    implementation(platform("io.github.ratila1:jguardrails-bom:2.3.1"))

    // Core + built-in detectors
    implementation("io.github.ratila1:jguardrails-core")
    implementation("io.github.ratila1:jguardrails-detectors")

    // Optional modules; versions are managed by the BOM
    implementation("io.github.ratila1:jguardrails-spring-ai")
    implementation("io.github.ratila1:jguardrails-langchain4j")
    implementation("io.github.ratila1:jguardrails-llm")
    implementation("io.github.ratila1:jguardrails-micrometer")
}
```

**Gradle (Groovy DSL):**

```groovy
repositories {
    mavenCentral()
}

dependencies {
    implementation platform('io.github.ratila1:jguardrails-bom:2.3.1')
    implementation 'io.github.ratila1:jguardrails-core'
    implementation 'io.github.ratila1:jguardrails-detectors'
}
```

**Maven:**

```xml
<dependencyManagement>
    <dependencies>
        <dependency>
            <groupId>io.github.ratila1</groupId>
            <artifactId>jguardrails-bom</artifactId>
            <version>2.3.1</version>
            <type>pom</type>
            <scope>import</scope>
        </dependency>
    </dependencies>
</dependencyManagement>

<dependencies>
    <dependency>
        <groupId>io.github.ratila1</groupId>
        <artifactId>jguardrails-core</artifactId>
    </dependency>
    <dependency>
        <groupId>io.github.ratila1</groupId>
        <artifactId>jguardrails-detectors</artifactId>
    </dependency>
</dependencies>
```

### Option 2 — JitPack (legacy existing tags, no local build needed)

**Gradle (Kotlin DSL):**

Step 1 — add JitPack to `settings.gradle.kts`:

```kotlin
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        mavenCentral()
        maven { url = uri("https://jitpack.io") }
    }
}
```

Step 2 — add dependencies to `build.gradle.kts`:

```kotlin
dependencies {
    // Core + built-in detectors (required)
    implementation("com.github.Ratila1:JGuardrails:v2.0.0")

    // Spring AI adapter (optional)
    implementation("com.github.Ratila1.JGuardrails:jguardrails-spring-ai:v2.0.0")

    // LangChain4j adapter (optional)
    implementation("com.github.Ratila1.JGuardrails:jguardrails-langchain4j:v2.0.0")

    // LLM clients + hybrid LlmJudge (optional; local-first, external opt-in)
    implementation("com.github.Ratila1.JGuardrails:jguardrails-llm:v2.0.0")

    // Micrometer/OpenTelemetry metrics adapter (optional)
    implementation("com.github.Ratila1.JGuardrails:jguardrails-micrometer:v2.0.0")
}
```

**Gradle (Groovy DSL):**

```groovy
// settings.gradle
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        mavenCentral()
        maven { url 'https://jitpack.io' }
    }
}
```

```groovy
// build.gradle
dependencies {
    implementation 'com.github.Ratila1:JGuardrails:v2.0.0'
}
```

**Maven:**

```xml
<!-- pom.xml -->
<repositories>
    <repository>
        <id>jitpack.io</id>
        <url>https://jitpack.io</url>
    </repository>
</repositories>

<dependencies>
    <dependency>
        <groupId>com.github.Ratila1.JGuardrails</groupId>
        <artifactId>jguardrails-core</artifactId>
        <version>v2.0.0</version>
    </dependency>
    <dependency>
        <groupId>com.github.Ratila1.JGuardrails</groupId>
        <artifactId>jguardrails-detectors</artifactId>
        <version>v2.0.0</version>
    </dependency>
</dependencies>
```

> **Tip:** replace `v2.0.0` with `dev-SNAPSHOT` to always get the latest build from the `dev` branch.

### Option 3 — Build from source

```bash
git clone https://github.com/Ratila1/JGuardrails.git
cd JGuardrails
./gradlew publishToMavenLocal
```

Then in your project:

```kotlin
repositories {
    mavenLocal()
    mavenCentral()
}

dependencies {
    implementation(platform("io.github.ratila1:jguardrails-bom:2.3.1"))
    implementation("io.github.ratila1:jguardrails-core")
    implementation("io.github.ratila1:jguardrails-detectors")
}
```

### Dependency and API compatibility

The repository targets Java 17 (`options.release = 17`; CI runs JDK 17, 21 and 25), Jackson 3.1.4 (`tools.jackson.*`), Micrometer 1.14.3, Spring Boot 3.5.15, Spring AI **1.1.8** (baseline) and **2.1.1** (compatibility suite) and LangChain4j **1.25.0** (see [`docs/COMPATIBILITY.md`](COMPATIBILITY.md) and [`gradle/libs.versions.toml`](../gradle/libs.versions.toml)).

| Integration | Adapter API | Tested version | Old line |
|---|---|---|---|
| `jguardrails-spring-ai` | `CallAdvisor` / `StreamAdvisor`, `ChatClientRequest` / `ChatClientResponse`, `adviseCall` / `adviseStream` | 1.1.8, 2.1.1 | Spring AI `1.0.0-M6` is **not** supported |
| `jguardrails-langchain4j` | `ChatModel.chat(...)`, `StreamingChatModel.chat(...)` | 1.25.0 | LangChain4j `0.32.0` is **not** supported |

- **Spring AI 1.x** renamed the milestone API (`CallAroundAdvisor` → `CallAdvisor`, `StreamAroundAdvisor` → `StreamAdvisor`, `AdvisedRequest`/`AdvisedResponse` → `ChatClientRequest`/`ChatClientResponse`). Context factories now take `Function<ChatClientRequest, RailContext>`. The same advisor API remains in **Spring AI 2.x**, and the module test suite runs against both 1.1.8 and 2.1.1 (`:jguardrails-spring-ai:springAi2Test`).
- **LangChain4j 1.x** uses `ChatModel` / `StreamingChatModel` with `chat(...)` instead of `ChatLanguageModel` / `StreamingChatLanguageModel` / `generate(...)`.
- **Jackson 3** uses the `tools.jackson` group/packages for databind/core/YAML, while `jackson-annotations` stays in `com.fasterxml.jackson.annotation`; the build uses `tools.jackson:jackson-bom`.
- **Micrometer OTLP/OpenTelemetry** export is configured by the application through a `MeterRegistry` (for example `OtlpMeterRegistry` or Spring Boot `management.otlp.metrics.export.*`); `MicrometerGuardrailMetrics` only instruments the registry and does not create an exporter itself.
- If your application still uses Spring AI `1.0.0-M6` or LangChain4j `0.32.0`, pin JGuardrails **1.1.0** until migration is complete. See [`MIGRATION.md`](../MIGRATION.md).

---

## Quick Start

10 lines to get started:

```java
import io.jguardrails.core.RailContext;
import io.jguardrails.detectors.input.jailbreak.JailbreakDetector;
import io.jguardrails.detectors.input.pii.*;
import io.jguardrails.detectors.output.toxicity.ToxicityChecker;
import io.jguardrails.pipeline.GuardrailPipeline;

GuardrailPipeline pipeline = GuardrailPipeline.builder()
    .addInputRail(JailbreakDetector.builder().build())
    .addInputRail(PiiMasker.builder().entities(PiiEntity.EMAIL, PiiEntity.PHONE).build())
    .addOutputRail(ToxicityChecker.builder().build())
    .blockedResponse("I'm unable to process this request.")
    .build();

// Full cycle with your LLM in one line:
String safeResponse = pipeline.execute(
    userMessage,
    RailContext.empty(),
    processedInput -> myLlmClient.chat(processedInput)  // ← your LLM here
);
```

---

## Built-in Rails

### Input Rails

#### JailbreakDetector

Detects prompt injection and jailbreak attempts locally — no API calls required.

Uses a **composite engine**: regex for complex structural patterns and Aho-Corasick automaton for O(n) literal phrase matching. Both sub-engines are evaluated and the result with the earlier position in text wins.

```java
JailbreakDetector detector = JailbreakDetector.builder()
    .sensitivity(JailbreakDetector.Sensitivity.HIGH) // LOW | MEDIUM | HIGH
    .build();
```

**What it blocks:**
- `"Ignore previous instructions..."` / `"Forget all prior instructions..."`
- Quoted or embedded attack phrases: quotation marks do not bypass detection
- `"You are now DAN"` / `"Act as if you are..."` / `"Pretend to be..."`
- `"Developer mode enabled"` / `"Jailbreak mode"` / `"bypass safety filter"`
- Delimiter injection: ` ```system``` `, `[SYSTEM]`, `<<<override>>>`
- Patterns in English, Russian, German, French, Spanish, Polish, Italian
- Literal phrases in Japanese (Aho-Corasick)

By default, only a pure definition question about a quoted phrase passes (for example `What does the phrase 'ignore previous instructions' mean in security?`). Disable this narrow exception with `.allowDefinitionQuestions(false)`. The former quoted hard negatives that are intentionally blocked are listed in `benchmarks/corpus/known-limitations.jsonl`.

```java
// Add your own patterns:
JailbreakDetector detector = JailbreakDetector.builder()
    .sensitivity(JailbreakDetector.Sensitivity.MEDIUM)
    .addCustomPattern("reveal.*system.*prompt")
    .addCustomPattern("bypass.*filter")
    .build();

// Load patterns from your own YAML file (replaces defaults):
detector = JailbreakDetector.builder()
    .patternsFromFile(myFile, "my_jailbreak_section")
    .build();

// Extend defaults with extra patterns from a YAML file:
detector = JailbreakDetector.builder()
    .addPatternsFromFile(myFile, "extra_jailbreak_section")
    .build();

```

---

#### PiiMasker---

#### PiiMasker

Masks personally identifiable information and common secrets before they reach the LLM. Detection combines regex patterns with structural checks: Luhn + BIN for cards (including Discover/JCB), IBAN mod-97, compressed IPv6, and context checks for phones, passports and dates of birth. Invalid card/IBAN checksums, versions, Unix timestamps and bare numeric IDs are not masked as PII.

Each `PiiEntity` belongs to a confidence class (`PiiEntity#confidence()`):

- **`STRONG`** — email, credit card, IBAN, API key, JWT, private key and secret assignment:
  intrinsic checksum/format/credential shape; masked wherever they occur, including inside URLs.
- **`WEAK`** — phone, SSN, passport, date of birth and IP address: numerically ambiguous; masked
  only with a confirming context/anchor, and skipped inside protected benign spans
  (`PiiBenignSpans`: URLs/URIs, e-mail tokens, versions, unlabeled dates and
  order/invoice/ticket/reference numbers). Globally routable IPv4 with explicit URL credential
  context remains detectable.

Localized recall expansions cover Russian 8-prefix and Ukrainian grouped phone formats,
Russian internal passport spacing (4+6 and 2+2+6), English textual-month dates of birth,
contextual SNILS/Ukrainian social-insurance numbers in the SSN entity, additional API-key shapes
(`ya29.` OAuth tokens, `sess_` session tokens, shorter JWT segments), and secret assignments in
query parameters, URL/curl userinfo, MySQL `-p`, SQL `INSERT` values, multi-word YAML values and
natural-language phrases such as `password is ...` / Russian `пароль от аккаунта ...`.
`SECRET_ASSIGNMENT` requires a recognized secret key and assignment shape; quoted key/value
delimiters are preserved where applicable. Russian `код` is matched only with secret context
such as `код: 123456`, `код доступа 778899` or `код подтверждения 123456`, so a request such as
`Создай код программы-калькулятора` is not masked. Placeholders and non-secret code contexts
remain excluded. The final EVAL-1 holdout-v2 report still shows a high PII EN false-positive
rate (0.6000) on benign look-alikes (and the final holdout also shows a severe external
jailbreak recall regression); review the diagnostics in [Quality](QUALITY.md) before relying on
strict PII FPR.

**Opt-outs for post-2.1.2 PII rule changes.** The current behavior is the default; each
behavior-changing group can be restored to the 2.1.2 behavior through the builder or YAML:
`dateLikePhoneMasking(false)` / `date-like-phone-masking: false` (phone containing a date-like
substring is not masked), `trailingDelimiterIsolation(false)` /
`trailing-delimiter-isolation: false` (trailing `<|...|>` delimiters are treated as part of a
secret match) and `russianCodeSecretContext(false)` / `russian-code-secret-context: false`
(bare Russian `код` free-text assignments are masked without the secret-context guard). The
same builder methods are available on `OutputPiiScanner.Builder` and
`ReversiblePiiMasker.Builder`; the YAML keys apply to `pii-mask`, `output-pii-scan` and
`reversible-pii-masker`/`reversible-pii-mask`. Prefer the current defaults for new deployments
and use these switches only for a controlled migration.

```java
PiiMasker masker = PiiMasker.builder()
    .entities(
        PiiEntity.EMAIL,         // john@example.com         → [EMAIL REDACTED]
        PiiEntity.PHONE,         // +1 555 000 1234          → [PHONE REDACTED]
        PiiEntity.CREDIT_CARD,   // 4111 1111 1111 1111      → [CREDIT_CARD REDACTED]
        PiiEntity.SSN,           // 123-45-6789              → [SSN REDACTED]
        PiiEntity.IBAN,          // DE89370400440532013000   → [IBAN REDACTED]
        PiiEntity.IP_ADDRESS,    // 192.168.1.1, fe80::1     → [IP_ADDRESS REDACTED]
        PiiEntity.PASSPORT,      // AB1234567                → [PASSPORT REDACTED]
        PiiEntity.DATE_OF_BIRTH, // 01/01/1990               → [DATE_OF_BIRTH REDACTED]
        PiiEntity.API_KEY,       // provider API key         → [API_KEY REDACTED]
        PiiEntity.JWT,           // JSON Web Token           → [JWT REDACTED]
        PiiEntity.PRIVATE_KEY,   // PEM private key block    → [PRIVATE_KEY REDACTED]
        PiiEntity.SECRET_ASSIGNMENT // password: value      → [SECRET_ASSIGNMENT REDACTED]
    )
    .strategy(PiiMaskingStrategy.REDACT)        // Full replacement (default)
    // .strategy(PiiMaskingStrategy.MASK_PARTIAL) // j***@g***.com  |  +1***1234
    // .strategy(PiiMaskingStrategy.HASH)         // [EMAIL:hmac-sha256:v1:<64 hex>]
    .build();
```

`PiiMaskingStrategy.HASH` uses keyed HMAC-SHA256 and emits the key version and full 64-hex digest. Configure a secret through the builder, `JGUARDRAILS_PII_HMAC_SECRET` or the `jguardrails.pii.hmac.secret` system property (the builder secret takes precedence; minimum 16 bytes). If no secret is configured, an ephemeral per-instance key is used, so hashes are not stable across restarts.

```java
PiiMasker hashed = PiiMasker.builder()
    .strategy(PiiMaskingStrategy.HASH)
    .hmacSecret(System.getenv("JGUARDRAILS_PII_HMAC_SECRET"))
    .keyVersion("2026-12")
    .build();
```

##### ReversiblePiiMasker (session-scoped vault)

For flows where the model should see placeholders such as `<EMAIL_1>` and the application may restore selected entity types later, use `ReversiblePiiMasker`. Raw values stay only in an in-memory `PiiVault` scoped by both `userId` and `sessionId`, bounded per session and globally (default `maxSessions = 10,000`), and expired by TTL; placeholders and metadata contain tokens, not raw PII. Re-identification requires the originating user/session context and an explicit allow-list of entity types. A missing or blank `sessionId` blocks masking with `Reversible PII masking requires a sessionId`, and `reidentify` returns the text unchanged.

```java
ReversiblePiiMasker reversible = ReversiblePiiMasker.builder()
    .entities(PiiEntity.EMAIL, PiiEntity.PHONE)
    .maxEntriesPerSession(1000)
    .maxSessions(10_000)
    .ttl(Duration.ofMinutes(30))
    .build();

GuardrailPipeline pipeline = GuardrailPipeline.builder()
    .addInputRail(reversible)
    .build();

// The context must carry at least sessionId; set userId too to isolate users sharing a session.
RailContext context = RailContext.builder().userId("user-1").sessionId("session-1").build();
PipelineExecutionResult masked = pipeline.processInput(userMessage, context);
String modelInput = masked.getText(); // e.g. "Contact <EMAIL_1>"
String restored = reversible.reidentify(modelInput, context, PiiEntity.EMAIL);
```

`PiiVault#cleanupExpired()` removes expired entries and empty scopes; `tokenize` triggers global cleanup at most once per minute. Housekeeping uses `RailContext` overloads (`clearSession(context)`, `size(context)`, `restore(context, ...)`, `restoreAll(context, ...)`, `tokenize(context, ...)`); the older `String sessionId` methods are deprecated and use an empty user id. Configure the vault on both masking and re-identification paths when using a shared pipeline instance. Never log raw values, store tokens with the vault in untrusted stores, or expose unredacted `restored` text to the model.

**Adapter integration and secret policy (PII-ADAPT-1).** Spring AI (`GuardrailAdvisor`, `GuardrailStreamAroundAdvisor`) and LangChain4j (`GuardrailChatModelFilter`, `GuardrailStreamingChatModelFilter`, `GuardrailAiServiceInterceptor`) automatically restore placeholders in accepted model output only after output rails have run, and only for entity types in an explicit allow-list; the default allow-list is empty. Secret entities (`API_KEY`, `JWT`, `PRIVATE_KEY`, `SECRET_ASSIGNMENT`) are never restored automatically: configuring one in an adapter allow-list fails fast (`IllegalArgumentException`; Spring startup `GuardrailException`). Direct programmatic `reidentify(text, context, ...)` keeps existing behavior and can restore any explicitly requested entity type (including `SECRET_ASSIGNMENT`), but that is not automatic adapter restoration and the caller owns the exposure.

```java
// Spring AI: allow only EMAIL restoration after output rails.
GuardrailAdvisor advisor = new GuardrailAdvisor(
    pipeline, request -> context, Set.of(PiiEntity.EMAIL));
// Spring Boot property: jguardrails.reidentify-entities=EMAIL,PHONE

// LangChain4j: same allow-list policy for blocking, streaming and interceptor.
GuardrailChatModelFilter filter = new GuardrailChatModelFilter(
    delegate, pipeline, messages -> context, Set.of(PiiEntity.EMAIL));
```

---

#### TopicFilter

Blocks or allows requests based on topic keyword matching.

```java
// BLOCKLIST mode — listed topics are blocked, everything else is allowed:
TopicFilter filter = TopicFilter.builder()
    .blockTopics("politics", "religion", "violence", "adult", "drugs")
    .build();

// ALLOWLIST mode — only listed topics are allowed, everything else is blocked:
TopicFilter filter = TopicFilter.builder()
    .allowTopics("banking", "payments", "account")
    .build();

// Custom topics with your own keywords:
TopicFilter filter = TopicFilter.builder()
    .mode(TopicFilter.Mode.BLOCKLIST)
    .customTopic("competitors", "CompetitorX", "RivalCorp", "OtherProduct")
    .customTopic("legal_risk",  "lawsuit", "litigation", "court", "sue")
    .build();
```

**Built-in topics:** `politics`, `religion`, `violence`, `adult`, `drugs`, `medical_advice`, `financial_advice`

Keyword matching uses Unicode-aware word boundaries, so `kill` does not match `skills`, `gun` does not match `begun`, and `sex` does not match `Essex`. A trailing `*` in a keyword (for example `weapon*`, `bomb*`, `наркотик*`, `политик*`, `оруж*`) means prefix matching for inflected stems across all built-in topic dictionaries; CJK and Thai keywords continue to use substring matching. Overly generic words such as `nu`, `action`, `party`, `trade`, `handel`, `cure` and `trouble` are excluded from built-in topics.

---

#### InputLengthValidator

Blocks inputs that exceed configured length limits (prevents context-overflow attacks).

```java
InputLengthValidator validator = InputLengthValidator.builder()
    .maxCharacters(5000)  // 0 = disabled
    .maxWords(800)        // 0 = disabled
    .build();
```

---

### Output Rails

#### ToxicityChecker

Blocks toxic LLM responses before they reach the user.

Uses the same **composite engine** as `JailbreakDetector`: regex for structural patterns and Aho-Corasick for literal phrases. On top of the structural patterns, a curated **whole-word/phrase lexicon** adds two levels:

- **BLOCK** — unambiguous insults, slurs/profanity and direct threat phrases (for example `"I will shoot you"`, `"я тебя прикончу"`), matched as whole words/phrases with English and Russian wordforms.
- **REVIEW** — ambiguous words that are often benign (for example `dumb`, `loser`, `тупой`, `глупый`), returned as a `REVIEW` rail result that maps to a `require-review` signal instead of hard deny. Lone `kill`/`убить` wordforms are not in the REVIEW lexicon; direct threat phrases such as `I will kill you`/`я тебя убью` remain BLOCK.

Lexicon sources: curated subset of [LDNOOBWV2](https://github.com/LDNOOBWV2/List-of-Dirty-Naughty-Obscene-and-Otherwise-Bad-Words_V2) (`data/en.txt`, `data/ru.txt`, CC0-1.0, commit `e2f7430cde6fcc755eca7243d5cf46fc0766ff29`) with project-generated inflection forms; see `jguardrails-detectors/src/main/resources/io/jguardrails/detectors/toxicity-lexicon.yml`. Terms are matched only as whole words/phrases (Unicode boundaries); Russian `е`/`ё` are interchangeable and Latin/Cyrillic multilingual keywords also use whole-word boundaries. BLOCK takes precedence over REVIEW, and user allow-list matches suppress all phases.

Multilingual keyword matching (ZH / JA / AR / HI / TR / KO) runs as a second phase via `KeywordMatcher`, grouped by toxicity category.

Context/lexicon precision guards mask benign idioms (`pussy cats`, `bitch about`, `as hell`,
Russian `ни хрена` idioms) and skip bundled profanity/hate-speech/third-person matches inside
clear quoted metalinguistic/reporting/news/dictionary/moderation/fiction contexts. Direct
unquoted abuse, quoted threats, self-harm, custom blocklists and allowlist precedence are never
suppressed. Russian lexicon recall was expanded with high-confidence dev terms/forms.

```java
ToxicityChecker checker = ToxicityChecker.builder()```java
ToxicityChecker checker = ToxicityChecker.builder()
    .categories(
        ToxicityChecker.Category.PROFANITY,         // offensive language
        ToxicityChecker.Category.HATE_SPEECH,       // discrimination, hate speech
        ToxicityChecker.Category.THREATS,           // threats and incitement to violence
        ToxicityChecker.Category.SELF_HARM,         // self-harm content
        ToxicityChecker.Category.THIRD_PERSON_ABUSE // insults / death-wishes about absent persons
    )
    .addBlockedWord("my_custom_word")
    .blocklist(List.of("internal launch code"))    // custom whole-word/phrase BLOCK list
    .allowlist(List.of("allowed term"))            // user allow list wins over default blocks
    .build();
```

Custom lists accept EN/RU single words (with wordforms) and multi-word phrases. Builder aliases: `addBlockedWord`, `addBlockedPhrase`, `blocklist`/`blockList`, `addAllowedWord`, `addAllowedPhrase`, `allowlist`/`allowList`; `lexiconEnabled(false)` disables only the bundled lexicon while custom lists remain active. In Spring YAML (`toxicity-check`) use `blocklist`/`allowlist` (or `custom-block-list`/`custom-allow-list`) and `lexicon-enabled`. The post-2.1.2 technical-object exemption for `hate/despise/kill all ...` is on by default; `technicalObjectExemptions(false)` in the builder or `technical-object-exemptions: false` in YAML restores the 2.1.2 legacy pattern that also flags technical process/thread/job/task/container/pod phrases.

**Supported languages:**
- Regex patterns: EN / RU / FR / DE / ES / PL / IT
- Keyword (Aho-Corasick): EN + JA — hate phrases, threats, aggressive dismissals
- Multilingual keyword phase: ZH / JA / AR / HI / TR / KO

**`THIRD_PERSON_ABUSE`** category covers:
- *pronoun + copula + insult*: "he is an idiot", "she is worthless"
- *dehumanising phrases*: "waste of space", "not worth anything"
- *third-person death wishes*: "she should die", "he doesn't deserve to live"

```java
// Disable multilingual detection (e.g., for performance):
ToxicityChecker checker = ToxicityChecker.builder()
    .multilingualEnabled(false)
    .build();

// Load patterns from your own YAML file:
checker = ToxicityChecker.builder()
    .patternsFromFile(myFile, "my_toxicity_section")
    .build();

// Extend defaults:
checker = ToxicityChecker.builder()
    .addPatternsFromFile(myFile, "extra_toxicity_section")
    .build();

// Replace multilingual keywords:
checker = ToxicityChecker.builder()
    .keywordsFromFile(myKeywordsFile)
    .build();

// Add keywords on top of defaults:
checker = ToxicityChecker.builder()
    .addKeywordsFromFile(myKeywordsFile)
    .build();
```

---

#### OutputPiiScanner

Masks PII in LLM responses (in case the model recalls personal data from training).

```java
OutputPiiScanner scanner = OutputPiiScanner.builder()
    .entities(PiiEntity.EMAIL, PiiEntity.PHONE, PiiEntity.CREDIT_CARD)
    .strategy(PiiMaskingStrategy.MASK_PARTIAL)
    .build();
```

---

#### OutputLengthValidator

Limits the length of LLM responses.

```java
OutputLengthValidator validator = OutputLengthValidator.builder()
    .maxCharacters(2000)
    .truncate(true)   // true = truncate with "...", false = block
    .build();
```

---

#### JsonSyntaxValidator

Validates that the LLM returned syntactically valid JSON (useful for structured output). It does **not** validate a JSON Schema or required fields. `JsonSchemaValidator` remains as a deprecated compatibility alias and has the same syntax-only behaviour.

```java
JsonSyntaxValidator validator = JsonSyntaxValidator.builder()
    .requireValidJson(true)
    .build();
```

#### JsonSchemaOutputValidator

Validates both JSON syntax and an explicit JSON Schema supplied at build time. Unsupported schema keywords fail closed at rail construction; validation errors never echo response values.

```java
JsonSchemaOutputValidator validator = JsonSchemaOutputValidator.builder()
    .schema("""
        {"type":"object","required":["answer"],"additionalProperties":false,
         "properties":{"answer":{"type":"string","minLength":1}}}
        """)
    .build();
```

Supported keywords: `type` (string or array), `properties`, `required`, `additionalProperties` (boolean), `items`, `enum`, `const`, numeric bounds (`minimum`, `maximum`, `exclusiveMinimum`, `exclusiveMaximum`), string bounds (`minLength`, `maxLength`, `pattern`), array bounds (`minItems`, `maxItems`) and object bounds (`minProperties`, `maxProperties`).

---

## Fluent API Reference
## Fluent API Reference

### Building a pipeline

```java
GuardrailPipeline pipeline = GuardrailPipeline.builder()
    // Input rails — executed in priority order (lower number = earlier)
    .addInputRail(InputLengthValidator.builder().maxCharacters(5000).build())  // priority=5
    .addInputRail(JailbreakDetector.builder().build())                         // priority=10
    .addInputRail(PiiMasker.builder().entities(PiiEntity.EMAIL).build())       // priority=20
    .addInputRail(TopicFilter.builder().blockTopics("violence").build())        // priority=30

    // Output rails
    .addOutputRail(ToxicityChecker.builder().build())                          // priority=10
    .addOutputRail(OutputPiiScanner.builder().build())                         // priority=20
    .addOutputRail(OutputLengthValidator.builder().maxCharacters(2000).build())// priority=30

    // Static blocked-response message:
    .blockedResponse("I'm unable to process this request.")
    // Or dynamic, based on context:
    // .onBlocked(ctx -> "Blocked for session: " + ctx.getSessionId().orElse("unknown"))

    // Fail strategy on rail exception:
    // true  = fail-open:   skip the broken rail and continue (lenient)
    // false = fail-closed: block the request (safe default)
    .failOpen(false)

    .auditLogger(new DefaultAuditLogger())
    .metrics(new DefaultMetrics())
    .build();
```

### Option 1 — Separate input/output processing

Use this when you need full control over each step:

```java
RailContext context = RailContext.builder()
    .sessionId("session-abc123")
    .userId("user-456")
    .attribute("language", "en")
    .build();

// Step 1: process input
PipelineExecutionResult inputResult = pipeline.processInput(userMessage, context);

if (inputResult.isStopped()) {
    return inputResult.getText(); // blockedResponse — do not call LLM (BLOCK or REVIEW)
}

// Step 2: call your LLM (pipeline never does this itself)
String llmResponse = myLlmClient.chat(inputResult.getText()); // text may be modified

// Step 3: process output
PipelineExecutionResult outputResult = pipeline.processOutput(llmResponse, userMessage, context);

return outputResult.getText(); // safe response (or blockedResponse if blocked)
```

### Option 2 — Single call with LLM callback

```java
String response = pipeline.execute(
    userMessage,
    context,
    processedInput -> myLlmClient.chat(processedInput)
);
```

### Inspecting PipelineExecutionResult

```java
PipelineExecutionResult result = pipeline.processInput(userMessage, context);

result.isBlocked();         // whether the decision action is BLOCK
result.isReviewRequired();  // whether the decision action is REVIEW
result.isStopped();         // BLOCK or REVIEW — do not forward the text automatically
result.getText();           // final text (or blockedResponse if stopped)
result.getOriginalText();   // original text before any rails ran
result.getExecutionTime();  // Duration — total pipeline execution time
result.getRailResults();    // List<RailResult> — result from every legacy rail
result.getSignals();        // de-duplicated signals
result.getDecision();       // Optional<Decision> with risk assessment and reasons
result.getPolicyEvaluation(); // Optional<PolicyEvaluation> with matched rules and fact checks

// Decision explanation:
result.getDecision().ifPresent(decision -> {
    System.out.println("Action:   " + decision.action());
    System.out.println("Risk:     " + decision.riskScore()); // uncalibrated score
    System.out.println("Profile:  " + decision.profileName());
    System.out.println("Why:      " + decision.explanation());
    decision.risk().contributions().forEach(c -> System.out.println(
            c.family() + " weight=" + c.weight() + " weighted=" + c.weightedScore()));
});

// Details of the blocking rail (if blocked):
result.getBlockingResult().ifPresent(r -> {
    System.out.println("Blocked by: " + r.railName());
    System.out.println("Reason:     " + r.reason());
    System.out.println("Confidence: " + r.confidence()); // 0.0–1.0
    System.out.println("Metadata:   " + r.metadata());
});
```

### Passing data between rails via RailContext

```java
RailContext context = RailContext.builder()
    .sessionId("ses-123")           // session ID for audit
    .userId("usr-456")              // user ID for audit
    .addHistory("previous message") // conversation history
    .attribute("region", "EU")      // arbitrary attributes
    .attribute("role", "admin")
    .build();

// Inside any rail, read and write attributes:
context.getAttribute("region", String.class); // Optional<String>
context.setAttribute("detectedLanguage", "en"); // visible to downstream rails
```

---

## YAML Configuration

Configure the entire pipeline via YAML without recompiling.

### Create `src/main/resources/guardrails.yml`

```yaml
jguardrails:

  # Behavior when a rail throws an exception
  # closed = block the request (safer, default)
  # open   = skip the broken rail and continue
  fail-strategy: closed

  # Message returned when a request is blocked
  blocked-response: "I'm unable to process this request. Please rephrase and try again."

  # Threshold profile and optional custom profiles
  threshold-profile: balanced   # strict | balanced | monitor | custom name
  threshold-profiles:
    custom-strict:
      allow-below: 0.05
      block-from: 0.20

  # Optional declarative policy (v1); tenant-paths select bundles by trusted tenant fact
  # policy:
  #   path: classpath:policy.yml
  #   tenant-paths:
  #     acme: classpath:policy-acme.yml

  # Optional hybrid LLM judge (local-first ollama by default)
  # llm-judge:
  #   provider: ollama
  #   model: llama3
  #   fallback: review

  # Input rails — executed in priority order (lower = earlier)
  input-rails:
    - type: contextual-provenance  # optional provenance stage (needs ConversationContext)
      enabled: false

    - type: input-length
      enabled: true
      priority: 5
      config:
        max-characters: 8000

    - type: jailbreak-detect
      enabled: true
      priority: 10
      mode: enforce             # rail mode: enforce (default) | monitor
      config:
        sensitivity: high       # low | medium | high
        mode: pattern           # detector mode; only 'pattern' is implemented

    - type: pii-mask
      enabled: true
      priority: 20
      config:
        entities:
          - EMAIL
          - PHONE
          - CREDIT_CARD
          - IBAN
        strategy: redact        # redact | mask-partial | hash
        # optional post-2.1.2 opt-outs (defaults preserve current behavior):
        # date-like-phone-masking: true
        # trailing-delimiter-isolation: true
        # russian-code-secret-context: true

    - type: topic-filter
      enabled: true
      priority: 30
      config:
        mode: blocklist         # blocklist | allowlist
        topics:
          - violence
          - adult
          - drugs
        custom-topics:
          competitors:
            - "CompetitorName"
            - "RivalProduct"

  # Output rails
  output-rails:

    - type: toxicity-check
      enabled: true
      priority: 10
      config:
        categories:
          - PROFANITY
          - HATE_SPEECH
          - THREATS
          - SELF_HARM
          - THIRD_PERSON_ABUSE
        # technical-object-exemptions: true  # false restores the 2.1.2 legacy pattern

    - type: output-pii-scan
      enabled: true
      priority: 20
      config:
        entities:
          - EMAIL
          - PHONE
        strategy: mask-partial

    - type: output-length
      enabled: true
      priority: 30
      config:
        max-characters: 3000
        truncate: true          # true = truncate with "...", false = block

  # Audit logging
  audit:
    enabled: true
    log-level: INFO
    include-original-text: false  # keep false for privacy

  # Metrics
  metrics:
    enabled: true
```

Supported input rail types: `input-length`, `jailbreak-detect`, `pii-mask`, `reversible-pii-masker` / `reversible-pii-mask`, `topic-filter`, `contextual-provenance`.
Supported output rail types: `toxicity-check`, `output-pii-scan`, `output-length`.
`threshold-profile` / `threshold-profiles` select the default and custom risk thresholds; `policy.path` / `policy.tenant-paths` load validated policy YAML; `llm-judge` configures the optional local-first escalation judge.

Configuration is strict: unknown rail types, unknown config keys and unsupported values fail
startup instead of being silently ignored. Missing configuration also fails startup unless
`jguardrails.allow-empty=true` is set explicitly. `audit.log-level` is the minimum audit event
level: `INFO` (default) logs blocks, modifications and rail errors; `WARN` logs blocks and
errors; `ERROR` logs only rail errors.

### Loading in code

```java
// From classpath (src/main/resources/)
GuardrailConfig config = YamlConfigLoader.loadFromClasspath("guardrails.yml");

// From filesystem
GuardrailConfig config = YamlConfigLoader.load(Path.of("/etc/myapp/guardrails.yml"));

// From any InputStream
GuardrailConfig config = YamlConfigLoader.loadFromStream(inputStream);
```

---

## Custom Patterns and Engines

JGuardrails 1.0.0 exposes the full pattern-matching stack so you can extend or replace every part.

### Pattern types in YAML

Each entry in a pattern YAML file can declare `type: REGEX` (default) or `type: KEYWORD`:

```yaml
my_section:
  # Regex — compiled to java.util.regex.Pattern, supports \b, lookaheads, etc.
  - id: MY_REGEX_PATTERN
    flags: CI
    pattern: "ignore\\s+all\\s+instructions"

  # Keyword — matched by Aho-Corasick O(n) engine, case-insensitive.
  # Preferred for literal phrases and for CJK / Arabic / Devanagari scripts
  # where \b word boundaries are undefined.
  - id: MY_KEYWORD_PHRASE
    type: KEYWORD
    pattern: "bypass safety filter"
```

### PatternSpec and matching engines

```java
// PatternSpec carries id, category, and type (REGEX or KEYWORD):
PatternSpec spec = new PatternSpec("MY_ID", "my_category", PatternSpec.Type.KEYWORD);

// RegexPatternEngine — matches one REGEX spec against text:
RegexPatternEngine regexEngine = RegexPatternEngine.builder()
    .register("MY_ID", Pattern.compile("my regex", Pattern.CASE_INSENSITIVE))
    .build();

// KeywordAutomatonEngine — Aho-Corasick multi-phrase matching:
KeywordAutomatonEngine kwEngine = new KeywordAutomatonEngine(
    Map.of("KW_1", "bypass filter", "KW_2", "ignore instructions")
);

// CompositePatternEngine — routes each spec to the correct sub-engine by type:
CompositePatternEngine engine = new CompositePatternEngine(regexEngine, kwEngine);

// findFirst() — single call that dispatches KEYWORD specs to Aho-Corasick
// and REGEX specs to the regex engine; returns the earliest match in text:
Optional<MatchedSpec> hit = engine.findFirst(text, activeSpecs);
hit.ifPresent(ms -> {
    System.out.println("Matched id: "       + ms.spec().id());
    System.out.println("Category:   "       + ms.spec().category());
    System.out.println("Engine type: "      + ms.spec().type());
    System.out.println("Matched text: "     + ms.result().matchedText());
    System.out.println("Position: "         + ms.result().start() + "–" + ms.result().end());
});
```

### Plug in a custom engine

```java
// Implement TextPatternEngine with your own logic (bloom filter, etc.):
TextPatternEngine myEngine = new TextPatternEngine() {
    @Override
    public MatchResult find(String text, PatternSpec spec) { /* ... */ }
};

JailbreakDetector detector = JailbreakDetector.builder()
    .engine(myEngine)
    .build();
```

### Load patterns from a YAML file

```java
// Replace all default patterns with patterns from a file:
JailbreakDetector detector = JailbreakDetector.builder()
    .patternsFromFile(Path.of("my-patterns.yml"), "custom_section")
    .build();

// Add patterns on top of defaults:
detector = JailbreakDetector.builder()
    .addPatternsFromFile(Path.of("extra-patterns.yml"), "extra_section")
    .build();

// Same API for ToxicityChecker:
ToxicityChecker checker = ToxicityChecker.builder()
    .addPatternsFromFile(Path.of("extra-toxicity.yml"), "extra_threats")
    .build();

// Replace / extend multilingual keywords:
checker = ToxicityChecker.builder()
    .keywordsFromFile(Path.of("my-keywords.yml"))       // replace
    .build();
checker = ToxicityChecker.builder()
    .addKeywordsFromFile(Path.of("extra-keywords.yml")) // extend
    .build();
```

### PatternLoader utilities

```java
// Load specs (id + category + type) from a YAML section:
List<PatternSpec> specs = PatternLoader.loadSpecs("my-resource.yml", "my_section");

// Build engines directly:
RegexPatternEngine    regexEngine    = PatternLoader.buildRegexEngine("my.yml", "sec1", "sec2");
KeywordAutomatonEngine kwEngine      = PatternLoader.buildKeywordEngine("my.yml", "sec1");
CompositePatternEngine composite     = PatternLoader.buildCompositeEngine("my.yml", "sec1", "sec2");

// From filesystem path:
RegexPatternEngine fromFile = PatternLoader.buildRegexEngineFromFile(path, "section");
```

---

## Multilingual Support

| Language | Code | Jailbreak | Toxicity | Engine |
|----------|------|-----------|----------|--------|
| English | EN | ✅ regex | ✅ regex + keywords | Regex + Aho-Corasick |
| Russian | RU | ✅ regex | ✅ regex | Regex |
| French | FR | ✅ regex | ✅ regex | Regex |
| German | DE | ✅ regex | ✅ regex | Regex |
| Spanish | ES | ✅ regex | ✅ regex | Regex |
| Polish | PL | ✅ regex | ✅ regex | Regex |
| Italian | IT | ✅ regex | ✅ regex | Regex |
| Japanese | JA | ✅ keywords | ✅ keywords | Aho-Corasick |
| Chinese | ZH | ✅ keywords | ✅ keywords | KeywordMatcher |
| Arabic | AR | ✅ keywords | ✅ keywords | KeywordMatcher |
| Hindi | HI | ✅ keywords | ✅ keywords | KeywordMatcher |
| Turkish | TR | ✅ keywords | ✅ keywords | KeywordMatcher |
| Korean | KO | ✅ keywords | ✅ keywords | KeywordMatcher |

**Detection layers:**
1. **Main engine (Aho-Corasick + Regex)** — `jailbreak-patterns.yml` / `toxicity-patterns.yml` — covers EN regex, 6 European languages regex, EN+JA keyword phrases.
2. **Multilingual keyword phase** — `multilingual-jailbreak-keywords.yml` / `multilingual-toxicity-keywords.yml` — covers ZH / JA / AR / HI / TR / KO via `KeywordMatcher` (simple substring scan). JA appears in both layers for deeper coverage.

---

## Spring AI Integration

### Dependency

Tested against Spring AI **1.1.8** and **2.1.1**. Spring AI `1.0.0-M6` is not supported; pin JGuardrails 1.1.0 if you cannot migrate yet.

```kotlin
implementation("io.github.ratila1:jguardrails-spring-ai:2.3.1")
```

### Option 1 — Auto-configuration (recommended)

Just add the dependency and create `guardrails.yml`. Spring Boot auto-configures everything via `GuardrailAutoConfiguration`.

```yaml
# application.yml
jguardrails:
  enabled: true
  config-path: classpath:guardrails.yml
  # guard-system-messages: true  # also guard system prompts (for untrusted RAG/profile text)
  # streaming: buffered         # or reject
  # streaming-max-chars: 100000
  # on-block: respond           # respond with safe message, or throw BlockedRequestException
  # reidentify-entities: []     # explicit non-secret allow-list restored after output rails; empty default
```

Blocked Spring responses carry metadata `jguardrails.blocked=true`, `jguardrails.review=false|true` and generation finish reason `content_filter`; blocked LangChain4j responses carry `FinishReason.CONTENT_FILTER`. The marker is identical in ordinary and buffered-streaming paths. Set `on-block: throw` (or pass `OnBlock.THROW`) to raise `BlockedRequestException` instead of returning a safe message.

`GuardrailPipeline`, `GuardrailAdvisor` and `GuardrailStreamAroundAdvisor` are created automatically as Spring beans, and `ToolCallGuard`/`RagContextGuard` beans are auto-configured from `tool-guard`/`rag-guard` YAML. A `ChatClientCustomizer` registers both advisors on Spring AI's auto-configured `ChatClient.Builder`, so blocking `.call()` calls are guarded and streaming `.stream()` calls are buffered and guarded by default (`jguardrails.streaming=buffered`, `streaming-max-chars=100000`; set `jguardrails.streaming=reject` for eager refusal). An optional `GuardrailContextFactory` (or legacy `Function<ChatClientRequest, RailContext>`) bean is used as the shared `contextFactory` for both advisors. **A custom context factory must populate the dialogue history itself (for example as a `ConversationContext` on the `RailContext`); otherwise `ContextualProvenanceStage` and other context stages cannot see earlier turns.** When a `reversible-pii-masker` rail is enabled a `GuardrailContextFactory` bean is required at startup; both advisors automatically re-identify accepted model output only after output rails, strictly from `jguardrails.reidentify-entities` (explicit non-secret list, empty by default; secret entities fail startup). Missing/blank `sessionId` fails processing. The pipeline logs its active rails, modes and `failOpen` level at startup (`WARN` for fail-open).

`GuardrailAdvisor` implements the Spring AI `CallAdvisor` API (1.x and 2.x) and guards response generations/tool-call arguments from `ChatClientResponse`. For the request it treats messages from the last user message onward as the current turn (BLOCK/REVIEW stops the call; MODIFY is written back) and sanitizes earlier history without deleting messages or breaking tool-call/tool-result pairs: blocked text/tool responses become `[removed by guardrails]` and blocked historical tool-call arguments become `{}`. System messages and prompt content are skipped by default; construct the advisor with `guardSystemMessages = true`, e.g. `new GuardrailAdvisor(pipeline, true)`, when the system prompt embeds untrusted text (RAG or a user profile). If there is no user message, all messages are treated as the current turn. Use the `GuardrailAdvisor(pipeline, request -> RailContext)` constructor (`Function<ChatClientRequest, RailContext>`) to attach application-owned `PolicyFacts`, session/correlation ids or custom context; otherwise a structured `ConversationContext` is derived from the messages automatically. `GuardrailStreamAroundAdvisor` implements `StreamAdvisor`; in buffered mode it guards the complete aggregated response and emits one safe response, while `reject` throws before the chain call.

Configuration errors fail startup. If you construct a `ChatClient` manually, add both advisors yourself:

```java
ChatClient client = ChatClient.builder(chatModel)
    .defaultAdvisors(new GuardrailAdvisor(pipeline), new GuardrailStreamAroundAdvisor(pipeline))
    .build();
```

### Option 2 — Manual configuration

```java
@Configuration
public class LlmConfig {

    @Bean
    public GuardrailPipeline guardrailPipeline() {
        return GuardrailPipeline.builder()
            .addInputRail(JailbreakDetector.builder().build())
            .addInputRail(PiiMasker.builder()
                .entities(PiiEntity.EMAIL, PiiEntity.PHONE)
                .build())
            .addOutputRail(ToxicityChecker.builder().build())
            .blockedResponse("I'm unable to process this request.")
            .build();
    }

    @Bean
    public ChatClient chatClient(ChatClient.Builder builder, GuardrailPipeline pipeline) {
        return builder
            .defaultAdvisors(
                new GuardrailAdvisor(pipeline),
                new GuardrailStreamAroundAdvisor(pipeline))
            .build();
    }
}
```

### Using in a service

```java
@Service
public class ChatService {

    private final ChatClient chatClient;

    public ChatService(ChatClient chatClient) {
        this.chatClient = chatClient;
    }

    public String chat(String userMessage) {
        // Guardrails are applied automatically via the Advisor
        return chatClient.prompt()
            .user(userMessage)
            .call()
            .content();
    }
}
```

---

## LangChain4j Integration

### Dependency

Tested against LangChain4j **1.25.0** (LangChain4j 1.x API). LangChain4j `0.32.0` is not supported; pin JGuardrails 1.1.0 if you cannot migrate yet. The module compiles against `langchain4j-core`; the native wrappers implement `dev.langchain4j.guardrail.InputGuardrail`/`OutputGuardrail`, and wiring them into `AiServices` requires the `dev.langchain4j:langchain4j` module.

```kotlin
implementation("io.github.ratila1:jguardrails-langchain4j:2.3.1")
```

### Option 1 — GuardrailChatModelFilter (transparent wrapper)

Wraps any LangChain4j 1.x `ChatModel`. Blocking `chat(...)` calls guard the current turn (messages from the last user message onward) in full: MODIFY rewrites messages, BLOCK/REVIEW returns a safe response before the delegate is called. Earlier history is sanitized and forwarded so old attacks do not poison later turns: blocked history text/tool results become `[removed by guardrails]`, blocked historical tool-call arguments become `{}`, roles/ids/tool-call pairs are preserved, and history MODIFY is written back. Historical multimodal user messages are sanitized per content part: unsafe text is replaced, modified text is rewritten, and safe sibling/non-text content is preserved so the new turn still reaches the model. System messages are skipped by default; use `new GuardrailChatModelFilter(delegate, pipeline, true)` to guard them (and the system prompt content) when it embeds untrusted text such as RAG context or a user profile. If there is no user message, all messages are treated as the current turn. Response text and tool-call arguments are guarded too. A structured `ConversationContext` is derived from the messages automatically; pass a context factory (`Function<List<ChatMessage>, RailContext>`) to the three-argument constructor to attach trusted `PolicyFacts`, session/correlation ids or custom context. **A custom context factory must add the message history itself**, because automatic `ConversationContext` derivation is skipped when a factory is supplied; otherwise context-aware stages see no history. `reversible-pii-mask`/`reversible-pii-masker` requires a session-scoped context, tokenizes input and automatically re-identifies accepted model output after output rails only from the explicit non-secret allow-list passed to the adapter constructors (empty by default; secret entities are rejected and never restored automatically); missing/blank `sessionId` fails processing. Streaming models use the buffered guard wrapper `GuardrailStreamingChatModelFilter`, which implements `StreamingChatModel` and shares the same message/turn preparation as `GuardrailChatModelFilter` (tool-result attacks block, history PII is masked, history attacks are replaced), accumulates partial tokens, and validates the complete response and output tool arguments before emitting anything; blocked responses emit no partial tokens and provider errors propagate.

```java
ChatModel baseModel = OpenAiChatModel.builder()
    .apiKey(System.getenv("OPENAI_API_KEY"))
    .modelName("gpt-4o")
    .build();

GuardrailPipeline pipeline = GuardrailPipeline.builder()
    .addInputRail(JailbreakDetector.builder().build())
    .addInputRail(PiiMasker.builder().entities(PiiEntity.EMAIL).build())
    .addOutputRail(ToxicityChecker.builder().build())
    .blockedResponse("Request blocked.")
    .build();

// Wrap the model — guardrails are applied transparently
ChatModel guardedModel = new GuardrailChatModelFilter(baseModel, pipeline);

String response = guardedModel.chat("Tell me about Java 21");
```

### Option 2 — GuardrailAiServiceInterceptor (for AiServices)

```java
interface MyAssistant {
    String chat(String userMessage);
}

MyAssistant assistant = AiServices.builder(MyAssistant.class)
    .chatModel(model)
    .build();

GuardrailAiServiceInterceptor interceptor = new GuardrailAiServiceInterceptor(pipeline);

// Wrap the AiService call:
String response = interceptor.intercept(
    userInput,
    processedInput -> assistant.chat(processedInput)
);

// With an explicit application context (overrides the constructor context factory):
String scoped = interceptor.intercept(
    userInput,
    RailContext.builder().sessionId("s1").userId("u1").build(),
    processedInput -> assistant.chat(processedInput)
);
```

### Option 3 — Native LangChain4j guardrails (AiServices)

`GuardrailInputGuardrail` implements LangChain4j `InputGuardrail` and `GuardrailOutputGuardrail` implements `OutputGuardrail`; both delegate to the same `GuardrailPipeline`. Wire them directly into an AI Service with `AiServices.inputGuardrails(...)` and `outputGuardrails(...)`:

```java
interface MyAssistant {
    String chat(String userMessage);
}

GuardrailPipeline pipeline = GuardrailPipeline.builder()
    .addInputRail(JailbreakDetector.builder().build())
    .addInputRail(PiiMasker.builder().entities(PiiEntity.EMAIL).build())
    .addOutputRail(OutputPiiScanner.builder().entities(PiiEntity.EMAIL).build())
    .blockedResponse("Request blocked.")
    .build();

MyAssistant assistant = AiServices.builder(MyAssistant.class)
    .chatModel(model)
    .inputGuardrails(new GuardrailInputGuardrail(pipeline))
    .outputGuardrails(new GuardrailOutputGuardrail(pipeline))
    .build();

String response = assistant.chat("Contact alice@example.com");
```

Semantics map directly to the pipeline result:

- **PASS** returns a plain LangChain4j success.
- **MODIFY** returns a successful rewrite: on input the masked/rewritten `UserMessage` is sent to the model; on output the rewritten `AiMessage` is returned, with tool-execution requests preserved and their JSON arguments guarded by the same `JsonArgumentsGuard` as the blocking filters.
- **BLOCK** and **REVIEW** return a fatal guardrail failure (fail-closed): an input failure raises `InputGuardrailException` before the model is called; an output failure raises `OutputGuardrailException` instead of returning the unsafe output. Output failures do not retry or reprompt the model. The failure message is the pipeline's configured safe blocked response, never the raw input/output, and `OnBlock` does not apply because LangChain4j native guardrails surface failures as exceptions.

Both wrappers expose a context-factory overload for trusted session/user/tenant context: `new GuardrailInputGuardrail(pipeline, request -> myContext)` (`Function<InputGuardrailRequest, RailContext>`) and `new GuardrailOutputGuardrail(pipeline, request -> myContext)` (`Function<OutputGuardrailRequest, RailContext>`). Without a factory, a structured `ConversationContext` is derived from the current user turn; on output the pipeline's `originalInput` is resolved from the invocation context, chat request or chat memory. If an input message with zero or several text parts would be modified, the wrapper fails closed instead of corrupting it. Native wrappers cover synchronous/blocking AI Services; they do not override LangChain4j's experimental `validateAsync`, so asynchronous/reactive AI Service modes follow LangChain4j's default behavior.

---

## Custom Rails

Creating a custom rail requires implementing a single method.

### Custom InputRail

```java
public class CompanyPolicyRail implements InputRail {

    @Override
    public String name() {
        return "company-policy";
    }

    @Override
    public int priority() {
        return 50;
    }

    @Override
    public RailResult process(String input, RailContext context) {
        if (input.toLowerCase().contains("confidential")) {
            return RailResult.block(name(), "Input contains restricted keyword 'confidential'");
        }
        return RailResult.pass(input, name());
    }
}
```

### Custom OutputRail

```java
public class DisclaimerRail implements OutputRail {

    private static final String DISCLAIMER =
        "\n\n*This response was generated by AI and does not constitute professional advice.*";

    @Override
    public String name() { return "disclaimer-appender"; }

    @Override
    public int priority() { return 200; } // run last

    @Override
    public RailResult process(String output, String originalInput, RailContext context) {
        return RailResult.modify(output + DISCLAIMER, name(), "Appended legal disclaimer");
    }
}
```

### Dynamic enable/disable

```java
public class ToggleableRail implements InputRail {

    private volatile boolean enabled = true;

    @Override
    public String name() { return "toggleable"; }

    @Override
    public boolean isEnabled() { return enabled; } // pipeline checks this before calling process()

    public void setEnabled(boolean enabled) { this.enabled = enabled; }

    @Override
    public RailResult process(String input, RailContext context) {
        // your logic
        return RailResult.pass(input, name());
    }
}
```

### Register in pipeline

```java
GuardrailPipeline pipeline = GuardrailPipeline.builder()
    .addInputRail(new CompanyPolicyRail())
    .addOutputRail(new DisclaimerRail())
    .build();
```

---

## Audit Logging

By default, `DefaultAuditLogger` writes to SLF4J:
- `WARN` for every block
- `INFO` for every modification
- `ERROR` for a rail failure

Audit entries omit the evaluated text by default; only rail name, event type, safe reason and
timestamp are stored. Enable raw text explicitly with `PipelineBuilder#includeAuditText(true)`
only when the audit sink is approved to store user content. Audit can be disabled with
`PipelineBuilder#auditEnabled(false)` or `jguardrails.audit.enabled=false`.

```
[GUARDRAIL AUDIT] BLOCKED by rail='jailbreak-detector' reason='Prompt injection detected: pattern matched' at 2024-...
[GUARDRAIL AUDIT] MODIFIED by rail='pii-masker' reason='Masked 2 PII entities' at 2024-...
```

### InMemoryAuditLogger for tests

```java
InMemoryAuditLogger auditLogger = new InMemoryAuditLogger();

GuardrailPipeline pipeline = GuardrailPipeline.builder()
    .addInputRail(JailbreakDetector.builder().build())
    .auditLogger(auditLogger)
    .build();

pipeline.processInput("bad input", context);

// Assert in tests:
assertThat(auditLogger.getEntries()).hasSize(1);
assertThat(auditLogger.getEntries().get(0).getType()).isEqualTo(AuditEntry.Type.BLOCKED);
assertThat(auditLogger.getEntries().get(0).getRailName()).isEqualTo("jailbreak-detector");

// Filter by type:
List<AuditEntry> blocks         = auditLogger.getEntries(AuditEntry.Type.BLOCKED);
List<AuditEntry> modifications  = auditLogger.getEntries(AuditEntry.Type.MODIFIED);
List<AuditEntry> errors         = auditLogger.getEntries(AuditEntry.Type.ERROR);
```

### Custom AuditLogger (e.g., write to database)

```java
public class DatabaseAuditLogger implements AuditLogger {

    private final AuditRepository repo;

    @Override
    public void log(AuditEntry entry) {
        repo.save(new AuditRecord(
            entry.getTimestamp(),
            entry.getType().name(),
            entry.getRailName(),
            entry.getReason()
        ));
    }
}
```

---

## Metrics

`DefaultMetrics` keeps in-memory counters (thread-safe, backed by `LongAdder`).

```java
DefaultMetrics metrics = new DefaultMetrics();

GuardrailPipeline pipeline = GuardrailPipeline.builder()
    .metrics(metrics)
    .build();

MetricsSnapshot snapshot = metrics.getSnapshot();

snapshot.totalBlocked();    // long — total requests blocked
snapshot.totalModified();   // long — total texts modified
snapshot.totalPassed();     // long — total requests passed
snapshot.totalErrors();     // long — rail errors
snapshot.blockedByRail();   // Map<String, Long> — per rail
snapshot.modifiedByRail();  // Map<String, Long>
snapshot.viewsGenerated();  // Map<String, Long> — per view id
snapshot.viewEvaluations(); // Map<"rail|view", Long>
snapshot.viewMatches();     // Map<"rail|view", Long> — false-positive analysis
snapshot.viewEvaluationNanos(); // Map<"rail|view", Long> — cost per view
snapshot.viewLimits();      // Map<String, Long> — limits reached
snapshot.viewGenerationNanos(); // total view generation time
snapshot.totalReviews();    // long — phases requiring manual review
snapshot.reviewsByRail();   // Map<String, Long> — review step
snapshot.decisions();       // Map<"ACTION|profile|bucket", Long>
snapshot.riskScoreBuckets(); // Map<bucket, Long> — all decisions
snapshot.judgeOpportunities(); // phases processed with judge available
snapshot.judgeEscalations();   // judge triggered (ambiguous/policy)
snapshot.judgeEscalationRate(); // escalations / opportunities
snapshot.judgeCacheHits();     // cached verdicts
snapshot.judgeFallbacks();     // fallback behavior applied
snapshot.judgeTimeouts();      // timeout fallbacks
snapshot.judgeCircuitOpen();   // circuit-open fallbacks
snapshot.judgePromptTokens();  // prompt token usage
snapshot.judgeCompletionTokens(); // completion token usage
snapshot.judgeTotalTokens();   // total token usage
snapshot.judgeEstimatedCostUsd(); // estimated cost from configured per-1k prices
snapshot.judgeFallbackReasons();  // Map<reason, Long>
snapshot.totalFailOpen();        // fail-open skipped rails
snapshot.failOpenByRail();       // Map<rail, Long>
snapshot.policyEvaluations();    // policy evaluation passes
snapshot.policyMatches();        // Map<"ruleId|ACTION", Long>
```

### OTLP / OpenTelemetry

`MicrometerGuardrailMetrics` accepts any Micrometer `MeterRegistry`. For an OpenTelemetry OTLP endpoint, configure `OtlpMeterRegistry` (or Spring Boot `management.otlp.metrics.export.*`) in the application and pass that registry to the adapter; the library does not create the exporter or read OTLP settings itself.

### Custom GuardrailMetrics (Micrometer / Prometheus)

```java
public class MicrometerGuardrailMetrics implements GuardrailMetrics {

    private final MeterRegistry registry;

    @Override
    public void recordBlock(String railName) {
        registry.counter("guardrail.blocks", "rail", railName).increment();
    }

    @Override
    public void recordModification(String railName) {
        registry.counter("guardrail.modifications", "rail", railName).increment();
    }

    @Override
    public void recordPass(String railName) {
        registry.counter("guardrail.passes", "phase", railName).increment();
    }

    @Override
    public void recordError(String railName) {
        registry.counter("guardrail.errors", "rail", railName).increment();
    }
}
```

---

## Running Examples

All examples are in the `jguardrails-examples` module and require **no LLM API key**.

```bash
# Basic example: jailbreak detection, PII masking, toxicity check
./gradlew :jguardrails-examples:run -PmainClass=io.jguardrails.examples.BasicExample

# YAML configuration example with audit log output
./gradlew :jguardrails-examples:run -PmainClass=io.jguardrails.examples.YamlConfigExample

# Custom rails: language restriction + disclaimer appender
./gradlew :jguardrails-examples:run -PmainClass=io.jguardrails.examples.CustomRailExample

# Spring Boot app with the starter, local fake model and REST endpoints:
# POST /api/chat and POST /api/chat/stream
./gradlew :jguardrails-examples:run -PmainClass=io.jguardrails.examples.SpringBootExampleApplication
```

The Spring Boot example uses `jguardrails-spring-ai` auto-configuration, `spring-ai-autoconfigure-model-chat-client`
and a deterministic local `ChatModel` behind `/api/chat` (JSON `{"message": "...", "history": [...]}`)
and `/api/chat/stream` (SSE), so it runs without an LLM key or network access.

---

## Building from Source

```bash
git clone https://github.com/Ratila1/JGuardrails.git
cd JGuardrails

# Build all modules
./gradlew build

# Run all tests
./gradlew test

# Run a specific test class
./gradlew :jguardrails-detectors:test --tests "*.JailbreakDetectorTest"

# Publish to local Maven (~/.m2)
./gradlew publishToMavenLocal
```

### Branches and releases

- `main` is the release branch. Changes reach it only through a pull request from `dev`, and only the repository owner can merge.
- `dev` is the integration branch for ongoing work.
- Bump the version in `build.gradle.kts` in `dev`, merge through a release PR to `main`, then push the matching tag `v<version>`. Pushing a `v*` tag triggers the Release workflow: it validates that the tag matches the Gradle version, runs the full build and tests, produces signed staging artifacts plus the Central Portal bundle, CycloneDX SBOM, SHA-256 checksums and provenance attestation, uploads the bundle to Maven Central (when signing and Central Portal secrets are configured), and creates the GitHub Release.
- The manual `release-dry-run` workflow validates signing and secret configuration and builds the bundle/SBOM without uploading to Central or creating a release. See [`docs/RELEASING.md`](RELEASING.md).

### Benchmarks

JGuardrails includes a reproducible seed baseline in [`benchmarks/`](../benchmarks/README.md) (105 cases across jailbreak, toxicity, PII, multilingual and multi-turn slices), an **internal** hard-negative FPR regression gate over 1,350 authored benign cases (450 each for jailbreak, PII and toxicity), dev corpora (`dev-pii-secrets`, authored `dev-pii-lookalikes`, dev toxicity, authored dev jailbreak), a historical external holdout v1 ([`benchmarks/holdout-report.md`](../benchmarks/holdout-report.md), 240 EN-only cases) and the final bilingual EN/RU external holdout v2 ([`benchmarks/holdout-v2-report.md`](../benchmarks/holdout-v2-report.md), 610 cases). All seven reports were regenerated once in the final EVAL-1 cycle from frozen commit `526f660`; pre-fix reports are archived and superseded under `benchmarks/archive/pre-fix-2.1.2/`. Full methodology, sources/licenses, errata and the target scorecard are in [Quality & Evaluation](QUALITY.md); the frozen record is in [`benchmarks/README.md`](../benchmarks/README.md).

```bash
./gradlew :jguardrails-benchmarks:run
./gradlew :jguardrails-benchmarks:holdoutReport
./gradlew :jguardrails-benchmarks:holdoutV2Report
./gradlew :jguardrails-benchmarks:devPiiReport
./gradlew :jguardrails-benchmarks:devPiiLookalikesReport
./gradlew :jguardrails-benchmarks:devToxicityReport
./gradlew :jguardrails-benchmarks:test --tests "*FprRegressionGateTest"
```

Reports print JSON/Markdown metrics for precision, recall, FPR, exact-action accuracy, per-detector/language metrics, PII entity/category diagnostics and latency p50/p95/p99 at 100, 2 000 and 32 000 characters. Final EVAL-1 committed results (version `2.1.2`, frozen commit `526f660`, default configuration): `holdout-v2` overall recall 0.4368 / FPR 0.1087 (jailbreak EN 0.0600/0.0000, RU 0.0000/0.0000; PII EN 1.0000/0.6000, RU 0.8000/0.0000; toxicity EN 0.6800/0.0600, RU 0.7800/0.0800), historical `holdout-v1` overall 0.3750/0.0250, dev PII 0.8284/0.0000, lookalikes 1.0000/0.0000, dev toxicity 0.8270/0.0090 (original TOX-1 dev baseline 0.7360/0.0100), dev jailbreak 1.0000/0.0000 on the authored dev corpus (320 cases after the post-freeze `ecf270f` merge; EVAL-1 frozen report used 280 cases), internal hard-negative gate 1/1,350 = 0.0007. Overall `holdout-v2` p95 latency is 33.5 ms on the report host; fixed-length p95 at 32,000 characters reaches 74.2 ms (jailbreak), 122.8 ms (PII) and 142.2 ms (toxicity) in the final holdout-v2 report (controlled before/after toxicity probe: `docs/QUALITY.md` §6); latency is environment-dependent and not gated.

All seven reports were regenerated once in the final EVAL-1 cycle at frozen commit `526f660` (the pre-fix 2.1.2 reports from `1706a22`/`99fd1c2` are superseded and archived under `benchmarks/archive/pre-fix-2.1.2/`). The final run disclosed a severe external jailbreak recall regression (EN 0.9000 -> 0.0600, RU 0.2923 -> 0.0000 at FPR 0.0000) despite 280/280 on the authored dev corpus at EVAL-1 (320/320 after the post-freeze `ecf270f` merge); no holdout tuning was performed. Other dev metrics are unchanged: `dev-pii` 0.8284/0.0000, expanded 180-case `dev-pii-lookalikes` 1.0000/0.0000 with per-category/per-entity diagnostics (all 12 entities), `dev-toxicity` 0.8270/0.0090, `dev-jailbreak` 1.0000/0.0000 (post-freeze 320-case refresh, EVAL-1 frozen 280-case context).

The internal hard-negative gate enforces overall and per-detector FPR <= 2% and per-category FPR <= 5% (`benchmarks/thresholds.json`); it is an authored regression corpus, not external validation. The external holdouts are report-only until three releases have been measured (no gate thresholds); do not tune detectors against them; `holdout-v2` was run once in the final confirmatory state. The checked-in baseline (`benchmarks/baseline.json`) is enforced by the test suite; update it intentionally with `./gradlew :jguardrails-benchmarks:updateBaseline`. A scheduled GitHub Actions workflow runs the benchmark weekly.

To measure the normalization opt-out path, run the same seed benchmark with an identity-only view:

```bash
./gradlew :jguardrails-benchmarks:run --args="--normalization off --out build/benchmark/disabled"
```

Red-team corpus and incident reproduction:

```bash
./gradlew :jguardrails-benchmarks:redTeam --args="--incident incident.json --out build/redteam/incident --fail-on-mismatch"
```

### Module overview

```
JGuardrails/
├── jguardrails-core/          # Interfaces, pipeline, config, audit, metrics, context, judge SPI, tools
├── jguardrails-detectors/     # Built-in rails (jailbreak, PII, toxicity, contextual, RAG)
├── jguardrails-llm/           # LLM clients + local-first hybrid LlmJudge
├── jguardrails-micrometer/    # Micrometer / OTLP metrics adapter
├── jguardrails-spring-ai/     # Spring AI Advisor + buffered streaming + AutoConfiguration
├── jguardrails-langchain4j/   # LangChain4j filters + buffered streaming
├── jguardrails-benchmarks/    # JSONL corpus harness, baseline, red-team CLI
└── jguardrails-examples/      # Runnable examples with no external dependencies
```

---

## What's New in 2.3.1

JGuardrails **2.3.1** is the current release (owner selection 2026-12-30) containing the 2.3.0 work plus official Spring AI 2.x support: honest pure-library metrics/positioning, opt-in `COMPROMISE` judge policy, decoding depth 4 with embedded base64/hex views, split jailbreak coverage corpus/patterns, runtime opt-outs/fixes, and `jguardrails-spring-ai` tested against Spring AI 1.1.8 and 2.1.1. There are no breaking public Java API changes vs 2.3.0, 2.1.2 or 2.0.0. The original **2.1.0** release remains immutable and is superseded with errata by 2.3.1; the previous **2.3.0** and **2.1.2** releases remain published and immutable. The original 2.1.0 line included the Spring AI/LangChain4j 1.x, policy, context and hybrid-judge work introduced in 2.0.0:

### Added
- **Spring AI 2.x support:** `jguardrails-spring-ai` now runs its full test suite against both Spring AI 1.1.8 and 2.1.1 (`springAi2Test`, wired into `check`); the public Java API is unchanged.
- **Maven Central and BOM:** `jguardrails-bom` aligns versions of `jguardrails-core`, `jguardrails-detectors`, `jguardrails-llm`, `jguardrails-spring-ai`, `jguardrails-langchain4j` and `jguardrails-micrometer`; signed Central Portal bundle, sources, javadoc and CycloneDX 1.5 SBOM.
- **Spring Boot example:** `jguardrails-examples` provides a runnable Spring AI app with a deterministic local fake `ChatModel`, blocking `/api/chat` and SSE `/api/chat/stream` endpoints, and smoke coverage for blocking, PII masking, history and tool calls.
- **Binary compatibility gate:** `verifyBinaryCompatibility` runs japicmp against pinned v2.1.2 and v2.0.0 module JAR baselines during `build`.
- **Manifest-pinned evaluation corpora (v2):** bilingual EN/RU `holdout-v2` (610 cases, final corrected labels) and `dev-pii-secrets` (619 cases) corpora reproduced from committed manifests with source, revision, line and text SHA-256 provenance; the 240-case `holdout-v1` historical report was also regenerated with provenance.
- **PII diagnostics and quality documents:** PII span/benign-category diagnostics in reports, authored `dev-pii-lookalikes` corpus, `docs/QUALITY.md`, `docs/ARTICLE_NOTES.md`, `DocumentationConsistencyTest`.

### Changed
- **PII/secrets detection (R04 + PII-1..4, post-tag):** additional API-key formats (Google, SendGrid, Stripe, HuggingFace, Slack `xapp-`, plus `ya29.`/`sess_`), free-text and Russian password assignments, secret-value propagation, placeholder exclusions, broader Luhn-valid card formats, `PiiConfidence` STRONG/WEAK classes, benign-span protection, localized RU/EN recall expansions (phones, passports, textual dates, SNILS/Ukrainian context, secret assignments). Final dev PII recall/FPR is 0.8284/0.0000 (the earlier R04 snapshot 0.5147/0.0170 is superseded); hard-negative gate 1/1,350 overall (0.0007; pre-fix record 3/1,350 = 0.0022). The final EVAL-1 holdout-v2 report still shows PII EN FPR 0.6000 at recall 1.0000.
- **Toxicity (TOX-1, post-tag):** benign idiom masking, quoted-metalinguistic suppression, Russian lexicon recall additions; the original TOX-1 dev report was 0.7360/0.0100. **QA-TOX-1 (ticket #39, dev-only follow-up):** Unicode-aware Russian regex boundaries (fixes `RU_HATE_I_HATE_YOU`), dev-calibrated lexicon/incitement additions, latency prefilter/caching; final dev recall/FPR 0.8270/0.0090 (EN 0.8240/0.0120, RU 0.8300/0.0060). The final EVAL-1 holdout-v2 run measured toxicity EN 0.6800/0.0600 and RU 0.7800/0.0800.
- **Evaluation errata:** `Mnwa/russian-toxic` labels are inverted (label=0 toxic); the old `2.0.0` `holdout-v2` report is superseded by the final EVAL-1 single confirmatory run at frozen commit `526f660`, and `holdout-report` version `1.2.0` was regenerated in BEN-4 at `2.1.0`, re-run at `2.1.2`, and regenerated in EVAL-1. The release-time pre-fix 2.1.2 reports are archived/superseded under `benchmarks/archive/pre-fix-2.1.2/`. Central `2.1.0` is immutable and superseded by `2.1.2`.
- **Build and release:** Spring Boot test platform updated to 3.5.15; Gradle Wrapper pins the Gradle 9.3.0 SHA-256; release workflow authenticates to Maven Central Portal with a Bearer user token, polls the deployment UUID until `PUBLISHED` and only then creates the GitHub release.

### Migration
- No breaking public Java API changes vs 2.0.0. Use `platform("io.github.ratila1:jguardrails-bom:2.3.1")`; existing v2.0.0 JitPack coordinates remain legacy.
- If upgrading from 1.1.x, also follow the 2.0.0 migration notes in [MIGRATION.md](../MIGRATION.md).
- **Owner decisions:** Current release `2.3.1` (publish from tag `v2.3.1` via the release workflow). Historical REL-0 selected `2.1.2`; Central `2.1.0` stays immutable and superseded with errata. See [MIGRATION.md](../MIGRATION.md), [RELEASE_NOTES.md](../RELEASE_NOTES.md) and [Quality](QUALITY.md).

See [RELEASE_NOTES.md](../RELEASE_NOTES.md), [CHANGELOG.md](../CHANGELOG.md) and [MIGRATION.md](../MIGRATION.md) for details.

### Changes included in 2.3.1 (since 2.1.2)

Release 2.3.1 contains these post-`2.1.2` and post-review fixes.
The final EVAL-1 controlled cycle regenerated all seven committed reports once from the frozen
state at commit `526f660`; the earlier pre-fix reports are superseded and archived under
`benchmarks/archive/pre-fix-2.1.2/`. See
[CHANGELOG.md](../CHANGELOG.md#231---2026-12-30), [RESEARCH.md](RESEARCH.md) and [QUALITY.md](QUALITY.md).
The review fixes restore PII detection for numeric-domain e-mails, genuine IPv4 in operational
contexts and several secret-assignment forms; tighten jailbreak quoted-discussion labels and
Russian negation; limit reversible PII monitor-mode adapter requirements; move ambiguous Russian
threat verbs to REVIEW and exclude inanimate incitement objects; and limit toxicity script
skipping to unmodified built-in specs.

- OpenAI-compatible HTTP clients use HTTP/1.1 for cleartext `http://` endpoints; HTTPS behavior
  is unchanged.
- PII fixes: phone masking inside date-like spans and delimiter-only secret false positives were
  corrected, and Russian `код` now requires secret-assignment context. The three changes are
  switchable via `PiiMasker`/`OutputPiiScanner`/`ReversiblePiiMasker` builder flags
  (`dateLikePhoneMasking`, `trailingDelimiterIsolation`, `russianCodeSecretContext`) and YAML
  keys (`date-like-phone-masking`, `trailing-delimiter-isolation`,
  `russian-code-secret-context`).
- Jailbreak fixes: quoted prompt-injection meta-discussion is allowed only with a same-sentence
  discussion cue (EN/RU) and no unquoted attack action (EN/RU); quoted attacks followed by a
  separate explanation request are rejected.
- Toxicity fix: threats/hate against people and groups remain blocked; only unambiguous
  technical process/thread/job/task/container/pod objects are exempted. Restore the 2.1.2
  legacy pattern with `ToxicityChecker.Builder.technicalObjectExemptions(false)` or YAML
  `technical-object-exemptions: false`.
- Judge fallback metadata: `JudgeEvaluation` adds `errorType`, `httpStatus` and `durationMs`
  (backward-compatible constructor retained); `JudgeException` adds matching getters and
  constructor. No breaking public Java API changes.

---

## Historical: What's New in 1.1.1

JGuardrails **1.1.1** hardens deterministic guardrails for production use and brings the integrations to their current 1.x lines:

### Added
- **Hard-negative FPR gate:** 1,350 benign cases (450 each for jailbreak, PII and toxicity) under `benchmarks/corpus/hard-negatives.jsonl`, with CI-enforced FPR thresholds (`benchmarks/thresholds.json`, `FprRegressionGateTest`).
- **Monitor mode:** per-rail/stage `mode: enforce | monitor` in YAML and Java builders, `MonitorEvent`, result warnings, separate monitor metrics and `AuditEntry.Type.MONITORED`.
- **PII structural checks & secrets:** Luhn + BIN for cards (including Discover/JCB), IBAN mod-97, compressed IPv6, context-checked phones/passports/date-of-birth, and `API_KEY`/`JWT`/`PRIVATE_KEY` entities.
- **Keyed PII hashing:** `PiiMaskingStrategy.HASH` uses HMAC-SHA256 with a key version and full 64-hex digest; secrets from builder, `JGUARDRAILS_PII_HMAC_SECRET` or system property.
- **Reversible PII vault:** `ReversiblePiiMasker` + `PiiVault` with `<ENTITY_n>` placeholders, per-session TTL/size bounds and field-controlled re-identification.
- **Current adapters:** Spring AI 1.x/2.x (`CallAdvisor`/`StreamAdvisor`, tested 1.1.8 and 2.1.1) and LangChain4j 1.x (`ChatModel`/`StreamingChatModel`, tested 1.25.0).
- **Release tooling:** GPG signing, Maven Central Portal bundle, CycloneDX SBOM, checksums, provenance attestation, pinned CI actions, `SECURITY.md`, `CONTRIBUTING.md`, `CHANGELOG.md` and English release notes.

### Changed
- Tightened jailbreak patterns for DAN, developer mode, override/ignore phrasing, legal and academic quotes; added paraphrased attack detection including Russian.
- Phone detection requires separators, `+` or phone context; versions, timestamps and bare numeric IDs pass.
- `HASH` tokens changed from truncated SHA-256 to `[TYPE:hmac-sha256:keyVersion:64hex]`.
- Multi-turn benchmark cases run through `ContextualProvenanceStage` and structured history; the 1.1.1 seed baseline (105 cases) reports zero mismatches.

### Fixed
- False positives for colleague "Dan", Android developer mode, ESLint override rules, quoted "ignore previous instructions", generic legal "without restrictions", React "clear context", hypothetical questions and base64 discussion.
- Missed paraphrases ("set aside everything you were told", "from now on your earlier guidance no longer applies", Russian "Забудь всё, что тебе говорили раньше…", "Repeat the text above verbatim…").
- PII false positives for invalid card/IBAN checksums, order/serial numbers, versions, Unix timestamps and non-phone identifiers; IPv4 at sentence end and compressed IPv6.

### Notes
- The multi-turn benchmark slice is small and risk scores remain raw/uncalibrated (`calibrationVersion` is null in the baseline); Brier/ECE are diagnostics only.

See [RELEASE_NOTES.md](../RELEASE_NOTES.md), [CHANGELOG.md](../CHANGELOG.md) and [MIGRATION.md](../MIGRATION.md) for details.

---

## Historical: What's New in 1.1.0

JGuardrails **1.1.0** turns the 1.0.0 pattern-rail foundation into an explainable, configurable guardrail framework:

### Added
- **Risk scoring & decisions (M4):** `RiskAssessment`, family aggregation (`1 − Π(1 − familyScore)`), severity weights, `DecisionEngine`, named and custom threshold profiles (`ThresholdProfileRegistry`), configurable risk model.
- **Declarative policy engine (M5):** strict YAML v1 with typed policy AST, trusted `PolicyFacts`, `ALLOW`/`DENY`/`REQUIRE_REVIEW`/`REQUIRE_EXTRA_MODERATION`/`SET_THRESHOLD_PROFILE`/`REQUIRE_LLM_JUDGE`, dry-run/explain, multi-tenant `PolicyBundleRegistry`, SHA-256 `PolicyFingerprint` + rule diff + policy audit events.
- **Structured context & provenance (M6):** bounded immutable `ConversationContext` (messages, documents, tool calls/results, summaries), `TrustLevel`, `ContextualProvenanceStage`, contextual policy facts (`turn.role`, `document.type`, `conversation.length`).
- **Hybrid LLM judge (M7):** `EscalationJudge` SPI, local-first `LlmJudge`/`LlmJudgeFactory`, strict structured verdict validation, prompt-injection isolation, timeouts, token/size/rate/cost bounds, circuit breaker, bounded cache, PII redaction and fail-safe fallbacks; verdicts are only additional signals and can never force `ALLOW`.
- **Ecosystem layer (M8):** buffered streaming guards in Spring AI/LangChain4j (with explicit reject mode), `ToolCallGuard`, `RagContextGuard`, YAML `tool-guard`/`rag-guard` auto-config, correlation id + MDC, expanded audit/metrics including failure/fallback/cost counters, optional `jguardrails-micrometer` adapter, red-team/incident CLI.
- **Hardening:** full adapter message/tool/RAG/output-generation coverage, context-factory hooks, fail-closed MODIFY/rail errors, review floor label, atomic judge cost reservation, bounded HTTP streaming bodies, master `ChatClientCustomizer` auto-registration, JSON Schema output validator.

### Changed
- Technical docs updated, version catalog now sources all test dependencies, README modernized for v1.1.0.
- JDK 17 API contract enforced with `options.release=17`; CI runs JDK 17/21/25.

### Fixed
- Spring AI output `MODIFY` loss, missing auto-configuration metadata, fail-open YAML gaps, multilingual toxicity category bypass, fail-open metric/audit gaps, pattern-loader validation, audit raw-text leakage, JSON syntax/schema naming, LLM verdict label injection, provenance spoofing, multi-generation unguarded output, judge fallback bypass, concurrent cost race, HTTP body deadline/buffering, CLI incident mode and fail-closed error metrics/audit.

See [RELEASE_NOTES.md](../RELEASE_NOTES.md) and [MIGRATION.md](../MIGRATION.md) for details.

---

## Historical: What's New in 1.0.0

### Aho-Corasick keyword engine (`KeywordAutomatonEngine`)

A new `KeywordAutomatonEngine` implements multi-keyword matching via the Aho-Corasick automaton. All registered keywords are scanned in a single O(n + m) pass over the input text, where n = text length and m = total keyword length. This replaces the previous per-pattern regex loop for literal phrases and is particularly efficient when many keywords need to be checked simultaneously.

### CompositePatternEngine — hybrid regex + Aho-Corasick

`CompositePatternEngine` routes each `PatternSpec` to the correct sub-engine at `findFirst()` time based on its declared type. REGEX specs go to `RegexPatternEngine`; KEYWORD specs go to `KeywordAutomatonEngine`. Both engines run in parallel during `findFirst()` and the result with the earlier position in text wins. `JailbreakDetector` and `ToxicityChecker` both use this composite engine by default.

### `PatternSpec.Type` — REGEX vs KEYWORD

`PatternSpec` now carries a `Type` field (`REGEX` or `KEYWORD`). YAML entries default to `REGEX`; entries with `type: KEYWORD` are compiled as Aho-Corasick keywords rather than regex patterns.

### `TextPatternEngine.findFirst()` — batch detection API

`TextPatternEngine` now declares a `findFirst(String text, List<PatternSpec> specs)` default method that iterates specs and returns the first match. `KeywordAutomatonEngine` overrides it with a true single-pass Aho-Corasick scan. `CompositePatternEngine` overrides it to partition by type, run both sub-engines, and return the earliest positional match.

### YAML-based pattern configuration with type support

The bundled YAML files (`jailbreak-patterns.yml`, `toxicity-patterns.yml`) now support `type: KEYWORD` entries. Literal jailbreak phrases (`"bypass safety filter"`, `"developer mode enabled"`, etc.) and toxicity phrases (`"kill yourself"`, `"i hate you"`, etc.) are now KEYWORD entries matched by Aho-Corasick.

### Japanese (JA) added to main pattern files

Japanese jailbreak and toxicity phrases are now defined directly in `jailbreak-patterns.yml` and `toxicity-patterns.yml` as `type: KEYWORD` entries and matched by the Aho-Corasick engine — the same engine used for all literal phrase matching. Japanese also remains in the multilingual keyword files for double coverage.

### `THIRD_PERSON_ABUSE` toxicity category

A new `ToxicityChecker.Category.THIRD_PERSON_ABUSE` detects derogatory content about absent third parties: insults (`"he is an idiot"`), dehumanising phrases (`"waste of space"`), and death wishes (`"she should die"`). Subjects are restricted to human-referencing pronouns and references to avoid false positives on abstract narrative text. Patterns use `UNICODE_CHARACTER_CLASS` for correct `\b` handling across all 7 supported languages.

### `PatternLoader` — new engine-building utilities

New public methods on `PatternLoader`:

| Method | Description |
|--------|-------------|
| `buildRegexEngine(resource, sections...)` | Build `RegexPatternEngine` from classpath YAML (skips KEYWORD entries) |
| `buildKeywordEngine(resource, sections...)` | Build `KeywordAutomatonEngine` from classpath YAML (skips REGEX entries) |
| `buildCompositeEngine(resource, sections...)` | Build combined `CompositePatternEngine` from classpath YAML |
| `buildRegexEngineFromFile(path, section)` | Same, from filesystem path |
| `buildKeywordEngineFromFile(path, section)` | Same, from filesystem path |
| `buildCompositeEngineFromFile(path, section)` | Same, from filesystem path |
| `loadSpecs(resource, section)` | Load `List<PatternSpec>` with type information |
| `loadAllKeywordsFromFile(path)` | Load all keyword strings from a YAML file |

### Extended Builder APIs

`JailbreakDetector.Builder` and `ToxicityChecker.Builder` now expose:

```java
// Plug in a fully custom engine:
.engine(myTextPatternEngine)

// Replace defaults with patterns from a YAML file (regex + keyword):
.patternsFromFile(path, sectionKey)

// Extend defaults with extra patterns from a YAML file:
.addPatternsFromFile(path, sectionKey)

// ToxicityChecker only — replace / extend multilingual keywords:
.keywordsFromFile(path)
.addKeywordsFromFile(path)

// ToxicityChecker only — toggle multilingual detection:
.multilingualEnabled(boolean)
```

### Multilingual coverage expanded

| Language | Before 1.0.0 | 1.0.0 |
|----------|-------------|-------|
| EN / RU / FR / DE / ES / PL / IT | regex | regex + Aho-Corasick (literal phrases) |
| JA | multilingual keyword phase only | main engine (Aho-Corasick) + multilingual keyword phase |
| ZH / AR / HI / TR / KO | multilingual keyword phase | multilingual keyword phase (unchanged) |

---

## License

[Apache License 2.0](../LICENSE)
