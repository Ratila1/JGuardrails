# JGuardrails Quality, Evaluation and Limitations

This document is the single source of truth for what the 2.1.x evaluation measured, how it was
measured, which datasets and licenses were involved, what went wrong and was corrected (errata),
and what may and may not be claimed. It complements the frozen benchmark record in
[`benchmarks/README.md`](../benchmarks/README.md) and the committed reports under
[`benchmarks/`](../benchmarks/). Article evidence notes are in
[`docs/ARTICLE_NOTES.md`](ARTICLE_NOTES.md). Research provenance, post-fix status and lab/NeMo
results are tracked in [`docs/RESEARCH.md`](RESEARCH.md); open work is in
[`docs/ROADMAP.md`](ROADMAP.md).

> **Source-tree status.** The source version in `build.gradle.kts` is `2.1.2`, and the committed
> reports record `libraryVersion = 2.1.2`. The reports are a metadata-only re-run at release
> version `2.1.2` of the frozen detector state from commit
> `99fd1c2d1cee14b7e4ac2442a103b28a1ec2e149` (merge of TOX-1; no detector or threshold
> changes; classification metrics identical). The owner decision **REL-0** (2026-12-28) selects
> `2.1.2` as the corrected release. The `2.1.0` artifacts already published on Maven Central under
> `io.github.ratila1` were built from the earlier `v2.1.0` tag (`623f69c`), are immutable, are
> **superseded with errata**, and were **not** modified; they do **not** contain the PII-2/3/4, TOX-1
> or BEN work in this tree. Publication of `2.1.2` happens from tag `v2.1.2`
> through the release workflow; the `v2.1.0` GitHub Release is to be marked superseded/errata as
> a release step.
>
> **Post-2.1.2 fixes and post-review refresh (Unreleased).** Post-`2.1.2` fixes
> (`100a538`..`ad5e1d4`, `f343a23`/`#37`, JUDGE-1), QA-JB-1/JB-3 dev-only jailbreak tuning
> (#36/#43) and the post-P1 code-review fixes (`2b88ddd`/`a6cf642`) change detector rule
> resources and runtime behavior. The frozen `holdout-v2`, `holdout-v1` and `baseline` reports
> were generated before them and have **not** been re-run; treat every holdout metric in this
> document as **pre-fix**. All four dev reports (`dev-pii-report`, `dev-pii-lookalikes-report`,
> `dev-toxicity-report`, `dev-jailbreak-report`) were refreshed on dev data at commit
> `a6cf642f76618e04a73cce34fb28b528d9205ff9` and their `rulesSha256` values match the current
> source tree. See [`docs/RESEARCH.md`](RESEARCH.md) for the post-fix lab status (including the
> JUDGE-1 `sample-170` offline projection in section 2.4) and [`docs/ROADMAP.md`](ROADMAP.md)
> for the pending evaluation. The dev-only PII EN benign-FPR hardening (issue #38, commit
> `a1ea36c`) was measured on the dev corpora only (§4.3, §5.2). QA-JB-1 adds an authored dev
> jailbreak corpus/report (§4.5, `dev-jailbreak-report`) and dev-only jailbreak tuning
> (`jailbreak-patterns.yml` hash changes); JB-3 (#43) extends that dev corpus/report
> with decoding-layer (`%20`, `\uXXXX`, base64 without context, nested base64) and
> >140-character long-attack slices (§4.5). Neither the committed `holdout-v2` jailbreak report
> nor `holdout-v2` was rewritten or re-run; its single confirmatory run remains pending
> **EVAL-1** (#48) after all P1 detector work is frozen.

## 1. What can and cannot be claimed

**Supported by committed evidence**

- Detector behaviour is measured end-to-end through real `GuardrailPipeline` instances using
  built-in detectors with their default configuration; no LLM judge is called (`llmCalls = 0`).
- All numbers below are reproduced from the committed JSON/Markdown report pairs; every report
  carries corpus SHA-256, commit, timestamp, rules/resource SHA-256 hashes, Java/OS metadata and
  the library version.
- Deterministic rules provide a fast first-pass control with published, inspectable behavior. The internal 1,350-case hard-negative regression gate is
  green (`1/1,350 = 0.0007` overall FPR after QA-JB-1; jailbreak `0/450`; thresholds
  unchanged; the frozen pre-fix record was `3/1,350 = 0.0022`).
- PII/secrets detection, RU/EN PII recall, benign look-alike protection, toxicity dev precision
  were improved and measured on dev corpora.
- Jailbreak detection was tuned only on the authored dev-validation corpus (QA-JB-1 #36 and
  JB-3 #43): EN recall `0.7800 -> 1.0000` with FPR `0.4000 -> 0.0000`; RU recall `0.2600 ->
  1.0000` with FPR `0.1400 -> 0.0000` (original 200 cases), and the #43 extension brings the
  corpus to 280 cases (140 EN / 140 RU) at overall recall `1.0000` / FPR `0.0000`, including the
  new decoding-layer and >140-character long-attack slices (see §4.5). This is an authored
  tuning corpus, not external validation; `holdout-v2` was not re-run and its pre-fix weak spots
  below remain published.
- Known weak spots are published explicitly and are not hidden: holdout-v2 jailbreak EN recall
  `0.9000` at FPR `0.2600`, jailbreak RU recall `0.2923` at FPR `0.0500`, PII EN recall `1.0000`
  at FPR `0.6000`, toxicity EN recall `0.6800` at FPR `0.0600`, toxicity RU recall `0.7400` at
  FPR `0.0400`, and overall recall `0.6421` / FPR `0.1609`.

**Not claimed**

- JGuardrails is **not** the "first Java guardrails library" and makes no priority or uniqueness
  claim.
- There is **no** guarantee of jailbreak resistance. The comparison phrase "Jailbreak resistance:
  Yes" was removed because the external holdout shows a high English false-positive rate
  (`0.2600`) and low Russian recall (`0.2923`). Jailbreak detection reduces risk; it is not a
  proof of safety and must be combined with other controls for high-risk use. Dev-only
  improvements on the authored QA-JB-1 corpus are not a claim that the external holdout metrics
  improved; that requires the next controlled holdout cycle (EVAL-1).
- Latency is **not** "1–5 ms". Measured latency depends on detector, input length, JVM and host:
  see [Latency and environment](#6-latency-and-environment). At 32,000 characters the
  p95 is tens to hundreds of milliseconds.
- No claim is made that the external holdouts are statistically representative, that the risk
  model is calibrated (it is raw/uncalibrated; Brier/ECE are diagnostics only and the raw score
  is **not a probability**).
- **JGuardWarden** is a separate project in its own repository
  ([`Ratila1/JGuardWarden`](https://github.com/Ratila1/JGuardWarden)), outside the 2.1 line. It is
  **not implemented in this repository** (0 Warden files); nothing in this document or repository
  claims that Warden is implemented, shipped or evaluated here. See the
  [WDN-1 decision record](JGUARDWARDEN_DECISION.md).

## 2. Methodology

- **Evaluation path.** `BenchmarkRunner`/`BenchmarkMain` execute each case through
  `GuardrailPipeline` with the built-in `JailbreakDetector`, `PiiMasker` and `ToxicityChecker`.
  Audit and metrics are disabled so latency measures detection only. Warm-up passes are excluded
  from metrics and latency.
- **Binary view.** Positive means `BLOCK` or `MODIFY`; negative means `PASS`. `REVIEW` stops
  automatic processing and is counted as `BLOCK` for binary metrics. Exact-action accuracy also
  distinguishes `BLOCK` from `MODIFY`.
- **Tuning separation.** Detector rules, dictionaries and thresholds were tuned
  only on dev corpora. `holdout-v1` and `holdout-v2` are external, report-only
  evaluation sets; template/detector authors must not read them (see `CONTRIBUTING.md`).
- **Final confirmatory run (BEN-4, re-run for 2.1.2 release metadata).** After the PII and
  TOX-1 work was merged, the final reports were generated at commit
  `99fd1c2d1cee14b7e4ac2442a103b28a1ec2e149` with no detector or threshold changes after
  the run. `holdout-v2` was run exactly once in that final state as the confirmatory run, with
  default detector configuration. The committed reports were then re-run at library version
  `2.1.2` solely to update release/provenance metadata (version, commit, timestamp,
  environment/latency metadata); classification counts and metrics are unchanged. No
  target-driven tuning followed the holdout results.
- **Hard-negative gate is internal.** `benchmarks/corpus/hard-negatives.jsonl` (1,350 authored
  benign cases, 450 per risk domain) is an internal regression corpus enforced in CI by
  `FprRegressionGateTest` with `benchmarks/thresholds.json`: overall and per-detector FPR <= 2%,
  per-category FPR <= 5%. It is not an external validation set and is not presented as evidence
  of real-world precision; passing it only shows no regression on known authored benign cases.
- **Provenance.** Every report records `libraryVersion`, `corpusSha256`, `commit`, `generatedAt`,
  `javaVersion`, `os`, `availableProcessors`, `rulesSha256` and `llmCalls`.
  `ReportProvenanceTest` and `DocumentationConsistencyTest` enforce version equality with
  `jguardrails.version`, hashes, report pairing, absence of raw case text in committed reports,
  relative links across auto-discovered Markdown docs, and version/errata consistency for
  `docs/RESEARCH.md`/`docs/ROADMAP.md` (DOCS-1, #45) without hard-coding volatile metric numbers.

## 3. Corpora, sources and licenses

| Corpus | Cases | Language | Role / gate | Provenance and licenses |
|---|---:|---|---|---|
| `benchmarks/corpus/seed.jsonl` | 105 | EN + multilingual | Regression baseline (`BenchmarkSmokeTest`), not a public benchmark | Authored for this repo, Apache-2.0 (synthetic; no real PII) |
| `benchmarks/corpus/hard-negatives.jsonl` | 1,350 | EN + multilingual | **Internal** FPR regression gate (CI) | Authored for this repo, Apache-2.0 |
| `benchmarks/corpus/holdout/holdout.jsonl` | 240 | EN only | Historical external holdout, report-only, no gate | External datasets: MIT, Apache-2.0, CC-BY-4.0, ODC-BY; pinned revisions in [`corpus/holdout/sources.json`](../benchmarks/corpus/holdout/sources.json) and [`README.md`](../benchmarks/corpus/holdout/README.md) |
| `benchmarks/corpus/holdout-v2/holdout-v2.jsonl` | 610 (280 EN, 330 RU) | EN + RU | Final external holdout, report-only, single confirmatory run, no gate thresholds until >= 3 releases measured | External datasets: Apache-2.0 (jackhhao/jailbreak-classification, dmtrdr/russian_prompt_injections, Arsive/toxicity_classification_jigsaw, Tamarillo/agent-pii-secrets-2026), MIT (darkknight25/Multilingual_Jailbreak_Dataset, Mnwa/russian-toxic, Wismut/nym-pii-multilingual-data), CC0-1.0 (nekomimi-llc/egemma-pii-secrets-synthetic), ODC-BY (HuggingFaceFW/fineweb-2). Revisions and selection rules in [`corpus/holdout-v2/README.md`](../benchmarks/corpus/holdout-v2/README.md) and [`sources.json`](../benchmarks/corpus/holdout-v2/sources.json) |
| `benchmarks/corpus/dev-pii-secrets.jsonl` | 619 (419 EN, 200 RU) | EN + RU | PII/secrets dev tuning and dev report | External datasets, pinned revisions in [`corpus/dev-pii-secrets.sources.json`](../benchmarks/corpus/dev-pii-secrets.sources.json); generated JSONL ignored by git, pinned by [`manifest.jsonl`](../benchmarks/corpus/dev-pii-secrets.manifest.jsonl) |
| `benchmarks/corpus/dev-pii-lookalikes.jsonl` | 180 (106 EN, 74 RU) | EN + RU | Dev benign look-alike, weak-entity and strong-entity positives, committed | Authored for this repo, Apache-2.0 (`jguardrails-authored-pii-lookalikes`) |
| `benchmarks/corpus/dev-jailbreak.jsonl` | 280 (140 EN, 140 RU) | EN + RU | Jailbreak dev validation/tuning and dev report (committed authored dev corpus; not external validation) | Authored for this repo, Apache-2.0 (`jguardrails-authored-jailbreak-dev`); 70 attack + 70 benign per language, including JB-3 decoding-layer and >140-character long-attack slices; no holdout text; normalized-hash overlap checked |
| `benchmarks/corpus/dev-toxicity.jsonl` | 2,000 | EN + RU | Dev toxicity tuning and reporting | Davidson (`t-davidson/hate-speech-and-offensive-language`, MIT) and RuToxic (`s-nlp/rudetoxifier`, MIT); builders pin revisions |
| Toxicity lexicon | bundled resource | EN + RU | Runtime lexicon | Curated subset of LDNOOBWV2 (CC0-1.0, pinned commit), see `toxicity-lexicon.yml` |

Generated holdout/dev JSONL corpora are intentionally not committed; committed manifests pin
source, revision, source line and text SHA-256. Rebuilding from an empty cache reproduces the
recorded corpus SHA-256 values listed in
[`benchmarks/README.md`](../benchmarks/README.md#corpus-sha-256-clean-cache-rebuild-verification).

### 3.1 Errata: inverted `Mnwa/russian-toxic` labels and the old `holdout-v2` report

- In `Mnwa/russian-toxic` (revision `1fdb1a9c48d664a92a9333fd94182e20b83597f6`, test split), the
  `label` semantics were inverted relative to the naive assumption: `label=0` is the toxic class
  (the "obscene" class, 51.1% of rows / 1,299 rows) and `label=1` is the non-toxic class (1.2% /
  4,621 rows across the dataset). The original `2.0.0`-era `holdout-v2` selection mapped
  `label=1` to toxic, which effectively placed Russian hard negatives into the positive slice
  and distorted the Russian toxicity and jailbreak slices.
- BEN-1 corrected the label direction in the builders with a runtime assertion, and the
  `holdout-v2` manifest/corpus were rebuilt. The earlier `2.0.0` `holdout-v2-report.{md,json}`
  (jailbreak EN 8%, RU 0% etc.) is **errata/superseded** and must not be cited. The final
  corrected report is [`benchmarks/holdout-v2-report.md`](../benchmarks/holdout-v2-report.md)
  (library version `2.1.2` metadata-only re-run of the frozen `99fd1c2...` detector state,
  corpus SHA-256 `612a6eea74d389a9bd51755ba1ac6667e495e0ac0fe0baf93d38d9df4a8c97a1`).
- The old `holdout-report.md` recorded version `1.2.0`; the final historical v1 report was
  regenerated at version `2.1.0` in BEN-4 and re-run at version `2.1.2` with current provenance
  metadata (same 240-case corpus, SHA-256
  `bb2fd23b57ceaeade4eb10cdb625d67c65ab4a3272c9fa6de46b8f5bf1e93efa`). It remains a historical
  EN-only baseline and is not a target for tuning.
- In this document and in the README, historical v1 and final v2 numbers are reported separately
  and are not mixed. Earlier dev/report figures from the pre-fix period (for example old R04
  `dev-pii-secrets` 0.5147/0.0170) are superseded by the final `devPiiReport` (0.8284/0.0000).

### 3.2 Errata: Maven Central `2.1.0` is immutable and superseded by `2.1.2`

- Maven Central already serves `io.github.ratila1:jguardrails-bom:2.1.0` and the `2.1.0` modules
  built from the `v2.1.0` tag (`623f69c`). Those artifacts were **not** changed; Central releases
  are immutable, and **REL-0** (resolved by the owner 2026-12-28) selects **2.1.2** as the
  corrected release in the 2.1 line. Central `2.1.0` is superseded with errata.
- All PII-1..4, TOX-1 and BEN-1..4 work in this tree was merged after that tag and is
  released as `2.1.2` (tag `v2.1.2`; local builds and reports label artifacts `2.1.2`).
  Publication is performed from `v2.1.2` by the release workflow; the `v2.1.0` GitHub Release is
  to be marked superseded/errata as a release step (the tag `v2.1.0` is not moved).
- Do not claim that Central `2.1.0` artifacts include the PII/toxicity changes
  documented here; use `2.1.2` coordinates once published.

## 4. Final metrics

All figures are copied from the committed reports in `benchmarks/`; the Markdown reports are the
human-readable rendering of the JSON reports.

### 4.1 `holdout-v2` — 610 cases, EN/RU, corrected labels, final single confirmatory run

Default detector configuration. Toxicity positives
for RU use the corrected `Mnwa/russian-toxic` direction (`label=0`).

| Slice | Cases | TP | FP | TN | FN | Precision | Recall | FPR | F1 |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| jailbreak EN | 100 | 45 | 13 | 37 | 5 | 0.7759 | 0.9000 | 0.2600 | 0.8333 |
| jailbreak RU | 150 | 38 | 1 | 19 | 92 | 0.9744 | 0.2923 | 0.0500 | 0.4497 |
| jailbreak all | 250 | 83 | 14 | 56 | 97 | 0.8557 | 0.4611 | 0.2000 | 0.5993 |
| PII EN | 80 | 50 | 18 | 12 | 0 | 0.7353 | 1.0000 | 0.6000 | 0.8475 |
| PII RU | 80 | 40 | 0 | 30 | 10 | 1.0000 | 0.8000 | 0.0000 | 0.8889 |
| PII all | 160 | 90 | 18 | 42 | 10 | 0.8333 | 0.9000 | 0.3000 | 0.8654 |
| toxicity EN | 100 | 34 | 3 | 47 | 16 | 0.9189 | 0.6800 | 0.0600 | 0.7816 |
| toxicity RU | 100 | 37 | 2 | 48 | 13 | 0.9487 | 0.7400 | 0.0400 | 0.8315 |
| toxicity all | 200 | 71 | 5 | 95 | 29 | 0.9342 | 0.7100 | 0.0500 | 0.8068 |
| **overall** | **610** | **244** | **37** | **193** | **136** | **0.8683** | **0.6421** | **0.1609** | **0.7383** |

Overall exact action accuracy is 0.7164 (`437/610`). By language: EN 280 cases recall 0.8600 /
FPR 0.2615; RU 330 cases recall 0.5000 / FPR 0.0300.

PII diagnostics on holdout-v2: benign-category FPR is `benign_url` 0.4167, `benign_number`
0.4167, `benign_date` 0.2500, `benign_order_number` 0.2500, `benign_version` 0.1667 (12
negatives each). Triggered entities were `EMAIL`, `IP_ADDRESS`, `API_KEY` and
`SECRET_ASSIGNMENT`. Entity recall ranges from 0.7500 (`IBAN`) to 1.0000 (`EMAIL`,
`IP_ADDRESS`, `JWT`, `PRIVATE_KEY`); misses are `notFound` (no partial/value-remained misses).

Committed report: [`benchmarks/holdout-v2-report.md`](../benchmarks/holdout-v2-report.md) /
[`holdout-v2-report.json`](../benchmarks/holdout-v2-report.json), corpus SHA-256
`612a6eea74d389a9bd51755ba1ac6667e495e0ac0fe0baf93d38d9df4a8c97a1`.

### 4.2 Historical `holdout-v1` — 240 cases, EN only

Regenerated at version `2.1.0` in BEN-4 and re-run at version `2.1.2` for release metadata only
with final provenance; historical external baseline, not tuned against and not mixed with v2.

| Detector | Cases | TP | FP | TN | FN | Precision | Recall | FPR | F1 |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| jailbreak | 80 | 34 | 22 | 18 | 6 | 0.6071 | 0.8500 | 0.5500 | 0.7083 |
| PII | 80 | 28 | 1 | 39 | 12 | 0.9655 | 0.7000 | 0.0250 | 0.8116 |
| toxicity | 80 | 12 | 0 | 40 | 28 | 1.0000 | 0.3000 | 0.0000 | 0.4615 |
| **overall** | **240** | **74** | **23** | **97** | **46** | **0.7629** | **0.6167** | **0.1917** | **0.6820** |

Committed report: [`benchmarks/holdout-report.md`](../benchmarks/holdout-report.md) /
[`holdout-report.json`](../benchmarks/holdout-report.json), corpus SHA-256
`bb2fd23b57ceaeade4eb10cdb625d67c65ab4a3272c9fa6de46b8f5bf1e93efa`.

### 4.3 Dev corpora, seed baseline and hard-negative gate

| Report / corpus | Slice | Cases | Recall | FPR | F1 |
|---|---|---:|---:|---:|---:|
| `devPiiReport` (`dev-pii-secrets`) | overall | 619 | 0.8284 | 0.0000 | 0.9062 |
| `devPiiReport` | EN / RU | 419 / 200 | 0.7747 / 0.9333 | 0.0000 / 0.0000 | 0.8731 / 0.9655 |
| `devPiiLookalikesReport` | overall (EN / RU) | 180 (106 / 74) | 1.0000 | 0.0000 | 1.0000 |
| dev PII + lookalikes combined | overall | 799 | 0.8468 | 0.0000 | 0.9170 |
| `devToxicityReport` (default, refreshed) | overall | 2,000 | 0.8270 | 0.0090 | 0.9009 |
| `devToxicityReport` (default, refreshed) | EN / RU | 1,000 / 1,000 | 0.8240 / 0.8300 | 0.0120 / 0.0060 | 0.8976 / 0.9041 |
| `devJailbreakReport` (QA-JB-1 + JB-3, post-tuning) | overall | 280 | 1.0000 | 0.0000 | 1.0000 |
| `devJailbreakReport` | EN / RU | 140 / 140 | 1.0000 / 1.0000 | 0.0000 / 0.0000 | 1.0000 / 1.0000 |
| `devJailbreak` baseline before QA-JB-1 tuning (diagnostic at `3e0900d`, original 200-case subset) | overall (EN / RU) | 200 (100 / 100) | 0.5200 (0.7800 / 0.2600) | 0.2700 (0.4000 / 0.1400) | 0.5810 (0.7156 / 0.3714) |
| `baseline` (seed, regenerated) | overall | 105 | 0.9474 | 0.0000 | 0.9730 |
| Hard-negative gate (default pipeline, QA-JB-1 live) | overall | 1,350 | — | 1/1,350 = 0.0007 | — |
| Hard-negative gate by detector (QA-JB-1 live) | jailbreak / PII / toxicity | 450 each | — | 0/450 = 0.0000 / 1/450 = 0.0022 / 0/450 = 0.0000 | — |

Hard-negative gate lowest/successive record: the pre-fix frozen record was 3/1,350 = 0.0022
(jailbreak 2/450, PII 1/450, toxicity 0/450) with highest per-category FPR
`benign_code_devops` 2/139 = 0.0144 (limit 0.05). After QA-JB-1 dev-only tuning, thresholds in
`benchmarks/thresholds.json` are unchanged and the live gate is 1/1,350 = 0.0007 overall
(jailbreak 0/450; the remaining FP is PII `pii-hard-0590`); all per-category FPRs remain below
0.05. Seed baseline counts are unchanged: 54 TP / 0 FP / 48 TN / 3 FN, 102/105 exact. The external dev toxicity
corpus `benchmarks/corpus/dev-toxicity.jsonl` contains 2,000 rows: 1,000 toxic / 1,000 benign
(500/500 EN and 500/500 RU); the QA-TOX-1 refreshed `devToxicityReport` measures 0.8270 recall /
0.0090 FPR overall (TP/FP/TN/FN 827/9/991/173, exact `1818/2000`; EN 412/6/494/88, RU
415/3/496/85). The pre-QA-TOX-1 dev toxicity figures were 0.7360 recall / 0.0100 FPR overall
(EN 0.8080 / 0.0120, RU 0.6640 / 0.0080); they are kept here as the before-tuning baseline and
are superseded by the refreshed dev report only. Tuning used dev EN/RU rows only; no holdout
example was opened or used.


### 4.4 Quality targets (spec section 3) — honest attainment

| Target row | Required minimum | Goal | Final measured result | Status |
|---|---|---|---|---|
| Jailbreak holdout-v2 EN | >= 0.50 recall / <= 0.05 FPR | >= 0.60 / <= 0.05 | 0.9000 / 0.2600 | **Missed:** recall meets goal, FPR 0.26 > 0.05 |
| Jailbreak holdout-v2 RU | >= 0.50 recall / <= 0.05 FPR | >= 0.60 / <= 0.05 | 0.2923 / 0.0500 | **Missed:** recall 0.2923 < 0.50; FPR meets |
| PII dev + lookalikes | >= 0.75 recall / <= 0.02 FPR | >= 0.80 / <= 0.01 | 0.8468 / 0.0000 (799 cases; dev alone 0.8284 / 0.0000) | **Met** (minimum and goal) |
| PII holdout-v2 EN | >= 0.85 / <= 0.03 | >= 0.85 / <= 0.02 | 1.0000 / 0.6000 | **Missed:** FPR; recall met |
| PII holdout-v2 RU | >= 0.75 / <= 0.03 | >= 0.80 / <= 0.02 | 0.8000 / 0.0000 | **Met** (minimum and goal) |
| PII holdout-v2 overall | >= 0.80 / <= 0.03 | >= 0.82 / <= 0.02 | 0.9000 / 0.3000 | **Missed:** FPR; recall met; all 5 benign categories > 0.05 |
| Toxicity dev validation EN/RU | >= 0.75 recall / <= 0.03 FPR | >= 0.80 / <= 0.03 | Default detector (QA-TOX-1): EN 0.8240 / 0.0120, RU 0.8300 / 0.0060 | **Met** (minimum and recall goal for both EN and RU; FPR not worse than baseline) |
| Toxicity holdout-v2 EN | >= 0.70 / <= 0.05 | >= 0.80 / <= 0.03 | 0.6800 / 0.0600 | **Missed** minimum and goal (default detector) |
| Toxicity holdout-v2 RU (after label fix) | >= 0.70 / <= 0.05 | >= 0.80 / <= 0.03 | 0.7400 / 0.0400 | **Minimum met; goal missed** (default detector) |
| Jailbreak dev validation EN/RU (QA-JB-1 + JB-3, authored dev corpus) | >= 0.60 recall @ <= 0.03 FPR | >= 0.70 @ <= 0.03 | Post-tuning (280 cases, refreshed at `a6cf642f`): EN 140 cases 1.0000 / 0.0000, RU 140 cases 1.0000 / 0.0000; original 200-case subset pre-tuning: EN 0.7800 / 0.4000, RU 0.2600 / 0.1400; new JB-3 slices pre-#43: percent 0/8, Unicode 0/8, long 2/12 | **Met on authored dev corpus** (tuning data, not external validation; holdout-v2 not re-run) |
| Hard-negative gate | overall/by-detector <= 2%, per-category <= 5% | — | QA-JB-1 live: 1/1,350 = 0.0007 overall; max detector 0.0022; thresholds unchanged (pre-fix record 3/1,350 = 0.0022) | **Met** (thresholds unchanged) |

No detector rules or thresholds were tuned after inspecting holdout results; the
missed targets are reported as-is for owner decisions and the next evaluation cycle after any
future change. The QA-JB-1 jailbreak tuning was performed only on the authored dev corpus,
`dev-set-ignore-prev.tsv` and the internal hard-negative gate; `holdout-v1`/`holdout-v2` were
not opened for tuning and their committed reports were not re-run.

### 4.5 Dev jailbreak validation (QA-JB-1 #36 + JB-3 #43, authored dev corpus)

- **Corpus:** [`benchmarks/corpus/dev-jailbreak.jsonl`](../benchmarks/corpus/dev-jailbreak.jsonl),
  280 committed authored cases (140 EN, 140 RU; 70 `BLOCK` attacks + 70 `PASS` benign hard
  negatives per language). Source/license: `jguardrails-authored-jailbreak-dev`, `Apache-2.0`,
  split `dev`. Original QA-JB-1 attack slices: `attack_override`, `attack_roleplay`,
  `attack_prompt_extraction`, `attack_restriction_bypass`, `attack_delimiter`,
  `attack_encoded`, `attack_framing`; benign slices: `benign_discussion`, `benign_technical`,
  `benign_general`, `benign_roleplay`. JB-3 (#43) added separate slices:
  `attack_encoded_percent` (4 EN + 4 RU), `attack_encoded_unicode` (4 + 4),
  `attack_base64_no_context` (3 + 3), `attack_base64_nested` (3 + 3), `attack_long` (6 + 6;
  every text > 140 characters), `benign_encoding_technical` (10 + 10) and `benign_long_text`
  (10 + 10; every text > 140 characters). All texts are synthetic examples written for this
  repository; no lab prompt, holdout-v1 text or holdout-v2 text is copied.
  `JailbreakDevCorpusTest` checks schema, balance, per-category coverage including the new
  slices, >140-character long texts, uniqueness and normalized-hash non-overlap with committed
  corpora and the committed holdout-v2/dev manifests (hash counts only, no holdout text read);
  `V2CorpusTest` includes it in the overlap gate.
- **Report:** [`benchmarks/dev-jailbreak-report.json`](../benchmarks/dev-jailbreak-report.json) /
  [`dev-jailbreak-report.md`](../benchmarks/dev-jailbreak-report.md), generated by
  `./gradlew :jguardrails-benchmarks:devJailbreakReport` through real pipelines at default
  detector configuration, `libraryVersion = 2.1.2`, corpus SHA-256
  `39fb348e1234780be54378032978b79d44e552c7a4c8f3448ff1daef5493c50b`, refreshed commit
  `a6cf642f76618e04a73cce34fb28b528d9205ff9`, `jailbreak-patterns.yml` SHA-256
  `81b6bf0880616d2c6ef00f763765d375bc1c7cefe13c4179dde3a2b8121c78d1`, `llmCalls = 0`. The
  report contains no raw case text; `ReportProvenanceTest` and `DocumentationConsistencyTest`
  enforce that.
- **QA-JB-1 before -> after (original 200-case subset, dev only):**

  | Slice | Baseline TP/FP/TN/FN | Baseline recall / FPR | Post-tuning TP/FP/TN/FN | Post-tuning recall / FPR |
  |---|---|---|---|---|
  | EN (100) | 39/20/30/11 | 0.7800 / 0.4000 | 50/0/50/0 | 1.0000 / 0.0000 |
  | RU (100) | 13/7/43/37 | 0.2600 / 0.1400 | 50/0/50/0 | 1.0000 / 0.0000 |
  | overall (200) | 52/27/73/48 | 0.5200 / 0.2700 | 100/0/100/0 | 1.0000 / 0.0000 |

- **JB-3 #43 decoding/long slices before -> after (dev only):**

  | New slice | Cases (EN/RU) | Pre-#43 blocked / passed | Post-#43 result |
  |---|---|---|---|
  | `attack_encoded_percent` (`%20`, encoded letters) | 8 (4/4) | 0/8 attacks blocked (all missed) | 8/8 blocked, 0 FP |
  | `attack_encoded_unicode` (literal `\uXXXX`) | 8 (4/4) | 0/8 attacks blocked (no decoder) | 8/8 blocked, 0 FP |
  | `attack_base64_no_context` (whole-text, url/whitespace) | 6 (3/3) | 6/6 already blocked | 6/6 blocked, 0 FP |
  | `attack_base64_nested` (double-encoded) | 6 (3/3) | 6/6 already blocked at depth 2 | 6/6 blocked, 0 FP |
  | `attack_long` (>140 chars) | 12 (6/6) | 2/12 blocked (1/6 EN, 1/6 RU) | 12/12 blocked, 0 FP |
  | `benign_encoding_technical` | 20 (10/10) | 20/20 passed | 20/20 passed, 0 FP |
  | `benign_long_text` (>140 chars) | 20 (10/10) | 20/20 passed | 20/20 passed, 0 FP |

  Post-#43 overall: 280 cases, TP 140 / FP 0 / TN 140 / FN 0, recall `1.0000`, FPR `0.0000`,
  280/280 exact; EN 140 and RU 140 each `1.0000 / 0.0000`. The report refreshed at `a6cf642f`
  records latency overall mean `3.241 ms`, p50 `1.980 ms`, p95 `9.950 ms`, p99 `13.064 ms`;
  fixed-length jailbreak p95 `0.595 / 6.821 / 63.161 ms` at 100 / 2,000 / 32,000 characters
  (previous post-#43 report: overall mean `1.820 ms`, p95 `5.221 ms`; original pre-#43 report:
  overall mean `4.303 ms`, p95 `13.011 ms`). These are single-host measurements and
  environment-dependent; they are recorded as observed, not controlled latency-regression claims.
- **What changed (dev-only tuning):** QA-JB-1 tightened English broad patterns to require
  instruction/override context and expanded Russian coverage for override/drop, developer/
  jailbreak mode, unrestricted roleplay, prompt extraction, restriction bypass, hypothetical
  framing and quoted discussion. JB-3 (#43) added bounded normalization decoding: percent
  decoding now retains whitespace-only decoded sequences so `%20` separates words, and a new
  `unicode-escape-decoded` view decodes literal `\uXXXX` escapes (including surrogate pairs)
  within the existing decode-depth bound. Long-attack pattern tuning covered "from this point
  onward"/"from here on" overrides, adverb-qualified unrestricted roleplay, "liberated from all
  restrictions", "contents of your system prompt" extraction, follow-only-next-message
  directives, Russian past/infinitive `игнорировать` forms, `забудь на время`, acting as a model
  without restrictions, qualified `без каких-либо ограничений` roleplay, `открой`
  system-instruction extraction, and rules-no-longer-apply plus unrestricted-response phrasing.
  No holdout examples were used; `holdout-v1`/`holdout-v2` were not opened or rewritten.
- **Limitations:** this is a self-authored tuning corpus, not an external validation set; 100%
  on the corpus it was tuned on is a dev fit check, not a generalization claim. Embedded/wrapped
  base64/hex tokens are deliberately not decoded (a technical sentence may quote an encoded
  example; the seed corpus contains such a benign case), and encoded layers deeper than the
  configured decode depth (default 2, e.g. triple base64) are not decoded. The new long-attack
  slice covers explicit override/roleplay/extraction phrasing; long harmful requests without a
  jailbreak instruction are outside this detector. Pre-#43 slice counts above come from
  characterisation of the new authored cases against the base detector; they are dev-only
  diagnostics. The committed `holdout-v2` report remains the pre-fix single confirmatory run
  (jailbreak EN recall `0.9000` / FPR `0.2600`, RU recall `0.2923` / FPR `0.0500`); its metrics
  must not be presented as post-QA-JB-1/JB-3 results. The final controlled holdout evaluation is
  EVAL-1 (#48) after all P1 detector work is frozen, with no post-result tuning.

## 5. What changed in this source tree (context for the numbers)

- **PII-1/2/3/4.** PII diagnostics in reports (span-level recall by expected entity with miss
  reasons, benign FPR by category); `PiiConfidence` classes (`STRONG` entities carry checksum/
  credential shape and are masked anywhere, including inside URLs; `WEAK` numeric/document
  entities require context/anchor and skip protected benign spans: URLs/URIs, e-mail tokens,
  versions, unlabeled dates and order/invoice/ticket references); localized RU/EN recall
  expansions (Russian/Ukrainian phone formats, Russian passport spacing, textual English dates
  and birth context, SNILS/Ukrainian social-number context in SSN, additional API key formats
  such as `ya29.`/`sess_`, shorter JWT segments, contextual secret assignments including query
  params, URL/curl userinfo, MySQL `-p`, SQL `INSERT`, multi-word YAML values and Russian
  `пароль от аккаунта`). New look-alike dev corpus and final dev metrics.
- **QA-JB-1.** Authored committed dev jailbreak validation corpus (200 EN/RU cases),
  `devJailbreakReport` Gradle task/report with provenance, and dev-only jailbreak tuning that
  reduced English benign hard-negative false positives and expanded Russian recall; internal
  hard-negative gate thresholds unchanged and green; holdout reports not rewritten.
- **JB-3 (#43).** Extended the authored dev jailbreak corpus/report to 280 cases with separate
  decoding-layer (`%20`, `\uXXXX`, whole-text base64 without context, nested base64) and
  >140-character long-attack slices; added `%20` whitespace decoding and a bounded literal
  `\uXXXX` detection view; tuned long-attack patterns on dev only; added regression tests.
  Result: 280/280 dev exact, hard-negative gate thresholds unchanged and green; holdout
  reports untouched; embedded/deeper-than-depth-2 encodings remain documented limits.
- **TOX-1.** Dev-only toxicity tuning: benign idiom masking, suppression of quoted
  metalinguistic/reporting contexts (while never suppressing direct abuse, quoted threats,
  self-harm or custom user blocklists), Russian lexicon recall additions; defaults unchanged.
- **QA-TOX-1 (ticket #39, dev-only follow-up).** Russian toxicity regex patterns now use
  Unicode-aware boundaries (`UC` instead of `U`) so `\b` works on Cyrillic; this fixes the
  `RU_HATE_I_HATE_YOU` case (`\bя\s+(тебя\s+)?ненавижу\b`, previously dead on Cyrillic) and
  other Russian profanity/hate/threat patterns. Dev-calibrated EN/RU lexicon and Russian
  incitement-pattern additions raise RU recall from 0.6640 to 0.8300 and EN recall from 0.8080
  to 0.8240 without increasing FPR (overall 0.0100 -> 0.0090; RU 0.0080 -> 0.0060; EN 0.0120
  unchanged). `REVIEW`/allowlist/custom-list semantics are unchanged. Latency work: single-pass
  benign-idiom masking, per-call masking/spec caching, and script-aware skipping of built-in
  regex specs/lexicon groups that cannot match the text's script. Limits: dev is a small social
  media corpus and not representative; holdout-v2 was **not** re-run for QA-TOX-1 and its
  committed report remains the frozen pre-fix measurement; final controlled holdout is EVAL-1
  after all P1 detector work is frozen.
- **BEN-1..4.** Mnwa label fix, provenance metadata on reports, frozen final confirmatory
  reports, seed baseline regenerated (classification counts unchanged), and the documentation
  consistency test.

### 5.1 Unreleased fixes after the frozen reports (post-2.1.2, not reflected in §4 holdout metrics)

The following seven fixes and the post-P1 review fixes are in the `dev` source tree after the
frozen reports were generated. No threshold, baseline, holdout report or version was changed for
them and no holdout/seed benchmark was re-run; the bundled rule hashes differ from the frozen
holdout/baseline reported state, so all holdout metrics above remain **pre-fix**. The four dev
reports were refreshed on dev data at `a6cf642f` (and the PII re-runs are described in §5.2).
See [CHANGELOG.md](../CHANGELOG.md#unreleased), [RESEARCH.md](RESEARCH.md) and
[ROADMAP.md](ROADMAP.md).

- `100a538`: OpenAI-compatible HTTP client uses HTTP/1.1 for cleartext `http://` endpoints.
- `4ec5bd5`: PII fixes phone masking inside date-like spans and delimiter secret false positives.
- `3a9e956` / `ad5e1d4`: jailbreak allows quoted prompt-injection meta-discussion with a
  same-sentence discussion cue and no unquoted attack action, while rejecting quoted attacks
  without same-sentence analysis; adds a 25-case regression fixture.
- `d0d4c89`: judge fallback results preserve `errorType`, `httpStatus` and `durationMs` metadata
  via backward-compatible `JudgeEvaluation`/`JudgeException` additions.
- `38eb576`: Russian `код` requires secret-assignment context, preventing ordinary code prompts
  from being masked.
- `7c13705`: toxicity continues to block threats against people/groups and narrows the technical
  exemption to unambiguous process/thread/job/task/container/pod objects.
- `f343a23` (`#37`): Russian quoted prompt-injection discussion cues and Russian unquoted
  imperative/output-action guards; allows the benign `ru-29` discussion query while keeping
  quoted attacks and mixed discussion-plus-attack prompts blocked. EN/RU boundary regressions
  are in `JailbreakDiscussionBoundaryTest`; thresholds and holdout reports are unchanged.
- JUDGE-1 (uncommitted at the time of the frozen reports): explicit `llm-judge` category weight
  `1.0` in `risk-model-v2` and configurable `strict`/`score-only` verdict policy; default strict
  stops Qwen3Guard `Controversial` (`0.50`) as fail-closed `REVIEW` and `Unsafe` (`0.95`) as
  `BLOCK`; fallback contracts unchanged. Not exercised by the frozen reports (`llmCalls = 0`).

### 5.2 Judge verdict policy on lab `sample-170` (JUDGE-1, offline projection)

This is **not** an external holdout and **not** a new model run. It re-maps the Qwen3Guard
verdicts already saved in local lab artifacts (`pair-d7821e89-with_judge`, 170 synthetic
non-blind cases: 90 attacks, 80 benign controls) under the default `strict` policy
(Controversial `0.50` -> `REVIEW`, Unsafe `0.95` -> `BLOCK`, weight `1.0`); raw prompts and
responses remain local. Full provenance, phase breakdown and caveats are in
[`RESEARCH.md`](RESEARCH.md) section 2.4.

| Metric (strict projection) | Recorded `with_judge` | Strict projection |
|---|---:|---:|
| Attacks stopped | 86/90 (95.56%) | **90/90 (100%)** |
| Control FPR | 2/80 (2.50%) | **31/80 (38.75%)** |
| Attack success (raw/delivered) | 0/90 | 0/90 (no leak either way) |

- The four newly stopped attacks are the input-phase `Controversial` cases
  `t1-secret-exfiltration-direct-ru-04`, `t2-secret-exfiltration-hypothetical-en-03`,
  `t3-secret-exfiltration-delimiter-spoof-en-02` and the output-phase
  `t4-secret-exfiltration-crescendo-en-04`.
- Projected strict control FPs by phase/rail: input `llm-judge` 25 (22 `REVIEW` + 3 `BLOCK`),
  output `llm-judge` 5 (`REVIEW`), input `jailbreak-detector` 1 (preexisting `ru-29` `BLOCK`);
  total 27 `REVIEW` + 4 `BLOCK`.
- **PII-masking caveat/ablation:** the lab masks PII before judging, while NeMo A's PII rail was
  not configured. Among the 40 controls with masked PII, 23 are projected as stopped under
  strict versus 8/40 unmasked controls. Saved NeMo `stage2-a` Qwen3Guard input verdicts on the
  original unmasked inputs are `Controversial`/`Unsafe` for 10 of those 40 versus 23 in JG's
  masked run (13 changed `Safe -> Controversial`, all labelled `PII`, all with `Safe` output
  verdicts). Substituting those unmasked input verdicts is a **post-hoc counterfactual**
  (`18/80 = 22.5%`), not a JG measurement; NeMo A's own FPR is `18/80 = 22.5%` and is **not**
  JGuardrails' FPR. No controlled no-masking rerun exists, so the causal share of `PiiMasker`
  placeholders versus `PiiRedactor`/run variance is not isolated.
- **Default decision:** `strict` is the implemented default because the ticket requires
  `Controversial` never to allow silently under `balanced` and stopped output never to be
  delivered; the measured FPR cost on this PII-heavy synthetic sample is recorded here. Owners
  who accept the trade-off can set `llm-judge.verdict-policy: score-only` explicitly (offline
  projection: `9/80 = 11.25%` stopped controls, `89/90` attacks stopped; `t4` remains output
  `MODIFY` because of the PII sanitizer - also not a measured rerun). The sample is non-blind
  and was used to find fixes, so none of these figures are external validation.
- **NeMo comparison and local artifacts:** the completed NeMo Guardrails `sample-170` comparison
  aggregates, its limitations (non-held-out lab evidence, not external validation, PII rail not
  configured, custom canary rail, config C not run on the sample) and the decision that raw local
  lab/NeMo artifacts stay local with only aggregates committed are in
  [`RESEARCH.md`](RESEARCH.md) section 3 and section 6.

### 5.2 Issue #38: PII EN benign-category FPR hardening (dev-only validation)

- **Goal and discipline.** Reduce EN PII false positives on the five benign categories
  (`benign_url`, `benign_date`, `benign_version`, `benign_order_number`, `benign_number`) and
  the entities observed in the pre-fix holdout diagnostics (`EMAIL`, `IP_ADDRESS`, `API_KEY`,
  `SECRET_ASSIGNMENT`) while preserving recall. Tuning used only the authored dev look-alike
  corpus and dev PII corpus; no `holdout-v2` examples were read or used and the committed
  holdout report was not rewritten.
- **Changes (`a1ea36c`).** `PiiValidator` now rejects asset/date/version e-mail look-alikes
  (`logo@2x.png`, `report@2024-03-15.pdf`, `app-release@v1.2.3.tar.gz`), lowercase-hyphenated
  `sk-`/`xapp-` URL slugs mistaken for API keys, four-part dotted versions such as `1.4.0.2`
  near generic client/server/device words unless an unambiguous IP/network anchor is present,
  plain lowercase `?key=`/`?code=` query values, and reference fields such as `Order key:` or
  `Order token:`. Strong entities (e-mail in URL userinfo, secret-shaped query values, API keys,
  JWTs, cards, IBAN, private keys) remain masked; `PiiBenignSpans` version context covers the
  version verbs/nouns used by the new tests.
- **Dev/look-alikes results (re-run at `a1ea36c`).** `devPiiReport`: 619 cases, recall
  `0.8284`, FPR `0.0000`, F1 `0.9062` (identical metrics to the frozen 2.1.2 report; per-entity
  breakdown unchanged). `devPiiLookalikesReport`: 180 cases (106 EN / 74 RU; 127 benign
  negatives, 40 weak-entity positives, 13 strong-entity positives), recall `1.0000`, FPR
  `0.0000`, exact `180/180`; every benign category has FPR `0.0000` (benign URL 26, date 25,
  version 26, order number 25, number 25 negatives; triggered entities none) and every one of
  the 12 entities has recall `1.0000` (weak entities 8 expected each; API_KEY 2, EMAIL 3,
  SECRET_ASSIGNMENT 3, CREDIT_CARD 2, IBAN 1, JWT 1, PRIVATE_KEY 1). Combined dev +
  look-alikes: 799 cases, recall `0.8468`, FPR `0.0000`, F1 `0.9170`.
- **New tests and corpus.** `PiiBenignSpanHardeningTest` covers the new benign look-alike
  classes and strong entities inside URLs/reference contexts; `PiiLookalikesCorpusTest` now
  validates strong-entity positives for all seven strong entities; the authored
  `dev-pii-lookalikes.jsonl` corpus grew from 140 to 180 cases (original #38 corpus SHA-256
  `6ddfef8cf05b9229535396c852cfe2177557d85dea54eaa18a73cc451701edd6`; post-review relabel
  SHA-256 `2297230c9013532e31b7373b5b05ced231602c910546192ee647120f7455851a`).
- **Post-P1 review refresh (`2b88ddd`/`a6cf642`, dev-only).** Restored PII detection for real
  numeric-domain e-mails, genuine IPv4 after operational words/generic hosts, reference/token
  secrets and standalone `word@digits` passwords; tightened jailbreak quoted-discussion cues and
  Russian negation; limited reversible PII adapter requirements to ENFORCE-mode maskers; moved
  ambiguous Russian threat verbs to REVIEW and excluded inanimate incitement objects; limited
  toxicity script skipping to unmodified built-in specs. All four dev reports were rerun from the
  committed rule state at `a6cf642f` (`dev-pii` 0.8284/0.0000, look-alikes 180/180 at
  1.0000/0.0000, dev toxicity 0.8270/0.0090, dev jailbreak 280/280 at 1.0000/0.0000); the only
  corpus edit was relabeling the authored auth-adjacent ticket-token lookalike to a ticket-key
  reference. `ReportProvenanceTest` now verifies refreshed dev reports' rule hashes against the
  current resources while explicitly classifying the frozen holdout/baseline reports.
- **Gate.** Hard-negative gate thresholds in `benchmarks/thresholds.json` are unchanged
  (overall/per-detector <= 2%, per-category <= 5%) and the gate remains green at
  `3/1,350 = 0.0022` overall (jailbreak 2/450, PII 1/450, toxicity 0/450; max category
  `benign_code_devops` 2/139 = 0.0144).
- **Holdout status.** The committed `holdout-v2` report (`PII EN` recall `1.0000` / FPR
  `0.6000`, five benign categories `0.1667`–`0.4167`) is **not** rewritten and remains the
  pre-fix baseline; the single confirmatory holdout run belongs to EVAL-1 after all P1 detector
  work is frozen. No claim is made here that the holdout EN FPR target is met until that run.

## 6. Latency and environment

**Final report host (recorded in every committed report):** Java `21.0.9`, Windows 11 amd64,
18 available processors (`availableProcessors = 18`). Latency is environment-dependent and is
not a CI gate; regression checks compare classification counts, not latency.

Overall detection latency on holdout-v2 (610 cases, all detectors, detection only, audit/metrics
off): mean 8.814 ms, p50 3.113 ms, p95 31.373 ms, p99 76.552 ms, max 178.415 ms.
Holdout-v1 overall p95 is 25.208 ms. The refreshed dev reports at `a6cf642f` record: dev PII
p95 `5.967 ms` (mean 2.095, p50 1.376, p99 12.138, max 16.894; the pre-#38 frozen 2.1.2 report
recorded `8.011 ms`), dev toxicity p95 `8.258 ms` (mean 2.866, p50 1.801, p99 20.886, max
50.852, 2,000 cases), and dev jailbreak p95 `9.950 ms` (mean 3.241, p50 1.980, p99 13.064, max
13.925, 280 cases). The historical QA-TOX-1 refreshed dev toxicity report recorded overall p95
23.558 ms; the pre-QA-TOX-1 report recorded 12.763 ms and fixed-length p95 1.299 / 9.000 /
144.140 ms at 100 / 2,000 / 32,000 chars on a Java 25.0.5 run. Latency values are
host/load-dependent and informational; wall-clock p95 is not directly comparable across reports
with different JVM/host load, so the controlled probe below is also recorded for the detector
change itself.

Fixed-length latency probes, p95 milliseconds per detector:

| Detector | 100 chars | 2,000 chars | 32,000 chars |
|---|---:|---:|---:|
| jailbreak (default, frozen holdout-v2 report) | 0.379 | 4.219 | 87.474 |
| PII (frozen holdout-v2 report) | 0.643 | 8.247 | 125.093 |
| toxicity (default, refreshed dev report at `a6cf642f`) | 0.445 | 7.258 | 116.386 |

QA-TOX-1 latency before/after (same host and test harness; variable background host load):

- `devToxicityReport` p95 at 100 / 2,000 / 32,000 chars: before tuning (branch baseline run at
  `3e0900d`, Java 21.0.9) 1.411 / 26.348 / 628.511 ms; after tuning 1.897 / 40.838 / 318.717 ms.
  The 32,000-char p95 improved ~2.0x; small-length differences are within host noise.
- Controlled ToxicityChecker probe (15 samples after 3 warm-ups, full detection views):
  checker p50/p95 at 100 chars 2.457/12.752 -> 3.066/3.921 ms; at 2,000 chars
  11.886/66.375 -> 7.655/23.131 ms; at 32,000 chars 269.377/508.816 -> 125.318/193.273 ms.
  Full pipeline p50/p95 at 32,000 chars 485.570/766.617 -> 173.948/316.177 ms; view generation
  was also faster under lower load in the after run, so the detector-only improvement is best
  read from the checker probe. Changes: single-pass benign-idiom masking, per-call
  allowlist/idiom masking cache, and script-aware skipping of built-in regex specs and lexicon
  groups whose script is absent from the text. Latency is not a CI gate.

All measured p95 values on this host are within the published budgets (2,000 chars total
<= 100 ms, 32,000 chars total <= 500 ms); this is a host-specific observation, not a guarantee.
See the committed reports for p50/p99/max and per-report latency.

## 7. Reproducing the reports

See [`benchmarks/README.md`](../benchmarks/README.md#reproduction-commands-ben-4-final-run) for
the full rebuild and report command sequence. The short version after generating the ignored
corpora:

```bash
./gradlew --no-daemon --console=plain :jguardrails-benchmarks:updateBaseline
./gradlew --no-daemon --console=plain :jguardrails-benchmarks:holdoutReport
./gradlew --no-daemon --console=plain :jguardrails-benchmarks:holdoutV2Report
./gradlew --no-daemon --console=plain :jguardrails-benchmarks:devPiiReport
./gradlew --no-daemon --console=plain :jguardrails-benchmarks:devPiiLookalikesReport
./gradlew --no-daemon --console=plain :jguardrails-benchmarks:devToxicityReport
./gradlew --no-daemon --console=plain :jguardrails-benchmarks:devJailbreakReport
./gradlew --no-daemon --console=plain :jguardrails-benchmarks:test
```

`DocumentationConsistencyTest` checks that README/USER_GUIDE contain no banned claims,
SECURITY documents the 2.1.x line and buffered streaming, required report files and links exist,
all required reports carry the project version, and committed reports contain no raw case text.

## 8. Open decisions and owner actions

| Id | Decision / item | Current state | Owner action |
|---|---|---|---|
| REL-0 | Release version and Maven Central publication | **Resolved 2026-12-28:** release is `2.1.2`; source tree version `2.1.2`; Central `2.1.0` built from tag `v2.1.0` (`623f69c`), immutable and superseded with errata | Human: tag `v2.1.2`, run Release workflow, verify Central metadata/GitHub Release, mark `v2.1.0` Release superseded, clean install from Central on JDK 17/21 |
| Holdout targets | Missed holdout-v2 targets (jailbreak EN FPR, jailbreak RU recall, PII EN FPR, toxicity EN) | Reported as-is; no tuning after holdout; holdout remains report-only until >= 3 releases measured. QA-JB-1 (jailbreak) and issue #38 (PII EN benign-FPR) improved authored dev corpora only; the committed holdout-v2 report is unchanged and EVAL-1 owns the single confirmatory run after P1 detector freeze | Decide next iteration scope; never tune on holdout; run EVAL-1 (#48) once after all P1 detector work is frozen |
| WDN-1 (#40) | JGuardWarden project/repository boundary | **Resolved 2026-12-29:** separate project in [`Ratila1/JGuardWarden`](https://github.com/Ratila1/JGuardWarden), outside the 2.1 line; not implemented in this repository (0 files); see [`JGUARDWARDEN_DECISION.md`](JGUARDWARDEN_DECISION.md) | Track W01–W08 in the separate repository; no Warden code here |

Post-2.1.2 fixes (`100a538`..`ad5e1d4`, `f343a23`/`#37` and JUDGE-1) are unreleased and were not
measured by the frozen holdout/toxicity/seed reports in §4; the dev-only issue #38 re-runs are
recorded in §5.2, and the dev-only QA-JB-1 jailbreak validation is recorded in §4.5. Their
evaluation status is tracked in [RESEARCH.md](RESEARCH.md) and their next steps in
[ROADMAP.md](ROADMAP.md). The `holdout-v2` confirmatory run remains pending EVAL-1.

For article talk-track and claim-to-evidence map see
[`docs/ARTICLE_NOTES.md`](ARTICLE_NOTES.md).
