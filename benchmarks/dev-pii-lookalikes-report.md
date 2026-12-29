# JGuardrails benchmark report

| Field | Value |
|---|---|
| Corpus SHA-256 | `2297230c9013532e31b7373b5b05ced231602c910546192ee647120f7455851a` |
| Library version | 2.1.2 |
| Commit | `b2917564f0303742498a925b42047e6d2cadc482` |
| Generated at | `2026-12-29T20:54:45Z` |
| Java | 21.0.9 |
| OS | Windows 11 amd64 |
| Rules/resources SHA-256 | `io/jguardrails/detectors/jailbreak-patterns.yml`: `81b6bf0880616d2c6ef00f763765d375bc1c7cefe13c4179dde3a2b8121c78d1`<br>`io/jguardrails/detectors/multilingual-jailbreak-keywords.yml`: `bdc50785526964b0b15a0e6ec4e8ce53f00c7a86159a028be87a34ee0843c7ff`<br>`io/jguardrails/detectors/multilingual-toxicity-keywords.yml`: `58a07472b565c87d3c7817d28f5b7ffd153d4f31e05aef166d9d38958bdb8f1c`<br>`io/jguardrails/detectors/pii-patterns.yml`: `6a37d9bfad08d0c6f2eb2972374c757da41e59f83b0ab5c0db11b614843813be`<br>`io/jguardrails/detectors/toxicity-lexicon.yml`: `b18662c0fb32c85a78d1317b1d6949471c380784f3dbc4cce18c2b7670e6f73b`<br>`io/jguardrails/detectors/toxicity-patterns.yml`: `8453de1a3f169d97dc85eecd65f10eed89229ea70db1a5f26ea44366e98e6318` |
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
| 180 | 3.135 | 2.043 | 6.736 | 25.518 | 61.872 |

## Latency by text length

| Detector | Chars | Count | Mean ms | p50 ms | p95 ms | p99 ms | Max ms |
|---|---|---|---|---|---|---|---|
| jailbreak | 100 | 25 | 2.708 | 2.099 | 4.547 | 9.806 | 9.806 |
| jailbreak | 2000 | 25 | 12.677 | 12.563 | 14.860 | 15.652 | 15.652 |
| jailbreak | 32000 | 25 | 99.788 | 98.691 | 139.515 | 152.705 | 152.705 |
| pii | 100 | 25 | 0.817 | 0.805 | 0.947 | 0.955 | 0.955 |
| pii | 2000 | 25 | 10.131 | 9.869 | 12.311 | 12.339 | 12.339 |
| pii | 32000 | 25 | 149.747 | 144.455 | 175.696 | 175.710 | 175.710 |
| toxicity | 100 | 25 | 2.013 | 1.899 | 2.715 | 2.809 | 2.809 |
| toxicity | 2000 | 25 | 10.094 | 9.239 | 12.159 | 12.295 | 12.295 |
| toxicity | 32000 | 25 | 142.132 | 133.682 | 168.399 | 169.880 | 169.880 |

## Risk calibration

| Field | Value |
|---|---|
| Model version | `risk-model-v2` |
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
