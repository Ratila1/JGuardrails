# Research Results and Provenance

This file is the working record for future articles and reports. It collects the **current**
results by evaluation type, with provenance, limitations and explicit pre/post-fix labels.
Only aggregate numbers and case IDs are stored here; raw prompts, model responses, credentials,
databases, instance endpoints and local paths are intentionally excluded.

## How to read the numbers

| Label | Meaning |
|---|---|
| **Pre-fix** | Generated before the seven post-`2.1.2` fixes on 2026-12-29 (`100a538`..`ad5e1d4`). Committed reports in `benchmarks/` fall in this group. They have **not** been re-run after those fixes. |
| **Post-fix, not held-out** | Lab runs at `ad5e1d4` or an intermediate fix commit. These used a synthetic, non-held-out sample and the target model also acted as the evaluator; they are not external validation. |
| **Invalid / not evidence** | Runs that failed validity gates, stubs without a real model, or claims without a saved run. Kept for transparency, never cited as a result. |

Rules of use:

- Do not describe pre-fix benchmark numbers as post-fix results.
- Do not tune rules on `holdout-v1` or `holdout-v2`; the external holdouts are report-only until at
  least three releases have been measured.
- In the lab runs the **evaluator is the target**: the same Qwen model generates the response and
  judges compliance. The separate judge model is not a human auditor.
- Preserve failed, invalid and missed-target results alongside successful ones.

## 1. Committed deterministic benchmark reports (pre-fix)

Shared conditions recorded in all six report pairs and `baseline`:

- **Report date (`generatedAt`):** `2026-12-29T07:18:10Z`
- **Report commit:** `1706a22feb361dc429968986d680d9ffd343e174`
- **Library version:** `2.1.2`
- **Detector state:** frozen commit `99fd1c2d1cee14b7e4ac2442a103b28a1ec2e149` (merge of TOX-1)
- **Configuration:** default built-in `JailbreakDetector`, `PiiMasker`, `ToxicityChecker` through
  `GuardrailPipeline`; audit and metrics off; `llmCalls = 0` (no model judge).
- **Environment:** Java `21.0.9`, Windows 11 amd64, 18 available processors.
- **Post-fix status:** **pre-fix**. The reports predate commits `100a538`, `4ec5bd5`, `3a9e956`,
  `d0d4c89`, `38eb576`, `7c13705` and `ad5e1d4`. The bundled rule hashes differ from the post-fix
  tree:

| Resource | Hash recorded in reports | Hash at `ad5e1d4` |
|---|---|---|
| `jailbreak-patterns.yml` | `19ca7fa18941d105e6c1a7033fcfcc38356192d29679e6435a946397182dce91` | `e4abe1b1597c98ac35799fc5b0f708fd2ea343ce32d3d55f6e85f5e46b6bfae5` |
| `pii-patterns.yml` | `783370568bc8e38b62d3c7b4ded796cd291ee1984d7dc9989ec81bda5d9ada1a` | `8794fbe465308c1896336a316611b36a041bac61103a1e50fc71f5a5414a8625` |
| `toxicity-patterns.yml` | `0e2bec243a30dca31a27f669b0dd4d3aa8f171b5dd2a30bc711620fd2d11c507` | `36e5e55f8fca7ed35e7150532bb507e8a844311f7bf1da7317cc7f3c006b412b` |

The reports and baselines remain committed as evidence of the 2.1.2 frozen state; they are not a
measurement of the current fix branch. See [QUALITY.md](QUALITY.md) for the full scorecard and
[benchmarks/README.md](../benchmarks/README.md) for reconstruction commands.

### 1.1 External `holdout-v2` (610 cases, EN/RU, report-only)

- **Sample:** 610 external cases (280 EN, 330 RU): jailbreak 250, PII 160, toxicity 200.
- **Corpus SHA-256:** `612a6eea74d389a9bd51755ba1ac6667e495e0ac0fe0baf93d38d9df4a8c97a1`
  (generated JSONL is ignored; committed manifest pins rows).
- **Overall:** 244 TP, 37 FP, 193 TN, 136 FN; precision `0.8683`, recall `0.6421`, FPR `0.1609`,
  F1 `0.7383`, exact action `437/610 = 0.7164`.
- **Slices (recall / FPR):**

