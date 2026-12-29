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

## P0 — Correctness of evidence and release state

- **No release now — continue in `dev` (owner decision, 2026-12-29, REL-2 #29).** The seven
  post-`2.1.2` detector fixes, JUDGE-1 and current P0 changes stay in `dev` without a version
  bump, tag or publication. The frozen holdout reports and seed baseline were generated before
  the code changes and remain explicitly marked pre-fix; the four dev reports were refreshed on
  dev data at commit `a6cf642f` after the review fixes (holdout unchanged). The next controlled
  evaluation cycle (`EVAL-1` #48) stays pending
  until the P1 detector/quality work is accepted; use the existing threshold and holdout
  discipline (no tuning on holdout; previous reports marked non-final if superseded).
- **REL-0 external verification — one human step outstanding.** Verified 2026-12-29: Maven
  Central metadata and all `io.github.ratila1:*:2.1.2` artifacts exist, GitHub Release `v2.1.2`
  assets/checksums match Central artifact SHA-256 values, and clean consumer builds from Central
  with BOM `2.1.2` passed on JDK 17 and 21 (JDK 21 runtime check passed). The `v2.1.0` tag was
  not moved. Remaining human step: mark GitHub Release `v2.1.0` as superseded/errata with a
  pointer to `2.1.2`.
- **P1 prerequisite before next release.** PII human sign-off is recorded as **approved with
  conditions** in [`PII_PROTECTION_REVIEW.md`](PII_PROTECTION_REVIEW.md): condition
  `PII-ADAPT-1` (#35, automatic reversible masking/re-identification in adapters) is
  completed in the source tree; final release verification remains a human step.

## P1 — Unimplemented features from the specifications

- **T18: reversible masking in adapters** is completed in the source tree by `PII-ADAPT-1`
  (#35); see `CHANGELOG.md`, `docs/USER_GUIDE.md` and `docs/PII_PROTECTION_REVIEW.md`.
- **Quality targets and uncovered slices.** Close or explicitly re-baseline the missed targets
  in [QUALITY.md](QUALITY.md#44-quality-targets-spec-section-3---honest-attainment): jailbreak EN
  FPR `0.2600` and RU recall `0.2923`; PII EN FPR `0.6000` with all five benign categories above
  `0.05`; toxicity holdout EN `0.6800/0.0600` and toxicity holdout RU goal. Dev RU toxicity was
  raised to `0.8300/0.0060` by QA-TOX-1 (ticket #39, refreshed dev report); the holdout report
  remains frozen and was not re-run. Any tuning stays dev-only with one controlled holdout run
  per stage. **PII EN benign-FPR hardening (issue #38)** is complete on dev/look-alikes only
  (`dev-pii` unchanged 0.8284/0.0000; look-alikes expanded to 180 cases, 1.0000/0.0000) and was
  refreshed after the post-P1 review fixes at `a6cf642f` (same metrics); the committed
  `holdout-v2` PII EN FPR `0.6000` remains the pre-fix baseline until the single confirmatory
  EVAL-1 run after P1 detector freeze. Jailbreak dev validation/report (QA-JB-1 #36 plus JB-3
  #43) is complete on the authored 280-case dev corpus (280/280 exact, refreshed at `a6cf642f`;
  §4.5).
- **Research backlog from lab experiments (not verified in this repository).** Decoding layers
  (`%20`, `\uXXXX`, whole-text base64 without context, nested base64 up to depth 2) and long
  attacks over 140 characters were converted into authored dev-validation slices for JB-3
  (#43) and measured in [QUALITY.md](QUALITY.md) §4.5 (`%20` and Unicode escape gaps fixed;
  long-attack patterns improved on dev; embedded/wrapped base64 and depth >2 remain explicit
  limits). QA-TOX-1 (#39) addressed the RU `RU_HATE_I_HATE_YOU` lexicon case and dev toxicity
  latency. The NeMo comparison is completed and its aggregates are recorded in
  [RESEARCH.md](RESEARCH.md) section 3. The local lab corpus stays local-only unless its
  license/publication question is resolved.

## P2 — Documentation, tests and maintenance

- Keep [docs/RESEARCH.md](RESEARCH.md) current after any new evaluation; do not rewrite history
  to make pre-fix reports look post-fix, and keep failed/invalid runs recorded separately.
- `DocumentationConsistencyTest` (DOCS-1, #45) now auto-discovers Markdown documents, checks
  relative links offline (including `RESEARCH.md`/`ROADMAP.md` and future docs), and verifies
  version/errata consistency for those docs without hard-coding volatile metric numbers, so
  legitimate metric/status updates do not require bypassing the check.
- Replace remaining `Thread.sleep`-based waiting in `JudgeOrchestratorTest`,
  `OllamaClientTest` and `OpenAiClientTest` with deterministic clock/condition-based tests.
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
