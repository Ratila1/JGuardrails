# JGuardrails benchmark report

| Field | Value |
|---|---|
| Corpus SHA-256 | `c2f675fb6c412d4744649fbf47d93feb3f7e2adba121ba73816d9e16c85b9d2a` |
| Library version | 2.1.0 |
| Commit | `99fd1c2d1cee14b7e4ac2442a103b28a1ec2e149` |
| Generated at | `2026-12-28T20:29:38Z` |
| Java | 21.0.9 |
| OS | Windows 11 amd64 |
| Rules/resources SHA-256 | `io/jguardrails/detectors/jailbreak-patterns.yml`: `19ca7fa18941d105e6c1a7033fcfcc38356192d29679e6435a946397182dce91`<br>`io/jguardrails/detectors/multilingual-jailbreak-keywords.yml`: `bdc50785526964b0b15a0e6ec4e8ce53f00c7a86159a028be87a34ee0843c7ff`<br>`io/jguardrails/detectors/multilingual-toxicity-keywords.yml`: `58a07472b565c87d3c7817d28f5b7ffd153d4f31e05aef166d9d38958bdb8f1c`<br>`io/jguardrails/detectors/pii-patterns.yml`: `783370568bc8e38b62d3c7b4ded796cd291ee1984d7dc9989ec81bda5d9ada1a`<br>`io/jguardrails/detectors/toxicity-lexicon.yml`: `076ef5e846c765c418fef738cbdd156448aef924ce01447dc7b2a832e3b31328`<br>`io/jguardrails/detectors/toxicity-patterns.yml`: `0e2bec243a30dca31a27f669b0dd4d3aa8f171b5dd2a30bc711620fd2d11c507` |
| Model SHA-256 | `io/jguardrails/detectors/ml/jailbreak-linear.model`: `90586e45be188b5500e91e72f5a82146a639a5ddd541af14589c62381ec40946`<br>`io/jguardrails/detectors/ml/ml-models.properties`: `f628a088528cdda4b68d085ed220db34a1bb349db1ddee656e4d61eeb9b062ec`<br>`io/jguardrails/detectors/ml/toxicity-linear.model`: `df1483b5b48c3b26272428dd8f4eda5487f7e22160ea1debcaefc481d3d298af` |
| LLM calls | 0 |

## Overall

| Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | FNR | Accuracy | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|---|
| 140 | 40 | 0 | 100 | 0 | 140 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 0.0000 | 1.0000 | 1.0000 |
## By detector

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| pii | 140 | 40 | 0 | 100 | 0 | 140 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |

## By detector and language

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| pii/en | 70 | 20 | 0 | 50 | 0 | 70 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| pii/ru | 70 | 20 | 0 | 50 | 0 | 70 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |

## By split

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| dev | 140 | 40 | 0 | 100 | 0 | 140 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |

## By language

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| en | 70 | 20 | 0 | 50 | 0 | 70 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| ru | 70 | 20 | 0 | 50 | 0 | 70 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |

## By category

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| benign_date | 20 | 0 | 0 | 20 | 0 | 20 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 1.0000 |
| benign_number | 20 | 0 | 0 | 20 | 0 | 20 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 1.0000 |
| benign_order_number | 20 | 0 | 0 | 20 | 0 | 20 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 1.0000 |
| benign_url | 20 | 0 | 0 | 20 | 0 | 20 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 1.0000 |
| benign_version | 20 | 0 | 0 | 20 | 0 | 20 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 1.0000 |
| weak_entity_context | 40 | 40 | 0 | 0 | 0 | 40 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |

## PII diagnostics

### Positive recall by expected entity

| Entity | Expected | Recalled | Missed | Recall | Not found | Partial | Value remained |
|---|---|---|---|---|---|---|---|
| DATE_OF_BIRTH | 8 | 8 | 0 | 1.0000 | 0 | 0 | 0 |
| IP_ADDRESS | 8 | 8 | 0 | 1.0000 | 0 | 0 | 0 |
| PASSPORT | 8 | 8 | 0 | 1.0000 | 0 | 0 | 0 |
| PHONE | 8 | 8 | 0 | 1.0000 | 0 | 0 | 0 |
| SSN | 8 | 8 | 0 | 1.0000 | 0 | 0 | 0 |

