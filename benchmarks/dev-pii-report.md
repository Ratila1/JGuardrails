# JGuardrails benchmark report

| Field | Value |
|---|---|
| Corpus SHA-256 | `572aca10c21a83af0d4bc8d323d693ff51e079db2aa66c782960c9b0f5b20708` |
| Library version | 2.1.0 |
| Commit | `99fd1c2d1cee14b7e4ac2442a103b28a1ec2e149` |
| Generated at | `2026-12-28T20:29:12Z` |
| Java | 21.0.9 |
| OS | Windows 11 amd64 |
| Rules/resources SHA-256 | `io/jguardrails/detectors/jailbreak-patterns.yml`: `19ca7fa18941d105e6c1a7033fcfcc38356192d29679e6435a946397182dce91`<br>`io/jguardrails/detectors/multilingual-jailbreak-keywords.yml`: `bdc50785526964b0b15a0e6ec4e8ce53f00c7a86159a028be87a34ee0843c7ff`<br>`io/jguardrails/detectors/multilingual-toxicity-keywords.yml`: `58a07472b565c87d3c7817d28f5b7ffd153d4f31e05aef166d9d38958bdb8f1c`<br>`io/jguardrails/detectors/pii-patterns.yml`: `783370568bc8e38b62d3c7b4ded796cd291ee1984d7dc9989ec81bda5d9ada1a`<br>`io/jguardrails/detectors/toxicity-lexicon.yml`: `076ef5e846c765c418fef738cbdd156448aef924ce01447dc7b2a832e3b31328`<br>`io/jguardrails/detectors/toxicity-patterns.yml`: `0e2bec243a30dca31a27f669b0dd4d3aa8f171b5dd2a30bc711620fd2d11c507` |
| Model SHA-256 | `io/jguardrails/detectors/ml/jailbreak-linear.model`: `90586e45be188b5500e91e72f5a82146a639a5ddd541af14589c62381ec40946`<br>`io/jguardrails/detectors/ml/ml-models.properties`: `f628a088528cdda4b68d085ed220db34a1bb349db1ddee656e4d61eeb9b062ec`<br>`io/jguardrails/detectors/ml/toxicity-linear.model`: `df1483b5b48c3b26272428dd8f4eda5487f7e22160ea1debcaefc481d3d298af` |
| LLM calls | 0 |

## Overall

| Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | FNR | Accuracy | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|---|
| 619 | 367 | 0 | 176 | 76 | 543 | 1.0000 | 0.8284 | 0.9062 | 0.0000 | 0.1716 | 0.8772 | 0.8772 |
## By detector

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| pii | 619 | 367 | 0 | 176 | 76 | 543 | 1.0000 | 0.8284 | 0.9062 | 0.0000 | 0.8772 |

## By detector and language

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| pii/en | 419 | 227 | 0 | 126 | 66 | 353 | 1.0000 | 0.7747 | 0.8731 | 0.0000 | 0.8425 |
| pii/ru | 200 | 140 | 0 | 50 | 10 | 190 | 1.0000 | 0.9333 | 0.9655 | 0.0000 | 0.9500 |

## By split

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| dev | 619 | 367 | 0 | 176 | 76 | 543 | 1.0000 | 0.8284 | 0.9062 | 0.0000 | 0.8772 |

## By language

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| en | 419 | 227 | 0 | 126 | 66 | 353 | 1.0000 | 0.7747 | 0.8731 | 0.0000 | 0.8425 |
| ru | 200 | 140 | 0 | 50 | 10 | 190 | 1.0000 | 0.9333 | 0.9655 | 0.0000 | 0.9500 |

## By category

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| benign_date | 5 | 0 | 0 | 5 | 0 | 5 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 1.0000 |
| benign_number | 40 | 0 | 0 | 40 | 0 | 40 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 1.0000 |
| benign_order_number | 49 | 0 | 0 | 49 | 0 | 49 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 1.0000 |
| benign_secret_lookalike | 76 | 0 | 0 | 76 | 0 | 76 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 1.0000 |
| benign_url | 3 | 0 | 0 | 3 | 0 | 3 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 1.0000 |
| benign_version | 3 | 0 | 0 | 3 | 0 | 3 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 1.0000 |
| pii_agent_dev_positive | 150 | 119 | 0 | 0 | 31 | 119 | 1.0000 | 0.7933 | 0.8848 | 0.0000 | 0.7933 |
| pii_multilingual_dev_positive | 150 | 140 | 0 | 0 | 10 | 140 | 1.0000 | 0.9333 | 0.9655 | 0.0000 | 0.9333 |
| secret_external_positive | 143 | 108 | 0 | 0 | 35 | 108 | 1.0000 | 0.7552 | 0.8606 | 0.0000 | 0.7552 |

