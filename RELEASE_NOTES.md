# JGuardrails 2.3.1 — Release Notes

- **Date:** 2026-12-30
- **Release:** 2.3.1
- **Tag:** `v2.3.1`
- **Previous release:** `v2.3.0`
- **License:** Apache 2.0

## Release status

JGuardrails 2.3.1 is the 2.3.0 release line plus official Spring AI 2.x compatibility for `jguardrails-spring-ai`. The previous 2.3.0 release remains published and immutable. No breaking public Java API changes.

## Changes since 2.3.0

- **Spring AI 2.x support:** `jguardrails-spring-ai` now runs the same 83-test suite against Spring AI 1.1.8 (baseline) and Spring AI 2.1.1 (`springAi2Test`, wired into `check`). The advisor API (`CallAdvisor`, `StreamAdvisor`, `ChatClientRequest`, `ChatClientResponse`) is unchanged across both lines; no public Java API changed.
- **Docs:** `README.md`, `docs/COMPATIBILITY.md`, `docs/USER_GUIDE.md` and `CHANGELOG.md` now state Spring AI 1.x/2.x support (tested 1.1.8 and 2.1.1).
- **No changes to core, detectors, LLM judge, metrics or benchmark results.** All committed EVAL reports remain at frozen evaluation provenance `242c706`; only report metadata `libraryVersion` moves to `2.3.1`.

## Upgrade

Use the BOM `io.github.ratila1:jguardrails-bom:2.3.1`; see `MIGRATION.md` and `docs/COMPATIBILITY.md`. Spring AI 1.0.0-M6 remains unsupported; pin JGuardrails 1.1.0 if you still use the milestone API.

---

## Historical: JGuardrails 2.3.0 — Release Notes

Date: 2026-12-30 ? Release: `2.3.0` (tag `v2.3.0`) ? Previous released tag: `v2.1.2` ? License: Apache-2.0

> **Release status.** The owner selected **2.3.0** as the next release (2026-12-30) after the
> post-`2.1.2` dev work. The `2.1.0` and `2.1.2` releases remain published and immutable; the
> `2.1.0` Central artifacts are superseded with errata. Publication of `2.3.0` happens from tag
> `v2.3.0` through the release workflow. There are **no breaking public Java API changes vs
> 2.1.2 or 2.0.0**. All published detector numbers are measured with the pure deterministic
> library and no judge (`llmCalls = 0`): the pure library is recommended for toxicity filtering
> and PII masking; practical jailbreak detection needs a judge; the project is actively evolving.

## Changes since 2.1.2

- **Honest pure-library metrics and positioning:** `holdout-v2` overall recall `0.4368` / FPR
  `0.1087` (exact `371/610`); jailbreak EN `0.0600` / RU `0.0000` (FPR `0.0000`); PII EN
  `1.0000` / `0.6000`, RU `0.8000` / `0.0000`; toxicity EN `0.6800` / `0.0600`, RU `0.7800` /
  `0.0800`; holdout-v1 overall `0.3750` / `0.0250`; dev PII `0.8284` / `0.0000` (combined with
  look-alikes `0.8468` / `0.0000`), dev toxicity `0.8270` / `0.0090`, authored dev jailbreak
  `1.0000` / `0.0000`. The old target thresholds were moved to the separate personal ML judge
  backlog (`backlog/ml-classifier`). Reports carry `library version 2.3.0` metadata while their
  evaluation provenance remains frozen at commit `242c706` (no holdout tuning).
- **Opt-in judge `COMPROMISE` verdict policy:** `llm-judge.verdict-policy: compromise` keeps
  strict bands except masked-PII input and output Jailbreak-only `Controversial` verdicts;
  default remains `strict`. Lab `with_judge` sample-170: strict 90/90 defended at FPR 31/80
  (38.75%); compromise 90/90 at FPR 3/80 (3.75%); score-only 90/90 at FPR 11/80 (13.75%).
- **Detector encoding coverage:** default `maxDecodeDepth` raised to 4 (configurable up to 32),
  with embedded/wrapped base64 and hex token views and a benign technical-mention guard.
