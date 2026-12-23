# JGuardrails

JGuardrails is a Java guardrail library for LLM applications. It runs deterministic
pattern, checksum and context checks on input and output text before messages reach a model
or a user, then combines findings through an explainable risk and policy decision engine.

**Current version:** 1.1.1 · **Java:** 17+ (CI: 17, 21, 25) · **License:** Apache-2.0

## What it provides

- Input and output rails: prompt-injection/jailbreak detection, PII and secret masking,
  toxicity checks, topic/length filters, JSON syntax/schema validation.
- Structural validation for PII: Luhn + BIN for cards, IBAN mod-97, IPv4/IPv6 (including
  compressed forms), phone/version/order-ID disambiguation, birth-context dates, API keys,
  JWTs and PEM private keys.
- Keyed HMAC-SHA256 PII hashing with key-version labels and secret aliases.
- Optional reversible session-scoped PII vault (`ReversiblePiiMasker`/`PiiVault`) with
  tokenized placeholders, TTL, bounded storage and field-controlled re-identification.
- Per-rail/stage `monitor` and `enforce` modes: monitor observations never block or modify,
  but are counted separately in metrics, audit and result warnings.
- Risk scoring, threshold profiles, declarative policies, structured conversation context,
  an optional local-first LLM escalation judge, tool-call and RAG guards.
- Spring AI 1.x (`CallAdvisor`/`StreamAdvisor`) and LangChain4j 1.x (`ChatModel`/
  `StreamingChatModel`) adapters.
- A hard-negative false-positive regression corpus and CI gate, plus a reproducible
  benchmark/baseline harness.

## Modules

| Module | Purpose |
|---|---|
| `jguardrails-core` | Pipeline, decisions, policy, risk, context, audit, metrics |
| `jguardrails-detectors` | Built-in input/output rails and patterns |
| `jguardrails-llm` | Local-first LLM clients and escalation judge |
| `jguardrails-spring-ai` | Spring AI 1.x ChatClient advisor integration |
| `jguardrails-langchain4j` | LangChain4j 1.x ChatModel/StreamingChatModel wrappers |
| `jguardrails-micrometer` | Micrometer/OTLP metrics adapter |
| `jguardrails-benchmarks` | Benchmark runner, red-team CLI and FPR gate |

## Installation

Published artifacts use Maven Central coordinates under `io.jguardrails`:

```kotlin
dependencies {
    implementation("io.jguardrails:jguardrails-core:1.1.1")
    implementation("io.jguardrails:jguardrails-detectors:1.1.1")
    // optional integrations:
    implementation("io.jguardrails:jguardrails-spring-ai:1.1.1")
    implementation("io.jguardrails:jguardrails-langchain4j:1.1.1")
    implementation("io.jguardrails:jguardrails-micrometer:1.1.1")
}
```

Release bundles are signed, include sources/javadoc jars, a CycloneDX SBOM and SHA-256
checksums; see [`docs/RELEASING.md`](docs/RELEASING.md).

## Quick start

```java
GuardrailPipeline pipeline = GuardrailPipeline.builder()
    .addInputRail(JailbreakDetector.builder().build())
    .addInputRail(PiiMasker.builder().strategy(PiiMaskingStrategy.REDACT).build())
    .addOutputRail(ToxicityChecker.builder().build())
    .blockedResponse("I can't process this request.")
    .build();

PipelineExecutionResult input = pipeline.processInput(userMessage, RailContext.empty());
if (input.isStopped()) {
    return input.getText();
}
String answer = llm.chat(input.getText());
return pipeline.processOutput(answer, userMessage, RailContext.empty()).getText();
```

Spring Boot auto-configuration is available from `jguardrails-spring-ai`; LangChain4j 1.x
wrappers are available from `jguardrails-langchain4j`.

## Compatibility

| Integration | Required line | Tested version |
|---|---|---|
| Spring AI | 1.0+ (`CallAdvisor`, `ChatClientRequest`, `ChatClientResponse`) | 1.1.8 |
| LangChain4j | 1.0+ (`ChatModel.chat`, `StreamingChatModel.chat`) | 1.25.0 |
| Jackson | 3.x (`tools.jackson.*`) | 3.1.4 |

Spring AI `1.0.0-M6` and LangChain4j `0.32.0` APIs are **not** supported by this release.
See [`docs/COMPATIBILITY.md`](docs/COMPATIBILITY.md) and [`MIGRATION.md`](MIGRATION.md).

## Streaming

Streaming is intentionally **blocking-only** with guardrails enabled. Both adapters fail closed
before the model is called; use blocking calls, or buffer/validate in application code. See
[`docs/STREAMING.md`](docs/STREAMING.md).

## Verification and benchmarks

The build runs unit tests and the hard-negative FPR regression gate (`benchmarks/thresholds.json`):

- Hard-negative corpus: 450 benign cases per risk domain (jailbreak, PII, toxicity).
- Gate thresholds: overall and per-detector FPR <= 2%, per-category FPR <= 5%.
- Seed benchmark: 105 cases, updated in `benchmarks/baseline.json` / `benchmarks/baseline.md`.
- Brier/ECE are diagnostics; the risk model is not yet a calibrated probability model.

```bash
./gradlew build --no-daemon --console=plain
./gradlew :jguardrails-benchmarks:test --tests "*FprRegressionGateTest"
./gradlew :jguardrails-benchmarks:updateBaseline
```

## Security and limitations

- Detection is regex/keyword/checksum based; it is not a substitute for a dedicated
  ML classifier. An optional LLM escalation judge exists but is off by default.
- PII patterns operate on original text; false positives and false negatives remain possible
  on unusual formats. Review `benchmarks/corpus/seed.jsonl` and the hard-negative corpus.
- Multi-turn benchmark cases use `ContextualProvenanceStage` with structured conversation
  history; the slice is small and does not replace full conversation monitoring.
- Do not use `PiiMaskingStrategy.HASH` without configuring `JGUARDRAILS_PII_HMAC_SECRET`
  (or a builder secret) if tokens must be stable across restarts.
- Report vulnerabilities according to [`SECURITY.md`](SECURITY.md).

## Documentation

- [User guide](docs/USER_GUIDE.md) — detailed configuration and API reference
- [Migration guide](MIGRATION.md)
- [Changelog](CHANGELOG.md) and [release notes](RELEASE_NOTES.md)
- [Compatibility matrix](docs/COMPATIBILITY.md)
- [Streaming positioning](docs/STREAMING.md)
- [Release process](docs/RELEASING.md)
- [Architecture notes](docs/ARCHITECTURE.md)
- [Contributing](CONTRIBUTING.md)
