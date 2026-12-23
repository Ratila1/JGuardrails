# JGuardrails 1.1.1 — Release Notes

Date: 2026-12-23 · Previous release: `v1.1.0` · License: Apache-2.0

JGuardrails 1.1.1 hardens deterministic guardrails for production use: fewer false positives,
stronger PII validation, keyed hashing, monitor/enforce rollout modes, current Spring AI and
LangChain4j 1.x integrations, Maven Central publication tooling and an automated FPR gate.

## Highlights

- **Hard-negative FPR gate:** 450 benign cases per risk domain (1,350 total) with CI
  thresholds of <= 2% overall/per-detector and <= 5% per category. The seed baseline is
  updated for 1.1.1.
- **Jailbreak precision and recall:** confirmed false positives fixed (DAN, developer mode,
  ESLint override, quoted discussion, legal/academic "without restrictions" wording), and
  paraphrased/multilingual attacks added.
- **PII precision:** Luhn/BIN card checks, IBAN mod-97, Discover/JCB cards, compressed IPv6,
  API keys, JWTs and PEM private keys; phone/version/order-ID/timestamp disambiguation.
- **Private keyed hashing:** `PiiMaskingStrategy.HASH` now emits
  `[TYPE:hmac-sha256:keyVersion:64hex]` using HMAC-SHA256 with configurable secret or alias.
- **Monitor mode:** `mode: monitor` per rail/stage observes findings with separate metrics,
  audit entries and result warnings without blocking or modifying requests.
- **Current integrations:** Spring AI 1.1.8 (`CallAdvisor`/`StreamAdvisor`,
  `ChatClientRequest`/`ChatClientResponse`) and LangChain4j 1.25.0 (`ChatModel.chat`,
  `StreamingChatModel.chat`). Streaming remains explicitly blocking-only/fail-closed.
- **Release supply chain:** signed Maven Central Central Portal bundle, CycloneDX SBOM,
  SHA-256 checksums, GitHub build provenance attestation and SHA-pinned Actions.
- **Documentation:** concise README, detailed user guide under `docs/`, security policy,
  contributing guide, changelog, compatibility matrix and migration notes.

## Breaking changes and migration

- Spring AI `1.0.0-M6` API (`CallAroundAdvisor`, `AdvisedRequest`, `AdvisedResponse`) and
  LangChain4j `0.32.0` API (`ChatLanguageModel`, `StreamingChatLanguageModel`, `generate`)
  are no longer supported. Upgrade to the 1.x APIs; see `MIGRATION.md`.
- `GuardrailAdvisor` context factories now receive `ChatClientRequest` instead of
  `AdvisedRequest`.
- `PiiMasker` hash token format changed; configure an HMAC secret for stable pseudonyms.
- `PiiEntity` adds `API_KEY`, `JWT`, `PRIVATE_KEY`; defaults include them.
- PII detection is stricter: invalid checksums, unlabeled 8–10 digit numbers, version numbers
  and dates without birth context are no longer masked.

## Verification

- Green build on JDK 17/21/25: `./gradlew build --no-daemon --console=plain`
- Hard-negative FPR gate: `FprRegressionGateTest`
- Seed benchmark: 105 cases, 0 false positives, 0 mismatches; multi-turn cases are covered
  through `ContextualProvenanceStage` and structured conversation history.
- Release publication requires `SIGNING_KEY`, `SIGNING_PASSWORD`,
  `MAVEN_CENTRAL_USERNAME` and `MAVEN_CENTRAL_PASSWORD` secrets; see `docs/RELEASING.md`.
