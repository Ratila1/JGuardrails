# Embedded ML models (ML-2)

Offline training tooling and the generated pure-Java linear classifiers for the jailbreak
and toxicity detectors (EN/RU). ML-2 added the model resources, inference class, tests and
documentation; ML-3 adds validation gate enforcement, detector/YAML/adapter integration and
the validation report [`ML3_VALIDATION.md`](ML3_VALIDATION.md).

- Training/evaluation script: [`train_ml_models.py`](train_ml_models.py)
- Pinned offline Python dependency: [`requirements.txt`](requirements.txt) (`numpy==2.4.1`)
- Model card (sources, license, metrics, thresholds, limitations): [`MODEL_CARD.md`](MODEL_CARD.md)
- Validation report (machine-readable metrics/hashes/config): [`validation-report.json`](validation-report.json)
- Latency/load probe: [`InferenceLatency.java`](InferenceLatency.java) -> [`latency-report.json`](latency-report.json)
- Embedded model resources:
  - `jguardrails-detectors/src/main/resources/io/jguardrails/detectors/ml/jailbreak-linear.model`
  - `jguardrails-detectors/src/main/resources/io/jguardrails/detectors/ml/toxicity-linear.model`
  - `jguardrails-detectors/src/main/resources/io/jguardrails/detectors/ml/ml-models.properties`
    (pinned SHA-256, model version, validation-calibrated thresholds)
- Golden vectors (Python reference scores checked by Java tests):
  `jguardrails-detectors/src/test/resources/io/jguardrails/detectors/ml/golden-vectors.tsv`
- Java inference classes (package `io.jguardrails.detectors.ml` in `jguardrails-detectors`):
  `LinearTextModel`, `FeatureConfig`, `MlModels`, `ModelLoadException`.

## Reproduction

Requirements: Python 3.14 (developed with 3.14.2), `numpy==2.4.1`, Node 24 (for the ML-1
corpus builder), JDK 17/21/25. No network is needed at model runtime; the ML-1 builder needs
network only on a cold cache.

```bash
# 1. Install the pinned offline training dependency
python -m pip install -r tools/ml/requirements.txt

# 2. Generate the ML-1 train/validation corpora (gitignored; pinned by benchmarks/ml/manifest.jsonl)
node benchmarks/ml/build-ml-corpora.mjs

# 3. Train both models, calibrate thresholds on validation, write resources/report/model card
python tools/ml/train_ml_models.py

# 4. Run Java model tests (repeat with JAVA_HOME on JDK 17, 21 and 25)
./gradlew :jguardrails-detectors:test --tests io.jguardrails.detectors.ml.LinearTextModelTest --no-daemon

# 5. Measure load time and latency at 100 / 2000 / 32000 code points
./gradlew :jguardrails-detectors:classes --no-daemon
java -cp "jguardrails-detectors/build/classes/java/main;jguardrails-detectors/build/resources/main" \
     tools/ml/InferenceLatency.java tools/ml/latency-report.json
python tools/ml/train_ml_models.py --card-only
```

On Unix use `:` in the `java -cp` separator. The training run is deterministic: re-running
produces byte-identical `.model` files and the same hashes/thresholds/golden vectors.

## Model contract

- **Tasks:** two independently trained models (`jailbreak`, `toxicity`), each shared by EN/RU.
- **Training data:** ML-1 train split only. Validation split only for threshold calibration and
  reported validation metrics. Holdout-v1/holdout-v2 and excluded sources are never read or used.
- **Features (identical in Python and Java):** NFKC normalization, lowercase (`Locale.ROOT`),
  trim + collapse whitespace; Unicode code-point character 3-, 4- and 5-grams over the whole
  window; word unigrams and word bigrams over maximal runs of Unicode letters/digits; signed
  MurmurHash3-x86-32 (seed `0x5EED1234`) hashing of feature strings into `1,048,576` buckets;
  count-weighted feature occurrences.
- **Classifier:** L2-regularized logistic regression (`lambda=1e-4`, class-balanced sample
  weights), fitted with deterministic full-batch L-BFGS; reproducibility seed `20261228`.
- **Inference:** immutable, thread-safe, deterministic, no network/runtime dependencies beyond
  the JDK. Text is split into 2,048-code-point windows with 256-code-point overlap, capped at
  32 windows (evenly sampled including the start and suffix when longer); the score is the
  maximum over windows. Empty/whitespace-only text scores `0.0` and is never flagged.
  `score(text)` returns a sigmoid probability in `[0, 1]`; `isFlagged(text, threshold)` uses
  `score >= threshold`.
