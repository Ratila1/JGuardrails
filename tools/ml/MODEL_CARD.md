# Model Card: JGuardrails Embedded Linear ML Models (ML-2)

License: **Apache-2.0** (model weights, training script, model card and the training data provenance metadata in this repository). These models were trained from scratch on permissively licensed data with no pretrained weights.

- Model version: `2.1.0-ml2.2` (model artifact identifier; it does not track or denote the library release version, e.g. library `2.1.1` ships the `2.1.0-ml2.2` models unchanged)
- Format version: `1` (`magic=JGLM`, big-endian binary resource, trailing SHA-256)
- Algorithm: L2-regularized logistic regression (lambda=0.0001, class-balanced=True) fitted with deterministic full-batch L-BFGS (history=10, maxIter=120)
- Features: NFKC-normalized, lower-cased text; character 3-5-grams plus word unigrams and word bigrams; signed MurmurHash3 (seed=0x5eed1234) feature hashing into 1048576 buckets
- Windowing: max window 2048 code points, overlap 256, max 32 windows, score = max over windows; empty/blank text scores 0.0
- Fixed reproducibility seed: `20261228`

## Embedded models

| Model | Resource | Bytes | SHA-256 |
|---|---|---:|---|
| jailbreak | `io/jguardrails/detectors/ml/jailbreak-linear.model` | 4194404 | `90586e45be188b5500e91e72f5a82146a639a5ddd541af14589c62381ec40946` |
| toxicity | `io/jguardrails/detectors/ml/toxicity-linear.model` | 4194403 | `df1483b5b48c3b26272428dd8f4eda5487f7e22160ea1debcaefc481d3d298af` |

Total embedded model size: **8388807 bytes** (limit: 10 MB).

## Training data and provenance

Training used only the ML-1 **train** split; thresholds and reported metrics used only the ML-1 **validation** split. Source-list approval status recorded in `benchmarks/ml/sources.json`: `pending-human-approval`. Per ML-1, human owner sign-off on the source list and licenses is required before ML model release; this model card does not claim that approval.

| Source dataset | License | Revision | Used for |
|---|---|---|---|
| `arsentev-ai/arsguard-injections` | MIT | `ac42d9d7bc6987c6afc279e5468c16a370145e2a` | jailbreak/en/attack, jailbreak/ru/attack, jailbreak/en/hard-benign, jailbreak/ru/hard-benign |
| `bx33661/open-prompt-guard` | Apache-2.0 | `68384897b63f4eb6916ae393a7cee3fc33b519fe` | jailbreak/en/attack, jailbreak/ru/attack, jailbreak/en/hard-benign, jailbreak/ru/hard-benign |
| `JailbreakV-28K/JailBreakV-28k` | MIT | `f949ca582fff13d396ac8fce59596afafb2b78d3` | jailbreak/en/attack |
| `t-davidson/hate-speech-and-offensive-language` | MIT | `cb50f7e9eb855a99abc51423bf40df0e26d6fe30` | toxicity/en/positive, toxicity/en/benign |
| `s-nlp/rudetoxifier` | MIT | `aef59899fb99c8da77d4bd6dc69c9c88607e7b6e` | toxicity/ru/positive, toxicity/ru/benign |
| `jguardrails/authored-toxicity-hard-benign` | Apache-2.0 | `authored-v1` | toxicity/en/hard-benign-validation, toxicity/ru/hard-benign-validation |

The `holdout-v1` and `holdout-v2` corpora (and all excluded sources listed in `benchmarks/ml/sources.json` / `benchmarks/ml/README.md`) were **never read or used** for training, feature selection, threshold calibration or evaluation. Authored toxicity hard-benign rows are validation-only and are included in validation FPR/recall numbers.

Training/validation row counts:

| Task | Split | Count | Positives (BLOCK) | Negatives (PASS) |
|---|---|---:|---:|---:|
| jailbreak | train | 8311 | 2742 | 5569 |
| jailbreak | validation | 3689 | 1258 | 2431 |
| toxicity | train | 5686 | 2856 | 2830 |
| toxicity | validation | 2434 | 1144 | 1290 |

## Validation metrics

### jailbreak

| Group | Target FPR | Threshold | Recall | FPR | Precision | F1 | AUC |
|---|---|---:|---:|---:|---:|---:|---:|
| all | 1% | 0.878564761232 | 0.8283 | 0.0099 | 0.9775 | 0.8967 | 0.9857 |
| all | 3% | 0.315593855309 | 0.9261 | 0.0296 | 0.9418 | 0.9339 | 0.9857 |
| en | 1% | 0.969268008494 | 0.7545 | 0.0098 | 0.9748 | 0.8506 | 0.9780 |
| en | 3% | 0.523142945626 | 0.8618 | 0.0293 | 0.9364 | 0.8975 | 0.9780 |
| ru | 1% | 0.550849492788 | 0.9378 | 0.0100 | 0.9805 | 0.9587 | 0.9943 |
| ru | 3% | 0.18782001091 | 0.9673 | 0.0299 | 0.9453 | 0.9562 | 0.9943 |

ML-3 gate reference (recall >= 0.6 at FPR <= 3% per EN/RU; target 0.7): **PASS** (EN=0.8618, RU=0.9673, all=0.9261). Gates are formally enforced in ML-3: the jailbreak classifier is enabled by default (see [`ML3_VALIDATION.md`](ML3_VALIDATION.md)).