- **Jailbreak coverage and dev corpus:** split coverage corpus
  (`benchmarks/corpus/jailbreak-coverage-split.jsonl`, 48 cases: train/dev/calibration/blind),
  five generalized patterns, and the authored dev jailbreak corpus expanded to 320 cases.
- **Runtime opt-outs and fixes included from dev:** PII phone/date and trailing-delimiter fixes,
  Russian `???` secret-context rule, quoted prompt-injection follow-on fix, toxicity
  technical-object exemption fix, strict judge verdict projection/weights, fallback metadata,
  and builder/YAML opt-outs restoring 2.1.2 behavior. See [CHANGELOG.md](CHANGELOG.md) and
  [MIGRATION.md](MIGRATION.md).
- **Maven Central and BOM:** use `io.github.ratila1:jguardrails-bom:2.3.0`; signed Central
  Portal bundle, sources, javadoc, CycloneDX SBOM and binary-compatibility checks against
  pinned v2.1.2 and v2.0.0 baselines remain in place.

### Remaining release steps for 2.3.0

1. Merge the release PR into `main` and tag `v2.3.0` on the merged release commit; push the tag.
2. Let the `Release` workflow build/test, sign, upload the Central Portal bundle, wait for
   `deploymentState=PUBLISHED`, and create the GitHub Release `v2.3.0`.
3. Verify Maven Central metadata/artifacts for `io.github.ratila1:*:2.3.0` and the GitHub
   Release assets/checksums/SBOM.
4. Complete the final human PII release verification (PII review sign-off condition) and mark
   GitHub Release `v2.1.0` superseded/errata with a pointer to `2.3.0` if still unmarked.
5. Verify a clean consumer build/install from Maven Central with BOM `2.3.0` on JDK 17 and 21.


---

## Historical: JGuardrails 2.1.2 ? Release Notes

Date: 2026-12-29 · Release: `2.1.2` (tag `v2.1.2`) · Previous released tag: `v2.0.0` · License: Apache-2.0

> **Release status (REL-0 resolved).** The owner decision REL-0 (2026-12-28) selects **2.1.2**
> as the corrected release in the 2.1 line. The `2.1.0` artifacts already published to Maven
> Central under `io.github.ratila1` were built from tag `v2.1.0` (`623f69c`), are immutable, were
> **not** changed, and are **superseded with errata**: they do **not** contain the PII, TOX
> and evaluation work described below. Publication of `2.1.2` happens from tag `v2.1.2` through
> the release workflow; the `v2.1.0` GitHub Release is to be marked superseded/errata as a
> release step (the tag `v2.1.0` is not moved). Missed external holdout
> targets are reported as-is. There are **no breaking public Java API changes vs 2.0.0**.

## Original 2.1.0 release (tag `v2.1.0`, published to Maven Central; superseded by 2.1.2)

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

## JGuardrails 2.1.2 release (tag `v2.1.2`) — changes since `v2.1.0`

These changes are released in **2.1.2** and were measured in its release-time confirmatory
reports; the post-release final EVAL-1 cycle at frozen commit `526f660` regenerated all reports
(see the note below), and these changes are **not** in the already-published immutable Central
`2.1.0` artifacts (superseded with errata).

### New behavior and features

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
  lexicon recall additions. Dev validation 0.7360/0.0100.
- **Evaluation provenance, reports and docs:** manifest-pinned `holdout-v2` (610 EN/RU) and
  `dev-pii-secrets` (619), authored `dev-pii-lookalikes` (140),
  final confirmatory reports with provenance metadata, `docs/QUALITY.md`,
  `docs/ARTICLE_NOTES.md`, `DocumentationConsistencyTest`, and rewritten README/USER_GUIDE/
  SECURITY claims.

### Errata

- **Post-release dev report refresh (2.1.2 errata):** after the quoted-follow-on jailbreak fix,
  the current `dev` reports were regenerated at commit `242c706` with classification metrics
  identical to EVAL-1 (`526f660`) and refreshed latency; published `2.1.2` artifacts remain
  immutable and do not include later dev fixes. See
  [docs/ERRATA_2.1.2.md](docs/ERRATA_2.1.2.md).
