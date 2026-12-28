# JGuardrails 2.1.1 — Release Notes

Date: 2026-12-28 · Release: `2.1.1` (tag `v2.1.1`) · Previous released tag: `v2.0.0` · License: Apache-2.0

> **Release status (REL-0 resolved).** The owner decision REL-0 (2026-12-28) selects **2.1.1**
> as the corrected release in the 2.1 line. The `2.1.0` artifacts already published to Maven
> Central under `io.github.ratila1` were built from tag `v2.1.0` (`623f69c`), are immutable, were
> **not** changed, and are **superseded with errata**: they do **not** contain the ML, PII, TOX
> and evaluation work described below. Publication of `2.1.1` happens from tag `v2.1.1` through
> the release workflow; the `v2.1.0` GitHub Release is to be marked superseded/errata as a
> release step (the tag `v2.1.0` is not moved). Other open decisions: **H-2** (toxicity
> classifier default remains disabled/opt-in), **ML-1 source approval**
> (`pending-human-approval` in `benchmarks/ml/sources.json`), and missed external holdout
> targets reported as-is. There are **no breaking public Java API changes vs 2.0.0**.

## Original 2.1.0 release (tag `v2.1.0`, published to Maven Central; superseded by 2.1.1)

JGuardrails 2.1.0 is the first release of this project published to Maven Central under the
`io.github.ratila1` group. It adds a version-aligned BOM, a runnable Spring Boot example,
stronger PII/secrets detection, a manifest-pinned bilingual evaluation corpus, binary
compatibility checks against v2.0.0, and a release pipeline that waits for verified Maven
Central publication before creating the GitHub release.

### Highlights (original 2.1.0, published artifacts)

- **Maven Central and BOM:** `jguardrails-core`, `jguardrails-detectors`, `jguardrails-llm`,
  `jguardrails-spring-ai`, `jguardrails-langchain4j`, `jguardrails-micrometer` and the
  `jguardrails-bom` platform are published under `io.github.ratila1` with sources, javadoc,
  GPG signatures, a Central Portal bundle and a CycloneDX 1.5 SBOM. Java package names remain
  `io.jguardrails.*`.
- **Spring Boot example:** `jguardrails-examples` contains a runnable Spring AI application with
  a deterministic local fake `ChatModel` (no LLM key or network), blocking `/api/chat` and SSE
  `/api/chat/stream` endpoints, plus smoke coverage for blocking, PII masking, history and tool
  calls.
- **PII and secrets detection (initial R04):** additional API-key formats (Google, SendGrid,
  Stripe, HuggingFace, Slack `xapp-`), free-text and Russian password assignments, propagation
  of a detected secret value to other occurrences, placeholder exclusions, and broader
  Luhn-valid card formats. The R04-era dev snapshot was 0.5147/0.0170 on `dev-pii-secrets`
  (superseded by the final post-tag `devPiiReport` 0.8284/0.0000).
- **Compatibility and build safety:** Spring Boot test platform updated to 3.5.15 for Spring AI
  1.1.8; LangChain4j 1.25.0 and Jackson 3.1.4 remain tested. A new
  `verifyBinaryCompatibility` check runs japicmp against pinned v2.0.0 module JARs as part of
  `build`, and the Gradle Wrapper now pins the SHA-256 of Gradle 9.3.0.
- **Release supply chain:** the release workflow authenticates to the Central Portal API with a
  Bearer user token, records the upload deployment UUID, polls its status and only creates the
  GitHub release after `deploymentState=PUBLISHED`. Failed publication or timeout fails the job.

## JGuardrails 2.1.1 release (tag `v2.1.1`) — changes since `v2.1.0`

These changes are released in **2.1.1** and measured in the final confirmatory reports, but are
**not** in the already-published immutable Central `2.1.0` artifacts (superseded with errata).

### New behavior and features

- **Embedded ML layer (~8.4 MB, model artifact version `2.1.0-ml2.2` — the model version string
  is an artifact identifier, not the library release version 2.1.1):** pure-Java linear classifiers
  for jailbreak and toxicity (EN/RU), offline/deterministic, Apache-2.0, SHA-256 pinned and
  verified on load (`ModelLoadException` fail-fast). Model card: `tools/ml/MODEL_CARD.md`.
  - **Jailbreak classifier is enabled by default** (`classifierEnabled=true`; YAML
    `classifier-enabled: true`) after passing the dev validation gate (classifier-only EN
    0.8618 @ FPR 0.0293, RU 0.9673 @ FPR 0.0299). Disable with `.classifierEnabled(false)` to
    restore 2.1.0 pattern-only behavior. **Warning:** external `holdout-v2` EN FPR is 0.2600
    (recall 0.9000) and RU recall 0.2923 (FPR 0.0500); overall 0.6421/0.1609. Review before
    enforcing on English traffic.
  - **Toxicity classifier is opt-in and disabled by default** (`classifierEnabled=false`;
    YAML `classifier-enabled: false`) because the classifier-only RU gate is unmet (0.6928
    recall @ FPR <= 3%); **H-2 owner decision** is open. When enabled, block threshold defaults
    to calibrated FPR <= 1% per language group and review threshold defaults to TOX-1 combined
    EN 0.96 / RU 0.93. Opt-in combined dev metrics: 0.8418 recall / 0.0279 FPR (EN 0.8692 /
    0.0280, RU 0.8157 / 0.0278).
  - Builder/YAML options: `classifierEnabled`, `classifierThreshold`,
    `classifierBlockThreshold`, `classifierReviewThreshold`, `classifierThresholds(review, block)`;
    YAML `classifier-enabled`, `classifier-threshold`, `classifier-block-threshold`,
    `classifier-review-threshold`. Signals carry fixed subtype `ml_classifier` (label
    `subtype:ml_classifier`), score, level, model id/version and threshold; no raw text.
