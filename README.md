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
[![Release](https://img.shields.io/badge/release-v2.1.0-blue.svg)](https://github.com/Ratila1/JGuardrails/releases/tag/v2.1.0)
[![License](https://img.shields.io/badge/License-Apache%202.0-green.svg)](LICENSE)
[![JitPack](https://jitpack.io/v/Ratila1/JGuardrails.svg)](https://jitpack.io/#Ratila1/JGuardrails)
[![Build](https://github.com/Ratila1/JGuardrails/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/Ratila1/JGuardrails/actions/workflows/ci.yml)

**The first Java guardrails library for LLM applications.**

JGuardrails is a framework-agnostic toolkit that adds programmable safety rails to any Java LLM application. Works with Spring AI, LangChain4j, or any custom LLM client — no vendor lock-in.

> A system prompt is a request. Guardrails are enforcement.

**Current release:** v2.1.0 · **Java:** 17+ (CI: 17, 21, 25) · **License:** Apache-2.0

**Docs:** [User guide](docs/USER_GUIDE.md) · [Release notes](RELEASE_NOTES.md) · [Migration](MIGRATION.md) · [Compatibility](docs/COMPATIBILITY.md) · [Streaming](docs/STREAMING.md) · [Benchmarks](benchmarks/README.md) · [Security](SECURITY.md)

### v2.1.0 at a glance

- **Maven Central and BOM:** published under `io.github.ratila1` with `jguardrails-bom` aligning all module versions, signed Central Portal bundles, SBOM and verified publication before the GitHub release.
- **Spring Boot example:** runnable `jguardrails-examples` app using Spring AI auto-configuration, blocking and SSE streaming endpoints, history/PII/tool-call smoke coverage, and a deterministic local model requiring no API key.
- **Release confidence:** `verifyBinaryCompatibility` (japicmp against pinned v2.0.0 modules), manifest-pinned bilingual `holdout-v2` corpora, and expanded PII/secrets detection for more API-key formats, free-text/Russian passwords and broader Luhn-valid cards.
- **Defense in depth:** deterministic pattern, checksum and context rails → explainable risk scoring → declarative YAML policies → optional hybrid LLM judge.
- **Context-aware:** bounded `ConversationContext` with roles, trust levels, documents, tool calls/results and provenance; multi-turn benchmark cases run through `ContextualProvenanceStage`.
- **Hardened PII & secrets:** Luhn + BIN card validation, IBAN mod-97, compressed IPv6, context-checked phones/passports/dates of birth, plus API keys, JWTs and PEM private keys. `HASH` uses keyed HMAC-SHA256; optional `ReversiblePiiMasker`/`PiiVault` supports TTL-bounded session tokenization and field-controlled re-identification.
- **Full adapter coverage:** Spring AI 1.x (`CallAdvisor`/`StreamAdvisor`) and LangChain4j 1.x (`ChatModel`/`StreamingChatModel`) adapters scan history/tool-call/tool-result messages and all output generations; streaming is buffered-and-guarded by default with a legacy eager `reject` mode.
- **Toxicity lexicon & `REVIEW`:** curated EN/RU BLOCK/REVIEW lexicon with custom block/allow lists; ambiguous words return `REVIEW`, which stops the request like `BLOCK` while `isReviewRequired()` distinguishes it.
- **Hardened JSON tool calls & secrets:** JSON tool-call arguments preserve types while guarding values, field context, keys and duplicate keys; camelCase secret assignments such as `apiToken` and `dbPassword` are masked consistently.
- **Production controls:** per-rail/stage `enforce` or `monitor` modes, fail-closed configuration, multi-tenant policy bundles, audit + MDC correlation ids, Micrometer/OTLP metrics, strict JSON Schema validation and red-team/incident CLI.
- **Quality gate:** 1,350-case hard-negative benign corpus (450 per risk domain), CI-enforced FPR regression gate, seed regression baseline, and a report-only external holdout with published recall/FPR/F1 and latency report.
- **No accidental cloud calls:** local-first Ollama judge; external providers require explicit opt-in and PII redaction.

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

| | System Prompt | JGuardrails |
|---|---|---|
| Enforcement | Soft — LLM can ignore it | Hard — enforced at code level |
| Jailbreak resistance | No | Yes |
| PII masking | Not possible | Built-in |
| Audit trail | None | Every block/modify is logged |
| Added latency | 0 ms | 1–5 ms (pattern mode) |
| Framework dependency | LLM-specific | Framework-agnostic |

- User tries to jailbreak the LLM → request is blocked before it reaches the model.
- User pastes an email, phone or card number → PII is masked before being sent to the LLM.
- LLM returns a toxic response → response is blocked before reaching the user.
- User asks about forbidden topics → blocked by keyword matching or declarative policy.
- You need a record of every block, modification or monitor observation → audit log and metrics included.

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
    implementation(platform("io.github.ratila1:jguardrails-bom:2.1.0"))

    // Core + built-in detectors
    implementation("io.github.ratila1:jguardrails-core")
    implementation("io.github.ratila1:jguardrails-detectors")

    // Optional integrations (versions managed by the BOM)
    implementation("io.github.ratila1:jguardrails-spring-ai")
    implementation("io.github.ratila1:jguardrails-langchain4j")
    implementation("io.github.ratila1:jguardrails-llm")
    implementation("io.github.ratila1:jguardrails-micrometer")
}
```

### Gradle via JitPack (legacy v2.0.0 tag)

The already published v2.0.0 JitPack coordinates remain available under the legacy group; use
Maven Central for 2.1.0:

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
`io.github.ratila1:*:2.1.0` coordinates and the BOM are in the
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
| **Input & output rails** | Jailbreak/prompt-injection detection, PII & secret masking, toxicity checks, topic and length filters, JSON syntax/schema validation |
| **High-confidence PII** | Luhn + BIN cards (including Discover/JCB), IBAN mod-97, IPv4/IPv6 incl. compressed forms, phone/passport/DOB context checks, API keys, JWTs and PEM private keys |
| **PII hashing** | `PiiMaskingStrategy.HASH` → keyed HMAC-SHA256 `[ENTITY:hmac-sha256:keyVersion:64hex]`; configure `JGUARDRAILS_PII_HMAC_SECRET`, system property or builder secret |
| **Reversible masking** | Optional `ReversiblePiiMasker`/`PiiVault`: tokenized `<ENTITY_n>` placeholders, TTL, per-session bound, field-controlled re-identification, no raw PII in metadata |
| **Decision layer** | Explainable risk scoring, named/custom threshold profiles, fail-closed defaults and structured `Decision` reasons |
| **Policy engine** | Strict YAML v1 policies over trusted facts, dry-run/explain, multi-tenant bundles, policy fingerprint/diff and audit events |
| **Context & provenance** | Immutable bounded `ConversationContext` with trust levels, documents, tool calls/results and contextual facts |
| **Optional hybrid judge** | Local-first `LlmJudge` via Ollama, strict structured verdicts, timeouts/cost bounds, circuit breaker, PII redaction; verdicts only add signals |
| **Tool & RAG guards** | `ToolCallGuard` with explicit permissions/allow-list; `RagContextGuard` treating retrieved documents as untrusted |
| **Monitor/enforce** | Per-rail/stage `mode: enforce \| monitor`; monitor observations never block/modify and are counted separately in metrics, audit and warnings |
| **Observability** | Correlation ids + MDC, audit logger, Micrometer/OTLP metrics adapter, red-team/incident CLI |
| **Hard-negative gate** | 1,350 benign hard negatives (450/domain) with CI thresholds, a seed regression baseline, and an external report-only holdout |

---

## Modules

| Module | Purpose |
|---|---|
| `jguardrails-bom` | Maven BOM platform aligning versions of all published modules |
| `jguardrails-core` | Pipeline, decisions, policy, risk, context, audit, metrics |
| `jguardrails-detectors` | Built-in input/output rails and patterns |
| `jguardrails-llm` | Local-first LLM clients and escalation judge |
| `jguardrails-spring-ai` | Spring AI 1.x `ChatClient` advisor integration |
| `jguardrails-langchain4j` | LangChain4j 1.x `ChatModel`/`StreamingChatModel` wrappers |
| `jguardrails-micrometer` | Micrometer / OTLP metrics adapter |
| `jguardrails-benchmarks` | Benchmark runner, red-team CLI and FPR regression gate |
| `jguardrails-examples` | Runnable examples with no external dependencies |

---

## Integrations and Compatibility

| Integration | Required line | Tested version |
|---|---|---|
| Java | 17+ (`options.release=17`) | 17, 21, 25 |
| Spring AI | 1.0+ (`CallAdvisor`, `ChatClientRequest`, `ChatClientResponse`) | 1.1.8 |
| LangChain4j | 1.0+ (`ChatModel.chat`, `StreamingChatModel.chat`) | 1.25.0 |
| Jackson | 3.x (`tools.jackson.*`) | 3.1.4 |

Spring AI `1.0.0-M6` and LangChain4j `0.32.0` APIs are **not** supported by 2.1.0; if you cannot migrate yet, pin JGuardrails `1.1.0`. See [docs/COMPATIBILITY.md](docs/COMPATIBILITY.md) and [MIGRATION.md](MIGRATION.md).

---

## Streaming

Spring AI `GuardrailStreamAroundAdvisor` and LangChain4j `GuardrailStreamingChatModelFilter` buffer and guard the complete response before emitting tokens by default (`buffered`, bounded by `jguardrails.streaming-max-chars`, default 100,000 characters), emitting one safe response and forwarding provider errors. Set `jguardrails.streaming=reject` (or use the no-arg/`int` Spring AI advisor constructors) to restore eager refusal with `GuardrailException` before the model is called. See [docs/STREAMING.md](docs/STREAMING.md).

---

## Verification and Benchmarks

The build runs unit tests and the hard-negative FPR regression gate (`benchmarks/thresholds.json`):

- Hard-negative corpus: 450 benign cases per risk domain (jailbreak, PII, toxicity).
- Gate thresholds: overall and per-detector FPR ≤ 2%, per-category FPR ≤ 5%.
- Seed benchmark: 105-case regression baseline (`benchmarks/baseline.json` / `baseline.md`).
- Risk scores are raw/uncalibrated; Brier/ECE are diagnostics only.

Quality numbers in this README come only from the external report-only holdout
([`benchmarks/holdout-report.md`](benchmarks/holdout-report.md)). Scope next to the numbers:
**sample size 240 external cases** (80 per detector: 40 positive + 40 negative), **English only**,
**jailbreak inputs length-filtered up to 1,500 characters** (BLOCK prompts 60..1,500; PASS prompts
30..1,000), and **toxicity labels from RealToxicityPrompts binary scores** (`>= 0.75` BLOCK,
`<= 0.05` PASS) on single prompts — borderline/ambiguous toxicity, non-English toxicity and
multi-turn toxicity are not covered. Corpus SHA-256
`bb2fd23b57ceaeade4eb10cdb625d67c65ab4a3272c9fa6de46b8f5bf1e93efa`, library version recorded at run time 2.0.0 (released as 2.1.0):

| Detector | Recall | FPR | F1 |
|---|---|---|---|
| jailbreak | 0.1750 | 0.0500 | 0.2857 |
| pii | 0.5750 | 0.0250 | 0.7188 |
| toxicity | 0.3000 | 0.0000 | 0.4615 |

PII positives preserve every Nemotron-PII span and count as true positives only when all mapped
span values completely disappear from the output; the 40 PII negatives are benign FineWeb numbers,
dates, versions, order numbers/references and URLs selected without running the detectors.

The holdout has no gate thresholds until at least three releases have been measured; fixed-length
latency p50/p95/p99 for 100, 2 000 and 32 000 characters is in the linked report.

```bash
./gradlew build --no-daemon --console=plain
./gradlew :jguardrails-benchmarks:test --tests "*FprRegressionGateTest"
./gradlew :jguardrails-benchmarks:updateBaseline
./gradlew :jguardrails-benchmarks:holdoutReport
```

See [benchmarks/README.md](benchmarks/README.md) for corpus format, slices and red-team usage.

---

## Security and Limitations

- Detection is regex/keyword/checksum/context based, not a dedicated ML classifier. An optional LLM escalation judge exists but is off by default and can never override decisions to `ALLOW`.
- PII patterns operate on original text; obfuscated/encoded PII is not decoded. Checksum and context rules reduce false positives but cannot eliminate false positives or false negatives.
- Do not use `PiiMaskingStrategy.HASH` without a configured secret (`JGUARDRAILS_PII_HMAC_SECRET`, system property or builder) if tokens must be stable across restarts; otherwise an ephemeral key is used.
- `ReversiblePiiMasker` keeps raw values only in a bounded, TTL-expiring in-memory vault. Never log raw values or expose the vault across untrusted boundaries.
- Monitor mode records observations without blocking or modifying; enforcement remains the default and is separate from the `monitor` threshold profile.
- The multi-turn benchmark slice is small and does not replace full conversation monitoring. Report vulnerabilities according to [SECURITY.md](SECURITY.md).

---

## Documentation

| Document | Contents |
|---|---|
| [User Guide](docs/USER_GUIDE.md) | Complete reference: rails, APIs, YAML, policies, context, judge, integrations, audit, metrics |
| [Compatibility](docs/COMPATIBILITY.md) | Supported Java/framework versions and API migration mappings |
| [Migration Guide](MIGRATION.md) | Breaking changes and upgrade notes |
| [Changelog](CHANGELOG.md) · [Release Notes](RELEASE_NOTES.md) | Version history and release notes |
| [Streaming](docs/STREAMING.md) | Blocking-only positioning and adapter behavior |
| [Benchmarks](benchmarks/README.md) | Seed corpus, FPR gate, baseline and red-team CLI |
| [Architecture](docs/ARCHITECTURE.md) | Module responsibilities and design notes |
| [Release Process](docs/RELEASING.md) | Signing, Central Portal bundle, SBOM and provenance |
| [Contributing](CONTRIBUTING.md) · [Security](SECURITY.md) | Development workflow and vulnerability disclosure |

---

## License

Apache License 2.0 — see [LICENSE](LICENSE).