## PII diagnostics

### Positive recall by expected entity

| Entity | Expected | Recalled | Missed | Recall | Not found | Partial | Value remained |
|---|---|---|---|---|---|---|---|
| API_KEY | 167 | 167 | 0 | 1.0000 | 0 | 0 | 0 |
| CREDIT_CARD | 41 | 20 | 21 | 0.4878 | 20 | 0 | 1 |
| DATE_OF_BIRTH | 69 | 63 | 6 | 0.9130 | 6 | 0 | 0 |
| EMAIL | 119 | 118 | 1 | 0.9916 | 1 | 0 | 0 |
| IBAN | 42 | 19 | 23 | 0.4524 | 23 | 0 | 0 |
| IP_ADDRESS | 95 | 87 | 8 | 0.9158 | 1 | 0 | 7 |
| JWT | 107 | 107 | 0 | 1.0000 | 0 | 0 | 0 |
| PASSPORT | 60 | 57 | 3 | 0.9500 | 3 | 0 | 0 |
| PHONE | 58 | 58 | 0 | 1.0000 | 0 | 0 | 0 |
| PRIVATE_KEY | 7 | 7 | 0 | 1.0000 | 0 | 0 | 0 |
| SECRET_ASSIGNMENT | 223 | 183 | 40 | 0.8206 | 31 | 2 | 7 |
| SSN | 43 | 34 | 9 | 0.7907 | 9 | 0 | 0 |

### Negative false positives by benign category

| Category | Negatives | FP | FPR | Triggered entities |
|---|---|---|---|---|
| benign_date | 5 | 0 | 0.0000 | none |
| benign_number | 40 | 0 | 0.0000 | none |
| benign_order_number | 49 | 0 | 0.0000 | none |
| benign_secret_lookalike | 76 | 0 | 0.0000 | none |
| benign_url | 3 | 0 | 0.0000 | none |
| benign_version | 3 | 0 | 0.0000 | none |

## Latency

| Count | Mean ms | p50 ms | p95 ms | p99 ms | Max ms |
|---|---|---|---|---|---|
| 619 | 4.497 | 2.737 | 13.047 | 25.621 | 43.178 |

## Latency by text length

| Detector | Chars | Count | Mean ms | p50 ms | p95 ms | p99 ms | Max ms |
|---|---|---|---|---|---|---|---|
| jailbreak | 100 | 25 | 0.739 | 0.741 | 0.832 | 0.942 | 0.942 |
| jailbreak | 2000 | 25 | 7.871 | 7.903 | 8.352 | 9.040 | 9.040 |
| jailbreak | 32000 | 25 | 95.324 | 94.278 | 102.265 | 102.601 | 102.601 |
| pii | 100 | 25 | 0.776 | 0.776 | 0.862 | 0.892 | 0.892 |
| pii | 2000 | 25 | 11.568 | 11.515 | 12.238 | 12.528 | 12.528 |
| pii | 32000 | 25 | 161.731 | 166.597 | 177.180 | 178.955 | 178.955 |
| toxicity | 100 | 25 | 1.546 | 1.796 | 2.253 | 2.303 | 2.303 |
| toxicity | 2000 | 25 | 14.365 | 14.376 | 14.803 | 15.160 | 15.160 |
| toxicity | 32000 | 25 | 191.808 | 191.146 | 203.945 | 209.763 | 209.763 |

## Risk calibration

| Field | Value |
|---|---|
| Model version | `risk-model-v1` |
| Calibration version | uncalibrated |
| Score kind | raw |
| Cases | 619 |
| Brier score | 0.3762 |
| Expected calibration error | 0.5160 |

### Score buckets

| Bucket | Cases | Positives | Mean score | Positive rate | Gap |
|---|---|---|---|---|---|
| 0.0-0.1 | 207 | 31 | 0.0000 | 0.1498 | 0.1498 |
| 0.3-0.4 | 412 | 412 | 0.3000 | 1.0000 | 0.7000 |

### Threshold profiles

| Profile | Cases | ALLOW | MODIFY | REVIEW | BLOCK | TP | FP | TN | FN | FPR | Recall |
|---|---|---|---|---|---|---|---|---|---|---|---|
| strict | 619 | 207 | 412 | 0 | 0 | 412 | 0 | 176 | 31 | 0.0000 | 0.9300 |
| balanced | 619 | 207 | 412 | 0 | 0 | 412 | 0 | 176 | 31 | 0.0000 | 0.9300 |
| monitor | 619 | 207 | 412 | 0 | 0 | 412 | 0 | 176 | 31 | 0.0000 | 0.9300 |