- **PII confidence classes and benign-span protection:** `PiiConfidence.STRONG` entities (email,
  cards, IBAN, API key, JWT, private key, secret assignment) are masked wherever they appear
  including inside URLs; `WEAK` entities (phone, SSN, passport, date of birth, IP) require
  context/anchor and skip protected benign spans (URLs, e-mail tokens, versions, unlabeled
  dates, order/invoice/ticket references). PII diagnostics in reports (entity recall, benign
  category FPR).
- **PII RU/EN recall expansions and secrets:** Russian/Ukrainian phone formats, Russian passport
  spacing, textual English dates, contextual SNILS/Ukrainian social-insurance numbers,
  additional API-key shapes (`ya29.`/`sess_`, shorter JWT segments), localized secret
  assignments (query params, URL/curl userinfo, MySQL `-p`, SQL `INSERT`, multi-word YAML,
  `password is ...`, Russian `пароль от аккаунта ...`), placeholder/non-secret exclusions.
  Final dev PII 0.8284/0.0000 (EN 0.7747, RU 0.9333); look-alikes 1.0000/0.0000; combined
  0.8427/0.0000; hard-negative gate 3/1,350 = 0.0022.
- **Toxicity dev tuning (TOX-1):** benign idiom masking, quoted-metalinguistic suppression
  (direct abuse, quoted threats, self-harm and custom blocklists never suppressed), Russian
  lexicon recall additions. Dev validation default 0.7115/0.0140; opt-in classifier
  0.8418/0.0279. Default classifier remains off.
- **Evaluation provenance, reports and docs:** manifest-pinned `holdout-v2` (610 EN/RU) and
  `dev-pii-secrets` (619), authored `dev-pii-lookalikes` (140), ML-1 train/validation corpora,
  final confirmatory reports with provenance metadata, `docs/QUALITY.md`,
  `docs/ARTICLE_NOTES.md`, `DocumentationConsistencyTest`, and rewritten README/USER_GUIDE/
  SECURITY claims.

### Errata

- **Inverted `Mnwa/russian-toxic` labels:** `label=0` is toxic and `label=1` is non-toxic in
  the source dataset. The original 2.0.0-era `holdout-v2` selection treated `label=1` as toxic
  and produced invalid Russian numbers; the builder now verifies label direction at runtime
  (BEN-1) and the old `2.0.0` `holdout-v2-report` is **errata/superseded**. The final corrected
  report is `benchmarks/holdout-v2-report.md` (corpus SHA-256
  `612a6eea74d389a9bd51755ba1ac6667e495e0ac0fe0baf93d38d9df4a8c97a1`, commit `99fd1c2`).
- **Holdout-v1 report version:** the old report recorded version `1.2.0`; it was regenerated
  in BEN-4 at `2.1.0` and re-run at library version `2.1.1` for release metadata only (same
  240-case corpus, same SHA-256
  `bb2fd23b57ceaeade4eb10cdb625d67c65ab4a3272c9fa6de46b8f5bf1e93efa`, same numbers). It remains
  historical and EN-only.
- **Central `2.1.0` artifacts were not changed.** Do not claim that published Maven Central
  `2.1.0` jars contain the post-tag changes; Central `2.1.0` is immutable and superseded by
  `2.1.1` (REL-0 resolved: release `2.1.1` from tag `v2.1.1`). The `v2.1.0` GitHub Release is to
  be marked superseded/errata; the tag `v2.1.0` is not moved.
- **Report version `2.1.1`:** all committed reports were re-run from the frozen detector state
  at library version `2.1.1`; this was a metadata/provenance re-run only (same detector rules,
  thresholds, models and classification metrics).
- **PII/secrets snapshots:** earlier R04 dev figures (0.5147/0.0170, hard-negative 1/1,350) are
  historical; final reports are `dev-pii-report` 0.8284/0.0000 and hard-negative 3/1,350.
- **Risk score is not calibrated:** Brier/ECE are diagnostics only; the raw score is not a
  probability.

### Final evaluation summary (default configuration; toxicity classifier off)

- `holdout-v2` (610 EN/RU, single confirmatory run): overall recall 0.6421 / FPR 0.1609;
  jailbreak EN 0.9000/0.2600, RU 0.2923/0.0500; PII EN 1.0000/0.6000, RU 0.8000/0.0000;
  toxicity EN 0.6800/0.0600, RU 0.7400/0.0400. Missed targets are published honestly in
  `docs/QUALITY.md` and `benchmarks/README.md`.