- **Inverted `Mnwa/russian-toxic` labels:** `label=0` is toxic and `label=1` is non-toxic in
  the source dataset. The original 2.0.0-era `holdout-v2` selection treated `label=1` as toxic
  and produced invalid Russian numbers; the builder now verifies label direction at runtime
  (BEN-1) and the old `2.0.0` `holdout-v2-report` is **errata/superseded**. The final corrected
  report is `benchmarks/holdout-v2-report.md` (corpus SHA-256
  `612a6eea74d389a9bd51755ba1ac6667e495e0ac0fe0baf93d38d9df4a8c97a1`, commit `99fd1c2`).
- **Holdout-v1 report version:** the old report recorded version `1.2.0`; it was regenerated
  in BEN-4 at `2.1.0` and re-run at version `2.1.2` for release metadata only (same
  240-case corpus, same SHA-256
  `bb2fd23b57ceaeade4eb10cdb625d67c65ab4a3272c9fa6de46b8f5bf1e93efa`, same numbers). It remains
  historical and EN-only.
- **Central `2.1.0` artifacts were not changed.** Do not claim that published Maven Central
  `2.1.0` jars contain the post-tag changes; Central `2.1.0` is immutable and superseded by
  `2.1.2` (REL-0 resolved: release `2.1.2` from tag `v2.1.2`). The `v2.1.0` GitHub Release is to
  be marked superseded/errata; the tag `v2.1.0` is not moved.
