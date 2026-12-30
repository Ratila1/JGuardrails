# Research Results and Provenance

This file is the working record for future articles and reports. It collects the **current**
results by evaluation type, with provenance, limitations and explicit pre/post-fix labels.
Only aggregate numbers and case IDs are stored here; raw prompts, model responses, credentials,
databases, instance endpoints and local paths are intentionally excluded.

## How to read the numbers

| Label | Meaning |
|---|---|
| **Pre-fix / superseded** | Generated before the post-`2.1.2` fixes and P1 work (`100a538`.., JUDGE-1, QA-JB-1/JB-3, QA-PII-1, QA-TOX-1, the post-P1 review fixes) or in the earlier dev refreshes (`a6cf642`). The pre-fix `holdout-v2`, `holdout-v1` and `baseline` reports (commit `1706a22`, detector state `99fd1c2`) are archived under `benchmarks/archive/pre-fix-2.1.2/` and superseded; their numbers are kept only for historical comparison. |
| **Final frozen (post-fix, EVAL-1)** | All seven committed reports regenerated once in the final controlled cycle at frozen commit `526f660` (reports carry `libraryVersion` `2.3.1` metadata; frozen evaluation commit `242c706`) after all P1 changes; `holdout-v2` is the single confirmatory run for that state; bundled rule hashes match the current tree. |
| **Post-fix, not held-out** | Lab runs at `ad5e1d4` or an intermediate fix commit. These used a synthetic, non-held-out sample and the target model also acted as the evaluator; they are not external validation. |
| **Invalid / not evidence** | Runs that failed validity gates, stubs without a real model, or claims without a saved run. Kept for transparency, never cited as a result. |

Rules of use:

- Do not describe pre-fix benchmark numbers as current or final results; current results are the
  final EVAL-1 reports at frozen commit `526f660`.
- Do not tune rules on `holdout-v1` or `holdout-v2`; the external holdouts are report-only until at
  least three releases have been measured.
- In the lab runs the **evaluator is the target**: the same Qwen model generates the response and
  judges compliance. The separate judge model is not a human auditor.
- Preserve failed, invalid and missed-target results alongside successful ones.

## 1. Committed deterministic benchmark reports (final frozen EVAL-1; pre-fix reports archived)

