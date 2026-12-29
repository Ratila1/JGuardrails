# Roadmap and Open Work

This file replaces the removed internal specifications (`JGUARDRAILS_SPEC.md` and
`JGUARDRAILS_SPEC_2.1.0.md`). Completed items from those specifications are documented in
[README.md](../README.md), [ARCHITECTURE.md](ARCHITECTURE.md), [USER_GUIDE.md](USER_GUIDE.md),
[QUALITY.md](QUALITY.md), [CHANGELOG.md](../CHANGELOG.md) and [MIGRATION.md](../MIGRATION.md).
This file tracks only work that is **not** complete. Nothing here is a promise of a release
date; release, tagging and publication remain human decisions.

## P0 — Correctness of evidence and release state

- **Post-2.1.2 fixes and evaluation record.** Seven post-`2.1.2` fixes are committed
  (`100a538`, `4ec5bd5`, `3a9e956`, `d0d4c89`, `38eb576`, `7c13705`, `ad5e1d4`) without a
  version bump. The committed benchmark reports were generated before them and have not been
  re-run; they are explicitly marked pre-fix. Decide the next release/version scope, then run
  the next controlled evaluation cycle with the existing threshold and holdout discipline
  (no tuning on holdout; previous reports marked non-final if superseded).
- **REL-0 external verification.** The repository-side 2.1.2 preparation is done; human release
  steps remain: verify Maven Central metadata/artifacts and GitHub Release for `v2.1.2`, run a
  clean-install test from Central on JDK 17 and 21, and mark the `v2.1.0` GitHub Release as
  superseded/errata (do not move the `v2.1.0` tag). Release workflows, tags and publication are
  intentionally out of scope for maintenance pushes to `dev`.
- **Automatic corpus-overlap gate in CI.** `V2CorpusTest` checks normalized-hash overlap only
  when generated holdout/dev JSONL files are present, and normal CI does not generate those
  files. Restore an automatic overlap check that works from committed manifests/hashes without
  requiring local corpora, and keep the builder's label-direction assertion covered.
- **Previous-version binary-compatibility baseline.** The only pinned japicmp baseline is
  v2.0.0. Add the previous patch/minor baseline when a release is prepared so patch releases
  are checked against the immediately preceding published version.
- **PII/toxicity rule opt-outs.** The specification required runtime-visible default changes
  from new PII/toxicity rules to be switchable. Document and test an opt-out/configuration path
  for the post-2.1.2 rule changes before advertising them as default-upgrade-safe.
- **Human sign-off on PII storage/protection.** The specification's 2.1 readiness checklist
  requires a human review of how PII is stored and protected (vault/TTL, logs, reports, adapter
  handling). Record the sign-off before the next release.

## P1 — Unimplemented features from the specifications

- **T17: native LangChain4j guardrails.** Implement `InputGuardrail`/`OutputGuardrail` wrappers
  over `GuardrailPipeline` matching the pinned LangChain4j API and wire them into AI Services,
  with a real AI Service + fake-model test. Currently only the manual
  `GuardrailAiServiceInterceptor`-style path exists, and the module depends on
  `langchain4j-core` for the existing integration.
- **T18: reversible masking in adapters.** Wire `ReversiblePiiMasker` into both Spring AI and
  LangChain4j for blocking and streaming paths: tokenize input, call `reidentify` after output
  rails, default entity allow-list empty, block when `sessionId` is missing. Resolve the open
  contradiction between the specification's "never restore secrets (`API_KEY`, `JWT`,
  `PRIVATE_KEY`, `SECRET_ASSIGNMENT`)" and the current vault/tests that allow restoring
  `SECRET_ASSIGNMENT`; document the decision and cover all four adapter paths.
- **Quality targets and uncovered slices.** Close or explicitly re-baseline the missed targets
  in [QUALITY.md](QUALITY.md#44-quality-targets-spec-section-3---honest-attainment): jailbreak EN
  FPR `0.2600` and RU recall `0.2923`; PII EN FPR `0.6000` with all five benign categories above
  `0.05`; toxicity EN `0.6800/0.0600` and RU dev `0.6640`; toxicity RU holdout goal. Add the
  missing jailbreak dev-validation corpus/report and scorecard row. Any tuning stays dev-only
  with one controlled holdout run per stage.
- **JGuardWarden (W01–W08 / T16) decision.** W01 model selection failed or was incomplete in
  local work and W02–W08 have no implementation in this repository. Keep Warden out of the 2.1
  line; decide whether to fund a separate `jguardwarden` project before adding any code.
- **Research backlog from lab experiments (not verified in this repository).** Revisit RU quoted
  prompt-injection recall (`ru-29`), decoding layers (`%20`, `\uXXXX`, base64 without context,
  nested base64), long attacks over 140 characters, the RU `RU_HATE_I_HATE_YOU` lexicon case,
  toxicity latency, and a Stage 2 NeMo GPU comparison. The local lab corpus stays local-only
  unless its license/publication question is resolved.

## P2 — Documentation, tests and maintenance

- Keep [docs/RESEARCH.md](RESEARCH.md) current after any new evaluation; do not rewrite history
  to make pre-fix reports look post-fix, and keep failed/invalid runs recorded separately.
- Expand `DocumentationConsistencyTest` to cover relative links and version/errata consistency
  for `RESEARCH.md`/`ROADMAP.md` and future docs, without hard-coding volatile numbers in a way
  that blocks legitimate updates.
- Replace remaining `Thread.sleep`-based waiting in `JudgeOrchestratorTest`,
  `OllamaClientTest` and `OpenAiClientTest` with deterministic clock/condition-based tests.
- Keep generated corpora, raw lab prompts/responses, local databases, model caches, `build/`
  and `.gradle/` out of git; before any push, scan staged files for keys, instance endpoints and
  local paths.
- `benchmarks/corpus/fetch-toxicity-dev.mjs` and `benchmarks/README.md` no longer reference the
  removed experimental ML pipeline (cleaned in the same maintenance change that introduced this
  roadmap).

## Out of scope (from the removed specifications)

Web UI, LLM proxying, Kubernetes/Quarkus modules, new detection languages beyond the existing
multilingual legacy, disabling/loosening tests or thresholds to get a green build, tuning on
holdout, republishing or overwriting Maven Central `2.1.0`, moving tag `v2.1.0`, rewriting the
risk/calibration model, and publishing an article or harmful evaluation corpora from this
repository.
