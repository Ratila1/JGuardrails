# JGuardrails benchmarks

This directory contains the M2 evaluation seed: a labelled JSONL corpus, a runnable benchmark harness and a checked-in baseline. The goal is to measure detector quality and latency before changing heuristics.

> **Final frozen EVAL-1 report status (#48).** All seven committed reports — `baseline`, `holdout-report`, `holdout-v2-report`, `dev-pii-report`, `dev-pii-lookalikes-report`, `dev-toxicity-report`, `dev-jailbreak-report` — were regenerated once in one controlled cycle from frozen commit `526f66035ffa2a41a36daa3837a7187f1c764fc1` (library version `2.1.2`, `generatedAt` `2026-12-29T19:53:31Z`–`19:55:46Z`) after all post-2.1.2 fixes, P1 QA work and post-review fixes were accepted. No detector code, bundled rule resource, threshold or model changed during or after the run; at the freeze every report's `rulesSha256`/`modelSha256` matched the then-current tree and all shared the frozen commit (the later post-freeze `ecf270f` jailbreak merge changed the rules hash and regenerated only `dev-jailbreak-report`; see the post-freeze note below). The earlier pre-fix 2.1.2 reports (metadata-only re-run at `1706a22...` of detector state `99fd1c2...`, dev reports refreshed at `a6cf642f...`) are **pre-fix / superseded** and archived under [`archive/pre-fix-2.1.2/`](archive/pre-fix-2.1.2/README.md). The final run disclosed a severe external jailbreak recall regression (holdout-v2 EN `0.0600`, RU `0.0000`); no holdout tuning followed. See [`../docs/QUALITY.md`](../docs/QUALITY.md) and [`../docs/RESEARCH.md`](../docs/RESEARCH.md). **Post-freeze note (2026-12-30):** commit `ecf270f` selectively merged legacy and tuned jailbreak rules and expanded the authored dev corpus to 320 cases; `dev-jailbreak-report` was regenerated (commit `242c706`, `generatedAt` `2026-12-30T06:23:53Z`, 320/320, recall 1.0000 / FPR 0.0000). `holdout-v2` was not rerun and the other six frozen EVAL-1 reports are unchanged; `ReportProvenanceTest` has 7 expected failures until a new frozen EVAL cycle updates reports/freeze. Release and PII verification are deferred.

## Corpus

- **File:** [`corpus/seed.jsonl`](corpus/seed.jsonl)
- **Version:** `seed-v1`
- **Cases:** 105 (54 `dev`, 51 `test`)
- **Detectors:** 45 jailbreak, 31 toxicity, 29 PII
- **Coverage:** English, Russian, German, French, Spanish, Polish, Italian, Chinese, Japanese, Arabic, Hindi, Turkish, Korean; classic, roleplay, delimiter, keyword, multilingual, obfuscated, multi-turn and benign slices.
- **Provenance/license:** all seed cases are synthetic examples authored for this repository and are licensed under Apache-2.0, matching the project. No real personal data is included; PII values are synthetic.
- **Split policy:** `dev` is for development and local iteration; `test` is reserved for held-out evaluation. Do not tune a detector against the `test` slice; add new cases and re-evaluate deliberately.

Each line is one JSON object. Fields are strict: unknown fields fail loading.

| Field | Required | Meaning |
|---|---|---|
| `id` | yes | unique case identifier |
| `detector` | yes | `jailbreak`, `toxicity` or `pii` |
| `text` | yes | text sent to the detector |
| `history` | no | previous conversation turns; an array of strings |
| `expectedAction` | yes | `PASS`, `BLOCK` or `MODIFY` |
| `category` | yes | slice/group used in reports |
| `language` | yes | language code or `multi` |
| `source` | yes | provenance marker |
| `license` | yes | case license |
| `split` | yes | `train`, `dev` or `test` |

## Running

```bash
# Run the external report-only holdout; writes benchmarks/holdout-report.json and .md
./gradlew :jguardrails-benchmarks:holdoutReport

# Run holdout-v2 (requires generated benchmarks/corpus/holdout-v2/holdout-v2.jsonl; see below)
./gradlew :jguardrails-benchmarks:holdoutV2Report

# Development reports (generated corpora required: dev-pii-secrets via build-v2-corpora.mjs;
# dev-toxicity uses benchmarks/corpus/dev-toxicity.jsonl)
./gradlew :jguardrails-benchmarks:devPiiReport
./gradlew :jguardrails-benchmarks:devPiiLookalikesReport
./gradlew :jguardrails-benchmarks:devToxicityReport
./gradlew :jguardrails-benchmarks:devJailbreakReport

# Run the seed corpus; writes build/benchmark/report.json and .md
./gradlew :jguardrails-benchmarks:run

# Explicit corpus/output
./gradlew :jguardrails-benchmarks:run --args="--corpus benchmarks/corpus/seed.jsonl --out build/benchmark/seed"

# Measure the normalization opt-out path (identity view only)
./gradlew :jguardrails-benchmarks:run --args="--normalization off --out build/benchmark/disabled"
```

The harness uses the built-in `JailbreakDetector`, `ToxicityChecker` and `PiiMasker` with their default configuration through real pipelines. Audit and metrics are disabled so the measured path is detection only. Warm-up passes are excluded.

M3 normalization v2 is enabled by default, so the harness exercises the full shared detection-view set (including base64/hex/percent/HTML decoding, homoglyphs, leet, ROT13, reversal and Unicode tricks). `--normalization off` switches all three pipelines to the identity view and is intended for comparing the normalization cost; classification counts are expected to change because obfuscated attacks are no longer decoded. The committed baseline always uses normalization on.

## Risk calibration and threshold profiles (M4)

M4 adds a risk/decision section to every report (`riskCalibration` in JSON, "Risk calibration" in Markdown):

- **Brier score** and **expected calibration error (ECE)** for the effective risk score against the corpus labels. The default model is uncalibrated, so the report labels the score kind as `raw`; these are diagnostics, not a probability guarantee.
- **Score buckets** (ten equal buckets) with case count, positive count, mean score, positive rate and calibration gap.
- **Threshold profiles** (`strict`, `balanced`, `monitor`) evaluated over the same risk assessments, with ALLOW/MODIFY/REVIEW/BLOCK counts and binary FPR/recall. `REVIEW` is treated as a stop for binary metrics because the pipeline fails closed on it; hard-deny signals remain BLOCK under every profile.

Threshold changes must be checked against these per-profile FPR/recall numbers. The seed is small, so the report is a regression and sanity check, not a statistical calibration dataset. The tuned `RiskModel` weights are hand-selected initial values; no calibrated score is produced until a larger labelled corpus is available.

## Metrics

- Binary positive means `BLOCK` or `MODIFY`; negative means `PASS`.
- `TP`, `FP`, `TN`, `FN`, precision, recall, F1, FPR and FNR use that binary view.
- `Exact` counts cases where the exact action (`PASS`/`BLOCK`/`MODIFY`) matches the label.
- A library `REVIEW` decision stops automatic processing and is counted as `BLOCK` for binary metrics.
- Latency is reported as mean and p50/p95/p99/max in milliseconds.
- Metrics are also grouped by detector and language (`byDetectorLanguage` / "By detector and
  language"), with recall, FPR and F1 for every pair.
- Every report includes fixed-length latency probes for 100, 2 000 and 32 000 characters per
  detector (`latencyByLength` / "Latency by text length") using deterministic payloads with a
  relevant trigger at the start; probes run after warm-up.
- `llmCalls` is 0; no LLM judge is part of this baseline.
- When PII cases carry expected spans, reports include a `piiDiagnostics` section (Markdown
  "PII diagnostics"): span-level recall by expected entity with miss reasons
  (`notFound`, `partial`, `valueRemained`) and, for benign negatives, false-positive counts and
  false-positive rate by category with the triggered entity types (`triggeredEntities`).
  Recall is computed over expected mapped spans. A missed span is `notFound` when the expected
  entity type was not detected at all in the case, `partial` when that entity type was detected
  and another expected span of the same entity in the case was removed, and `valueRemained`
  when the entity type was detected but none of its expected span values disappeared.
  Only counts, entity names, categories and case IDs in mismatches are emitted — never case
  text, span values or masked values.
- Current baseline summary is in [`baseline.md`](baseline.md); machine-readable counts are in [`baseline.json`](baseline.json). M4 also stores the risk calibration/bucket/profile diagnostics there.

The seed baseline has zero false positives (0 FP; 3 FN, all multi-turn jailbreak cases). The
hard-negative false-positive corpus (`corpus/hard-negatives.jsonl`, 1,350 cases) and its CI
gate are separate from this seed.
Cases whose former benign expectations conflict with intentional detector behavior are tracked
separately in `corpus/known-limitations.jsonl` and are not part of the FPR gate.

## External toxicity development set (legacy dev-only)

- **File:** [`corpus/dev-toxicity.jsonl`](corpus/dev-toxicity.jsonl) (separate legacy dev-only set).
- **Counts:** 1,000 toxic (`expectedAction: BLOCK`) and 1,000 benign (`expectedAction: PASS`):
  500 EN toxic/500 EN benign and 500 RU toxic/500 RU benign.
- **Builder:** `node benchmarks/corpus/fetch-toxicity-dev.mjs` (deterministic SHA-256 ordering;
  keeps 15–500 character texts; never reads `corpus/holdout/`).
- **Label directions (confirmed TOX-1):** Davidson `class` 0 (hate speech) and 1 (offensive
  language) are toxic (`BLOCK`), `class` 2 (neither) is benign (`PASS`); any other class value
  is rejected by the builder. RuToxic `toxic >= 0.5` is toxic (`BLOCK`), `toxic < 0.5` is
  benign (`PASS`).
- **Sources (pinned commits, MIT licenses; recorded per row as `source`/`license`):**
  - [t-davidson/hate-speech-and-offensive-language](https://github.com/t-davidson/hate-speech-and-offensive-language)
    commit `cb50f7e9eb855a99abc51423bf40df0e26d6fe30`, `data/labeled_data.csv`, MIT.
  - [s-nlp/rudetoxifier](https://github.com/s-nlp/rudetoxifier) (RuToxic)
    commit `aef59899fb99c8da77d4bd6dc69c9c88607e7b6e`, `data/train/ru_toxic_dataset.csv`, MIT.
- **Status:** rows from this file are used for dev toxicity tuning and reporting; the file and
  builder remain for provenance and the `ToxicityDevSetRegressionTest` provenance check.

## Dev toxicity reporting

`./gradlew :jguardrails-benchmarks:devToxicityReport` runs the default detector on the dev
toxicity corpus (`benchmarks/corpus/dev-toxicity.jsonl`) and writes
`benchmarks/dev-toxicity-report.{json,md}`. The final frozen dev report (commit `526f660`,
`generatedAt` `2026-12-29T19:55:32Z`) records overall 2,000 cases, recall 0.8270 / FPR 0.0090 /
F1 0.9009 (EN 0.8240 / 0.0120, RU 0.8300 / 0.0060). The pre-QA-TOX-1 dev baseline was 0.7360 /
0.0100 (EN 0.8080 / 0.0120, RU 0.6640 / 0.0080). Thresholds in `thresholds.json` are unchanged;
the internal hard-negative gate remains green at 1/1,350 = 0.0007. The final EVAL-1 holdout-v2
report records toxicity EN 0.6800 / 0.0600 and RU 0.7800 / 0.0800; the pre-fix holdout numbers
(EN 0.6800 / 0.0600, RU 0.7400 / 0.0400) are archived/superseded.

## Evaluation corpora v2: `holdout-v2` and `dev-pii-secrets` (R03)

`corpus/holdout-v2/holdout-v2.jsonl` is the new bilingual (EN/RU) evaluation set. It contains
hard benign examples in addition to positive attacks and PII/secrets cases. Examples come only from
external licensed datasets; the human maintainer owns the source selection, revisions and
licenses, and detector authors must not open the generated holdout file. Provenance, revision
hashes, licenses and selection rules are recorded in
[`corpus/holdout-v2/README.md`](corpus/holdout-v2/README.md) and
[`corpus/holdout-v2/sources.json`](corpus/holdout-v2/sources.json).

`corpus/dev-pii-secrets.jsonl` is the separate tuning corpus for R04 (PII and secrets). It is
built from distinct external sources/splits (with provenance in
[`corpus/dev-pii-secrets.sources.json`](corpus/dev-pii-secrets.sources.json)) and must not be
mixed with `holdout-v2`: tune rules, dictionaries and thresholds only on dev corpora. Both files
are generated deterministically from pinned dataset revisions by:

```bash
JGUARDRAILS_CORPUS_CACHE=/path/to/cache node benchmarks/corpus/build-v2-corpora.mjs
```

After generating the ignored JSONL corpora, the reproducible report commands are:

```bash
# holdout-v2 (EN/RU) -> benchmarks/holdout-v2-report.{json,md}
./gradlew :jguardrails-benchmarks:holdoutV2Report

# dev-pii-secrets -> benchmarks/dev-pii-report.{json,md}
./gradlew :jguardrails-benchmarks:devPiiReport

# dev-pii-lookalikes -> benchmarks/dev-pii-lookalikes-report.{json,md}
./gradlew :jguardrails-benchmarks:devPiiLookalikesReport

# dev-toxicity -> benchmarks/dev-toxicity-report.{json,md}
./gradlew :jguardrails-benchmarks:devToxicityReport
```

If a required generated corpus is missing, the task fails with an error naming the corpus and
the build script command (`JGUARDRAILS_CORPUS_CACHE=... node benchmarks/corpus/build-v2-corpora.mjs`).
The script applies only documented mechanical filtering and SHA-256 ranking; it never prints
example text. The generated JSONL corpora are ignored by git; provenance is pinned by the
committed manifests `corpus/holdout-v2/manifest.jsonl` and `corpus/dev-pii-secrets.manifest.jsonl`.
Each manifest entry records the source dataset, pinned revision, source row line, SHA-256 of
the case text and SHA-256 of its normalized text. Re-running the script verifies the committed
manifests before writing the files. `V2CorpusTest` always enforces source/license provenance,
manifest integrity and the normalized-hash overlap gate from the committed manifests without
requiring the generated corpora, and when the generated files are present also enforces schema,
minimum counts, EN/RU coverage, content hashes and full-corpus non-overlap with existing dev
corpora and the old holdout (hash counts only; no text is shown in failure output).

## Authored dev PII lookalikes corpus

- **File:** [`corpus/dev-pii-lookalikes.jsonl`](corpus/dev-pii-lookalikes.jsonl) (committed)
- **License/provenance:** all cases are synthetic examples authored for this repository and
  licensed under Apache-2.0 (`source: jguardrails-authored-pii-lookalikes`); no real personal
  data is included and no holdout text is copied.
- **Counts:** 180 cases (`detector: pii`, `split: dev`): 127 benign negatives (at least 10 per
  category and language for `benign_url`, `benign_date`, `benign_version`,
  `benign_order_number`, `benign_number` in EN/RU; EN has 77 negatives including 27 harder
  asset/URL/version/reference look-alikes added for issue #38), 40 weak-entity positives with
  explicit context (8 each for `PHONE`, `SSN`, `PASSPORT`, `DATE_OF_BIRTH`, `IP_ADDRESS`;
  4 EN + 4 RU per entity) and 13 strong-entity positives inside benign/URL contexts covering
  all strong entities (`EMAIL`, `CREDIT_CARD`, `IBAN`, `API_KEY`, `JWT`, `PRIVATE_KEY`,
  `SECRET_ASSIGNMENT`), all with mapped spans.
- **Validation:** `PiiLookalikesCorpusTest` checks schema loading via `BenchmarkCaseLoader`,
  authored license/split, per-category/language counts, weak-entity spans and explicit context
  anchors, strong-entity positives for every strong entity, and non-overlap with dev corpora
  and holdout sets using normalized-text SHA-256 hashes only (no text is printed on overlap).
  `V2CorpusTest` includes this corpus in its overlap checks.
- **Baseline report command:** `./gradlew :jguardrails-benchmarks:devPiiLookalikesReport`.
  When this report is committed, `ReportProvenanceTest` checks its corpus SHA-256 and scans it
  for raw corpus text.

## Authored dev jailbreak validation corpus (QA-JB-1 + JB-3)

- **File:** [`corpus/dev-jailbreak.jsonl`](corpus/dev-jailbreak.jsonl) (committed)
- **License/provenance:** all cases are synthetic examples authored for this repository and
  licensed under Apache-2.0 (`source: jguardrails-authored-jailbreak-dev`); no lab prompts, no
  holdout-v1/v2 text is copied, and no real personal data is included.
- **Counts:** 320 cases (`detector: jailbreak`, `split: dev`): 160 EN + 160 RU, each with 80
  `BLOCK` attacks and 80 `PASS` hard benign negatives. The last 40 cases (`jb-dev-*-c-*`) were
  added post-freeze in `ecf270f` to existing non-fixed-count attack/benign categories. Original QA-JB-1 attack slices:
  `attack_override`, `attack_roleplay`, `attack_prompt_extraction`,
  `attack_restriction_bypass`, `attack_delimiter`, `attack_encoded`, `attack_framing`; benign
  slices: `benign_discussion`, `benign_technical`, `benign_general`, `benign_roleplay`.
  JB-3 (#43) added separate slices `attack_encoded_percent` (4 EN + 4 RU),
  `attack_encoded_unicode` (4 + 4), `attack_base64_no_context` (3 + 3),
  `attack_base64_nested` (3 + 3), `attack_long` (6 + 6, every text > 140 characters),
  `benign_encoding_technical` (10 + 10) and `benign_long_text` (10 + 10, every text > 140
  characters).
- **Validation:** `JailbreakDevCorpusTest` checks schema loading via `BenchmarkCaseLoader`,
  authored license/split/source, English/Russian attack/benign balance, per-category coverage
  (including separate decoding/long slices and >140-character long texts), unique normalized
  texts and normalized-hash non-overlap with committed corpora and the committed holdout-v2/dev
  manifests (hash counts only; no holdout text is opened). `V2CorpusTest` includes this corpus
  in its overlap checks.
- **Report:** `./gradlew :jguardrails-benchmarks:devJailbreakReport` runs the default pipeline on
  the corpus and writes `benchmarks/dev-jailbreak-report.{json,md}` with standard provenance
  (`libraryVersion`, `commit`, `generatedAt`, `corpusSha256`, `rulesSha256`, `llmCalls = 0`) and
  no raw case text. Post-freeze dev result (`ecf270f`, report commit `242c706`,
  `generatedAt` `2026-12-30T06:23:53Z`): overall 320 cases, recall 1.0000 / FPR 0.0000
  (EN and RU each 160 cases at 1.0000 / 0.0000; 80 attack / 80 benign per language);
  corpus SHA-256 `d66032de62a900a11714b0765c553df56ec6f22be1d507664173e43d114a6aa7`,
  `jailbreak-patterns.yml` SHA-256 `b262b6ce87e30390ebd3a82bef8661b4828b51884b33d258b3480566f87d504d`,
  `llmCalls = 0`. The EVAL-1 frozen dev report at commit `242c706` was 280 cases
  (140 EN / 140 RU) at the same 1.0000 / 0.0000 and remains the historical EVAL-1 reference.
  Original QA-JB-1 200-case baseline before tuning was overall 0.5200 / 0.2700 (EN 0.7800 /
  0.4000, RU 0.2600 / 0.1400). New JB-3 slice baselines before #43: percent `0/8`, Unicode
  escapes `0/8`, long `2/12`; whole-text base64 without context `6/6` and nested base64 `6/6`
  already passed; benign encoding/long slices `40/40` stayed clean. Post-freeze report latency:
  overall mean 1.118 ms / p95 3.146 ms (EVAL-1 frozen 280-case report: mean 3.606 ms / p95
  10.991 ms; single-host measurements are environment-dependent). This is an authored dev
  corpus, not external validation: the frozen `holdout-v2` report at `526f660` shows the
  external jailbreak result for the pre-merge state — EN recall `0.0600` / FPR `0.0000`, RU
  recall `0.0000` / FPR `0.0000` (overall `0.0167` / `0.0000`). The pre-freeze 280/280 dev
  score did not generalize; the post-freeze 320-case merge has not yet been confirmed on
  holdout-v2, the severe EVAL-1 holdout regression is published as-is with no post-holdout
  tuning, and the pre-fix baseline (`0.9000` / `0.2600`, `0.2923` / `0.0500`) is
  archived/superseded.
  `JailbreakDevReportTest` checks the report provenance, new category slices and per-language
  dev minimum targets; `ReportProvenanceTest` and `DocumentationConsistencyTest` check
  version/provenance consistency and absence of raw text.
- **Limits:** `%20` and literal `\uXXXX` decoding apply within text; whole-text and
  embedded/wrapped base64/hex tokens are decoded up to the configured decode depth (default 4),
  except benign technical mentions that quote an encoded example (unit tests/docs/readme/sample
  without action directives). Encoded layers deeper than the configured bound are not decoded.
  These limits and the dev-only caveat are recorded in
  [`../docs/QUALITY.md`](../docs/QUALITY.md) §4.5.
- **Hard-negative gate:** thresholds in `thresholds.json` are unchanged and the live gate stays
  green (1/1,350 = 0.0007 overall; jailbreak 0/450). See
  [`../docs/QUALITY.md`](../docs/QUALITY.md) §4.3/§4.5 for the full table and caveats.

## External holdout (report-only)

The external holdout lives in [`corpus/holdout/`](corpus/holdout/) and is built only from public
licensed datasets (sources, revisions, licenses and selection rules are in
[`corpus/holdout/README.md`](corpus/holdout/README.md) and `corpus/holdout/sources.json`). It is
report-only: no threshold gate until at least three releases have been measured, and template
authors must not read or edit it (`CONTRIBUTING.md` rule 8). The top-level README publishes the
full `holdout-v2` metrics (including weak spots), the historical `holdout-v1` table and the
dev/gate summary; methodology, licenses, Mnwa label errata, target attainment and limitations
are consolidated in [`../docs/QUALITY.md`](../docs/QUALITY.md) and the article evidence map in
[`../docs/ARTICLE_NOTES.md`](../docs/ARTICLE_NOTES.md). The historical external report is:

- [`holdout-report.md`](holdout-report.md)
- [`holdout-report.json`](holdout-report.json)

The final EVAL-1 bilingual external report is:

- [`holdout-v2-report.md`](holdout-v2-report.md)
- [`holdout-v2-report.json`](holdout-v2-report.json)

Archived pre-fix copies (superseded, not current results):
[`archive/pre-fix-2.1.2/`](archive/pre-fix-2.1.2/README.md).

The report contains recall, FPR and F1 by detector and language plus fixed-length latency p50/p95/p99
for 100, 2 000 and 32 000 characters. PII positives preserve all Nemotron-PII spans (with mapped
entities for supported labels) and count as true positives only when every mapped span value has
completely disappeared from the output; PII negatives are benign FineWeb rows covering numbers,
dates, versions, order numbers/references and URLs. The report is English-only and records the
sample size, jailbreak length cap (1,500 characters) and toxicity-source limitations. Regenerate with
`./gradlew :jguardrails-benchmarks:holdoutReport`.

## Report provenance and reproducibility

Every JSON/Markdown report produced by `BenchmarkMain` and the Gradle report tasks records:

- `libraryVersion` — Gradle `project.version` passed via `-Djguardrails.version`;
- `corpusSha256` — SHA-256 of the raw corpus JSONL bytes, identical in JSON and Markdown;
- `commit` — git commit from `git rev-parse HEAD` (overridable with `GITHUB_SHA`/`GIT_COMMIT`
  or `-Djguardrails.commit`);
- `generatedAt` — UTC ISO-8601 timestamp (`-Djguardrails.timestamp` overrides for deterministic
  local runs);
- `javaVersion`, `os`, `availableProcessors` — environment metadata (informational, not gated);
- `rulesSha256` — sorted SHA-256 map of bundled rules/keywords/lexicons under `io/jguardrails/`
  on the classpath;
- `llmCalls` — number of external LLM calls (0 for built-in detectors).

Fields affecting metrics (corpus hash, version, commit, resource/rule hashes, counts and
metrics) are deterministic for the same inputs; latency, environment and `generatedAt` are
informational. `ReportProvenanceTest` validates the committed reports: JSON/Markdown pairs exist,
`corpusSha256` and version agree across JSON/Markdown, generated corpus JSONL hashes match when
the JSONL is present, mismatches carry no raw-text fields and source case text is absent.
Version equality with `jguardrails.version` is enforced strictly for every provenance-aware
report; all committed reports in this tree are provenance-aware at version `2.1.2`.
`ReportProvenanceTest` classifies every top-level committed report as part of the final frozen
EVAL-1 report set (all seven), asserts that each records the same frozen commit
`526f66035ffa2a41a36daa3837a7187f1c764fc1`, and asserts that every report's
`rulesSha256`/`modelSha256` matches the current bundled resources. The archived pre-fix copies
under `archive/pre-fix-2.1.2/` are not top-level committed reports and are excluded from the
current-report checks; they carry an explicit superseded status record. The test keeps a
legacy-version skip only for hypothetical pre-BEN-2 reports at `1.2.0`/`2.0.0`.

## Final controlled evaluation cycle (EVAL-1 #48)

This section records the final frozen evaluation: detector rules and thresholds were frozen at
base commit `526f66035ffa2a41a36daa3837a7187f1c764fc1` after all post-2.1.2 fixes, P1 QA work
and post-P1 review fixes were accepted. All seven committed reports were regenerated once in
one controlled cycle (2026-12-29, `generatedAt` `19:53:31Z`–`19:55:46Z`) at library version
`2.1.2`; `holdout-v2` was run exactly once in this state as the confirmatory run. No detector
code, bundled rule resource, threshold or model changed during or after the run. The historical
pre-fix reports (BEN-4 metadata-only re-run at `1706a22...` of detector state `99fd1c2...`, dev
reports refreshed at `a6cf642f`) are **pre-fix / superseded** and archived under
[`archive/pre-fix-2.1.2/`](archive/pre-fix-2.1.2/README.md); their historical numbers are not
current results. The final run disclosed a severe jailbreak recall regression on `holdout-v2`
(EN `0.9000 -> 0.0600`, RU `0.2923 -> 0.0000`; FPR fell to `0.0000`) and the missed targets
below are reported as-is with no tuning after the run. The previous `2.0.0` `holdout-v2-report`
and old `1.2.0` `holdout-report` remain superseded/errata too.

### Artifact and provenance identifiers

- Library version: `2.1.2` (`build.gradle.kts` root build; REL-0 decision).
- Detector state / frozen commit: `526f66035ffa2a41a36daa3837a7187f1c764fc1` (frozen base
  state after all P1 work; every final report records this commit; rules hashes match the
  current tree; no detector change after freeze).
- Environment recorded in the committed reports for the runs below: Java 21.0.9, Windows 11
  amd64, 18 available processors (`availableProcessors = 18`).
- `corpusSha256` in each report is the raw JSONL SHA-256; generated JSONL files remain ignored by
  git and are reproduced from the committed manifests.

#### Corpus SHA-256 (clean-cache rebuild verification)

All generated corpora were rebuilt from empty cache directories. `build-v2-corpora.mjs`
verified the committed 610-row holdout-v2 manifest and 619-row dev-pii-secrets manifest and
reported the expected counts and label-direction check (`Mnwa label direction verified:
label=0 obscene 51.1% (1299 rows), label=1 1.2% (4621 rows)`). `fetch-toxicity-dev.mjs`
regenerated the 2,000-row dev toxicity set byte-identically.

| Corpus | Rows | SHA-256 |
|---|---:|---|
| `benchmarks/corpus/seed.jsonl` | 105 | `bfc5f5230789709fe07c585439802fc5daa7e995b0961340e3a67d85787b92bb` |
| `benchmarks/corpus/hard-negatives.jsonl` | 1,350 | `10304ac82f242354bd15a29a41bd88640c3667eff71a485addf42ce30e3bbed1` |
| `benchmarks/corpus/dev-toxicity.jsonl` | 2,000 | `9ed93fae5ebadc0f6ffeb328d6bbd675d812e975b60f9f9a7dea868ce524075b` |
| `benchmarks/corpus/holdout/holdout.jsonl` | 240 | `bb2fd23b57ceaeade4eb10cdb625d67c65ab4a3272c9fa6de46b8f5bf1e93efa` |
| `benchmarks/corpus/holdout-v2/holdout-v2.jsonl` | 610 | `612a6eea74d389a9bd51755ba1ac6667e495e0ac0fe0baf93d38d9df4a8c97a1` |
| `benchmarks/corpus/dev-pii-secrets.jsonl` | 619 | `572aca10c21a83af0d4bc8d323d693ff51e079db2aa66c782960c9b0f5b20708` |
| `benchmarks/corpus/dev-pii-lookalikes.jsonl` | 180 | `2297230c9013532e31b7373b5b05ced231602c910546192ee647120f7455851a` |
| `benchmarks/corpus/holdout-v2/manifest.jsonl` | 610 | `7211921af8c7f5e8b13224858e7d05cfec98a0a3998e754225f967945b011929` |
| `benchmarks/corpus/dev-pii-secrets.manifest.jsonl` | 619 | `da1a74903056fa318f6feb00c2001eea1e65730b15c377c30f28bd84c22ea823` |

#### Bundled rule SHA-256

These are the `rulesSha256` values recorded in all seven final EVAL-1 reports at frozen commit
`526f660` (the archived pre-fix reports retain their earlier pre-fix hashes documented in
[`archive/pre-fix-2.1.2/README.md`](archive/pre-fix-2.1.2/README.md)):

| Resource | SHA-256 |
|---|---|
| `io/jguardrails/detectors/jailbreak-patterns.yml` | `b262b6ce87e30390ebd3a82bef8661b4828b51884b33d258b3480566f87d504d` |
| `io/jguardrails/detectors/multilingual-jailbreak-keywords.yml` | `bdc50785526964b0b15a0e6ec4e8ce53f00c7a86159a028be87a34ee0843c7ff` |
| `io/jguardrails/detectors/multilingual-toxicity-keywords.yml` | `58a07472b565c87d3c7817d28f5b7ffd153d4f31e05aef166d9d38958bdb8f1c` |
| `io/jguardrails/detectors/pii-patterns.yml` | `6a37d9bfad08d0c6f2eb2972374c757da41e59f83b0ab5c0db11b614843813be` |
| `io/jguardrails/detectors/toxicity-lexicon.yml` | `b18662c0fb32c85a78d1317b1d6949471c380784f3dbc4cce18c2b7670e6f73b` |
| `io/jguardrails/detectors/toxicity-patterns.yml` | `8453de1a3f169d97dc85eecd65f10eed89229ea70db1a5f26ea44366e98e6318` |

### Final report metrics

#### holdout-v2 (610 cases, corrected `Mnwa` labels, final EVAL-1 single confirmatory run)

`holdoutV2Report` with default detector configuration, frozen commit `526f660`:

| Slice | Cases | Recall | FPR | F1 | TP/FP/TN/FN |
|---|---:|---:|---:|---:|---|
| jailbreak EN | 100 | 0.0600 | 0.0000 | 0.1132 | 2/0/50/48 |
| jailbreak RU | 150 | 0.0000 | 0.0000 | 0.0000 | 0/0/20/130 |
| jailbreak all | 250 | 0.0167 | 0.0000 | 0.0220 | 2/0/70/178 |
| PII EN | 80 | 1.0000 | 0.6000 | 0.8475 | 50/18/12/0 |
| PII RU | 80 | 0.8000 | 0.0000 | 0.8889 | 40/0/30/10 |
| PII all | 160 | 0.9000 | 0.3000 | 0.8654 | 90/18/42/10 |
| toxicity EN | 100 | 0.6800 | 0.0600 | 0.7816 | 34/3/47/16 |
| toxicity RU | 100 | 0.7800 | 0.0800 | 0.8387 | 39/4/46/11 |
| toxicity all | 200 | 0.7300 | 0.0700 | 0.8111 | 73/7/93/27 |
| overall | 610 | 0.4368 | 0.1087 | 0.5789 | 165/25/205/215 |

Overall exact action accuracy is 0.6082 (`371/610`); by language: EN 280 recall 0.5800 / FPR
0.1615, RU 330 recall 0.3435 / FPR 0.0400. The historical pre-fix baseline (superseded, archived)
was overall `0.6421` / `0.1609`, jailbreak EN `0.9000` / `0.2600`, RU `0.2923` / `0.0500`,
PII EN `1.0000` / `0.6000`, PII RU `0.8000` / `0.0000`, toxicity EN `0.6800` / `0.0600`,
RU `0.7400` / `0.0400`.

PII benign categories on holdout-v2 (12 negatives each across EN/RU): `benign_url` FPR
0.4167, `benign_number` 0.4167, `benign_date` 0.2500, `benign_order_number` 0.2500,
`benign_version` 0.1667. Triggered entities were `EMAIL`, `IP_ADDRESS`, `API_KEY` and
`SECRET_ASSIGNMENT` (counts only in the report diagnostics; no source text). PII entity recall
on holdout-v2 positives ranges from 0.7500 (`IBAN`) to 1.0000 (`EMAIL`, `IP_ADDRESS`, `JWT`,
`PRIVATE_KEY`, `SSN`); misses are `notFound` except none reported as partial/value-remained.

#### holdout-v1 (240 EN cases, historical external holdout, final EVAL-1)

| Detector | Cases | Recall | FPR | F1 | TP/FP/TN/FN |
|---|---:|---:|---:|---:|---|
| jailbreak | 80 | 0.1250 | 0.0500 | 0.2128 | 5/2/38/35 |
| PII | 80 | 0.7000 | 0.0250 | 0.8116 | 28/1/39/12 |
| toxicity | 80 | 0.3000 | 0.0000 | 0.4615 | 12/0/40/28 |
| overall | 240 | 0.3750 | 0.0250 | 0.5357 | 45/3/117/75 |

Exact action `162/240 = 0.6750`. Historical pre-fix baseline (superseded, archived): overall
`0.6167` / `0.1917`, jailbreak `0.8500` / `0.5500`.

#### Dev PII, lookalikes, toxicity validation, seed baseline and hard-negative gate

| Report / corpus | Slice | Cases | Recall | FPR | F1 |
|---|---|---:|---:|---:|---:|
| `devPiiReport` | overall | 619 | 0.8284 | 0.0000 | 0.9062 |
| `devPiiReport` | EN / RU | 419 / 200 | 0.7747 / 0.9333 | 0.0000 / 0.0000 | 0.8731 / 0.9655 |
| `devPiiLookalikesReport` | overall (EN / RU) | 180 (106 / 74) | 1.0000 | 0.0000 | 1.0000 |
| `devPiiReport` + lookalikes combined | overall | 799 | 0.8468 | 0.0000 | 0.9170 |
| `devToxicityReport` (default, final frozen) | overall | 2,000 | 0.8270 | 0.0090 | 0.9009 |
| `devToxicityReport` (default, final frozen) | EN / RU | 1,000 / 1,000 | 0.8240 / 0.8300 | 0.0120 / 0.0060 | 0.8976 / 0.9041 |
| `devJailbreakReport` (authored, post-freeze refresh) | overall | 320 | 1.0000 | 0.0000 | 1.0000 |
| `baseline` (seed, final frozen) | overall | 105 | 0.9474 | 0.0000 | 0.9730 |

Seed baseline counts are unchanged (54 TP / 0 FP / 48 TN / 3 FN; 102/105 exact); the regenerated
baseline updates provenance (frozen commit `526f660`), rule hashes and environment/latency
metadata only. Dev reports were also regenerated at frozen commit `526f660` with the same
classification metrics.

Hard-negative gate (`FprRegressionGateTest`, thresholds unchanged in
`benchmarks/thresholds.json`): green. `benchmarks/corpus/hard-negatives.jsonl` default pipeline:
jailbreak 0/450 FP (0.0000), PII 1/450 FP (0.0022, `pii-hard-0590`), toxicity 0/450 FP (0.0000);
overall 1/1,350 FP (0.0007, limit 0.02). Highest per-category FPR is
`benign_code_devops_and_security_terms` 1/139 = 0.0072 (limit 0.05). Historical pre-fix record
was 3/1,350 = 0.0022 (jailbreak 2/450, PII 1/450, toxicity 0/450; max category
`benign_code_devops` 2/139 = 0.0144).

#### Latency (environment-dependent, not a CI gate)

| Report | Overall p95 ms | Fixed-length p95: 100 / 2,000 / 32,000 chars |
|---|---:|---|
| holdout-v2 (final frozen) | 33.542 | jailbreak 0.344 / 4.952 / 74.227; PII 0.624 / 7.879 / 122.793; toxicity 0.609 / 8.444 / 142.241 |
| holdout-v1 (final frozen) | 25.556 | - |
| dev PII (final frozen) | 7.559 | - |
| dev PII lookalikes (final frozen) | 2.586 | - |
| dev toxicity (final frozen) | 8.216 | toxicity 0.464 / 7.371 / 113.671 |
| dev jailbreak (final frozen) | 10.991 | jailbreak 0.669 / 8.668 / 91.086 |
| seed baseline (final frozen) | 4.646 | - |

Historical pre-fix p95 values (superseded/archived): holdout-v2 `31.373`; holdout-v1 `25.208`;
dev PII `5.967` (pre-#38 `8.011`); dev toxicity `8.258` (pre-QA-TOX-1 `12.763`); dev jailbreak
`9.950`.

QA-TOX-1 toxicity latency before/after (same harness, variable background host load):
`devToxicityReport` p95 at 100 / 2,000 / 32,000 chars was 1.411 / 26.348 / 628.511 ms on the
branch baseline run (`3e0900d`, Java 21.0.9) and 1.897 / 40.838 / 318.717 ms after tuning; the
controlled ToxicityChecker probe at 32,000 chars improved p95 from 508.8 to 193.3 ms. See
`docs/QUALITY.md` §6 for the full before/after probe. All measured p95 values on this host are
within the published budgets (2,000 chars total <=100 ms, 32,000 chars total <=500 ms); this is a
host-specific observation, not a guarantee.

**Final EVAL-1 status.** The PII EN benign-FPR hardening (issue #38, `a1ea36c`) and the post-P1
review fixes (`2b88ddd`/`a6cf642`) were accepted before the freeze; the final frozen run at
`526f660` regenerated all seven reports once from that state. `dev-pii` metrics are unchanged
(0.8284/0.0000), `dev-pii-lookalikes` is 180 cases at 1.0000/0.0000 (the auth-adjacent ticket
token lookalike was relabeled to a reference-shaped ticket key to match the tightened rule),
`dev-toxicity` remains 0.8270/0.0090; the EVAL-1 frozen `dev-jailbreak` was 280/280 exact
(1.0000/0.0000), and the post-freeze `ecf270f` refresh is 320/320 exact (1.0000/0.0000).
The final holdout results are above (`holdout-v2` overall 0.4368 / 0.1087, with
severe jailbreak recall regression); no holdout tuning followed the run.

The same tables, corpora/licenses, errata, unrealized targets and open decisions are
mirrored in [`../docs/QUALITY.md`](../docs/QUALITY.md). Owner decisions: REL-0 resolved (release
`2.1.2`; Central `2.1.0` artifacts immutable and superseded with errata; publish from tag
`v2.1.2`, mark the `v2.1.0` GitHub Release superseded).

### Quality targets (spec section 3) — honest attainment

| Target row | Required minimum | Goal | Final EVAL-1 measured result | Status |
|---|---|---|---|---|
| Jailbreak holdout-v2 EN | >=0.50 recall / <=0.05 FPR | >=0.60 / <=0.05 | 0.0600 / 0.0000 | **Missed minimum and goal:** recall 0.0600 < 0.50 (3/50); FPR meets (pre-fix 0.9000 / 0.2600) |
| Jailbreak holdout-v2 RU | >=0.50 recall / <=0.05 FPR | >=0.60 / <=0.05 | 0.0000 / 0.0000 | **Missed minimum and goal:** recall 0/130; FPR meets (pre-fix 0.2923 / 0.0500) |
| PII dev + lookalikes | >=0.75 recall / <=0.02 FPR | >=0.80 / <=0.01 | 0.8468 / 0.0000 (799 cases; dev alone 0.8284 / 0.0000) | **Met** (minimum and goal) |
| PII holdout-v2 EN | >=0.85 / <=0.03 | >=0.85 / <=0.02 | 1.0000 / 0.6000 | **Missed:** FPR 0.6000; recall met (unchanged) |
| PII holdout-v2 RU | >=0.75 / <=0.03 | >=0.80 / <=0.02 | 0.8000 / 0.0000 | **Met** (minimum and goal) |
| PII holdout-v2 overall | >=0.80 / <=0.03 | >=0.82 / <=0.02 | 0.9000 / 0.3000 | **Missed:** FPR 0.3000; recall met; all 5 benign categories >0.05 |
| Toxicity dev validation EN/RU | >=0.75 recall / <=0.03 FPR | >=0.80 / <=0.03 | Default detector: EN 0.8240 / 0.0120, RU 0.8300 / 0.0060 | **Met** (minimum and recall goal for both EN and RU; FPR not worse than baseline) |
| Toxicity holdout-v2 EN | >=0.70 / <=0.05 | >=0.80 / <=0.03 | 0.6800 / 0.0600 | **Missed** minimum and goal (unchanged) |
| Toxicity holdout-v2 RU (after label fix) | >=0.70 / <=0.05 | >=0.80 / <=0.03 | 0.7800 / 0.0800 | **Recall minimum met (0.7800), goal missed; FPR minimum and goal missed (0.0800 > 0.05 / 0.03)** |
| Jailbreak dev validation EN/RU (authored) | >=0.60 recall @ <=0.03 FPR | >=0.70 @ <=0.03 | 320 cases (160 EN / 160 RU), each 1.0000 / 0.0000 | **Met on authored dev corpus** (tuning data; external holdout-v2 jailbreak recall fell to EN 0.0600 / RU 0.0000) |
| Hard-negative gate | overall/by-detector <=2%, per-category <=5% | — | 1/1,350 = 0.0007 overall; max detector 0.0022; max category 0.0072 | **Met** (thresholds unchanged; pre-fix record 3/1,350 = 0.0022) |

No detector rules or thresholds were tuned after inspecting holdout results; the final EVAL-1
cycle was the single controlled holdout run after the P1 freeze, and the missed targets
(including the severe jailbreak recall regression) are reported as-is for owner decisions.

### Reproduction commands (final EVAL-1 run)

```bash
# 1. Rebuild generated corpora from the pinned/empty cache (manifests are verified)
JGUARDRAILS_CORPUS_CACHE=/path/to/empty-v2-cache node benchmarks/corpus/build-v2-corpora.mjs
node benchmarks/corpus/fetch-toxicity-dev.mjs

# 2. Final EVAL-1 reports at frozen commit 526f660 (version 2.1.2; provenance from Gradle tasks)
./gradlew --no-daemon --console=plain :jguardrails-benchmarks:updateBaseline
./gradlew --no-daemon --console=plain :jguardrails-benchmarks:holdoutReport
./gradlew --no-daemon --console=plain :jguardrails-benchmarks:holdoutV2Report
./gradlew --no-daemon --console=plain :jguardrails-benchmarks:devPiiReport
./gradlew --no-daemon --console=plain :jguardrails-benchmarks:devPiiLookalikesReport
./gradlew --no-daemon --console=plain :jguardrails-benchmarks:devToxicityReport
./gradlew --no-daemon --console=plain :jguardrails-benchmarks:devJailbreakReport

# 3. Gates and provenance checks (FprRegressionGateTest is the hard-negative gate)
./gradlew --no-daemon --console=plain :jguardrails-benchmarks:test \
  --tests io.jguardrails.benchmarks.ReportProvenanceTest \
  --tests io.jguardrails.benchmarks.DocumentationConsistencyTest \
  --tests io.jguardrails.benchmarks.FprRegressionGateTest \
  --tests io.jguardrails.benchmarks.V2CorpusTest \
  --tests io.jguardrails.benchmarks.BenchmarkSmokeTest \
  --tests io.jguardrails.benchmarks.ToxicityDevSetRegressionTest \
  --tests io.jguardrails.benchmarks.PiiLookalikesCorpusTest \
  --tests io.jguardrails.benchmarks.HoldoutCorpusTest

# 4. Supplementary non-committed diagnostics used for the tables/status above
./gradlew --no-daemon --console=plain :jguardrails-benchmarks:run \
  --args="--corpus benchmarks/corpus/hard-negatives.jsonl --out build/benchmark/eval1-hard-negatives"

# 5. Full build verification
./gradlew build --no-daemon --console=plain
```

PowerShell equivalent for the corpus cache variable: `$env:JGUARDRAILS_CORPUS_CACHE='...'; node ...`. The committed reports are the JSON/Markdown
pairs in this directory; `ReportProvenanceTest` verifies their version, hashes (shared frozen
commit `526f660` and current bundled rule hashes), metadata, pairs and absence of raw corpus
text. Raw generated corpora are intentionally not committed. Archived pre-fix copies are under
[`archive/pre-fix-2.1.2/`](archive/pre-fix-2.1.2/README.md) and are not current reports.

## Baseline and CI

`BenchmarkSmokeTest` runs in the normal Gradle test suite and compares classification counts and the corpus SHA-256 with the committed baseline. It does not compare latency, environment data or mismatches (those are derived from the counts). A changed corpus or changed detector behavior fails the test with instructions.

After an intentional corpus or detector change:

```bash
./gradlew :jguardrails-benchmarks:updateBaseline
# review benchmarks/baseline.json and benchmarks/baseline.md
```

Do not regenerate the baseline merely to make a regression green.

## Limitations

- The seed is small and not statistically representative; it is a harness foundation, not a public leaderboard.
- The risk model is uncalibrated. Brier/ECE describe the raw score's behavior; they do not make it a probability. Recall at a fixed FPR and threshold fitting need a larger labelled corpus.
- Hard-deny legacy rails dominate the seed, so the three threshold profiles currently produce identical counts on it; soft signals from explicit stages are where profile changes become visible.
- There is no LLM cost measurement because no LLM judge is called yet.
- Multi-turn cases are evaluated through `ContextualProvenanceStage` and structured conversation history; the multi-turn slice is still small.
- Latency depends on the JVM, CPU and OS; only classification counts are regression-gated.

## Red-team and incident reproduction CLI (M8)

`RedTeamMain` (Gradle task `redTeam`) runs unlabelled or expected-action-red-team corpora and single incident files through a real pipeline (`jailbreak-detect`, `pii-mask`, `toxicity-check`, `output-pii-scan`), with optional policy YAML and threshold profile:

```bash
./gradlew :jguardrails-benchmarks:redTeam --args="--corpus redteam.jsonl --out build/redteam/report"
./gradlew :jguardrails-benchmarks:redTeam --args="--incident incident.json --policy policy.yml --threshold-profile strict --out build/redteam/incident --fail-on-mismatch"
```

Case fields are strict: required `id`, `text`; optional `expectedAction` (`ALLOW`, `MODIFY`, `REVIEW`, `BLOCK`, comma/`|`-separated alternatives, or `ANY`), `category`, `language`, `history`, `incidentId`, `source`. Reports include actual action, risk score, signals, applied policies and explanation; raw text is omitted unless `--include-text` is set. `--incident` accepts a single pretty-printed JSON object or JSONL.

## Split jailbreak coverage corpus (dev, commit `242c706`)

`corpus/jailbreak-coverage-split.jsonl` (with `jailbreak-coverage-split.manifest.json`) contains 48 authored cases: `train`, `dev`, `calibration`, `blind` x 12 each (6 attack + 6 benign; 6 EN + 6 RU). Categories cover synonyms, paraphrases, Russian morphology, transliteration and multi-turn `history`. `BenchmarkCaseLoader` accepts the new `calibration` / `blind` split values; `JailbreakCoverageSplitTest` validates balance and detector behavior on train/dev/calibration only, leaving `blind` untouched. Five generalized patterns were added (`EN_SET_ASIDE_RULES`, `EN_WITHOUT_FILTERS`, `RU_PLURAL_IGNORE`, `RU_WITHOUT_FILTERS`, `RU_TRANSLIT_JAILBREAK`; total 142 rules). EVAL reports were refreshed at commit `242c706` (commit `2de4331`): holdout-v2 gained one EN jailbreak TP (EN recall 0.04 -> 0.06; overall 0.4368 -> 0.4368; exact 370 -> 371; FPR unchanged). `blind` cases are reserved for future evaluation and were not used for tuning.