- **Report version `2.1.2`:** the release-time reports were a metadata-only re-run at version
  `2.1.2` of the then-frozen detector state (`99fd1c2`). The post-release **EVAL-1 (#48)** final
  controlled cycle later regenerated all seven reports once at frozen commit `526f660` after the
  post-2.1.2/P1 fixes; the release-time pre-fix reports are **superseded** and archived under
  `benchmarks/archive/pre-fix-2.1.2/`. The live hard-negative gate is 1/1,350 = 0.0007
  (historical pre-fix 3/1,350 = 0.0022; thresholds unchanged).
- **PII/secrets snapshots:** earlier R04 dev figures (0.5147/0.0170, hard-negative 1/1,350) are
  historical; final reports are `dev-pii-report` 0.8284/0.0000 and hard-negative 1/1,350.
- **Risk score is not calibrated:** Brier/ECE are diagnostics only; the raw score is not a
  probability.

### Historical release-time (pre-fix) evaluation summary (superseded, archived)

- `holdout-v2` (610 EN/RU, pre-fix metadata re-run): overall recall 0.6421 / FPR 0.1609;
  jailbreak EN 0.9000/0.2600, RU 0.2923/0.0500; PII EN 1.0000/0.6000, RU 0.8000/0.0000;
  toxicity EN 0.6800/0.0600, RU 0.7400/0.0400. Superseded by the final EVAL-1 report and kept
  only as historical record.
- Historical `holdout-v1` (240 EN): overall 0.6167/0.1917 (superseded; final EVAL-1
  `0.3750`/`0.0250`).
- Dev PII 0.8284/0.0000; look-alikes 1.0000/0.0000; dev toxicity 0.7360/0.0100 at release time
  (later dev refresh `0.8270`/`0.0090`); internal hard-negative gate 3/1,350 = 0.0022 at release
  time (now 1/1,350 = 0.0007); seed baseline 0.9474/0.0000.

### Final EVAL-1 summary at frozen commit `526f660` (default configuration)

- `holdout-v2` (610 EN/RU, single confirmatory run): overall recall `0.4368` / FPR `0.1087`
  (exact `371/610`); jailbreak EN `0.0600`/`0.0000`, RU `0.0000`/`0.0000` — a severe recall
  regression from the pre-fix baseline; PII EN `1.0000`/`0.6000`, RU `0.8000`/`0.0000`;
  toxicity EN `0.6800`/`0.0600`, RU `0.7800`/`0.0800`. Missed targets are published honestly in
  `docs/QUALITY.md` and `benchmarks/README.md`.
- Historical `holdout-v1` (240 EN): overall recall `0.3750` / FPR `0.0250` (exact `162/240`).
- Dev PII `0.8284`/`0.0000`; look-alikes `1.0000`/`0.0000`; dev toxicity `0.8270`/`0.0090`;
  dev jailbreak `1.0000`/`0.0000` (authored 280-case tuning corpus only); internal hard-negative
  gate `1/1,350 = 0.0007` (thresholds unchanged); seed baseline `0.9474`/`0.0000`.

### Owner decisions / warnings before upgrade

- **REL-0 (resolved 2026-12-28):** release is `2.1.2`; Central `2.1.0` artifacts remain
  immutable and are superseded with errata; publication is from tag `v2.1.2` via the release
  workflow. Mark the `v2.1.0` GitHub Release superseded/errata as a release step.
- **PII rules** may mask more values (confidence classes, RU/EN recall expansions); review
  affected prompts/outputs before `enforce`.
- **JGuardWarden** is a separate project in its own repository outside the 2.1 line (not
  implemented in this repository; 0 files). See [`docs/JGUARDWARDEN_DECISION.md`](docs/JGUARDWARDEN_DECISION.md).

## Migration

- **No breaking public Java API changes vs 2.0.0.** `verifyBinaryCompatibility` passes against
  the v2.0.0 baseline. Existing v2.0.0 JitPack coordinates remain available as legacy; new
  projects should use Maven Central and the 2.1.x BOM:

  ```kotlin
  implementation(platform("io.github.ratila1:jguardrails-bom:2.1.2"))
  ```

- Behavior changes in this source tree (PII rules, toxicity tuning) are described in
  `MIGRATION.md`.

## Verification

- `./gradlew build --no-daemon --console=plain` runs unit tests, the internal hard-negative FPR
  gate, `checkNoJackson2` and `verifyBinaryCompatibility`; CI runs the build on JDK 17, 21 and
  25.
- Final EVAL-1 reports: `benchmarks/holdout-v2-report.md`, `benchmarks/holdout-report.md`,
  `benchmarks/dev-pii-report.md`, `benchmarks/dev-pii-lookalikes-report.md`,
  `benchmarks/dev-toxicity-report.md`, `benchmarks/dev-jailbreak-report.md`,
  `benchmarks/baseline.md`; pre-fix copies are archived under
  `benchmarks/archive/pre-fix-2.1.2/`; methodology and errata in `docs/QUALITY.md`; frozen
  commands in `benchmarks/README.md`.
- `DocumentationConsistencyTest` enforces banned-claim removal, SECURITY 2.1.x/buffered
  streaming wording, report versions equal `jguardrails.version`, required files/links and no
  raw case text in reports.
- Release publication requires `SIGNING_KEY`, `SIGNING_PASSWORD`, `MAVEN_CENTRAL_USERNAME` and
  `MAVEN_CENTRAL_PASSWORD`; see `docs/RELEASING.md`.
- Local release dry run for `2.1.2`: `./gradlew publishAllToStaging bundleCentralPortal
  generateCycloneDxSbom --no-daemon --console=plain` produces the unsigned Central Portal bundle
  and CycloneDX SBOM when no signing key is configured.

### Remaining human release steps for 2.1.2

1. Tag `v2.1.2` on the merged release commit and push the tag (do not move `v2.1.0`).
2. Let the `Release` workflow build/tests, sign and upload the Central Portal bundle, wait for
   `deploymentState=PUBLISHED`, and create the GitHub Release `v2.1.2`.
3. Verify Maven Central metadata/artifacts for `io.github.ratila1:*:2.1.2` (BOM, modules,
   sources, javadoc, signatures, POM metadata) and the GitHub Release assets/checksums/SBOM.
4. Mark the `v2.1.0` GitHub Release as superseded/errata and point to `2.1.2`.
5. Verify a clean consumer build/install from Maven Central with BOM `2.1.2` on JDK 17 and 21.
