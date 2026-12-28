# JGuardrails 2.1.0 — Release Notes

Date: 2026-12-28 · Previous release: `v2.0.0` · License: Apache-2.0

JGuardrails 2.1.0 is the first release published to Maven Central under the `io.github.ratila1`
group. It adds a version-aligned BOM, a runnable Spring Boot example, stronger PII/secrets
detection, a manifest-pinned bilingual evaluation corpus, binary compatibility checks against
v2.0.0, and a release pipeline that waits for verified Maven Central publication before creating
the GitHub release.

## Highlights

- **Maven Central and BOM:** `jguardrails-core`, `jguardrails-detectors`, `jguardrails-llm`,
  `jguardrails-spring-ai`, `jguardrails-langchain4j`, `jguardrails-micrometer` and the
  `jguardrails-bom` platform are published under `io.github.ratila1` with sources, javadoc,
  GPG signatures, a Central Portal bundle and a CycloneDX 1.5 SBOM. Java package names remain
  `io.jguardrails.*`.
- **Spring Boot example:** `jguardrails-examples` contains a runnable Spring AI application with
  a deterministic local fake `ChatModel` (no LLM key or network), blocking `/api/chat` and SSE
  `/api/chat/stream` endpoints, plus smoke coverage for blocking, PII masking, history and tool
  calls.
- **PII and secrets detection:** additional API-key formats (Google, SendGrid, Stripe,
  HuggingFace, Slack `xapp-`), free-text and Russian password assignments, propagation of a
  detected secret value to other occurrences, placeholder exclusions, and broader Luhn-valid card
  formats. Dev `dev-pii-secrets` recall/FPR improved from 0.3634/0.0455 to 0.5147/0.0170; the
  hard-negative gate remains green at 1/1350 overall (1/450 PII).
- **Evaluation provenance:** bilingual EN/RU `holdout-v2` and `dev-pii-secrets` corpora are
  generated from committed manifests pinning source, revision, line and text SHA-256. The
  one-time holdout report is recorded in `benchmarks/holdout-v2-report.md` and is a baseline, not
  a claim of production coverage.
- **Compatibility and build safety:** Spring Boot test platform updated to 3.5.15 for Spring AI
  1.1.8; LangChain4j 1.25.0 and Jackson 3.1.4 remain tested. A new `verifyBinaryCompatibility`
  check runs japicmp against pinned v2.0.0 module JARs as part of `build`, and the Gradle Wrapper
  now pins the SHA-256 of Gradle 9.3.0.
- **Release supply chain:** the release workflow authenticates to the Central Portal API with a
  Bearer user token, records the upload deployment UUID, polls its status and only creates the
  GitHub release after `deploymentState=PUBLISHED`. Failed publication or timeout fails the job.

## Migration

- **No breaking public Java API changes vs 2.0.0.** `verifyBinaryCompatibility` passes against
  the v2.0.0 baseline. Existing v2.0.0 JitPack coordinates remain available as legacy; new
  projects should use Maven Central and the 2.1.0 BOM:

  ```kotlin
  implementation(platform("io.github.ratila1:jguardrails-bom:2.1.0"))
  ```

- PII/secrets detection can now mask additional values (new key formats, free-text passwords,
  additional card formats). Review affected prompts or outputs before enabling `enforce`; details
  are in `MIGRATION.md`.
- Upgrading from 1.1.x also requires the 2.0.0 migration steps (Spring AI 1.x /
  LangChain4j 1.x APIs, keyed PII hashing, monitor mode and metric tags); see `MIGRATION.md`.

## Verification

- `./gradlew build --no-daemon --console=plain` runs unit tests, the hard-negative FPR gate,
  `checkNoJackson2` and `verifyBinaryCompatibility`; CI runs the build on JDK 17, 21 and 25.
- One-time bilingual `holdout-v2` report: `benchmarks/holdout-v2-report.md`.
- Release publication requires `SIGNING_KEY`, `SIGNING_PASSWORD`, `MAVEN_CENTRAL_USERNAME` and
  `MAVEN_CENTRAL_PASSWORD`; see `docs/RELEASING.md`.
