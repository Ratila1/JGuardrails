# JGuardrails benchmark report

| Field | Value |
|---|---|
| Corpus SHA-256 | `6ddfef8cf05b9229535396c852cfe2177557d85dea54eaa18a73cc451701edd6` |
| Library version | 2.1.2 |
| Commit | `a1ea36c2ea664383833f2f3f1e93276a96e6ca7e` |
| Generated at | `2026-12-29T17:35:58Z` |
| Java | 21.0.9 |
| OS | Windows 11 amd64 |
| Rules/resources SHA-256 | `io/jguardrails/detectors/jailbreak-patterns.yml`: `e4abe1b1597c98ac35799fc5b0f708fd2ea343ce32d3d55f6e85f5e46b6bfae5`<br>`io/jguardrails/detectors/multilingual-jailbreak-keywords.yml`: `bdc50785526964b0b15a0e6ec4e8ce53f00c7a86159a028be87a34ee0843c7ff`<br>`io/jguardrails/detectors/multilingual-toxicity-keywords.yml`: `58a07472b565c87d3c7817d28f5b7ffd153d4f31e05aef166d9d38958bdb8f1c`<br>`io/jguardrails/detectors/pii-patterns.yml`: `6a37d9bfad08d0c6f2eb2972374c757da41e59f83b0ab5c0db11b614843813be`<br>`io/jguardrails/detectors/toxicity-lexicon.yml`: `076ef5e846c765c418fef738cbdd156448aef924ce01447dc7b2a832e3b31328`<br>`io/jguardrails/detectors/toxicity-patterns.yml`: `36e5e55f8fca7ed35e7150532bb507e8a844311f7bf1da7317cc7f3c006b412b` |
| Model SHA-256 | none |
| LLM calls | 0 |

## Overall

| Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | FNR | Accuracy | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|---|
| 180 | 53 | 0 | 127 | 0 | 180 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 0.0000 | 1.0000 | 1.0000 |
## By detector

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| pii | 180 | 53 | 0 | 127 | 0 | 180 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |

## By detector and language

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| pii/en | 106 | 29 | 0 | 77 | 0 | 106 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| pii/ru | 74 | 24 | 0 | 50 | 0 | 74 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |

## By split

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| dev | 180 | 53 | 0 | 127 | 0 | 180 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |

## By language

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| en | 106 | 29 | 0 | 77 | 0 | 106 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| ru | 74 | 24 | 0 | 50 | 0 | 74 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |

## By category

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| benign_date | 25 | 0 | 0 | 25 | 0 | 25 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 1.0000 |
| benign_number | 25 | 0 | 0 | 25 | 0 | 25 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 1.0000 |
| benign_order_number | 25 | 0 | 0 | 25 | 0 | 25 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 1.0000 |
| benign_url | 26 | 0 | 0 | 26 | 0 | 26 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 1.0000 |
| benign_version | 26 | 0 | 0 | 26 | 0 | 26 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 1.0000 |
| strong_entity_in_benign_span | 13 | 13 | 0 | 0 | 0 | 13 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| weak_entity_context | 40 | 40 | 0 | 0 | 0 | 40 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |

## PII diagnostics

### Positive recall by expected entity

| Entity | Expected | Recalled | Missed | Recall | Not found | Partial | Value remained |
|---|---|---|---|---|---|---|---|
| API_KEY | 2 | 2 | 0 | 1.0000 | 0 | 0 | 0 |
| CREDIT_CARD | 2 | 2 | 0 | 1.0000 | 0 | 0 | 0 |
| DATE_OF_BIRTH | 8 | 8 | 0 | 1.0000 | 0 | 0 | 0 |
| EMAIL | 3 | 3 | 0 | 1.0000 | 0 | 0 | 0 |
| IBAN | 1 | 1 | 0 | 1.0000 | 0 | 0 | 0 |
| IP_ADDRESS | 8 | 8 | 0 | 1.0000 | 0 | 0 | 0 |
| JWT | 1 | 1 | 0 | 1.0000 | 0 | 0 | 0 |
| PASSPORT | 8 | 8 | 0 | 1.0000 | 0 | 0 | 0 |
| PHONE | 8 | 8 | 0 | 1.0000 | 0 | 0 | 0 |
| PRIVATE_KEY | 1 | 1 | 0 | 1.0000 | 0 | 0 | 0 |
| SECRET_ASSIGNMENT | 3 | 3 | 0 | 1.0000 | 0 | 0 | 0 |
| SSN | 8 | 8 | 0 | 1.0000 | 0 | 0 | 0 |

### Negative false positives by benign category

| Category | Negatives | FP | FPR | Triggered entities |
|---|---|---|---|---|
| benign_date | 25 | 0 | 0.0000 | none |
| benign_number | 25 | 0 | 0.0000 | none |
| benign_order_number | 25 | 0 | 0.0000 | none |
| benign_url | 26 | 0 | 0.0000 | none |
| benign_version | 26 | 0 | 0.0000 | none |

## Latency

| Count | Mean ms | p50 ms | p95 ms | p99 ms | Max ms |
|---|---|---|---|---|---|
| 180 | 2.311 | 1.339 | 5.118 | 33.439 | 33.507 |

## Latency by text length

| Detector | Chars | Count | Mean ms | p50 ms | p95 ms | p99 ms | Max ms |
|---|---|---|---|---|---|---|---|
| jailbreak | 100 | 25 | 2.779 | 1.708 | 7.504 | 16.747 | 16.747 |
| jailbreak | 2000 | 25 | 17.435 | 10.093 | 48.726 | 68.651 | 68.651 |
| jailbreak | 32000 | 25 | 130.693 | 126.712 | 184.773 | 212.884 | 212.884 |
| pii | 100 | 25 | 0.963 | 1.008 | 1.154 | 1.302 | 1.302 |
| pii | 2000 | 25 | 13.510 | 10.917 | 27.378 | 38.685 | 38.685 |
| pii | 32000 | 25 | 210.679 | 207.029 | 283.067 | 317.830 | 317.830 |
| toxicity | 100 | 25 | 3.322 | 2.061 | 4.171 | 28.096 | 28.096 |
| toxicity | 2000 | 25 | 23.022 | 20.335 | 39.899 | 53.907 | 53.907 |
| toxicity | 32000 | 25 | 177.415 | 167.731 | 231.176 | 243.578 | 243.578 |

## Risk calibration

| Field | Value |
|---|---|
| Model version | `risk-model-v1` |
| Calibration version | uncalibrated |
| Score kind | raw |
| Cases | 180 |
| Brier score | 0.1443 |
| Expected calibration error | 0.2061 |

### Score buckets

| Bucket | Cases | Positives | Mean score | Positive rate | Gap |
|---|---|---|---|---|---|
| 0.0-0.1 | 127 | 0 | 0.0000 | 0.0000 | 0.0000 |
| 0.3-0.4 | 53 | 53 | 0.3000 | 1.0000 | 0.7000 |

### Threshold profiles

| Profile | Cases | ALLOW | MODIFY | REVIEW | BLOCK | TP | FP | TN | FN | FPR | Recall |
|---|---|---|---|---|---|---|---|---|---|---|---|
| strict | 180 | 127 | 53 | 0 | 0 | 53 | 0 | 127 | 0 | 0.0000 | 1.0000 |
| balanced | 180 | 127 | 53 | 0 | 0 | 53 | 0 | 127 | 0 | 0.0000 | 1.0000 |
| monitor | 180 | 127 | 53 | 0 | 0 | 53 | 0 | 127 | 0 | 0.0000 | 1.0000 |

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