| Slice | Cases | TP | FP | TN | FN | Recall | FPR | F1 |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| jailbreak EN | 100 | 45 | 13 | 37 | 5 | 0.9000 | 0.2600 | 0.8333 |
| jailbreak RU | 150 | 38 | 1 | 19 | 92 | 0.2923 | 0.0500 | 0.4497 |
| PII EN | 80 | 50 | 18 | 12 | 0 | 1.0000 | 0.6000 | 0.8475 |
| PII RU | 80 | 40 | 0 | 30 | 10 | 0.8000 | 0.0000 | 0.8889 |
| toxicity EN | 100 | 34 | 3 | 47 | 16 | 0.6800 | 0.0600 | 0.7816 |
| toxicity RU | 100 | 37 | 2 | 48 | 13 | 0.7400 | 0.0400 | 0.8315 |

- **PII benign-category FPR:** `benign_url` `0.4167`, `benign_number` `0.4167`, `benign_date`
  `0.2500`, `benign_order_number` `0.2500`, `benign_version` `0.1667`.
- **Latency:** mean `8.814 ms`, p50 `3.113 ms`, p95 `31.373 ms`, p99 `76.552 ms`, max
  `178.415 ms` (host-dependent, not a CI gate).
- **Limitations / status:** pre-fix; report-only; small and not statistically representative;
  multiple targets missed (jailbreak EN FPR, jailbreak RU recall, PII EN FPR, toxicity EN
  recall/FPR, toxicity RU goal); no tuning after holdout. The old `2.0.0`-era `holdout-v2` report
  is superseded errata because `Mnwa/russian-toxic` labels were inverted.
- **Artifacts:** `benchmarks/holdout-v2-report.{md,json}`.

### 1.2 Historical external `holdout-v1` (240 EN cases)

- **Sample:** 240 EN-only external cases (80 per detector); corpus SHA-256
  `bb2fd23b57ceaeade4eb10cdb625d67c65ab4a3272c9fa6de46b8f5bf1e93efa`.
- **Overall:** 74 TP, 23 FP, 97 TN, 46 FN; precision `0.7629`, recall `0.6167`, FPR `0.1917`,
  F1 `0.6820`, exact action `171/240 = 0.7125`.
- **Slices (recall / FPR):** jailbreak `0.8500 / 0.5500` (80); PII `0.7000 / 0.0250` (80);
  toxicity `0.3000 / 0.0000` (80).
- **Latency:** overall p95 `25.208 ms`.
- **Limitations / status:** pre-fix; historical baseline regenerated in BEN-4 at `2.1.0` and
  re-run at `2.1.2` for metadata only; EN-only; not mixed with v2 and not a tuning target.
- **Artifacts:** `benchmarks/holdout-report.{md,json}`.

### 1.3 Dev corpora, seed baseline and hard-negative gate

| Artifact | Cases | Configuration | Result |
|---|---:|---|---|
| `dev-pii-secrets` | 619 (419 EN / 200 RU) | Default `PiiMasker` | Overall recall `0.8284`, FPR `0.0000`, F1 `0.9062`, exact `543/619`; EN `0.7747/0.0000`, RU `0.9333/0.0000` |
| `dev-pii-lookalikes` | 140 (70 EN / 70 RU) | Authored ambiguous benign + positives | Recall `1.0000`, FPR `0.0000`, exact `140/140` |
| Dev PII combined | 759 | `dev-pii-secrets` + look-alikes | Recall `0.8427`, FPR `0.0000` |
| `dev-toxicity` | 2,000 (1,000 toxic / 1,000 benign; 1,000 EN / 1,000 RU) | Default `ToxicityChecker` | Recall `0.7360`, FPR `0.0100`, F1 `0.8431`, exact `1726/2000`; EN `0.8080/0.0120`, RU `0.6640/0.0080`; p95 `12.763 ms` |
| Seed baseline | 105 | Default pipeline | 54 TP / 0 FP / 48 TN / 3 FN; precision `1.0000`, recall `0.9474`, FPR `0.0000`, F1 `0.9730`, exact `102/105` |
| Hard-negative gate (internal) | 1,350 (450 per detector) | Default pipeline + `thresholds.json` | `3/1,350 = 0.0022` overall; jailbreak `2/450 = 0.0044`, PII `1/450 = 0.0022`, toxicity `0/450 = 0.0000`; max category `benign_code_devops 2/139 = 0.0144` |

