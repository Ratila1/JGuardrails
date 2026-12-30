# Roadmap and Open Work

This file replaces the removed internal specifications (`JGUARDRAILS_SPEC.md` and
`JGUARDRAILS_SPEC_2.1.0.md`). Completed items from those specifications are documented in
[README.md](../README.md), [ARCHITECTURE.md](ARCHITECTURE.md), [USER_GUIDE.md](USER_GUIDE.md),
[QUALITY.md](QUALITY.md), [CHANGELOG.md](../CHANGELOG.md) and [MIGRATION.md](../MIGRATION.md).
This file tracks only work that is **not** complete. Nothing here is a promise of a release
date; release, tagging and publication remain human decisions.

## Resolved decisions

- **JGuardWarden is a separate project outside the 2.1 line (owner decision, 2026-12-29,
  WDN-1 #40).** JGuardWarden lives in its own repository,
  [`Ratila1/JGuardWarden`](https://github.com/Ratila1/JGuardWarden), as a standalone guardrails
  service powered by JGuardrails core. It is **not implemented in this repository** (0 Warden
  files): no Warden code, module, artifact or release is part of the JGuardrails 2.1 line.
  The owner decision, rationale, alternatives/costs/risks, boundaries and next steps for the
  separate project are recorded in
  [`JGUARDWARDEN_DECISION.md`](JGUARDWARDEN_DECISION.md). W01–W08 work is tracked in the
  separate project, not here.
- **NeMo comparison completed; local lab/NeMo artifacts stay local with aggregates only (#44,
  2026-12-29).** The full A/B NeMo Guardrails `0.25.0` comparison on local `sample-170` is
  documented in [RESEARCH.md](RESEARCH.md) section 3 as post-fix, non-held-out lab evidence (not
  external validation). `nemo-bench/` and `jguardrails-lab/` raw artifacts (cases, prompts,
  responses, verdicts, keys, endpoints, local paths) remain local and uncommitted; only
  documented aggregates are committed. Publishing raw artifacts or corpora requires an explicit
  owner decision on licensing/publication.
- **Quality target thresholds moved to the personal ML judge backlog (owner decision, 2026-12-30).**
  The old holdout target thresholds are tracked as a task in the separate personal ML judge
  backlog branch `backlog/ml-classifier` (`docs/JGUARDRAILS_ML_PLAN.md`). Current docs publish the
  honest **pure-library (no judge, `llmCalls = 0`)** numbers. Positioning: the pure library is
  **recommended for toxicity filtering and PII masking**; practical **jailbreak detection needs
  a judge**; the project is actively evolving.
- **Issue #13 spec closed as superseded (owner decision, 2026-12-30).** All implementation tasks
  from the old 2.1.x quality/documentation specification are complete in `dev` or moved to their
  separate homes (quality target thresholds -> `backlog/ml-classifier`; JGuardWarden -> separate
  repository; article -> owner's personal task; lab artifacts -> local-only). The issue was
  closed on GitHub with a pointer to the current `dev` documentation and reports. Remaining
  repository entries below are manual owner release actions and maintenance rules, not
  unimplemented detector work.

## P0 — Correctness of evidence and release state

- **Release 2.3.1 published (owner decision, 2026-12-30).** The accumulated `dev` changes since
  `2.1.2` were released as `2.3.1` from tag `v2.3.1` via the release workflow; release PR #50
  merged `dev` into `main` (`5180844`) before tagging. The release workflow run `52768098707`
  published the GitHub Release `v2.3.1` (21 assets) and Maven Central `2.3.1` artifacts (18 jar/
  sources/javadoc files matched `checksums.txt`; BOM `2.3.1` verified). The seven post-`2.1.2` detector fixes, JUDGE-1 and current
  P0/P1 changes are included. **EVAL-1 #48 final frozen cycle is complete** at base commit
  `526f660`: all seven committed reports were regenerated once (final `holdout-v2` overall
  `0.4368` recall / `0.1087` FPR; severe jailbreak recall regression EN `0.0600` / RU `0.0000`;
  PII EN FPR `0.6000`; toxicity EN `0.6800` / `0.0600`, RU `0.7800` / `0.0800`), pre-fix 2.1.2
  reports are marked superseded and archived under `benchmarks/archive/pre-fix-2.1.2/`, and the
  hard-negative gate is green (`1/1,350 = 0.0007`, thresholds unchanged). Holdout was used only
  for that single controlled run; no tuning followed. Reports carry `libraryVersion = 2.3.1`
  metadata while provenance remains frozen at `242c706`. These are pure-library (no judge)
  numbers; the old target thresholds were moved to the personal ML judge backlog, and the
  library is recommended for toxicity filtering and PII masking while jailbreak detection needs
  a judge.
- **REL-0 external verification — complete.** Verified 2026-12-29: Maven Central metadata and
  all `io.github.ratila1:*:2.1.2` artifacts existed, GitHub Release `v2.1.2` assets/checksums
  match Central artifact SHA-256 values, and clean consumer builds from Central with BOM
  `2.1.2` passed on JDK 17 and 21 (JDK 21 runtime check passed). The `v2.1.0` tag was not moved.
  For 2.3.1: all 18 Central artifacts and 21 GitHub Release assets verified with matching
  SHA-256 checksums, BOM `2.3.1` verified, and the `v2.1.0` GitHub Release is marked
  superseded/errata with a pointer to `2.3.1` (historical `2.1.2` and `2.3.0` releases remain
  published).
- **P1 prerequisite before next release.** PII human sign-off is recorded as **approved with
  conditions** in [`PII_PROTECTION_REVIEW.md`](PII_PROTECTION_REVIEW.md): condition
  `PII-ADAPT-1` (#35, automatic reversible masking/re-identification in adapters) is
  completed in the source tree; repository-side PII controls and live example canary checks
  passed on 2026-12-30 (deployment-specific storage/log/backup controls remain operator-owned).

## P1 — Specification outcomes and current positioning

- **T18: reversible masking in adapters** is completed in the source tree by `PII-ADAPT-1`
  (#35); see `CHANGELOG.md`, `docs/USER_GUIDE.md` and `docs/PII_PROTECTION_REVIEW.md`.
- **Pure-library baseline and positioning.** The final frozen EVAL-1 run at `526f660` measured
  the pure library without a judge (`llmCalls = 0`): jailbreak holdout-v2 EN recall `0.0600` /
  RU recall `0.0000` (both FPR `0.0000`; severe regression from the pre-fix baseline `0.9000` /
  `0.2923`), PII EN FPR `0.6000` with all five benign categories above `0.05`, toxicity holdout
  EN `0.6800` / `0.0600`, and toxicity holdout RU `0.7800` / `0.0800`. Dev metrics remain: PII
  `0.8284/0.0000`, look-alikes 180 cases `1.0000/0.0000`, combined `0.8468/0.0000`; toxicity
  `0.8270/0.0090` (EN `0.8240/0.0120`, RU `0.8300/0.0060`); authored jailbreak dev 320 cases
  (160 EN / 160 RU; 80 attack + 80 benign per language) `1.0000/0.0000` (dev fit only). The old
  target thresholds are now a task in the personal ML judge backlog (`backlog/ml-classifier`),
  not open pure-library requirements; see [QUALITY.md](QUALITY.md) section 4.4. Pure library is
  recommended for toxicity filtering and PII masking; practical jailbreak detection needs a
  judge; the project is actively evolving. Any future tuning stays dev-only with a new
  controlled holdout cycle after freeze; the current final reports remain frozen at `242c706`
  and would be marked superseded after a new cycle.
- **Post-freeze jailbreak merge (`ecf270f`, 2026-12-30).** Selective union of pre-tuning and
  tuned jailbreak rules: 24 modified patterns merged with guarded legacy coverage, 17 added
  rules retained, 4 raw removed keyword rules not restored; authored dev corpus expanded from
  280 to 320 cases and `dev-jailbreak-report` regenerated (320/320, recall `1.0000` / FPR
  `0.0000`). `holdout-v2` was not rerun after this change; external EVAL-1 metrics above remain
  the last frozen results. All seven committed reports were refreshed at commit `242c706` with
  current bundled rule hashes and `ReportProvenanceTest` / `ReportReproductionTest` are green.
  Included in release 2.3.1 (tag `v2.3.1`); semantic layer/custom LLM judge remain backlog.
- **Research backlog from lab experiments (not verified in this repository).** Decoding layers
  (`%20`, `\uXXXX`, whole-text base64 without context, nested base64 up to depth 2) and long
  attacks over 140 characters were converted into authored dev-validation slices for JB-3
  (#43) and measured in [QUALITY.md](QUALITY.md) §4.5 (`%20` and Unicode escape gaps fixed;
  long-attack patterns improved on dev; embedded/wrapped base64 and depth >2 were closed on dev
  by default decode depth 4 with embedded extraction and a benign-mention guard; requests without jailbreak phrasing remain explicit
  limits). QA-TOX-1 (#39) addressed the RU `RU_HATE_I_HATE_YOU` lexicon case and dev toxicity
  latency. The NeMo comparison is completed and its aggregates are recorded in
  [RESEARCH.md](RESEARCH.md) section 3. The local lab corpus stays local-only (owner decision).

## P2 — Documentation, tests and maintenance

- Keep [docs/RESEARCH.md](RESEARCH.md) current after any new evaluation; do not rewrite history
  to make pre-fix reports look post-fix, and keep failed/invalid runs recorded separately.
- `DocumentationConsistencyTest` (DOCS-1, #45) auto-discovers tracked Markdown documents, checks
  relative links offline (including `RESEARCH.md`/`ROADMAP.md`, archived docs and future docs),
  verifies version/errata consistency and asserts the final EVAL-1 metrics/status in README,
  QUALITY and RESEARCH.
- Deterministic-wait cleanup is complete (`02105ca`, #46): `Thread.sleep` was removed from
  `JudgeOrchestratorTest`, `OllamaClientTest` and `OpenAiClientTest`; no `Thread.sleep` remains
  in Java tests (they use `CountDownLatch` and bounded timeouts).
- Keep generated corpora, raw lab prompts/responses, local databases, model caches, `build/`
  and `.gradle/` out of git; before any push, scan staged files for keys, instance endpoints and
  local paths.
- `benchmarks/corpus/fetch-toxicity-dev.mjs` and `benchmarks/README.md` no longer reference the
  removed experimental ML pipeline (cleaned in the same maintenance change that introduced this
  roadmap).

## Out of scope (from the removed specifications)

Web UI, LLM proxying, Kubernetes/Quarkus modules, JGuardWarden service code/HTTP API/client/
starter/Docker artifacts (separate project, see [`JGUARDWARDEN_DECISION.md`](JGUARDWARDEN_DECISION.md)),
new detection languages beyond the existing multilingual legacy, disabling/loosening tests or
thresholds to get a green build, tuning on holdout, republishing or overwriting Maven Central
`2.1.0`, moving tag `v2.1.0`, rewriting the risk/calibration model, and publishing an article
or harmful evaluation corpora from this repository.
