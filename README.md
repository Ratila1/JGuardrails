# JGuardrails

```
   $$$$$╲  $$$$$$╲                                      $$╲                    $$╲ $$╲
   ╲__$$ │$$  __$$╲                                     $$ │                   ╲__│$$ │
      $$ │$$ ╱  ╲__│$$╲   $$╲  $$$$$$╲   $$$$$$╲   $$$$$$$ │ $$$$$$╲  $$$$$$╲  $$╲ $$ │ $$$$$$$╲
      $$ │$$ │$$$$╲ $$ │  $$ │ ╲____$$╲ $$  __$$╲ $$  __$$ │$$  __$$╲ ╲____$$╲ $$ │$$ │$$  _____│
$$╲   $$ │$$ │╲_$$ │$$ │  $$ │ $$$$$$$ │$$ │  ╲__│$$ ╱  $$ │$$ │  ╲__│$$$$$$$ │$$ │$$ │╲$$$$$$╲
$$ │  $$ │$$ │  $$ │$$ │  $$ │$$  __$$ │$$ │      $$ │  $$ │$$ │     $$  __$$ │$$ │$$ │ ╲____$$╲
╲$$$$$$  │╲$$$$$$  │╲$$$$$$  │╲$$$$$$$ │$$ │      ╲$$$$$$$ │$$ │     ╲$$$$$$$ │$$ │$$ │$$$$$$$  │
 ╲______╱  ╲______╱  ╲______╱  ╲_______│╲__│       ╲_______│╲__│      ╲_______│╲__│╲__│╲_______╱
```