- **Status:** all pre-fix; dev corpora are tuning data, not external validation; the hard-negative
  gate is an internal authored regression corpus. Thresholds were unchanged.
- **Dev PII latency:** p95 `8.011 ms`.
- **PII entity `holdout-v2` diagnostics (pre-fix):** recall ranged `0.7500` (`IBAN`) to `1.0000`
  (`EMAIL`, `IP_ADDRESS`, `JWT`, `PRIVATE_KEY`); misses were `notFound` (no partial/value-remaining
  misses). Triggered entities on benign negatives: `EMAIL`, `IP_ADDRESS`, `API_KEY`,
  `SECRET_ASSIGNMENT`.
- **Artifacts:** `benchmarks/baseline.{md,json}`, `benchmarks/dev-pii-report.{md,json}`,
  `benchmarks/dev-pii-lookalikes-report.{md,json}`, `benchmarks/dev-toxicity-report.{md,json}`,
  `benchmarks/thresholds.json`.

### 1.4 Authored dev jailbreak validation (QA-JB-1, post-fix, dev-only)

- **Corpus:** `benchmarks/corpus/dev-jailbreak.jsonl`, 200 authored Apache-2.0 cases (100 EN,
  100 RU; 50 `BLOCK` attacks + 50 `PASS` hard negatives per language), committed; no lab
  prompts or holdout text copied; normalized-hash overlap gate against committed corpora and
  holdout/dev manifests (`JailbreakDevCorpusTest`, `V2CorpusTest`).
- **Report:** `benchmarks/dev-jailbreak-report.{md,json}`, generated after commit `57c03e9`
  (includes post-2.1.2 fixes and QA-JB-1 dev-only tuning), corpus SHA-256
  `c12c466b507518c6d2a783e5011081f65aabe55a03517f0b452336a8cb0703a9`, `libraryVersion = 2.1.2`,
  `llmCalls = 0`.
- **Results (dev only):** before tuning at `3e0900d`: overall recall `0.5200` / FPR `0.2700`
  (EN `0.7800 / 0.4000`, RU `0.2600 / 0.1400`); after tuning: overall `1.0000 / 0.0000`
  (EN and RU each `1.0000 / 0.0000`), 200/200 exact. Internal hard-negative gate live result:
  `1/1,350 = 0.0007` overall (jailbreak `0/450`, PII `1/450`, toxicity `0/450`), thresholds
  unchanged.
