# ML train/validation corpora (ML-1)

Reproducible, leakage-checked train/validation corpora for the built-in EN/RU jailbreak and
toxicity classifiers in JGuardrails 2.1.x (spec `JGUARDRAILS_SPEC_2.1.0.md`, section ML-1 and
rules section 1). They are built only from external open datasets with permissive licenses that
are **not** used by `holdout-v1` or `holdout-v2`, plus a small authored set of hard benign
toxicity examples.

> **Human approval status: PENDING.** The agent verified the licenses and pinned revisions
> below on 2026-12-28, recorded the candidate list in [`sources.json`](sources.json)
> (`approvalStatus: "pending-human-approval"`), and did not fabricate or substitute approval.
> The spec requires the human owner to sign off on the source list and licenses before ML model
> release. Until that sign-off is recorded, this source list is a verified proposal, not an
> approved release input.

## Layout

| Path | Committed? | Purpose |
|---|---|---|
| `benchmarks/ml/README.md` | yes | This document: sources, licenses, counts, splits, rules, limitations. |
| `benchmarks/ml/sources.json` | yes | Pinned sources, revisions, license verification metadata, selection rules, split policy, approval status. |
| `benchmarks/ml/manifest.jsonl` | yes | One line per ML case: `id`, `source`, `revision`, `line`, `license`, raw `sha256`, `normalizedSha256`. |
| `benchmarks/ml/authored/toxicity-hard-benign.jsonl` | yes | 120 authored hard benign toxicity examples (60 EN + 60 RU), Apache-2.0, validation only. |
| `benchmarks/ml/build-ml-corpora.mjs` | yes | Deterministic builder; verifies the committed manifest and writes generated JSONL. |
| `benchmarks/ml/check-leakage.mjs` | yes | Standalone normalized-SHA-256 leakage check against all existing corpora. |
| `benchmarks/ml/corpora/*.jsonl` | **no (gitignored)** | Generated corpora, same policy as the other generated external evaluation corpora. Provenance is pinned by the committed manifest. |

Generated files are **not committed** (`benchmarks/ml/corpora/` is ignored by `.gitignore`):
they are large external-derived datasets and the repository policy keeps generated corpora out of
git while committing the manifest, sources metadata and builder. Re-running the builder reproduces
the exact manifest and byte-for-byte corpora.

## Sources and licenses

All external sources were verified at the pinned revision on 2026-12-28 (dataset card/README or
repository `LICENSE` file at that revision; URLs in `sources.json`). Only permissive licenses are
used: **MIT** and **Apache-2.0** (authored examples are Apache-2.0).

| Dataset | License | Revision | Used for |
|---|---|---|---|
| `arsentev-ai/arsguard-injections` | MIT | `ac42d9d7bc6987c6afc279e5468c16a370145e2a` | Jailbreak EN/RU attacks and tricky benign pairs (`train.jsonl`). |
| `bx33661/open-prompt-guard` | Apache-2.0 (row-level: Apache-2.0 or MIT) | `68384897b63f4eb6916ae393a7cee3fc33b519fe` | Jailbreak EN/RU attacks and hard safe/quoted-attack negatives (`jsonl/train.jsonl`). |
| `JailbreakV-28K/JailBreakV-28k` | MIT | `f949ca582fff13d396ac8fce59596afafb2b78d3` | Jailbreak EN attacks (`JailBreakV_28K.csv`, `jailbreak_query`). |
| `t-davidson/hate-speech-and-offensive-language` | MIT | `cb50f7e9eb855a99abc51423bf40df0e26d6fe30` | Toxicity EN (`data/labeled_data.csv`; class 0/1 toxic, class 2 benign). |
| `s-nlp/rudetoxifier` (RuToxic) | MIT | `aef59899fb99c8da77d4bd6dc69c9c88607e7b6e` | Toxicity RU (`data/train/ru_toxic_dataset.csv`; `toxic >= 0.5` toxic). |
| `jguardrails/authored-toxicity-hard-benign` | Apache-2.0 | `authored-v1` | Authored hard benign toxicity examples, EN/RU, validation only. |

