# JGuardrails benchmarks

This directory contains the M2 evaluation seed: a labelled JSONL corpus, a runnable benchmark harness and a checked-in baseline. The goal is to measure detector quality and latency before changing heuristics.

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
# dev-toxicity uses the generated ML-1 validation split via build-ml-corpora.mjs)
./gradlew :jguardrails-benchmarks:devPiiReport
./gradlew :jguardrails-benchmarks:devPiiLookalikesReport
# ML-1 validation split, default toxicity detector (classifier disabled)
./gradlew :jguardrails-benchmarks:devToxicityReport
# ML-1 validation split with the opt-in toxicity classifier enabled (TOX-1 combined pipeline)
./gradlew :jguardrails-benchmarks:devToxicityClassifierReport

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

The 1.1.1 seed baseline has zero mismatches. The hard-negative false-positive corpus
(`corpus/hard-negatives.jsonl`, 1,350 cases) and its CI gate are separate from this seed.
Cases whose former benign expectations conflict with intentional detector behavior are tracked
separately in `corpus/known-limitations.jsonl` and are not part of the FPR gate.

## External toxicity development set (legacy dev-only)

- **File:** [`corpus/dev-toxicity.jsonl`](corpus/dev-toxicity.jsonl) (separate legacy dev set;
  not part of the ML-1 corpora and not used for the TOX-1 validation gate after ML-1).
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
- **Status:** rows from this file are excluded from the ML-1 corpora by normalized SHA-256.
  Historical pre-ML measurements on this file (recall 0.735 / FPR 0.008) are superseded for
  validation gates by the ML-1 validation split below; the file and builder remain for
  provenance and the `ToxicityDevSetRegressionTest` provenance check.

## Dev validation toxicity reporting (TOX-1)

Per ML-1, toxicity dev reporting and gates use only the ML-1 validation split
(`benchmarks/ml/corpora/toxicity-validation.jsonl`, including authored hard benign), never the
train split. Generate the ignored ML corpora first with:
`node benchmarks/ml/build-ml-corpora.mjs`. The train split (`toxicity-train.jsonl`) is for
model fitting only.

- `./gradlew :jguardrails-benchmarks:devToxicityReport` runs the default detector (classifier
  disabled) on the validation split and writes `benchmarks/dev-toxicity-report.{json,md}`.
- `./gradlew :jguardrails-benchmarks:devToxicityClassifierReport` runs the same split with the
  opt-in toxicity classifier enabled and writes
  `benchmarks/dev-toxicity-classifier-report.{json,md}`.
- Current TOX-1 metrics, label confirmation and hard-negative results are recorded in
  [`../tools/ml/TOX1_VALIDATION.md`](../tools/ml/TOX1_VALIDATION.md). At the combined
  operating point (classifier enabled with TOX-1 default thresholds EN 0.96 / RU 0.93):
  EN recall 0.8692 / FPR 0.0280, RU recall 0.8157 / FPR 0.0278, overall 0.8418 / 0.0279;
  hard-negative gate green (toxicity 0/450 with either default-off or classifier-on).
  Thresholds in `thresholds.json` are unchanged.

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

# dev-toxicity validation split (generated via build-ml-corpora.mjs) -> benchmarks/dev-toxicity-report.{json,md}
./gradlew :jguardrails-benchmarks:devToxicityReport
# opt-in toxicity classifier on the same validation split -> benchmarks/dev-toxicity-classifier-report.{json,md}
./gradlew :jguardrails-benchmarks:devToxicityClassifierReport
```

If a required generated corpus is missing, the task fails with an error naming the corpus and
the build script command (`JGUARDRAILS_CORPUS_CACHE=... node benchmarks/corpus/build-v2-corpora.mjs`).
The script applies only documented mechanical filtering and SHA-256 ranking; it never prints
example text. The generated JSONL corpora are ignored by git; provenance is pinned by the
committed manifests `corpus/holdout-v2/manifest.jsonl` and `corpus/dev-pii-secrets.manifest.jsonl`.
Each manifest entry records the source dataset, pinned revision, source row line and SHA-256 of
the case text. Re-running the script verifies the committed manifests before writing the files.
`V2CorpusTest` always enforces source/license provenance and manifest integrity, and when the
generated files are present also enforces schema, minimum counts, EN/RU coverage, content hashes
and non-overlap with existing dev corpora and the old holdout using normalized-text hashes only
(no text is shown in failure output).

## Authored dev PII lookalikes corpus

- **File:** [`corpus/dev-pii-lookalikes.jsonl`](corpus/dev-pii-lookalikes.jsonl) (committed)
- **License/provenance:** all cases are synthetic examples authored for this repository and
  licensed under Apache-2.0 (`source: jguardrails-authored-pii-lookalikes`); no real personal
  data is included and no holdout text is copied.
- **Counts:** 140 cases (`detector: pii`, `split: dev`): 100 benign negatives (10 per category
  and language for `benign_url`, `benign_date`, `benign_version`, `benign_order_number`,
  `benign_number` in EN/RU) and 40 weak-entity positives with explicit context (8 each for
  `PHONE`, `SSN`, `PASSPORT`, `DATE_OF_BIRTH`, `IP_ADDRESS`; 4 EN + 4 RU per entity) with mapped
  spans.
- **Validation:** `PiiLookalikesCorpusTest` checks schema loading via `BenchmarkCaseLoader`,
  authored license/split, per-category/language counts, weak-entity spans and explicit context
  anchors, and non-overlap with dev corpora and holdout sets using normalized-text SHA-256
  hashes only (no text is printed on overlap). `V2CorpusTest` includes this corpus in its
  overlap checks.
- **Baseline report command:** `./gradlew :jguardrails-benchmarks:devPiiLookalikesReport`.
  When this report is committed, `ReportProvenanceTest` checks its corpus SHA-256 and scans it
  for raw corpus text.

## External holdout (report-only)

The external holdout lives in [`corpus/holdout/`](corpus/holdout/) and is built only from public
licensed datasets (sources, revisions, licenses and selection rules are in
[`corpus/holdout/README.md`](corpus/holdout/README.md) and `corpus/holdout/sources.json`). It is
report-only: no threshold gate until at least three releases have been measured, and template
authors must not read or edit it (`CONTRIBUTING.md` rule 8). Quality figures in the top-level
README are taken only from the checked-in report:

- [`holdout-report.md`](holdout-report.md)
- [`holdout-report.json`](holdout-report.json)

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
- `modelSha256` — sorted SHA-256 map of bundled model resources when present (`{}` / `none`
  until a model ships);
- `llmCalls` — number of external LLM calls (0 for built-in detectors).

Fields affecting metrics (corpus hash, version, commit, resource/model hashes, counts and
metrics) are deterministic for the same inputs; latency, environment and `generatedAt` are
informational. `ReportProvenanceTest` validates the committed reports: JSON/Markdown pairs exist,
`corpusSha256` and version agree across JSON/Markdown, generated corpus JSONL hashes match when
the JSONL is present, mismatches carry no raw-text fields and source case text is absent.
Version equality with `jguardrails.version` is enforced strictly for every provenance-aware
report; legacy reports from before this metadata (the old 1.2.0/2.0.0 holdout reports and 2.0.0
baseline) are skipped by that check and must be regenerated in the final confirmatory run
(BEN-4).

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