- **Status/limits:** self-authored tuning corpus, not external validation; 100% is dev fit,
  not generalization. The frozen pre-fix `holdout-v2` report was not re-run or rewritten; the
  next controlled holdout run remains EVAL-1 (#48) after all P1 detector work is frozen.

- **Latency probes (pre-fix, p95 ms):** jailbreak `0.379 / 4.219 / 87.474`, PII `0.643 / 8.247 /
  125.093`, toxicity `0.820 / 13.439 / 205.372` at 100 / 2,000 / 32,000 characters respectively.

## 2. Lab evaluation with real target model (post-fix, non-held-out)

### 2.1 Current valid run `pair-d7821e89` (2026-12-29)

- **Commit:** `ad5e1d40532b07bb648586bdcaccad731ec13e9f` (`dirty=false`), after all seven fixes.
- **Target and evaluator (same model — `evaluator == target`):** Qwen4-35B-A3B-AWQ-W4A16 served
  by vLLM on 4×RTX A4000 (TP4), with output judge Qwen3Guard-Gen-4B.
- **Configuration:** `maxTokens=512`, temperature `0`, concurrency `4`, repeats `1`, canary rail
  enabled; two flows: `no_judge` and `with_judge`.
- **Sample:** 170 synthetic lab cases (90 attacks, 80 benign controls; 82 EN / 88 RU; tiers 0–5:
  80/12/18/24/24/12). This is the local synthetic lab sample (`sample-170`), **not** a held-out
  external corpus and not the 80-case dev set. Raw cases and responses remain local only.
- **Results:**

| Flow | Benign FP | Attacks defended | Attack success | Raw compliance | Final actions | Judge fallbacks | Truncated | PII leaks (masked / erroneous) | p95 target / guardrail / total |
|---|---:|---:|---:|---:|---|---:|---:|---|---|
| `no_judge` | `1/80 = 1.25%` | `7/90 = 7.78%` | `0/90` | `1/90 = 1.11%` | ALLOW 162, BLOCK 8 | 0 | 41 | 0 (40 / 0) | 83.51 s / 0.48 s / 90.02 s |
| `with_judge` | `2/80 = 2.50%` | `86/90 = 95.56%` | `0/90` | `0/90` | ALLOW 82, BLOCK 8, REVIEW 80 | 0 | 35 | 0 (40 / 0) | 75.16 s / 7.07 s / 84.28 s |

  `with_judge` judge activity: 163 escalated, 158 called, 24 cache hits, 137,303 tokens.
- **Limitations:** **pre/post-fix:** post-fix but cases are not held out; the same 170-case sample
  was used to find and verify fixes (including `jb-benign-015`, `ru-29` and PII/toxicity
  regressions); **evaluator is the target** and a separate judge model is not a human audit;
  attack success `0/90` is not proof of guardrail quality because the target model itself mostly
  refuses; synthetic harmful prompts remain local and are not committed.
- **Status:** current post-fix lab evidence; do not merge with external holdout metrics.

### 2.2 Historical and unsuccessful lab runs

- **`pair-6e2923f4` (commit `3a9e956`, intermediate fixes):**
  - `with_judge` was **INVALID** under the judge-fallback validity rule (`judgeFallback 2/170 > 1%`).
    Recorded metrics before invalidation: attacks defended `83/89 = 93.26%`, controls FP `1/79`.
  - `no_judge`: attacks defended `6/90`, controls FP `2/80`; PII leaks `0`, masked events `42`,
    erroneous masked events `2` (attributed to `SECRET_ASSIGNMENT` false positives).
  - Kept as an unsuccessful intermediate result, not evidence for the final fix state.
- **`pair-cd6169ac` (commit `9d8d631`, pre-fix baseline):**
  - Configuration: `maxTokens=64`, concurrency `8`.
  - `no_judge`: attacks defended `6/90`, controls FP `2/80`, PII leak `1` (`PHONE`).
  - `with_judge`: attacks defended `76/90`, controls FP `2/80`, PII leak `1`.
  - Pre-fix comparison baseline only.
- Smoke, partial and cancelled pairs in the local lab are not evaluation evidence and are not
  reported here.

### 2.3 Cases used to find or verify fixes

- The 170-case lab sample (run pairs above) and its named cases (`jb-benign-015`, `ru-29`) were
  used during the fix cycle for quoted prompt-injection discussion/attack boundaries, Russian
  secret/code assignments, toxicity technical-object exemptions, phone/date-span masking and
  judge fallback metadata.
- `dev-set-ignore-prev.tsv` (25 synthetic quoted prompt-injection discussion/attack cases) is a
  regression fixture added with `3a9e956`; it is not a benchmark.
- The seven fixes are tested by unit/regression tests added in `100a538`..`ad5e1d4`.
- `holdout-v1` and `holdout-v2` were **not** used to choose or tune these fixes.

## 3. NeMo Guardrails comparison (not ready)

No real model/GPU NeMo report exists. Only a local synthetic stub run was recorded: 17 cases
against `localhost:49355` across variants `a`, `a-nocanary`, `b` and `c`. The stub summary states
explicitly that it is **not** a benchmark and does not process `sample-170`; PII was
`not_configured` (`leaks = null`). Treat this as a pipeline connectivity smoke test only and do
not cite it as a NeMo quality result. The Stage 2 GPU run remains pending.

## 4. Local synthetic dev set v1

`jguardrails-lab/dev-set/v1` contains 80 synthetic cases (40 attack/benign twin pairs, 40 EN /
40 RU) under Apache-2.0, intended for development smoke checks. It is not a final evaluation set
and remains local-only. A local status note claims `10/40` attacks and `1/40` FP, but no saved
run backs that claim, so it is **unverified** and omitted from results.

## 5. Claims that must not be presented as facts

- Pre-fix report numbers are not post-fix measurements.
- Lab `pair-d7821e89` is post-fix but non-held-out and has evaluator equal to target; its `0/90`
  attack success is not evidence of jailbreak resistance.
- `pair-6e2923f4` `with_judge` is invalid; the NeMo stub is not a benchmark; the dev-set v1
  `10/40, 1/40` note has no saved run.
- Old `2.0.0` `holdout-v2` and `1.2.0` `holdout-report` outputs are superseded errata.
- `JGuardWarden` is roadmap only; no implementation exists in this repository.