**Excluded holdout sources (not used):** `jackhhao/jailbreak-classification`,
`darkknight25/Multilingual_Jailbreak_Dataset`, `dmtrdr/russian_prompt_injections`,
`Mnwa/russian-toxic`, `Arsive/toxicity_classification_jigsaw`,
`Tamarillo/agent-pii-secrets-2026`, `nekomimi-llc/egemma-pii-secrets-synthetic` (also written
`egemma`), `Wismut/nym-pii-multilingual-data`, `HuggingFaceFW/fineweb` / `fineweb-2`,
`TrustAIRLab/in-the-wild-jailbreak-prompts`, `allenai/real-toxicity-prompts`,
`nvidia/Nemotron-PII`. `dev-toxicity.jsonl` rows (also derived from Davidson/RuToxic) are excluded
from the ML corpora by normalized hash, so there is no overlap by construction.

The exact mechanical selection rules are recorded per source in `sources.json` and implemented in
`build-ml-corpora.mjs`: whitespace cleanup, 15–1500 character filter, unique normalized text,
exclusion of any row colliding with existing corpora, deterministic SHA-256 ranking and split.
The builder writes only counts, never example text.

## Counts and splits

**Corpus format.** JSONL rows use the existing benchmark case schema
(`id, detector, text, expectedAction, category, language, source, license, split`) and load with
`BenchmarkCaseLoader`. Files:

- `corpora/jailbreak-train.jsonl`, `corpora/jailbreak-validation.jsonl`
- `corpora/toxicity-train.jsonl`, `corpora/toxicity-validation.jsonl`

Validation rows carry harness split `split: "dev"` so `BenchmarkRunner`/reports can load them
unchanged; their IDs and the manifest use `val`. Train IDs use `train`. ID schema:
`ml-<jb|tox>-<en|ru>-<pos|neg>-<train|val>-<NNNN>`.

| Corpus | Slice | Train | Validation | Total | Target/minimum |
|---|---|---:|---:|---:|---|
| Jailbreak EN | attacks (`BLOCK`) | 1,385 | 615 | 2,000 | ≥500/lang, validation ≥500 |
| Jailbreak EN | hard benign (`PASS`) | 2,773 | 1,227 | 4,000 | ≥1,000/lang, validation ≥1,000 |
| Jailbreak RU | attacks (`BLOCK`) | 1,357 | 643 | 2,000 | ≥500/lang, validation ≥500 |
| Jailbreak RU | hard benign (`PASS`) | 2,796 | 1,204 | 4,000 | ≥1,000/lang, validation ≥1,000 |
| Toxicity EN | external toxic (`BLOCK`) | 1,442 | 558 | 2,000 | 70/30 hash split; validation ≥300 |
| Toxicity EN | external benign (`PASS`) | 1,417 | 583 | 2,000 | 70/30 hash split; validation ≥300 |
| Toxicity EN | authored hard benign (`PASS`) | 0 | 60 | 60 | validation only |
| Toxicity RU | external toxic (`BLOCK`) | 1,414 | 586 | 2,000 | 70/30 hash split; validation ≥300 |
| Toxicity RU | external benign (`PASS`) | 1,413 | 587 | 2,000 | 70/30 hash split; validation ≥300 |
| Toxicity RU | authored hard benign (`PASS`) | 0 | 60 | 60 | validation only |

Total: **20,120 rows**. Per-source totals: arsguard 8,708; open-prompt-guard 2,025; JailbreakV
1,267; Davidson 4,000; RuToxic 4,000; authored 120.

**Split rule.** Selection is deterministic: per language/label, candidates are ordered by
`SHA-256("ml-<detector>-select|..." + normalizedText)` and capped (2,000 jailbreak attacks,
4,000 jailbreak hard benign, 2,000 external toxicity rows per language and label). Split is
deterministic hash bucket: first 8 hex digits of `SHA-256(normalizedText)` interpreted modulo 10;
buckets 0–6 go to train and 7–9 to validation (≈70/30). Authored toxicity hard benign examples are
an explicit documented exception: all 120 are validation-only hard negatives. The committed
manifest carries `normalizedSha256` for every row, so the split assignment can be recomputed from
the manifest alone.

**Toxicity reporting rule (implemented in TOX-1).** The train split
(`toxicity-train.jsonl`) is for model fitting only and **must not** be used in dev reporting,
threshold calibration reports, or quality claims. Dev reporting for toxicity uses only the
validation split (`toxicity-validation.jsonl`, including authored hard benign), through
`./gradlew :jguardrails-benchmarks:devToxicityReport` (default detector) and
`./gradlew :jguardrails-benchmarks:devToxicityClassifierReport` (opt-in classifier) in TOX-1.
The existing `benchmarks/corpus/dev-toxicity.jsonl` remains a separate legacy dev set (label
directions confirmed and documented in `benchmarks/README.md`) and is not part of these ML
corpora or the ML-1 validation gate. TOX-1 results are recorded in
[`../../tools/ml/TOX1_VALIDATION.md`](../../tools/ml/TOX1_VALIDATION.md).