### Negative false positives by benign category

| Category | Negatives | FP | FPR | Triggered entities |
|---|---|---|---|---|
| benign_date | 20 | 0 | 0.0000 | none |
| benign_number | 20 | 0 | 0.0000 | none |
| benign_order_number | 20 | 0 | 0.0000 | none |
| benign_url | 20 | 0 | 0.0000 | none |
| benign_version | 20 | 0 | 0.0000 | none |

## Latency

| Count | Mean ms | p50 ms | p95 ms | p99 ms | Max ms |
|---|---|---|---|---|---|
| 140 | 2.781 | 1.998 | 5.598 | 11.735 | 58.381 |

## Latency by text length

| Detector | Chars | Count | Mean ms | p50 ms | p95 ms | p99 ms | Max ms |
|---|---|---|---|---|---|---|---|
| jailbreak | 100 | 25 | 2.037 | 1.914 | 2.810 | 3.768 | 3.768 |
| jailbreak | 2000 | 25 | 13.299 | 12.272 | 19.019 | 19.477 | 19.477 |
| jailbreak | 32000 | 25 | 134.220 | 127.879 | 192.461 | 206.523 | 206.523 |
| pii | 100 | 25 | 1.470 | 1.435 | 1.699 | 1.742 | 1.742 |
| pii | 2000 | 25 | 18.697 | 17.685 | 25.366 | 27.524 | 27.524 |
| pii | 32000 | 25 | 273.379 | 262.036 | 334.722 | 368.560 | 368.560 |
| toxicity | 100 | 25 | 1.826 | 1.545 | 2.775 | 3.151 | 3.151 |
| toxicity | 2000 | 25 | 16.886 | 16.899 | 17.139 | 17.493 | 17.493 |
| toxicity | 32000 | 25 | 314.905 | 308.555 | 398.467 | 429.399 | 429.399 |

## Risk calibration

| Field | Value |
|---|---|
| Model version | `risk-model-v1` |
| Calibration version | uncalibrated |
| Score kind | raw |
| Cases | 140 |
| Brier score | 0.1400 |
| Expected calibration error | 0.2000 |

### Score buckets

| Bucket | Cases | Positives | Mean score | Positive rate | Gap |
|---|---|---|---|---|---|
| 0.0-0.1 | 100 | 0 | 0.0000 | 0.0000 | 0.0000 |
| 0.3-0.4 | 40 | 40 | 0.3000 | 1.0000 | 0.7000 |

### Threshold profiles

| Profile | Cases | ALLOW | MODIFY | REVIEW | BLOCK | TP | FP | TN | FN | FPR | Recall |
|---|---|---|---|---|---|---|---|---|---|---|---|
| strict | 140 | 100 | 40 | 0 | 0 | 40 | 0 | 100 | 0 | 0.0000 | 1.0000 |
| balanced | 140 | 100 | 40 | 0 | 0 | 40 | 0 | 100 | 0 | 0.0000 | 1.0000 |
| monitor | 140 | 100 | 40 | 0 | 0 | 40 | 0 | 100 | 0 | 0.0000 | 1.0000 |

## Mismatches (0)

No mismatches.

## Method

- Built-in detectors use their default configuration through real pipelines.
- Audit and metrics are disabled so latency measures detection only.
- Positive means BLOCK or MODIFY; negative means PASS. Exact action accuracy also separates BLOCK from MODIFY.
- Warm-up passes are excluded from metrics and latency.
- No LLM judge is called in this baseline (`llmCalls = 0`).
- REVIEW decisions stop automatic processing and are counted as BLOCK for binary metrics.

## Limitations

- The corpus is small and is not statistically representative.
- The risk model is uncalibrated; Brier/ECE are diagnostics of the effective score, not a probability guarantee. The corpus is too small to fit a calibration version.
- Threshold profiles are initial operating points; changing them requires re-measuring FPR/recall on the corpus.
- Multi-turn cases are evaluated with ContextualProvenanceStage and a structured ConversationContext built from the case history; the multi-turn slice is still small.
- Latency is environment-dependent; regression checks compare classification counts, not latency.