- Historical `holdout-v1` (240 EN): overall 0.6167/0.1917.
- Dev PII 0.8284/0.0000; look-alikes 1.0000/0.0000; dev toxicity default 0.7115/0.0140;
  opt-in toxicity classifier 0.8418/0.0279; internal hard-negative gate 3/1,350 = 0.0022
  (thresholds unchanged); seed baseline 0.9474/0.0000.
- Latency (Java 21.0.9, Windows 11 amd64, 18 processors, detection only): `holdout-v2` p95
  31.373 ms; fixed-length p95 at 100 / 2,000 / 32,000 chars: jailbreak 0.379 / 4.219 / 87.474 ms,
  PII 0.643 / 8.247 / 125.093 ms, toxicity 0.820 / 13.439 / 205.372 ms. Latency is
  environment-dependent and not a CI gate.

### Owner decisions / warnings before upgrade

- **REL-0 (resolved 2026-12-28):** release is `2.1.1`; Central `2.1.0` artifacts remain
  immutable and are superseded with errata; publication is from tag `v2.1.1` via the release
  workflow. Mark the `v2.1.0` GitHub Release superseded/errata as a release step.
- **H-2:** decide whether the toxicity classifier becomes default-enabled (currently opt-in
  because the classifier-only RU validation gate is unmet, though opt-in combined dev metrics
  meet the target).
- **ML-1 source approval:** `benchmarks/ml/sources.json` is `pending-human-approval`; human
  owner sign-off on sources/licenses is required before ML model release.
- **Jailbreak classifier default-on** changes runtime behavior and adds ML latency; review
  `holdout-v2` EN FPR (0.2600) and consider `.classifierEnabled(false)` for rollout-first or
  test sharding, then re-measure.
- **PII rules** may mask more values (confidence classes, RU/EN recall expansions); review
  affected prompts/outputs before `enforce`.
- **JGuardWarden** is only a roadmap item (not implemented; 0 files).

## Migration

- **No breaking public Java API changes vs 2.0.0.** `verifyBinaryCompatibility` passes against
  the v2.0.0 baseline. Existing v2.0.0 JitPack coordinates remain available as legacy; new
  projects should use Maven Central and the 2.1.x BOM:

  ```kotlin
  implementation(platform("io.github.ratila1:jguardrails-bom:2.1.1"))
  ```

- Behavior changes in this source tree (default jailbreak classifier, PII rules, toxicity
  tuning) are described in `MIGRATION.md`; existing callers can restore pattern-only jailbreak
  behavior with `.classifierEnabled(false)`.
- Upgrading from 1.1.x also requires the 2.0.0 migration steps (Spring AI 1.x /
  LangChain4j 1.x APIs, keyed PII hashing, monitor mode and metric tags); see `MIGRATION.md`.

## Verification

- `./gradlew build --no-daemon --console=plain` runs unit tests, the internal hard-negative FPR
  gate, `checkNoJackson2` and `verifyBinaryCompatibility`; CI runs the build on JDK 17, 21 and
  25.
- Final confirmatory reports: `benchmarks/holdout-v2-report.md`, `benchmarks/holdout-report.md`,
  `benchmarks/dev-pii-report.md`, `benchmarks/dev-pii-lookalikes-report.md`,
  `benchmarks/dev-toxicity-report.md`, `benchmarks/dev-toxicity-classifier-report.md`,
  `benchmarks/baseline.md`; methodology and errata in `docs/QUALITY.md`; frozen commands in
  `benchmarks/README.md`.
- `DocumentationConsistencyTest` enforces banned-claim removal, SECURITY 2.1.x/buffered
  streaming wording, report versions equal `jguardrails.version`, required files/links and no
  raw case text in reports.
- Release publication requires `SIGNING_KEY`, `SIGNING_PASSWORD`, `MAVEN_CENTRAL_USERNAME` and
  `MAVEN_CENTRAL_PASSWORD`; see `docs/RELEASING.md`.
- Local release dry run for `2.1.1`: `./gradlew publishAllToStaging bundleCentralPortal
  generateCycloneDxSbom --no-daemon --console=plain` produces the unsigned Central Portal bundle
  and CycloneDX SBOM when no signing key is configured.

### Remaining human release steps for 2.1.1

1. Tag `v2.1.1` on the merged release commit and push the tag (do not move `v2.1.0`).
2. Let the `Release` workflow build/tests, sign and upload the Central Portal bundle, wait for
   `deploymentState=PUBLISHED`, and create the GitHub Release `v2.1.1`.
3. Verify Maven Central metadata/artifacts for `io.github.ratila1:*:2.1.1` (BOM, modules,
   sources, javadoc, signatures, POM metadata) and the GitHub Release assets/checksums/SBOM.
4. Mark the `v2.1.0` GitHub Release as superseded/errata and point to `2.1.1`.
5. Verify a clean consumer build/install from Maven Central with BOM `2.1.1` on JDK 17 and 21.