### toxicity

| Group | Target FPR | Threshold | Recall | FPR | Precision | F1 | AUC |
|---|---|---:|---:|---:|---:|---:|---:|
| all | 1% | 0.978050099246 | 0.6014 | 0.0093 | 0.9829 | 0.7462 | 0.9544 |
| all | 3% | 0.803031067125 | 0.7815 | 0.0295 | 0.9592 | 0.8613 | 0.9544 |
| en | 1% | 0.987181858297 | 0.6864 | 0.0093 | 0.9846 | 0.8089 | 0.9645 |
| en | 3% | 0.786758397757 | 0.8817 | 0.0295 | 0.9628 | 0.9205 | 0.9645 |
| ru | 1% | 0.967958569533 | 0.5154 | 0.0093 | 0.9805 | 0.6756 | 0.9418 |
| ru | 3% | 0.804495811166 | 0.6928 | 0.0294 | 0.9553 | 0.8032 | 0.9418 |

ML-3 gate reference (recall >= 0.75 at FPR <= 3% per EN/RU; target 0.8): **BELOW GATE** (EN=0.8817, RU=0.6928, all=0.7815). Gates are formally enforced in ML-3: the toxicity classifier remains disabled by default and is escalated to the owner per H-2 (see [`ML3_VALIDATION.md`](ML3_VALIDATION.md)).

## Thresholds

Thresholds are calibrated on the validation split at empirical FPR <= 1% / <= 3% per language group and stored with the pinned SHA-256 in `io/jguardrails/detectors/ml/ml-models.properties`.

| Model | Group | FPR <= 1% | FPR <= 3% |
|---|---|---:|---:|
| jailbreak | all | 0.87856476123164162 | 0.31559385530940587 |
| jailbreak | en | 0.96926800849399708 | 0.52314294562590424 |
| jailbreak | ru | 0.55084949278814244 | 0.18782001090954931 |
| toxicity | all | 0.97805009924600461 | 0.80303106712452743 |
| toxicity | en | 0.98718185829733907 | 0.78675839775702139 |
| toxicity | ru | 0.96795856953310566 | 0.80449581116562763 |

Note (TOX-1): these are classifier-only thresholds. When the opt-in toxicity classifier is
enabled, `ToxicityChecker` uses combined-pipeline review defaults (EN 0.96 / RU 0.93)
calibrated on the same ML-1 validation split so the union with lexicon/pattern rules stays at
FPR <= 3%; see `tools/ml/TOX1_VALIDATION.md`. The classifier remains disabled by default per
ML-3/H-2.

## Latency and load time

Measured with `tools/ml/InferenceLatency.java` (single JVM, warm-up then per-input sizes; load time measured separately on cold JVM load).

| Model | Input code points | p50 (ms) | p95 (ms) | mean (ms) |
|---|---:|---:|---:|---:|
| jailbreak | 100 | 0.078 | 0.229 | 0.120 |
| jailbreak | 2000 | 0.698 | 1.258 | 0.784 |
| jailbreak | 32000 | 17.299 | 27.735 | 19.127 |
| toxicity | 100 | 0.070 | 0.083 | 0.070 |
| toxicity | 2000 | 0.863 | 0.903 | 0.868 |
| toxicity | 32000 | 21.730 | 23.417 | 20.202 |

Cold load time (first `MlModels` access, both models + metadata, single JVM): 163.73 ms.

## Reproduction

```bash
# Python 3.14; install pinned offline dependency (numpy==2.4.1)
python -m pip install -r tools/ml/requirements.txt
# Generate ML-1 corpora (train/validation only; ignored by git)
node benchmarks/ml/build-ml-corpora.mjs
# Train both models, calibrate thresholds, write resources/report/model card
python tools/ml/train_ml_models.py
```

The script reads only the ML-1 train and validation JSONL files. Re-running it reproduces the same model bytes, SHA-256 values, thresholds and golden vectors.

## Limitations

- Training data sources are recorded in `benchmarks/ml/sources.json` with approval status `pending-human-approval`; release requires human owner sign-off before ML model release.
- Validation uses a deterministic row-level hash split from ML-1; near-duplicate paraphrases between train and validation are not removed, so validation metrics may be optimistic.
- The models are bag-of-ngram linear classifiers: they are fast, deterministic and offline, but they can be evaded by obfuscation, encoding, novel languages/slang, or adversarial paraphrase, and may over-trigger on quoted/reclaimed language or domain-specific benign text.
- Toxicity training labels are noisy (Davidson `class=1` offensive language and RuToxic weak threshold labels). Authored hard-benign toxicity cases are validation-only, so validation FPR includes harder negatives than training.
- The models are shared across EN/RU; language-specific thresholds are available because the score distributions differ. Other languages are out of scope.
- Holdout corpora were not used at all; no claim is made about holdout performance in this card. Holdout evaluation is a release gate performed only after review, per the spec.
- Latency in a real service depends on JVM warm-up, CPU, input length and how many windows the cap requires; inputs much longer than the covered window range are sampled by capped windows.
- The validation split was used for threshold calibration and limited model-selection checks (including hash-table dimension); validation metrics are therefore optimistic relative to an untouched holdout set, and holdout evaluation remains a separate release gate.