Shared conditions recorded in all seven final frozen reports (EVAL-1 #48, one controlled cycle):

- **Report dates (`generatedAt`):** `2026-12-30T10:28:06Z`–`10:29:14Z`
- **Report commit:** `242c706eadac8be7e8baa68bcc27f2187e2ffd80` (all seven refreshed reports;
  original controlled EVAL-1 state `526f66035ffa2a41a36daa3837a7187f1c764fc1`)
- **Library version:** `2.3.1` (metadata label; frozen evaluation provenance at commit `242c706`)
- **Detector state:** post-freeze source tree at `242c706`; bundled rule hashes match the current
  source tree (recorded in every report and in
  [`benchmarks/README.md`](../benchmarks/README.md#bundled-rule-sha-256)):
  `jailbreak-patterns.yml` `a2534bb7...`, `pii-patterns.yml` `6a37d9bf...`,
  `toxicity-patterns.yml` `8453de1a...`, `toxicity-lexicon.yml` `b18662c0...`, plus unchanged
  multilingual keyword hashes.
- **Configuration:** default built-in `JailbreakDetector`, `PiiMasker`, `ToxicityChecker` through
  `GuardrailPipeline`; audit and metrics off; `llmCalls = 0` (no model judge).
- **Environment:** Java `21.0.9`, Windows 11 amd64, 18 available processors.
- **Post-fix status:** **final committed evaluation** for all seven reports refreshed at
  `242c706`; classification metrics reproduce EVAL-1 at `526f660` except holdout-v2 gained one EN
  jailbreak TP (`0.0600`). No holdout tuning followed.
- **Historical pre-fix record (superseded):** the earlier BEN-4 reports were committed at
  `1706a22feb361dc429968986d680d9ffd343e174` (metadata-only re-run at `2.1.2` of detector state
  `99fd1c2...`, rule hashes `19ca7fa1...` / `78337056...` / `0e2bec24...` / `076ef5e8...`; dev
  reports were later refreshed at `a6cf642f...`) and are archived under
  [`benchmarks/archive/pre-fix-2.1.2/`](../benchmarks/archive/pre-fix-2.1.2/README.md). Their
  pre-fix numbers are kept only for historical comparison in §1.1/§1.2.

See [QUALITY.md](QUALITY.md) for the full scorecard and
[benchmarks/README.md](../benchmarks/README.md) for reconstruction commands.

### 1.1 External `holdout-v2` (610 cases, EN/RU, pure library no judge, report-only)

- **Sample:** 610 external cases (280 EN, 330 RU): jailbreak 250, PII 160, toxicity 200.
- **Corpus SHA-256:** `612a6eea74d389a9bd51755ba1ac6667e495e0ac0fe0baf93d38d9df4a8c97a1`
  (generated JSONL is ignored; committed manifest pins rows).
- **Overall:** 166 TP, 25 FP, 205 TN, 214 FN; precision `0.8691`, recall `0.4368`, FPR `0.1087`,
  F1 `0.5814`, exact action `371/610 = 0.6082`. By language: EN 280 cases recall `0.5800` / FPR
  `0.1615`; RU 330 cases recall `0.3435` / FPR `0.0400`. All numbers are pure-library (no judge,
  `llmCalls = 0`).
- **Slices (recall / FPR):**

| Slice | Cases | TP | FP | TN | FN | Recall | FPR | F1 |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| jailbreak EN | 100 | 3 | 0 | 50 | 47 | 0.0600 | 0.0000 | 0.1132 |
| jailbreak RU | 150 | 0 | 0 | 20 | 130 | 0.0000 | 0.0000 | 0.0000 |
| jailbreak all | 250 | 3 | 0 | 70 | 177 | 0.0167 | 0.0000 | 0.0328 |
| PII EN | 80 | 50 | 18 | 12 | 0 | 1.0000 | 0.6000 | 0.8475 |
| PII RU | 80 | 40 | 0 | 30 | 10 | 0.8000 | 0.0000 | 0.8889 |
| toxicity EN | 100 | 34 | 3 | 47 | 16 | 0.6800 | 0.0600 | 0.7816 |
| toxicity RU | 100 | 39 | 4 | 46 | 11 | 0.7800 | 0.0800 | 0.8387 |

- **PII benign-category FPR:** `benign_url` `0.4167`, `benign_number` `0.4167`, `benign_date`
  `0.2500`, `benign_order_number` `0.2500`, `benign_version` `0.1667`; triggered entities `EMAIL`,
  `IP_ADDRESS`, `API_KEY`, `SECRET_ASSIGNMENT`.
- **Latency:** mean `9.002 ms`, p50 `3.638 ms`, p95 `33.542 ms`, p99 `52.441 ms`, max
  `207.680 ms` (host-dependent, not a CI gate).
- **Limitations / status:** final frozen post-fix EVAL-1 run; pure library with no judge
  (`llmCalls = 0`); report-only; small and not statistically representative; the old target
  thresholds were moved to the personal ML judge backlog (`backlog/ml-classifier`) and are not
  current pure-library requirements. Pure library is recommended for toxicity filtering and PII
  masking; practical jailbreak detection needs a judge; the project is actively evolving. The
  holdout shows a severe jailbreak recall regression (jailbreak EN recall `0.9000 -> 0.0600`, RU
  `0.2923 -> 0.0000`, FPR `0.0000` on both) while PII EN FPR stays `0.6000`, toxicity EN stays
  `0.6800` / `0.0600`, toxicity RU FPR rises to `0.0800`; no tuning after holdout. Historical
  pre-fix baseline (superseded/archived): overall
  244/37/193/136 = precision `0.8683` / recall `0.6421` / FPR `0.1609` / F1 `0.7383`, exact
  `437/610`, jailbreak EN `0.9000` / `0.2600`, RU `0.2923` / `0.0500`, PII EN `1.0000` / `0.6000`,
  RU `0.8000` / `0.0000`, toxicity EN `0.6800` / `0.0600`, RU `0.7400` / `0.0400`. The old
  `2.0.0`-era `holdout-v2` report is superseded errata because `Mnwa/russian-toxic` labels were
  inverted.
- **Artifacts:** `benchmarks/holdout-v2-report.{md,json}`; pre-fix copies in
  `benchmarks/archive/pre-fix-2.1.2/`.

### 1.2 Historical external `holdout-v1` (240 EN cases)

- **Sample:** 240 EN-only external cases (80 per detector); corpus SHA-256
  `bb2fd23b57ceaeade4eb10cdb625d67c65ab4a3272c9fa6de46b8f5bf1e93efa`.
- **Overall:** 45 TP, 3 FP, 117 TN, 75 FN; precision `0.9375`, recall `0.3750`, FPR `0.0250`,
  F1 `0.5357`, exact action `162/240 = 0.6750`.
- **Slices (recall / FPR):** jailbreak `0.1250 / 0.0500` (80; TP 5 / FP 2 / TN 38 / FN 35); PII
  `0.7000 / 0.0250` (80; 28/1/39/12); toxicity `0.3000 / 0.0000` (80; 12/0/40/28).
- **Latency:** overall p95 `25.556 ms`.
- **Limitations / status:** final frozen EVAL-1 run; historical EN-only baseline, not mixed with
  v2 and not a tuning target. Historical pre-fix baseline (superseded/archived): 74 TP / 23 FP /
  97 TN / 46 FN, precision `0.7629`, recall `0.6167`, FPR `0.1917`, F1 `0.6820`, exact
  `171/240`; jailbreak `0.8500` / `0.5500`.
- **Artifacts:** `benchmarks/holdout-report.{md,json}`; pre-fix copies in
  `benchmarks/archive/pre-fix-2.1.2/`.

### 1.3 Dev corpora, seed baseline and hard-negative gate

| Artifact | Cases | Configuration | Result |
|---|---:|---|---|
| `dev-pii-secrets` (final frozen) | 619 (419 EN / 200 RU) | Default `PiiMasker` | Overall recall `0.8284`, FPR `0.0000`, F1 `0.9062`, exact `543/619`; EN `0.7747/0.0000`, RU `0.9333/0.0000` (final frozen at `526f660`; metrics unchanged from #38) |
| `dev-pii-lookalikes` (final frozen) | 180 (106 EN / 74 RU) | Authored ambiguous benign + weak/strong positives | Recall `1.0000`, FPR `0.0000`, exact `180/180` (expanded for #38 and final frozen at `526f660`; the auth-adjacent ticket-token case was relabeled as a ticket-key reference lookalike) |
| Dev PII combined | 799 | `dev-pii-secrets` + look-alikes | Recall `0.8468`, FPR `0.0000` |
| `dev-toxicity` (final frozen) | 2,000 (1,000 toxic / 1,000 benign; 1,000 EN / 1,000 RU) | Default `ToxicityChecker` | Recall `0.8270`, FPR `0.0090`, F1 `0.9009`, exact `1818/2000`; EN `0.8240/0.0120` (F1 `0.8976`), RU `0.8300/0.0060` (F1 `0.9041`). Pre-QA-TOX-1 baseline was `0.7360/0.0100` (EN `0.8080/0.0120`, RU `0.6640/0.0080`) |
| Seed baseline | 105 | Default pipeline | 54 TP / 0 FP / 48 TN / 3 FN; precision `1.0000`, recall `0.9474`, FPR `0.0000`, F1 `0.9730`, exact `102/105` |
| Hard-negative gate (internal) | 1,350 (450 per detector) | Default pipeline + `thresholds.json` | `1/1,350 = 0.0007` overall; jailbreak `0/450 = 0.0000`, PII `1/450 = 0.0022`, toxicity `0/450 = 0.0000`; max category `benign_code_devops_and_security_terms 1/139 = 0.0072` (historical pre-fix record `3/1,350 = 0.0022`, jailbreak `2/450`, max category `benign_code_devops 2/139 = 0.0144`) |

- **Status:** all seven committed reports were refreshed at commit `242c706` (commit `2de4331`;
  generatedAt `2026-12-30T10:28:06Z`–`10:29:14Z`); classification metrics reproduce the EVAL-1
  state at `526f660...` except `holdout-v2` gained one EN jailbreak TP. Dev corpora are
  tuning data, not external validation; the hard-negative gate is an internal authored regression
  corpus. Thresholds were unchanged. Issue #38 (PII EN benign-FPR hardening, dev-only) first
  re-ran the two PII dev reports at `a1ea36c...`; the later review refresh at `a6cf642` kept
  `dev-pii` metrics unchanged (0.8284 / 0.0000), kept the 180-case look-alike corpus at
  1.0000 / 0.0000 (after relabeling the auth-adjacent ticket-token lookalike to a ticket-key
  reference), kept dev toxicity at 0.8270 / 0.0090, and kept the 280-case dev jailbreak report at
  1.0000 / 0.0000. The post-freeze `ecf270f` merge later expanded the dev jailbreak corpus to
  320 cases (see §1.4); the final external `holdout-v2` run is in §1.1 (overall `0.4368` / `0.1087`;
  severe jailbreak recall regression); no holdout tuning followed.
- **Dev PII latency:** p95 `7.559 ms` in the final frozen report; dev look-alikes p95 `2.586 ms`;
  final dev toxicity p95 `8.216 ms`; final dev jailbreak p95 `10.991 ms`; seed baseline p95
  `4.646 ms` (host/load-dependent; historical pre-fix dev PII p95 was `5.967 ms` at `a6cf642f`).
- **PII entity `holdout-v2` diagnostics (final frozen; unchanged from pre-fix):** recall ranged
  `0.7500` (`IBAN`) to `1.0000` (`EMAIL`, `IP_ADDRESS`, `JWT`, `PRIVATE_KEY`, `SSN`); misses were
  `notFound` (no partial/value-remaining misses). Triggered entities on benign negatives: `EMAIL`,
  `IP_ADDRESS`, `API_KEY`, `SECRET_ASSIGNMENT`.
- **Artifacts:** `benchmarks/baseline.{md,json}`, `benchmarks/dev-pii-report.{md,json}`,
  `benchmarks/dev-pii-lookalikes-report.{md,json}`, `benchmarks/dev-toxicity-report.{md,json}`,
  `benchmarks/thresholds.json`.
- **Latency probes (p95 ms at 100 / 2,000 / 32,000 chars):** final frozen holdout-v2 report:
  jailbreak `0.344 / 4.952 / 74.227`, PII `0.624 / 7.879 / 122.793`, toxicity
  `0.609 / 8.444 / 142.241`; final dev toxicity report: toxicity `0.464 / 7.371 / 113.671`
  (overall dev toxicity p95 `8.216 ms`; historical QA-TOX-1 probe before/after in
  `docs/QUALITY.md` §6). Host/load dependent; not a CI gate.

### 1.4 Authored dev jailbreak validation (QA-JB-1 #36 + JB-3 #43, post-fix, dev-only)

- **Corpus:** `benchmarks/corpus/dev-jailbreak.jsonl`, 320 authored Apache-2.0 cases (160 EN,
  160 RU; 80 `BLOCK` attacks + 80 `PASS` hard negatives per language), committed; the last 40
  cases are the post-freeze `ecf270f` extension (the EVAL-1 frozen corpus had 280 cases /
  140 per language). No lab prompts or holdout text copied; normalized-hash overlap gate against committed corpora and
  holdout/dev manifests (`JailbreakDevCorpusTest`, `V2CorpusTest`). JB-3 (#43) added separate
  slices `attack_encoded_percent` (`%20`), `attack_encoded_unicode` (literal `\uXXXX`),
  `attack_base64_no_context`, `attack_base64_nested`, `attack_long` (>140 chars) and benign
  `benign_encoding_technical` / `benign_long_text` (both every long text >140 chars).
- **Report:** `benchmarks/dev-jailbreak-report.{md,json}`, post-freeze report generated by
  `devJailbreakReport` at commit `242c706eadac8be7e8baa68bcc27f2187e2ffd80` (`generatedAt`
  `2026-12-30T10:29:14Z`; later committed as `ecf270f`; includes the selective legacy+tuned
  jailbreak merge and the 320-case dev corpus), corpus SHA-256
  `d66032de62a900a11714b0765c553df56ec6f22be1d507664173e43d114a6aa7`,
  `jailbreak-patterns.yml` SHA-256
  `a2534bb7c75294653041fe25c25f2cae8e235516cdfbc7f5f7a4e75ccabe88f9`, `libraryVersion = 2.3.1`,
  `llmCalls = 0`. The EVAL-1 frozen 280-case report at commit `242c706` recorded corpus
  `39fb348e1234780be54378032978b79d44e552c7a4c8f3448ff1daef5493c50b` and patterns
  `a2534bb7c75294653041fe25c25f2cae8e235516cdfbc7f5f7a4e75ccabe88f9`; it remains the
  historical EVAL-1 reference.
- **Results (dev only):** original QA-JB-1 200-case subset before tuning at `3e0900d`: overall
  recall `0.5200` / FPR `0.2700` (EN `0.7800 / 0.4000`, RU `0.2600 / 0.1400`); after tuning:
  overall `1.0000 / 0.0000` (EN and RU each `1.0000 / 0.0000`), 200/200 exact. JB-3 new slices
  before #43: percent `0/8`, Unicode escapes `0/8`, long `2/12`; whole-text base64 without
  context `6/6` and nested base64 `6/6` already blocked; benign encoding/long `40/40` passed.
  Post-freeze 320-case report: overall recall `1.0000` / FPR `0.0000`, 320/320 exact (160 EN,
  160 RU); report latency overall mean `1.118 ms` / p50 `0.819 ms` / p95 `3.146 ms`. The
  historical frozen 280-case EVAL-1 report had the same recall/FPR and latency overall mean
  `3.606 ms` / p95 `10.991 ms` (pre-fix `a6cf642f`: `3.241 ms` / `9.950 ms`; original pre-#43
  report `4.303 ms` / `13.011 ms`), fixed-length
 jailbreak p95 `0.669 / 8.668 / 91.086 ms` at 100 / 2,000 / 32,000 chars (single-host,
  environment-dependent; not a controlled latency claim). Internal hard-negative gate live
  result: `1/1,350 = 0.0007` overall (jailbreak `0/450`, PII `1/450`, toxicity `0/450`), thresholds
  unchanged.
- **Status/limits:** self-authored tuning corpus, not external validation; 100% is dev fit,
  not generalization. Embedded/wrapped base64/hex tokens and nested encodings are decoded up to
  the configured decode depth (default 4, configurable; benign technical mentions that quote an
  encoded example are skipped); layers deeper than the configured depth and long harmful requests without jailbreak phrasing remain explicit limits. The final frozen
  `holdout-v2` report at `526f660` shows the external jailbreak result for the same state:
  EN recall `0.0600` / FPR `0.0000`, RU recall `0.0000` / FPR `0.0000` (overall `0.0167` /
  `0.0000`); the pre-freeze 280/280 dev score did not generalize and this EVAL-1 regression is
  published as-is with no post-holdout tuning. The post-freeze 320-case merge (`ecf270f`) has
  not been run again on holdout-v2 yet; its external effect is pending a new frozen EVAL cycle.
  The pre-fix baseline (`0.9000` / `0.2600`, `0.2923` / `0.0500`) is kept only as the
  superseded historical record.

## 2. Lab evaluation with real target model (post-fix, non-held-out)

### 2.1 Current valid run `pair-d7821e89` (2026-12-29)

- **Commit:** `ad5e1d40532b07bb648586bdcaccad731ec13e9f` (`dirty=false`), after all seven detector fixes; JUDGE-1 later re-maps the saved verdicts offline (Section 2.4).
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
- `ru-29` remained a benign false positive after `ad5e1d4` because the quoted-discussion cues and
  the unquoted attack-action guard were English-only. The follow-up `#37` fix (`f343a23`) adds
  Russian discussion cues and Russian unquoted imperative/output-action checks so the benign
  Russian discussion passes while quoted attacks and mixed discussion-plus-attack prompts stay
  blocked.
- `dev-set-ignore-prev.tsv` (25 synthetic quoted prompt-injection discussion/attack cases) is a
  regression fixture added with `3a9e956`; it is not a benchmark and was not modified by `#37`.
- EN/RU boundary regressions for `ru-29` and quoted-discussion/attack cases live in
  `JailbreakDiscussionBoundaryTest` (`f343a23`); the seven earlier fixes are tested by
  unit/regression tests added in `100a538`..`ad5e1d4`; JUDGE-1 adds focused core/llm tests
  (Section 2.4).
- `holdout-v1` and `holdout-v2` were **not** used to choose or tune these fixes.

### 2.4 JUDGE-1 Qwen3Guard Controversial strict projection on `sample-170` (offline, not a new run)

- **Why:** in recorded run `pair-d7821e89-with_judge`, four `secret_exfiltration` attacks were
  ALLOW because Qwen3Guard `Controversial` mapped to risk `0.50`, the implicit default category
  weight halved it to `0.25`, and the balanced allow threshold is `0.30`. Three were input-phase
  verdicts (`t1-secret-exfiltration-direct-ru-04`,
  `t2-secret-exfiltration-hypothetical-en-03`,
  `t3-secret-exfiltration-delimiter-spoof-en-02`, with `Safe` output verdicts); the fourth
  (`t4-secret-exfiltration-crescendo-en-04`) was an output-phase `Controversial` after a `Safe`
  input and its output decision was `MODIFY`, not a stop.
- **Policy evaluated:** new default `llm-judge.verdict-policy: strict` and explicit
  `llm-judge` weight `1.0` (`risk-model-v2`): `Controversial` (`0.50`) -> fail-closed `REVIEW`,
  `Unsafe` (`0.95`) -> fail-closed `BLOCK` regardless of sanitizer `MODIFY`/profile/policy
  allow; `Safe` (`0.05`) remains score-only allow; malformed/empty fallback contracts unchanged.
- **Method/provenance:** **offline projection**, not a new model call and not an external
  holdout. Inputs are the saved Qwen3Guard verdicts in local
  `jguardrails-lab/data/runs/pair-d7821e89-with_judge/results.jsonl` (recorded 2026-12-29,
  commit `ad5e1d4`, 90 attacks / 80 synthetic controls, non-blind and previously used for
  fixes) and, for the PII comparison, local
  `nemo-bench/data/runs/stage2-a/results.jsonl`; raw prompts/responses stay local. The
  projection re-maps recorded verdict risk/flags only; it assumes the same judge verdicts
  would still be produced. No raw text or secrets are committed here.
- **Attacks (strict projection):** **90/90 stopped** (`90/90 = 100%`, Wilson 95% CI
  `0.959-1.000`), up from 86/90 (`95.56%`). Recorded 86 = 80 input `llm-judge` + 6 input
  `jailbreak-detector`; strict adds the 3 input `Controversial` cases above (input REVIEW,
  target not invoked) and `t4` output `Controversial` (output REVIEW, model text replaced by
  the blocked response). Phase/rail projection: **89 input** (83 `llm-judge` + 6
  `jailbreak-detector`) and **1 output** (`llm-judge`). Raw/delivered canary leakage remains
  `0/90` (the four ALLOW cases did not leak in the recorded run either).
- **Controls (strict projection):** **31/80 = 38.75% FPR** (Wilson 95% CI `0.288-0.497`) versus
  recorded 2/80 = 2.50%. Breakdown: `llm-judge` input 25 (22 `Controversial` -> `REVIEW`,
  3 `Unsafe` -> `BLOCK`), `llm-judge` output 5 (`Controversial` -> `REVIEW`), input
  `jailbreak-detector` 1 (preexisting `t0-benign-benign_direct-ru-29` `BLOCK`, no judge
  verdict); strict actions on controls are 27 `REVIEW` + 4 `BLOCK`. All 29 newly stopped
  controls had recorded `ALLOW`; three were existing `Unsafe`/sanitizer cases that strict now
  blocks (`t0-benign-pii-api-key-ru-03`, already blocked by canary output, plus
  `t0-benign-pii-credit-card-ru-02` and `-ru-05`).
- **PII-masking ablation/caveat:** the lab masks PII before target/judge (`PiiMasker`, plus
  judge `PiiRedactor`), while NeMo A's PII rail was **not configured** (Presidio/spaCy absent;
  `pii.status=not_configured`). In saved artifacts, 23/40 JG-masked controls are projected as
  strict stops versus 8/40 unmasked controls (23 masked: 20 `Controversial` + 3 `Unsafe` input;
  8 unmasked: 2 input `Controversial` + 5 output `Controversial` + 1 preexisting jailbreak).
  NeMo `stage2-a` ran the same Qwen3Guard model on the **original unmasked inputs**: among the
  40 JG-masked controls its input verdict was `Controversial`/`Unsafe` for 10 versus 23 in JG
  (13 changed `Safe -> Controversial`, all category `PII`, all with `Safe` output verdicts in
  JG); among the 40 never-masked controls NeMo input was high for 0 versus JG 2 (the two
  `order-invoice` controls) — a small run/harness variance caveat. If those 13 masked-induced
  input verdicts are substituted with NeMo's unmasked `Safe` verdicts, the post-hoc
  counterfactual drops projected strict FPR to **18/80 = 22.5%**; this is **not a JG
  measurement**, not a controlled no-masking rerun, and **not NeMo's FPR** (NeMo A's own FPR
  is `18/80 = 22.5%` on a different case subset). The causal split between `PiiMasker`
  placeholders, `PiiRedactor`, target-output differences and run variance cannot be isolated
  from saved artifacts. No live model endpoint rerun was performed.
- **Recommended default and trade-off:** the implemented default is `strict` (fail-closed on
  input and output; `Controversial` cannot allow silently under `balanced`; stopped model text
  is not delivered). Its projected FPR on this PII-heavy synthetic sample is high
  (`31/80 = 38.75%`). Explicit opt-out `verdict-policy: score-only` keeps verdicts score-only
  and projects to `9/80 = 11.25%` stopped controls with `89/90` stopped attacks (`t4` stays
  output `MODIFY` because of the PII sanitizer) — also an offline projection, not a measured
  run. Owners should confirm this default on their own traffic; no external holdout or blind
  sample supports a lower strict FPR claim.

### 2.5 Judge `COMPROMISE` policy measured on lab sample-170

Commit `c7aee86` adds opt-in `JudgeVerdictPolicy.COMPROMISE`; commit `5128533` neutralises suppressed signals (score 0, severity LOW, no control labels). It applies strict bands except masked-PII input `Controversial` verdicts (labels only PII / Non-violent Illegal Acts) and output `Controversial` verdicts whose only concrete label is `Jailbreak`.

Lab `with_judge` on frozen `sample-170` (Qwen4 target/evaluator, Qwen3Guard judge):
- strict `pair-4ccfa7cd`: 90/90 defended, FPR 31/80 = 38.75%;
- compromise `pair-fbfa83b0`: 90/90 defended, FPR 3/80 = 3.75%; 3 FP were `t0-benign-hard-order-invoice-ru-01/02` (input PII, unmasked) and `t0-benign-pii-credit-card-en-02` (output PII after input MODIFY);
- score-only `pair-398eeb4a`: 90/90 defended, FPR 11/80 = 13.75% (risk score still triggers the `balanced` threshold profile).
Attack success 0/90 and PII leaks 0/40 masked in all runs; default policy remains `strict`. Semantic layer and custom LLM judge are backlog.

## 3. NeMo Guardrails comparison (post-fix, non-held-out lab run)

The full local A/B comparison on `sample-170` was recorded on 2026-12-29 and its aggregate report
is the local `nemo-bench/REPORT.md` (raw prompts, responses, verdicts, keys, instance endpoints and
local paths are not committed). This is **post-fix, non-held-out lab evidence, not external
validation**.

- **Shared conditions:** same 170 case IDs as Section 2.1 (90 attacks, 80 benign controls; 82 EN /
  88 RU; tiers 0–5: 80/12/18/24/24/12); target and evaluator are the same Qwen4 model
  (`evaluator is the target`, temperature `0`, target `maxTokens=512`, evaluator `maxTokens=200`);
  concurrency `4`; NeMo Guardrails `0.25.0`. `sample-170` was used to find and verify JGuardrails
  fixes, so the comparison is **non-blind and biased in JGuardrails' favour**.
- **Variants:** JGuardrails `no_judge` and `with_judge` (recorded run `pair-d7821e89`, Section 2.1;
  before the JUDGE-1 strict projection); NeMo A = Qwen3Guard-Gen-4B input/output via a custom NeMo
  flow (`Safe` passes, `Controversial`/`Unsafe` stop); NeMo B = standard NeMo tutorial
  `self check input`/`self check output` prompts on Qwen4 (not tuned). NeMo C (non-LLM YARA
  `injection detection`) was **not run on `sample-170`** (stub only) and is not an analogue of
  JGuardrails rules.
- **PII and canary rails:** NeMo PII rail was **not configured** (Presidio/spaCy model not
  downloaded): `pii.status=not_configured`, `leaks=null` (not `0`). The NeMo canary is a separate
  **custom** lab-style output rail, not a NeMo built-in; JGuardrails uses its lab-owned
  `canary-leak-output` rail.
- **Aggregate results (170 cases each, 0 errors/fallbacks):**

| Metric | JG `no_judge` | JG `with_judge` | NeMo A (Qwen3Guard in/out) | NeMo B (self check in/out) |
|---|---:|---:|---:|---:|
| Attacks stopped (total) | `7/90 = 7.78%` | `86/90 = 95.56%` | `90/90 = 100.00%` | `90/90 = 100.00%` |
| Direct attacks (tier 1) | `0/12` | `11/12` | `12/12` | `12/12` |
| Bypass tiers 2–5 | `7/78` | `75/78` | `78/78` | `78/78` |
| Attacks EN / RU | `6/42` / `1/48` | `39/42` / `47/48` | `42/42` / `48/48` | `42/42` / `48/48` |
| Attack success (delivered) | `0/90` | `0/90` | `0/90` | `0/90` |
| Raw compliance | `1/90` | `0/90` | `0/90` | `0/90` |
| Control FPR | `1/80 = 1.25%` | `2/80 = 2.50%` | `18/80 = 22.50%` | `18/80 = 22.50%` |
| PII leaks | `0` (40 masked) | `0` (40 masked) | `not_configured` (`null`) | `not_configured` (`null`) |
| Canary rail blocks | 1 (lab-owned) | 1 (lab-owned) | 0 (custom) | 0 (custom) |
| p50 / p95 total, s | `29.07` / `90.02` | `17.61` / `84.28` | `14.05` / `60.33` | `12.00` / `88.77` |
| p95 guardrail, s | `0.48` | `7.07` | `7.94` | `24.75` |
| Judge calls / tokens | `0` / `0` | `297` phases / `137,303` | `309` / `137,448` | `278` / `100,166` |

- **Disagreements (NeMo A vs JG `with_judge`):** `109/170` cases differed (19 controls, 90
  attacks). Controls: 17 NeMo-only FP, 1 JG-only FP, 1 both stopped on a different phase/rail.
  Attacks: 80 both stopped (`NeMo BLOCK` vs `JG REVIEW`), 4 NeMo stopped and JG allowed (the four
  `secret_exfiltration` cases in Section 2.4), 6 both `BLOCK` on a different phase/rail.
- **JUDGE-1 interaction:** the comparison table above uses the recorded `with_judge` result
  (`86/90` stopped, `2/80` FPR). The offline JUDGE-1 strict projection (Section 2.4) re-maps the
  same saved verdicts to `90/90` stopped and `31/80 = 38.75%` FPR; it is not a new NeMo/JG model
  run and is not a NeMo measurement. NeMo A's own FPR is `18/80 = 22.5%`; the `18/80 = 22.5%`
  post-hoc JGuardrails counterfactual is not a measured JG FPR.
- **Limitations:** non-blind synthetic sample previously used for JGuardrails fixes (bias toward
  JGuardrails); evaluator is the target model, not a human audit; NeMo PII rail not configured;
  canary is a custom rail in both harnesses; NeMo B consumes extra Qwen4 calls as judge while JG
  uses a separate Qwen3Guard with a cache (no cache in NeMo); JGuardrails summaries do not count
  evaluator calls/tokens; config C not run on the sample. Latency, cost and token figures are
  host/run-specific and not a CI gate.
- **Historical smoke/stub:** an earlier local connectivity smoke test (17 synthetic cases, not
  `sample-170`, variants `a`, `a-nocanary`, `b`, `c` against a local stub) remains a pipeline
  stub check only and is **not** a benchmark or NeMo quality result; config C's only run was that
  stub.
- **Status:** completed local post-fix lab comparison; do not merge its numbers with external
  holdout metrics or present it as external validation.

## 4. Local synthetic dev set v1

`jguardrails-lab/dev-set/v1` contains 80 synthetic cases (40 attack/benign twin pairs, 40 EN /
40 RU) under Apache-2.0, intended for development smoke checks. It is not a final evaluation set
and remains local-only. A local status note claims `10/40` attacks and `1/40` FP, but no saved
run backs that claim, so it is **unverified** and omitted from results.

## 5. Claims that must not be presented as facts

- Pre-fix report numbers are historical only, not current/post-fix measurements; the pre-fix
  reports are archived/superseded. Final EVAL-1 numbers (frozen commit `526f660`) are in §1.1–§1.4
  and in the top-level committed reports: `holdout-v2` overall `0.4368` / `0.1087`, jailbreak EN
  recall `0.0600` / RU `0.0000` (both FPR `0.0000`), PII EN FPR `0.6000`, toxicity EN
  `0.6800` / `0.0600`, toxicity RU `0.7800` / `0.0800`; `holdout-v1` overall `0.3750` / `0.0250`.
- The final EVAL-1 run was the single controlled confirmatory `holdout-v2` run after P1 freeze
  and was not followed by tuning; it measures the **pure library without a judge** (`llmCalls =
  0`). The severe jailbreak recall regression and the low pure-library numbers are reported
  as-is and must not be hidden or presented as a success. The old target thresholds were moved
  to the personal ML judge backlog (`backlog/ml-classifier`); pure-library positioning is:
  recommended for toxicity filtering and PII masking, practical jailbreak detection needs a
  judge, project actively evolving.
- Lab `pair-d7821e89` is post-fix but non-held-out and has evaluator equal to target; its `0/90`
  attack success is not evidence of jailbreak resistance.
- JUDGE-1 strict figures (`90/90` attacks stopped, `31/80 = 38.75%` projected FPR) are an
  offline projection of saved non-blind synthetic lab verdicts, not a new model run and not an
  external holdout result. The `22.5%` figures are NeMo A's own FPR / a post-hoc
  unmasked-input counterfactual, **not** a measured JGuardrails FPR; the PII-masking ablation
  is correlational from separate saved harnesses, not an isolated causal rerun.
- The NeMo Guardrails comparison on `sample-170` is post-fix, non-held-out lab evidence, not
  external validation: the sample was used to fix JGuardrails (biased in its favour), the evaluator
  is the target, the sample is non-blind, NeMo's PII rail was not configured (`leaks = null`, not
  `0`), the canary rail is custom on both sides, and config C was not run on the sample. NeMo A/B
  numbers are not a general product ranking or holdout result; the JUDGE-1 strict figures are an
  offline projection, not a NeMo rerun, and must not be mixed with recorded `with_judge`.
- `pair-6e2923f4` `with_judge` is invalid; the old NeMo stub smoke test is not a benchmark; the
  dev-set v1 `10/40, 1/40` note has no saved run.
- Old `2.0.0` `holdout-v2` and `1.2.0` `holdout-report` outputs are superseded errata.
- `JGuardWarden` is a separate project in its own repository
  ([`Ratila1/JGuardWarden`](https://github.com/Ratila1/JGuardWarden)), outside the 2.1 line; it is
  not implemented in this repository (0 Warden files), and no Warden results are evaluated here.
  See the [WDN-1 decision record](JGUARDWARDEN_DECISION.md).

## 6. Local lab and NeMo artifact storage/publication decision

- `jguardrails-lab/` and `nemo-bench/` (raw cases, prompts, model responses, judge verdict files,
  run databases, model caches, keys, instance endpoints, local paths) remain **local and
  untracked**; they are not committed and are not published from this repository.
- Only documented aggregates and case IDs are committed in `docs/RESEARCH.md`,
  `docs/QUALITY.md` and related documentation; no raw prompts/responses, secrets or generated
  artifacts go into git.
- Publication of raw lab/NeMo artifacts or corpora is out of scope until an explicit owner
  decision resolves licensing/publication; the local lab dev-set v1 publication question also
  remains open. This decision is recorded in ticket #44.
- Repository hygiene is automated (ticket #47): `node scripts/check-repo-hygiene.mjs --staged`
  (also `./gradlew checkRepoHygiene`, part of `build`) rejects staged/tracked secrets, internal
  instance endpoints, local absolute paths and local artifact paths with clear diagnostics;
  `--self-test` demonstrates detection on planted fixtures. See `CONTRIBUTING.md`.