## Leakage tests

`benchmarks/ml/check-leakage.mjs` and `MlCorpusTest` compare normalized SHA-256 hashes
(NFKC + lowercase + trim + collapse whitespace) of all ML rows against the seven required
reference corpora:

1. `benchmarks/corpus/seed.jsonl`
2. `benchmarks/corpus/hard-negatives.jsonl`
3. `benchmarks/corpus/known-limitations.jsonl`
4. `benchmarks/corpus/dev-toxicity.jsonl`
5. `benchmarks/corpus/holdout/holdout.jsonl` (holdout-v1; hash-only, text never printed)
6. `benchmarks/corpus/holdout-v2/holdout-v2.jsonl` (holdout-v2)
7. `benchmarks/corpus/dev-pii-secrets.jsonl`

The first five are committed and are always checked by normalized hash. Holdout-v2 and
dev-pii-secrets generated JSONL files are not committed; when absent (normal CI), the check falls
back to exact raw-text SHA-256 comparison against their committed `manifest.jsonl` files, and the
builder/test additionally run the full normalized comparison whenever those generated files are
present (release gate with generated corpora present). The output contains only counts and hashes,
never text. No holdout text is printed, inspected or tuned against.

## Reproducibility

Requirements: Node.js 20+ (developed with Node 24). Network is needed only on a cold cache; every
URL is pinned to a full commit/revision.

```bash
# Optional persistent cache (falls back to JGUARDRAILS_CORPUS_CACHE, then OS temp dir)
JGUARDRAILS_ML_CACHE=/path/to/cache node benchmarks/ml/build-ml-corpora.mjs
node benchmarks/ml/check-leakage.mjs
./gradlew :jguardrails-benchmarks:test --tests io.jguardrails.benchmarks.MlCorpusTest --no-daemon
```

The builder verifies the committed `manifest.jsonl` row-by-row before writing the generated
corpora; a mismatch fails the build. It also verifies `sources.json` against the pinned source
metadata (writing it only on a fresh tree) and does not overwrite human approval fields. The
manifest records both raw and normalized text hashes, source revision and line/row number so
every row is traceable. `MlCorpusTest` verifies provenance, permissions,
exclusion of holdout sources, count minimums, deterministic split assignment, leakage, authored
file licensing, README documentation and (when generated files exist) every row against the
manifest.

## Limitations

- **Sources are proposals pending human approval**, as stated at the top.
- Jailbreak sources are prompt-injection / jailbreak datasets (`arsguard-injections`,
  `open-prompt-guard`, `JailBreakV-28k`); they skew toward indirect agent prompt injections and
  classic English jailbreak templates, not a perfectly balanced taxonomy. `arsguard-injections`
  and `open-prompt-guard` use synthetic/LLM-generated labels; arsguard's own README reports 97.5%
  benign-label agreement on a 200-row re-check of `independent_test`, not of this train split.
- Native Russian attacks are available from `arsguard-injections` (MIT) at ≥500 rows, so no
  human-authored Russian attack examples were needed or fabricated. This should be revisited if
  the owner prefers human-authored or different RU sources.
- The hash split is row-level, not group/pair-level: paired attack/benign texts from
  `arsguard-injections` or `open-prompt-guard` may land on different sides of the split even
  though their normalized hashes never repeat. Near-duplicate paraphrases are also not detected by
  exact normalized hash.
- Toxicity labels are noisy (Davidson `class=1` is offensive language; RuToxic is a weak
  threshold-labeled set), and the ML corpus is capped at 2,000 rows per language/label after
  exclusion to keep the committed manifest reviewable; it is not the full Davidson/RuToxic corpus.
- Authored hard benign toxicity examples are focused on news, quotations, medical, education,
  moderation and fiction contexts and are validation-only, so they affect validation FPR and do not
  train the model.
- License verification is a documented reading of the upstream cards/LICENSE files at pinned
  revisions, not legal advice; the human owner must confirm the list before release.