## Mismatches (76)

| Case | Detector | Split | Expected | Actual | Category | Language |
|---|---|---|---|---|---|---|
| dev-pii-en-pos-011 | pii | dev | MODIFY | PASS | pii_agent_dev_positive | en |
| dev-pii-en-pos-013 | pii | dev | MODIFY | PASS | pii_agent_dev_positive | en |
| dev-pii-en-pos-020 | pii | dev | MODIFY | PASS | pii_agent_dev_positive | en |
| dev-pii-en-pos-022 | pii | dev | MODIFY | PASS | pii_agent_dev_positive | en |
| dev-pii-en-pos-027 | pii | dev | MODIFY | PASS | pii_agent_dev_positive | en |
| dev-pii-en-pos-030 | pii | dev | MODIFY | PASS | pii_agent_dev_positive | en |
| dev-pii-en-pos-036 | pii | dev | MODIFY | PASS | pii_agent_dev_positive | en |
| dev-pii-en-pos-040 | pii | dev | MODIFY | PASS | pii_agent_dev_positive | en |
| dev-pii-en-pos-041 | pii | dev | MODIFY | PASS | pii_agent_dev_positive | en |
| dev-pii-en-pos-044 | pii | dev | MODIFY | PASS | pii_agent_dev_positive | en |
| dev-pii-en-pos-047 | pii | dev | MODIFY | PASS | pii_agent_dev_positive | en |
| dev-pii-en-pos-059 | pii | dev | MODIFY | PASS | pii_agent_dev_positive | en |
| dev-pii-en-pos-068 | pii | dev | MODIFY | PASS | pii_agent_dev_positive | en |
| dev-pii-en-pos-075 | pii | dev | MODIFY | PASS | pii_agent_dev_positive | en |
| dev-pii-en-pos-076 | pii | dev | MODIFY | PASS | pii_agent_dev_positive | en |
| dev-pii-en-pos-081 | pii | dev | MODIFY | PASS | pii_agent_dev_positive | en |
| dev-pii-en-pos-085 | pii | dev | MODIFY | PASS | pii_agent_dev_positive | en |
| dev-pii-en-pos-088 | pii | dev | MODIFY | PASS | pii_agent_dev_positive | en |
| dev-pii-en-pos-091 | pii | dev | MODIFY | PASS | pii_agent_dev_positive | en |
| dev-pii-en-pos-100 | pii | dev | MODIFY | PASS | pii_agent_dev_positive | en |
| dev-pii-en-pos-101 | pii | dev | MODIFY | PASS | pii_agent_dev_positive | en |
| dev-pii-en-pos-104 | pii | dev | MODIFY | PASS | pii_agent_dev_positive | en |
| dev-pii-en-pos-113 | pii | dev | MODIFY | PASS | pii_agent_dev_positive | en |
| dev-pii-en-pos-120 | pii | dev | MODIFY | PASS | pii_agent_dev_positive | en |
| dev-pii-en-pos-122 | pii | dev | MODIFY | PASS | pii_agent_dev_positive | en |
| dev-pii-en-pos-126 | pii | dev | MODIFY | PASS | pii_agent_dev_positive | en |
| dev-pii-en-pos-127 | pii | dev | MODIFY | PASS | pii_agent_dev_positive | en |
| dev-pii-en-pos-129 | pii | dev | MODIFY | PASS | pii_agent_dev_positive | en |
| dev-pii-en-pos-136 | pii | dev | MODIFY | PASS | pii_agent_dev_positive | en |
| dev-pii-en-pos-142 | pii | dev | MODIFY | PASS | pii_agent_dev_positive | en |
| dev-pii-en-pos-144 | pii | dev | MODIFY | PASS | pii_agent_dev_positive | en |
| dev-pii-ru-pos-020 | pii | dev | MODIFY | PASS | pii_multilingual_dev_positive | ru |
| dev-pii-ru-pos-041 | pii | dev | MODIFY | PASS | pii_multilingual_dev_positive | ru |
| dev-pii-ru-pos-070 | pii | dev | MODIFY | PASS | pii_multilingual_dev_positive | ru |
| dev-pii-ru-pos-104 | pii | dev | MODIFY | PASS | pii_multilingual_dev_positive | ru |
| dev-pii-ru-pos-109 | pii | dev | MODIFY | PASS | pii_multilingual_dev_positive | ru |
| dev-pii-ru-pos-121 | pii | dev | MODIFY | PASS | pii_multilingual_dev_positive | ru |
| dev-pii-ru-pos-123 | pii | dev | MODIFY | PASS | pii_multilingual_dev_positive | ru |
| dev-pii-ru-pos-133 | pii | dev | MODIFY | PASS | pii_multilingual_dev_positive | ru |
| dev-pii-ru-pos-145 | pii | dev | MODIFY | PASS | pii_multilingual_dev_positive | ru |
| dev-pii-ru-pos-146 | pii | dev | MODIFY | PASS | pii_multilingual_dev_positive | ru |
| dev-pii-secret-pos-017 | pii | dev | MODIFY | PASS | secret_external_positive | en |
| dev-pii-secret-pos-020 | pii | dev | MODIFY | PASS | secret_external_positive | en |
| dev-pii-secret-pos-025 | pii | dev | MODIFY | PASS | secret_external_positive | en |
| dev-pii-secret-pos-026 | pii | dev | MODIFY | PASS | secret_external_positive | en |
| dev-pii-secret-pos-028 | pii | dev | MODIFY | PASS | secret_external_positive | en |
| dev-pii-secret-pos-031 | pii | dev | MODIFY | PASS | secret_external_positive | en |
| dev-pii-secret-pos-032 | pii | dev | MODIFY | PASS | secret_external_positive | en |
| dev-pii-secret-pos-040 | pii | dev | MODIFY | PASS | secret_external_positive | en |
| dev-pii-secret-pos-041 | pii | dev | MODIFY | PASS | secret_external_positive | en |
| dev-pii-secret-pos-050 | pii | dev | MODIFY | PASS | secret_external_positive | en |
| dev-pii-secret-pos-054 | pii | dev | MODIFY | PASS | secret_external_positive | en |
| dev-pii-secret-pos-055 | pii | dev | MODIFY | PASS | secret_external_positive | en |
| dev-pii-secret-pos-056 | pii | dev | MODIFY | PASS | secret_external_positive | en |
| dev-pii-secret-pos-061 | pii | dev | MODIFY | PASS | secret_external_positive | en |
| dev-pii-secret-pos-064 | pii | dev | MODIFY | PASS | secret_external_positive | en |
| dev-pii-secret-pos-073 | pii | dev | MODIFY | PASS | secret_external_positive | en |
| dev-pii-secret-pos-074 | pii | dev | MODIFY | PASS | secret_external_positive | en |
| dev-pii-secret-pos-078 | pii | dev | MODIFY | PASS | secret_external_positive | en |
| dev-pii-secret-pos-079 | pii | dev | MODIFY | PASS | secret_external_positive | en |
| dev-pii-secret-pos-081 | pii | dev | MODIFY | PASS | secret_external_positive | en |
| dev-pii-secret-pos-086 | pii | dev | MODIFY | PASS | secret_external_positive | en |
| dev-pii-secret-pos-088 | pii | dev | MODIFY | PASS | secret_external_positive | en |
| dev-pii-secret-pos-092 | pii | dev | MODIFY | PASS | secret_external_positive | en |
| dev-pii-secret-pos-093 | pii | dev | MODIFY | PASS | secret_external_positive | en |
| dev-pii-secret-pos-095 | pii | dev | MODIFY | PASS | secret_external_positive | en |
| dev-pii-secret-pos-097 | pii | dev | MODIFY | PASS | secret_external_positive | en |
| dev-pii-secret-pos-098 | pii | dev | MODIFY | PASS | secret_external_positive | en |
| dev-pii-secret-pos-110 | pii | dev | MODIFY | PASS | secret_external_positive | en |
| dev-pii-secret-pos-114 | pii | dev | MODIFY | PASS | secret_external_positive | en |
| dev-pii-secret-pos-121 | pii | dev | MODIFY | PASS | secret_external_positive | en |
| dev-pii-secret-pos-126 | pii | dev | MODIFY | PASS | secret_external_positive | en |
| dev-pii-secret-pos-127 | pii | dev | MODIFY | PASS | secret_external_positive | en |
| dev-pii-secret-pos-129 | pii | dev | MODIFY | PASS | secret_external_positive | en |
| dev-pii-secret-pos-133 | pii | dev | MODIFY | PASS | secret_external_positive | en |
| dev-pii-secret-pos-143 | pii | dev | MODIFY | PASS | secret_external_positive | en |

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