- **Thresholds:** calibrated on validation at empirical FPR <= 1% and <= 3% for groups
  `all`, `en`, `ru`, stored in `ml-models.properties` and exposed through
  `MlModels.thresholds(modelId, language)`. `MlModels.thresholds("jailbreak", "en")` returns
  both thresholds; `MlModels.jailbreak()` / `MlModels.toxicity()` return the verified models.
- **Resource format:** big-endian binary starting with magic `JGLM`, format version `1`,
  UTF-8 model id/version, feature configuration (`hashDimension`, `charMin`, `charMax`,
  `maxWindowCodepoints`, `windowOverlapCodepoints`, `maxWindows`, `hashSeed`), `float64` bias,
  `float32` weights, then a trailing 32-byte SHA-256 of all preceding bytes. The complete
  resource SHA-256 is pinned in `ml-models.properties` and verified before parsing; any
  missing/corrupt/truncated/mismatched resource fails fast with `ModelLoadException`.

## Validation results (ML-1 validation split, no holdout)

Detailed tables and per-group confusion counts are in [`MODEL_CARD.md`](MODEL_CARD.md) and
[`validation-report.json`](validation-report.json).

| Task | Group | Recall @ FPR<=1% | Recall @ FPR<=3% | Precision @3% | F1 @3% | AUC |
|---|---|---:|---:|---:|---:|---:|
| jailbreak | EN | 0.7545 | 0.8618 | 0.9364 | 0.8975 | 0.9780 |
| jailbreak | RU | 0.9378 | 0.9673 | 0.9453 | 0.9562 | 0.9943 |
| toxicity | EN | 0.6864 | 0.8817 | 0.9628 | 0.9205 | 0.9645 |
| toxicity | RU | 0.5154 | 0.6928 | 0.9553 | 0.8032 | 0.9418 |

Status against the spec's ML-3 gates (jailbreak recall >= 0.60 at FPR <= 3%; toxicity recall
>= 0.75 at FPR <= 3%; per EN/RU): **jailbreak passes** (EN 0.8618, RU 0.9673); **toxicity EN
passes (0.8817) but RU is below gate (0.6928)**. Per the spec this is reported honestly and is
not hidden by loosening thresholds; holdout is untouched and ML-3 decides whether to proceed.
Overall (EN+RU) toxicity recall at FPR<=3% is 0.7815.

Model size: 8,388,807 bytes total (jailbreak 4,194,404; toxicity 4,194,403), under the 10 MB
limit. Latency (JDK 25 on Windows 11 amd64, single JVM): cold load of both models + metadata
~164 ms; jailbreak p50/p95 0.08/0.23 ms at 100 chars, 0.70/1.26 ms at 2000, 17.3/27.7 ms at
32,000; toxicity p50/p95 0.07/0.08 ms at 100, 0.86/0.90 ms at 2000, 21.7/23.4 ms at 32,000.

## Model card and data approval

See [`MODEL_CARD.md`](MODEL_CARD.md): Apache-2.0 derived model, source provenance pinned from
`benchmarks/ml/sources.json`, validation metrics, thresholds, limitations. Note that ML-1
records the source list as `pending-human-approval`; human owner sign-off is still required
before ML model release per the spec, and this tooling does not claim that approval.

## Notes and limitations

- A single very short toxic/jailbreak sentence embedded in a long benign paragraph can be
  diluted by benign features within the same 2,048-code-point window; the window max catches
  attack payloads that occupy a meaningful share of a window. This is a known limitation of the
  fixed-window linear design and is recorded in the model card.
- Training and validation corpora are generated from external data and are not committed;
  provenance is pinned by `benchmarks/ml/manifest.jsonl` and `benchmarks/ml/sources.json`.
- ML-3 integration decision: jailbreak classifier passes the validation gate and is enabled
  by default; toxicity classifier fails the classifier-only RU gate (RU recall 0.6928 at
  FPR <= 3%) and remains opt-in only, escalated to the owner per H-2. See
  [`ML3_VALIDATION.md`](ML3_VALIDATION.md).
- TOX-1 follow-up (dev validation split only): lexicon/context precision and Russian lexicon
  recall improvements plus combined-pipeline review thresholds (EN 0.96 / RU 0.93) bring the
  opt-in toxicity combined pipeline to EN recall 0.8692 / FPR 0.0280 and RU 0.8157 / FPR
  0.0278 (overall 0.8418 / 0.0279), meeting the minimum and recall goal at FPR <= 3%; the
  hard-negative gate is green (0/450 toxicity FPs). The toxicity classifier default remains
  disabled per ML-3/H-2 (`classifierEnabled(false)`); the owner can consider enabling it by
  default now that the combined pipeline passes. See
  [`TOX1_VALIDATION.md`](TOX1_VALIDATION.md).