[![Java 17+](https://img.shields.io/badge/Java-17%2B-blue.svg)](https://openjdk.org/projects/jdk/17/)
[![Release](https://img.shields.io/badge/release-2.3.1-blue.svg)](https://github.com/Ratila1/JGuardrails/releases/tag/v2.3.1)
[![License](https://img.shields.io/badge/License-Apache%202.0-green.svg)](LICENSE)
[![JitPack](https://jitpack.io/v/Ratila1/JGuardrails.svg)](https://jitpack.io/#Ratila1/JGuardrails)
[![Build](https://github.com/Ratila1/JGuardrails/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/Ratila1/JGuardrails/actions/workflows/ci.yml)

JGuardrails is a framework-agnostic Java toolkit that adds programmable, explainable safety rails
to Java LLM applications. It works with Spring AI, LangChain4j, or any custom LLM client — no
vendor lock-in.

> A system prompt is a request. Guardrails are enforcement.

**Line in this tree:** 2.3.x (release version `2.3.1`) · **Java:** 17+ (CI: 17, 21, 25) · **License:** Apache-2.0

**Docs:** [User guide](docs/USER_GUIDE.md) · [Quality & evaluation](docs/QUALITY.md) · [Research results](docs/RESEARCH.md) · [Roadmap](docs/ROADMAP.md) · [Release notes](RELEASE_NOTES.md) · [Migration](MIGRATION.md) · [Compatibility](docs/COMPATIBILITY.md) · [Streaming](docs/STREAMING.md) · [Benchmarks](benchmarks/README.md) · [Security](SECURITY.md) · [Article evidence notes](docs/ARTICLE_NOTES.md)

> **Release status.** The owner selected **2.3.1** as the next release (2026-12-30). The
> `io.github.ratila1` 2.1.0 artifacts on Maven Central were built from the earlier v2.1.0 tag
> (`623f69c`), are immutable, and are **superseded with errata**: they were not changed and do
> **not** include the PII confidence/recall work or toxicity tuning present in this tree. The
> previous `2.3.0` release is published on Maven Central and GitHub Release, and the earlier `2.1.2` release remains published; publication of
> `2.3.1` happens from tag `v2.3.1` through the release workflow. See
> [docs/QUALITY.md](docs/QUALITY.md) and [docs/RELEASING.md](docs/RELEASING.md).

### 2.3.x at a glance (release version 2.3.1)

- **Maven Central and BOM:** `io.github.ratila1` coordinates with `jguardrails-bom` aligning all
  module versions, signed Central Portal bundles, SBOM and verified publication before the GitHub
  release. Central `2.1.0` artifacts are immutable and superseded; `2.3.1` is the release prepared
  from this tree and is published from tag `v2.3.1`.
- **Hardened PII & secrets:** `STRONG` entities (email, Luhn+BIN card, IBAN mod-97, API keys,
  JWT, private key, secret assignment) are masked anywhere including URLs; `WEAK` entities
  (phone, SSN, passport, date of birth, IP address) require context/anchor and skip protected
  benign spans (URLs, e-mails, versions, unlabeled dates, order/invoice/ticket references).
  RU/EN recall expansions cover Russian/Ukrainian phone formats, Russian passport spacing,
  textual English dates, contextual SNILS/Ukrainian social numbers, additional API-key shapes
  and localized secret assignments. PII diagnostics (entity recall, benign-category FPR) are in
  the reports. `HASH` uses keyed HMAC-SHA256; optional `ReversiblePiiMasker`/`PiiVault` supports
  TTL-bounded session tokenization scoped by `userId` and `sessionId`. The Spring AI and
  LangChain4j adapters (blocking and buffered streaming) automatically re-identify tokens in
  model responses after output rails strictly from an explicit non-secret allow-list; the
  default allow-list is empty (tokens stay masked). Secret entities (`API_KEY`, `JWT`,
  `PRIVATE_KEY`, `SECRET_ASSIGNMENT`) are never restored automatically and are rejected in
  allow-list configuration; direct programmatic `ReversiblePiiMasker.reidentify` remains an
  explicit caller-controlled API. Missing/blank `sessionId` fails processing.
- **Toxicity controls and `REVIEW`:** curated EN/RU BLOCK/REVIEW lexicon, custom block/allow
  lists, dev-tuned benign idiom masking and quoted-metalinguistic suppression. `REVIEW` stops
  the request like `BLOCK` while `isReviewRequired()` distinguishes it.
- **Evaluation integrity:** manifest-pinned bilingual EN/RU `holdout-v2` (610 cases) and
  `dev-pii-secrets` (619 cases); all seven committed reports (baseline, holdout-v1, holdout-v2
  and the four dev reports) regenerated at commit `242c706` after the quoted-follow-on fix
  with matching provenance hashes (classification metrics identical to EVAL-1 at `526f660`;
  latency refreshed; see `docs/ERRATA_2.1.2.md`); pre-fix reports archived and marked superseded;
  corrected `Mnwa/russian-toxic` label direction (errata: the old `holdout-v2` report is
  superseded); regenerated historical `holdout-v1` report; and an internal 1,350-case
  hard-negative regression gate (not an external validation set).
- **Release confidence:** `verifyBinaryCompatibility` (japicmp against pinned previous-version
  v2.1.2 and historical v2.0.0 module baselines), no breaking public Java API changes vs 2.0.0,
  runnable Spring Boot example in `jguardrails-examples`.
- **Streaming, adapters and controls:** Spring AI 1.x/2.x and LangChain4j 1.x adapters guard history,
  tool calls/results and all output generations; LangChain4j 1.x also provides native
  `InputGuardrail`/`OutputGuardrail` wrappers (`GuardrailInputGuardrail`/`GuardrailOutputGuardrail`)
  for `AiServices` with fail-closed BLOCK/REVIEW and MODIFY semantics; streaming is buffered-and-guarded by default
  (`jguardrails.streaming=buffered`, bounded by `jguardrails.streaming-max-chars`, default
  100,000) with legacy eager `jguardrails.streaming=reject`; per-rail `enforce`/`monitor` modes,
  fail-closed configuration, multi-tenant policies, audit + MDC correlation ids, Micrometer/OTLP
  metrics, strict JSON Schema validation and red-team/incident CLI.
- **No accidental cloud calls:** local-first Ollama judge; external providers require explicit
  opt-in and PII redaction; built-in detectors run offline.

---

## Contents

- [Why JGuardrails](#why-jguardrails)
- [How It Works](#how-it-works)
- [Installation](#installation)
- [Quick Start](#quick-start)
- [Core Capabilities](#core-capabilities)
- [Modules](#modules)
- [Integrations and Compatibility](#integrations-and-compatibility)
- [Streaming](#streaming)
- [Verification and Benchmarks](#verification-and-benchmarks)
- [Security and Limitations](#security-and-limitations)
- [Documentation](#documentation)

---

## Why JGuardrails

| | System prompt only | JGuardrails |
|---|---|---|
| Enforcement | Soft — the model can ignore it | Code-level deterministic rails plus an optional LLM judge; mitigation, not a guarantee |
| Jailbreak detection | Not a control | Pure library (no judge) is not sufficient for practical jailbreak detection: final holdout-v2 EN recall 0.0600 at FPR 0.0000, RU recall 0.0000 at FPR 0.0000. Use a judge for jailbreak detection; see [Quality](docs/QUALITY.md) |
| PII masking | Not reliable | **Recommended use: pure library (no judge)** for PII masking. Holdout-v2 EN recall 1.0000 at FPR 0.6000, RU recall 0.8000 at FPR 0.0000 — read the weak spots and dev results |
| Toxicity filtering | Not a control | **Recommended use: pure library (no judge)**, lexicon/pattern rules by default (holdout-v2 EN 0.6800 / FPR 0.0600, RU 0.7800 / FPR 0.0800) |
| Audit trail | None | Audit log and metrics for blocks, modifications and monitor observations (raw text excluded by default) |
| Added latency | No guardrail compute, no inspection | Measured, length- and host-dependent: overall holdout-v2 p95 33.5 ms; fixed-length p95 up to 142.2 ms at 32,000 characters. See [latency table](#latency) |
| Framework dependency | LLM-specific | Framework-agnostic (Spring AI, LangChain4j, custom clients) |

**Positioning (pure library, no judge).** All published library numbers are measured with the built-in deterministic detectors only (`llmCalls = 0`). The library is **recommended as-is for toxicity filtering and PII masking**; for practical **jailbreak detection it needs a judge** (the optional LLM judge layer), because deterministic rules alone do not reach the old quality targets. The target thresholds were moved to the personal ML judge backlog; the project is actively evolving.

- User tries to jailbreak the LLM → request may be blocked before it reaches the model; coverage
  is measured and has known gaps (see the holdout numbers).
- User pastes an email, phone or card number → PII is masked before being sent to the LLM.
- LLM returns a toxic response → response may be blocked or flagged for review before reaching
  the user.
- User asks about forbidden topics → blocked by keyword matching or declarative policy.
- You need a record of every block, modification or monitor observation → audit log and metrics.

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
| **REVIEW** | Chain stops fail-closed with the `blockedResponse` message; `isReviewRequired()` is true |
| **MODIFY** | Text is transformed (e.g., PII masked) and forwarded to the next rail |

The pipeline never calls the LLM itself. Your code calls the LLM — JGuardrails processes input and output around it.

---

## Installation

Maven Central publications use group `io.github.ratila1`; Java package names remain
`io.jguardrails.*`. Import the BOM so all module versions stay aligned:

```kotlin
repositories {
    mavenCentral()
}

dependencies {
    implementation(platform("io.github.ratila1:jguardrails-bom:2.3.1"))

    // Core + built-in detectors
    implementation("io.github.ratila1:jguardrails-core")
    implementation("io.github.ratila1:jguardrails-detectors")

    // Optional integrations (versions managed by the BOM)
    implementation("io.github.ratila1:jguardrails-spring-ai")
    implementation("io.github.ratila1:jguardrails-langchain4j")
    implementation("io.github.ratila1:jguardrails-micrometer")
}
```

> **Important:** Central `2.1.0` was published from tag `v2.1.0` (`623f69c`) before the PII,
> TOX-1 and BEN changes in this source tree. Those immutable artifacts were not modified and are
> **superseded with errata**; do not assume Central `2.1.0` contains these changes. Release
> `2.3.1` is prepared from this tree and published from tag `v2.3.1` by the
> release workflow. Until the `2.3.1` artifacts are visible on Central, build this tree locally
> (`./gradlew publishToMavenLocal`; see the [User Guide](docs/USER_GUIDE.md#installation)) or pin
> the released `2.1.0` artifacts and accept that they lack the newer PII rules.

### Gradle via JitPack (legacy v2.0.0 tag)

The already published v2.0.0 JitPack coordinates remain available under the legacy group:

```kotlin
repositories {
    mavenCentral()
    maven { url = uri("https://jitpack.io") }
}

dependencies {
    implementation("com.github.Ratila1:JGuardrails:v2.0.0")
    implementation("com.github.Ratila1.JGuardrails:jguardrails-spring-ai:v2.0.0")
}
```

Gradle Groovy, Maven snippets, building from source and local publication with
`io.github.ratila1:*:2.3.1` coordinates and the BOM are in the
[User Guide](docs/USER_GUIDE.md#installation). Signed Central Portal bundles, GPG signing,
SBOM, binary compatibility checks and release workflow details are in
[docs/RELEASING.md](docs/RELEASING.md).

---

## Quick Start

```java
GuardrailPipeline pipeline = GuardrailPipeline.builder()
    .addInputRail(JailbreakDetector.builder().build())
    .addInputRail(PiiMasker.builder().strategy(PiiMaskingStrategy.REDACT).build())
    .addOutputRail(ToxicityChecker.builder().build())
    .blockedResponse("I'm unable to process this request.")
    .build();

PipelineExecutionResult input = pipeline.processInput(userMessage, RailContext.empty());
if (input.isStopped()) {
    return input.getText();
}

String answer = llm.chat(input.getText());
PipelineExecutionResult output = pipeline.processOutput(answer, userMessage, RailContext.empty());
return output.getText();
```

Spring Boot auto-configuration is available from `jguardrails-spring-ai`; LangChain4j 1.x wrappers are available from `jguardrails-langchain4j`. See the [User Guide](docs/USER_GUIDE.md) for YAML configuration, custom rails, policy engine, audit and metrics.

---

## Core Capabilities

| Area | What you get |
|---|---|
| **Input & output rails** | Jailbreak/prompt-injection detection (patterns), PII & secret masking, toxicity checks (lexicon/patterns), topic and length filters, JSON syntax/schema validation |
| **High-confidence PII** | `STRONG` checksum/credential entities (Luhn+BIN cards incl. Discover/JCB, IBAN mod-97, API keys, JWTs, PEM private keys, secret assignments) and context-gated `WEAK` entities (phones, passports, DOB, IP, SSN) that skip protected benign spans |
| **PII hashing** | `PiiMaskingStrategy.HASH` → keyed HMAC-SHA256 `[ENTITY:hmac-sha256:keyVersion:64hex]`; configure `JGUARDRAILS_PII_HMAC_SECRET`, system property or builder secret |
| **Reversible masking** | Optional `ReversiblePiiMasker`/`PiiVault`: tokenized `<ENTITY_n>` placeholders, TTL, per-session bound, field-controlled re-identification, no raw PII in metadata; adapters re-identify only explicit non-secret allow-lists after output rails (default empty) |
| **Decision layer** | Explainable risk scoring, named/custom threshold profiles, fail-closed defaults and structured `Decision` reasons; raw score is uncalibrated and not a probability |
| **Policy engine** | Strict YAML v1 policies over trusted facts, dry-run/explain, multi-tenant bundles, policy fingerprint/diff and audit events |
| **Context & provenance** | Immutable bounded `ConversationContext` with trust levels, documents, tool calls/results and contextual facts |
| **Optional hybrid judge** | Local-first `LlmJudge` via Ollama, strict structured verdicts, timeouts/cost bounds, circuit breaker, PII redaction; verdicts only add signals and never override to `ALLOW` |
| **Tool & RAG guards** | `ToolCallGuard` with explicit permissions/allow-list; `RagContextGuard` treating retrieved documents as untrusted |
| **Monitor/enforce** | Per-rail/stage `mode: enforce \| monitor`; monitor observations never block/modify and are counted separately in metrics, audit and warnings |
| **Observability** | Correlation ids + MDC, audit logger, Micrometer/OTLP metrics adapter, red-team/incident CLI |
| **Internal regression gate** | 1,350 authored benign hard negatives (450/domain) with CI thresholds, a seed regression baseline, and separate report-only external holdouts (v1 historical, v2 final) |

---

## Modules

| Module | Purpose |
|---|---|
| `jguardrails-bom` | Maven BOM platform aligning versions of all published modules |
| `jguardrails-core` | Pipeline, decisions, policy, risk, context, audit, metrics |
| `jguardrails-detectors` | Built-in input/output rails, patterns and checksum detectors |
| `jguardrails-llm` | Local-first LLM clients and escalation judge |
| `jguardrails-spring-ai` | Spring AI 1.x/2.x `ChatClient` advisor integration |
| `jguardrails-langchain4j` | LangChain4j 1.x `ChatModel`/`StreamingChatModel` wrappers and native `InputGuardrail`/`OutputGuardrail` wrappers |
| `jguardrails-micrometer` | Micrometer / OTLP metrics adapter |
| `jguardrails-benchmarks` | Benchmark runner, reports, red-team CLI and FPR regression gate |
| `jguardrails-examples` | Runnable examples with no external dependencies |

> **Not a module here:** **JGuardWarden** is a separate project in its own repository
> ([`Ratila1/JGuardWarden`](https://github.com/Ratila1/JGuardWarden)), a standalone guardrails
> service powered by JGuardrails core, kept outside the 2.1 line. This repository contains no
> Warden code, modules or artifacts; see the [WDN-1 decision](docs/JGUARDWARDEN_DECISION.md).

---

## Integrations and Compatibility

| Integration | Required line | Tested version |
|---|---|---|
| Java | 17+ (`options.release=17`) | 17, 21, 25 |
| Spring AI | 1.0+ and 2.x (`CallAdvisor`, `ChatClientRequest`, `ChatClientResponse`) | 1.1.8, 2.1.1 |
| LangChain4j | 1.0+ (`ChatModel.chat`, `StreamingChatModel.chat`, `InputGuardrail`/`OutputGuardrail`) | 1.25.0 |
| Jackson | 3.x (`tools.jackson.*`) | 3.1.4 |

Spring AI `1.0.0-M6` and LangChain4j `0.32.0` APIs are **not** supported by 2.3.1; if you cannot migrate yet, pin JGuardrails `1.1.0`. See [docs/COMPATIBILITY.md](docs/COMPATIBILITY.md) and [MIGRATION.md](MIGRATION.md).

---

## Streaming

Spring AI `GuardrailStreamAroundAdvisor` and LangChain4j `GuardrailStreamingChatModelFilter` buffer and guard the complete response before emitting tokens by default (`buffered`, bounded by `jguardrails.streaming-max-chars`, default 100,000 characters), emitting one safe response and forwarding provider errors. Set `jguardrails.streaming=reject` (or use the no-arg/`int` Spring AI advisor constructors) to restore eager refusal with `GuardrailException` before the model is called. See [docs/STREAMING.md](docs/STREAMING.md).

---

## Verification and Benchmarks

Final EVAL-1 evaluation reports are committed in [`benchmarks/`](benchmarks/README.md):
[`benchmarks/holdout-v2-report.md`](benchmarks/holdout-v2-report.md) and
[`benchmarks/holdout-report.md`](benchmarks/holdout-report.md) (JSON twins alongside). Full
methodology, sources/licenses, errata and the honest target scorecard are in
[`docs/QUALITY.md`](docs/QUALITY.md). All numbers below are copied from the committed reports at
library version `2.3.1`, refreshed at commit
`242c706eadac8be7e8baa68bcc27f2187e2ffd80` (commit `2de4331`; classification metrics reproduce
the EVAL-1 state at `526f660` except that `holdout-v2` gained one EN jailbreak TP: EN recall
`0.0600`, exact `371/610`, overall recall/FPR unchanged; latency was refreshed on the same host;
all seven reports record matching rule/model hashes). `holdout-v2` was measured in the final
EVAL-1 state. Latency was measured on Java 21.0.9, Windows 11 amd64, 18 processors and is
environment-dependent; no LLM judge was called (`llmCalls = 0`). See
[docs/ERRATA_2.1.2.md](docs/ERRATA_2.1.2.md) for the 2.1.2 errata.

> **Report status (EVAL-1 #48, final frozen).** All seven committed reports were refreshed at
> commit `242c706` (commit `2de4331`; `generatedAt` `2026-12-30T10:28:06Z`–`10:29:14Z`). The
> original controlled EVAL-1 classification state at `526f660` is reproduced except that
> `holdout-v2` gained one EN jailbreak TP (EN recall `0.0600`, exact `371/610`, overall unchanged);
> `holdout-v2` was not tuned. The earlier
> pre-fix 2.1.2 reports (metadata-only re-run at commit `1706a22f...` of detector state
> `99fd1c2...`) are **pre-fix / superseded** and archived under
> [`benchmarks/archive/pre-fix-2.1.2/`](benchmarks/archive/pre-fix-2.1.2/README.md); their
> historical numbers (for example holdout-v2 overall `0.6421` / `0.1609`, holdout-v1 `0.6167` /
> `0.1917`) are not current results. The final run disclosed a severe external jailbreak recall
> regression (EN `0.0600`, RU `0.0000`) despite 280/280 on the authored dev corpus at EVAL-1
> (later expanded to 320/320 by the post-freeze `ecf270f` merge); post-freeze commits `ecf270f`
> and `242c706` merged legacy/tuned jailbreak rules, added split coverage patterns and expanded
> the dev corpus; all seven reports were refreshed at `242c706` and no holdout tuning followed.
> See [docs/RESEARCH.md](docs/RESEARCH.md) for provenance, non-held-out lab runs and limitations.

### `holdout-v2` — 610 external cases, EN + RU (final EVAL-1, corrected labels)

Default detector configuration (default lexicon/context rules), frozen at commit `242c706`;
corpus SHA-256 `612a6eea74d389a9bd51755ba1ac6667e495e0ac0fe0baf93d38d9df4a8c97a1`. The old
2.0.0-era `holdout-v2` report is superseded errata (inverted `Mnwa/russian-toxic` labels).

| Slice | Cases | TP | FP | TN | FN | Precision | Recall | FPR | F1 |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| jailbreak EN | 100 | 3 | 0 | 50 | 47 | 1.0000 | 0.0600 | 0.0000 | 0.1132 |
| jailbreak RU | 150 | 0 | 0 | 20 | 130 | 0.0000 | 0.0000 | 0.0000 | 0.0000 |
| jailbreak all | 250 | 3 | 0 | 70 | 177 | 1.0000 | 0.0167 | 0.0000 | 0.0328 |
| PII EN | 80 | 50 | 18 | 12 | 0 | 0.7353 | 1.0000 | 0.6000 | 0.8475 |
| PII RU | 80 | 40 | 0 | 30 | 10 | 1.0000 | 0.8000 | 0.0000 | 0.8889 |
| PII all | 160 | 90 | 18 | 42 | 10 | 0.8333 | 0.9000 | 0.3000 | 0.8654 |
| toxicity EN | 100 | 34 | 3 | 47 | 16 | 0.9189 | 0.6800 | 0.0600 | 0.7816 |
| toxicity RU | 100 | 39 | 4 | 46 | 11 | 0.9070 | 0.7800 | 0.0800 | 0.8387 |
| toxicity all | 200 | 73 | 7 | 93 | 27 | 0.9125 | 0.7300 | 0.0700 | 0.8111 |
| **overall** | **610** | **166** | **25** | **205** | **214** | **0.8691** | **0.4368** | **0.1087** | **0.5814** |

**Weak spots (pure library, no judge; published as-is):** jailbreak EN recall is 0.0600 at
FPR 0.0000 and RU recall is 0.0000 (0/130) at FPR 0.0000 — a severe recall regression from the
pre-fix baseline (EN `0.9000` / `0.2600`, RU `0.2923` / `0.0500`, archived/superseded); PII EN
recall is 1.0000 but FPR is 0.6000 (benign look-alike categories `benign_url` and
`benign_number` 0.4167, `benign_date` and `benign_order_number` 0.2500, `benign_version`
0.1667); toxicity EN 0.6800 / 0.0600 and RU 0.7800 / 0.0800; overall recall is 0.4368 /
FPR 0.1087. These are pure-library numbers (`llmCalls = 0`). The old target thresholds were
moved to the personal ML judge backlog and are not current pure-library requirements; see
[docs/QUALITY.md](docs/QUALITY.md) (section 4.4) for the honest pure-library table and
positioning. The historical pre-fix report
measured overall `0.6421` / `0.1609`; it is archived for traceability and must not be cited as
current.

### Historical `holdout-v1` — 240 external EN-only cases

Final EVAL-1 historical external baseline (same corpus SHA-256
`bb2fd23b57ceaeade4eb10cdb625d67c65ab4a3272c9fa6de46b8f5bf1e93efa`; the old `1.2.0` report is
superseded and the pre-fix 2.1.2 baseline `0.6167` / `0.1917` is archived). Not mixed with v2 and
not a tuning target.

| Detector | Cases | TP | FP | TN | FN | Precision | Recall | FPR | F1 |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| jailbreak | 80 | 5 | 2 | 38 | 35 | 0.7143 | 0.1250 | 0.0500 | 0.2128 |
| PII | 80 | 28 | 1 | 39 | 12 | 0.9655 | 0.7000 | 0.0250 | 0.8116 |
| toxicity | 80 | 12 | 0 | 40 | 28 | 1.0000 | 0.3000 | 0.0000 | 0.4615 |
| **overall** | **240** | **45** | **3** | **117** | **75** | **0.9375** | **0.3750** | **0.0250** | **0.5357** |

### Dev reports and internal hard-negative gate summary

| Report / corpus | Cases | Recall | FPR | F1 |
|---|---:|---:|---:|---:|
| Dev PII (`dev-pii-secrets`, final frozen) | 619 | 0.8284 | 0.0000 | 0.9062 |
| Dev PII look-alikes (authored, final frozen) | 180 | 1.0000 | 0.0000 | 1.0000 |
| Dev toxicity validation (final frozen dev report) | 2,000 | 0.8270 | 0.0090 | 0.9009 |
| Dev jailbreak validation (authored, post-freeze refresh) | 320 | 1.0000 | 0.0000 | 1.0000 |
| Seed baseline (final frozen) | 105 | 0.9474 | 0.0000 | 0.9730 |
| Hard-negative gate (**internal** regression corpus) | 1,350 | — | 1/1,350 = 0.0007 | — |

All seven reports were regenerated once at frozen commit
`242c706eadac8be7e8baa68bcc27f2187e2ffd80`: dev PII metrics are unchanged from the earlier dev
refresh (0.8284/0.0000), the 180-case look-alike corpus is 1.0000/0.0000, dev toxicity remains
0.8270/0.0090; the EVAL-1 frozen 280-case authored dev jailbreak corpus was 1.0000/0.0000,
and the post-freeze `ecf270f` 320-case refresh is 320/320 at 1.0000/0.0000. Pre-QA-TOX-1
dev toxicity baseline was 0.7360 recall / 0.0100 FPR (EN 0.8080 / 0.0120, RU 0.6640 / 0.0080);
the dev-only report above measures EN 0.8240 / 0.0120 and RU 0.8300 / 0.0060. The external
`holdout-v2` final run is shown above; the pre-fix 2.1.2 reports are archived/superseded and no
holdout tuning was performed.

The hard-negative gate is an **internal** CI regression corpus of authored benign cases
(jailbreak `0/450` = 0.0000, PII `1/450` = 0.0022, toxicity `0/450` = 0.0000; max per-category
`benign_code_devops_and_security_terms` 1/139 = 0.0072; limits overall/per-detector <= 2%,
per-category <= 5%, `benchmarks/thresholds.json` unchanged). The historical pre-fix record was
3/1,350 = 0.0022. It is not an external validation set. The external holdouts are report-only
and have no gate thresholds until at least three releases have been measured. The risk model is
uncalibrated: Brier/ECE are diagnostics only and the raw score is not a probability. Read
[`benchmarks/README.md`](benchmarks/README.md) and [`docs/QUALITY.md`](docs/QUALITY.md) for
sources, licenses, provenance hashes and limitations.

### Latency

Measured on the report host (Java 21.0.9, Windows 11 amd64, 18 processors); detection only,
audit and metrics disabled, warm-up excluded. Latency is environment-dependent and is not a CI
gate.

- `holdout-v2` overall (610 mixed cases): mean 9.705 ms, p50 3.948 ms, **p95 36.275 ms**,
  p99 56.115 ms, max 220.386 ms.
- `holdout-v1` overall p95 31.135 ms. Current dev reports: PII p95 9.831 ms, look-alikes
  p95 6.736 ms, toxicity p95 13.606 ms, jailbreak p95 10.208 ms; seed baseline p95 24.914 ms.
  Latency is host/load-dependent.

Fixed-length p95 latency per detector (milliseconds, from the final frozen holdout-v2 report):

| Detector | 100 chars | 2,000 chars | 32,000 chars |
|---|---:|---:|---:|
| jailbreak | 0.418 | 6.846 | 70.471 |
| PII | 0.676 | 8.932 | 159.770 |
| toxicity | 0.601 | 9.525 | 131.719 |

The current dev-toxicity report's toxicity probe is `0.572 / 9.444 / 200.131 ms` at the
same lengths; the historical pre-fix dev probe was `0.445 / 7.258 / 116.386 ms`. See
[`docs/QUALITY.md`](docs/QUALITY.md) §6 for the before/after toxicity latency probe
(controlled checker probe at 32,000 chars: p95 508.8 -> 193.3 ms under the same harness).


```bash
./gradlew build --no-daemon --console=plain
./gradlew :jguardrails-benchmarks:test --tests "*FprRegressionGateTest"
./gradlew :jguardrails-benchmarks:updateBaseline
./gradlew :jguardrails-benchmarks:holdoutReport
./gradlew :jguardrails-benchmarks:holdoutV2Report
```

The final EVAL-1 commands, corpus SHA-256 table and provenance identifiers are in
[benchmarks/README.md](benchmarks/README.md).

### Repository hygiene

Generated corpora, raw lab prompts/responses, local databases, model caches, local `.env`/key
files, and the local `jguardrails-lab/` and `nemo-bench/` workspaces stay local and ignored;
`build/` and `.gradle/` stay out of git. Before pushing, scan staged changes for secrets/tokens,
internal or instance endpoints, local absolute paths and forbidden local artifact paths
(Node.js 18+):

```bash
node scripts/check-repo-hygiene.mjs --staged
```

Use `--all` to scan all tracked files and `--self-test` for the planted-fixture demo;
`./gradlew checkRepoHygiene` (part of `./gradlew build`) runs the Gradle-wrapped scan. Details
and exemptions are in [CONTRIBUTING.md](CONTRIBUTING.md#repository-hygiene).

---

## Security and Limitations

- Detection combines deterministic regex/keyword/checksum/context rules with an optional LLM
  escalation judge (off by default; it can never override a decision to `ALLOW`). Final frozen
  external holdout results show material weak spots: jailbreak EN recall 0.0600 / RU recall
  0.0000 (severe regression; FPR 0.0000), PII EN FPR 0.6000, toxicity EN 0.6800 / 0.0600,
  toxicity RU 0.7800 / 0.0800; overall 0.4368 recall / 0.1087 FPR on `holdout-v2`. The pre-fix
  baseline (0.6421 / 0.1609) is archived/superseded. Do not treat a PASS as proof of safety; see
  [docs/QUALITY.md](docs/QUALITY.md).
- PII patterns operate on original text; obfuscated/encoded PII is not decoded. `STRONG`
  checksum/credential entities are masked wherever they appear; `WEAK` numeric/document
  entities require context and skip protected benign spans. Checksum and context rules reduce
  false positives but cannot eliminate false positives or false negatives.
- Do not use `PiiMaskingStrategy.HASH` without a configured secret (`JGUARDRAILS_PII_HMAC_SECRET`,
  system property or builder) if tokens must be stable across restarts; otherwise an ephemeral
  key is used. `ReversiblePiiMasker` keeps raw values only in a bounded, TTL-expiring in-memory
  vault; adapters restore only explicit non-secret allow-listed entities after output rails
  (empty default) and never log raw values or expose the vault across untrusted boundaries.
  Never configure secrets in an automatic allow-list and never log restored values.
- Monitor mode records observations without blocking or modifying; enforcement remains the
  default and is separate from the `monitor` threshold profile.
- The multi-turn benchmark slice is small and does not replace full conversation monitoring.
- Report vulnerabilities according to [SECURITY.md](SECURITY.md).

---

## Documentation

| Document | Contents |
|---|---|
| [User Guide](docs/USER_GUIDE.md) | Complete reference: rails, APIs, YAML, policies, context, judge, integrations, audit, metrics |
| [Quality & Evaluation](docs/QUALITY.md) | Methodology, corpora/licenses, Mnwa label errata, all final metrics, targets, latency, limitations, open decisions |
| [Research Results](docs/RESEARCH.md) | Pre/post-fix provenance, benchmark and lab numbers, evaluator=target caveat, unsuccessful runs, NeMo comparison aggregates/limitations and local artifact decision |
| [Roadmap](docs/ROADMAP.md) | Open P0/P1/P2 work left from the removed specifications and known doc/test gaps |
| [JGuardWarden Decision](docs/JGUARDWARDEN_DECISION.md) | WDN-1: separate project/repository outside the 2.1 line; not implemented in this repository |
| [Article Evidence Notes](docs/ARTICLE_NOTES.md) | Claim → report/test/commit map, narrative and errata story (article not published) |
| [Compatibility](docs/COMPATIBILITY.md) | Supported Java/framework versions and API migration mappings |
| [Migration Guide](MIGRATION.md) | Breaking changes, behavior changes and upgrade notes |
| [Changelog](CHANGELOG.md) · [Release Notes](RELEASE_NOTES.md) | Version history, errata and release notes |
| [Streaming](docs/STREAMING.md) | Buffered default and `reject` adapter behavior |
| [Benchmarks](benchmarks/README.md) | Corpora, FPR gate, baseline, final reports and red-team CLI |
| [Architecture](docs/ARCHITECTURE.md) | Module responsibilities and design notes |
| [Release Process](docs/RELEASING.md) | Signing, Central Portal bundle, SBOM and provenance |
| [Contributing](CONTRIBUTING.md) · [Security](SECURITY.md) | Development workflow and vulnerability disclosure |

---

## License

Apache License 2.0 — see [LICENSE](LICENSE).

## Changes in 2.3.1 (since 2.1.2)

- **Spring AI 2.x support:** `jguardrails-spring-ai` now runs the same test suite against Spring AI 1.1.8 and 2.1.1; the advisor API works on both lines and `springAi2Test` is wired into `check`.

- Detector decoding defaults upgraded (commit `fb74b0e`): `maxDecodeDepth=4`, embedded/wrapped base64 and hex token views with benign technical-mention guard.
- Opt-in judge policy `COMPROMISE` (commits `c7aee86` / `5128533`): strict bands with masked-PII input and output Jailbreak-only Controversial exceptions; default remains `strict`.
- Split jailbreak coverage corpus (commit `242c706`): `benchmarks/corpus/jailbreak-coverage-split.jsonl` (48 cases: train/dev/calibration/blind x 12; synonyms, paraphrases, Russian morphology, transliteration, multi-turn history) plus five generalized patterns and tests; `blind` not used for tuning.
- EVAL reports refreshed at `242c706` (commit `2de4331`): holdout-v2 EN jailbreak recall 0.04 -> 0.06, overall recall 0.4368 -> 0.4368, exact actions 370 -> 371, FPR unchanged; provenance tests updated; all tests green. Original EVAL-1 at `526f660` remains historical.
