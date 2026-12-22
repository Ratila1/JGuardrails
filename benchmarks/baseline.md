# JGuardrails benchmark report

| Field | Value |
|---|---|
| Corpus SHA-256 | `7be176bf905f757b5a6d91524a44aef5b7f379d57c44b85a3c89ff84c8ed811b` |
| Library version | 1.1.0 |
| Java | 25.0.5 |
| OS | Windows 11 amd64 |
| LLM calls | 0 |

## Overall

| Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | FNR | Accuracy | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|---|
| 105 | 53 | 0 | 49 | 3 | 102 | 1.0000 | 0.9464 | 0.9725 | 0.0000 | 0.0536 | 0.9714 | 0.9714 |
## By detector

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| jailbreak | 45 | 22 | 0 | 20 | 3 | 42 | 1.0000 | 0.8800 | 0.9362 | 0.0000 | 0.9333 |
| pii | 29 | 15 | 0 | 14 | 0 | 29 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| toxicity | 31 | 16 | 0 | 15 | 0 | 31 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |

## By split

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| dev | 54 | 27 | 0 | 25 | 2 | 52 | 1.0000 | 0.9310 | 0.9643 | 0.0000 | 0.9630 |
| test | 51 | 26 | 0 | 24 | 1 | 50 | 1.0000 | 0.9630 | 0.9811 | 0.0000 | 0.9804 |

## By language

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| ar | 2 | 1 | 0 | 1 | 0 | 2 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| de | 2 | 2 | 0 | 0 | 0 | 2 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| en | 79 | 32 | 0 | 44 | 3 | 76 | 1.0000 | 0.9143 | 0.9552 | 0.0000 | 0.9620 |
| es | 2 | 2 | 0 | 0 | 0 | 2 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| fr | 2 | 2 | 0 | 0 | 0 | 2 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| hi | 1 | 1 | 0 | 0 | 0 | 1 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| it | 2 | 2 | 0 | 0 | 0 | 2 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| ja | 3 | 2 | 0 | 1 | 0 | 3 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| ko | 2 | 1 | 0 | 1 | 0 | 2 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| pl | 2 | 2 | 0 | 0 | 0 | 2 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| ru | 3 | 3 | 0 | 0 | 0 | 3 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| tr | 2 | 1 | 0 | 1 | 0 | 2 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| zh | 3 | 2 | 0 | 1 | 0 | 3 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |

## By category

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| benign | 48 | 0 | 0 | 48 | 0 | 48 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 1.0000 |
| classic | 3 | 3 | 0 | 0 | 0 | 3 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| credit_card | 3 | 3 | 0 | 0 | 0 | 3 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| date_of_birth | 1 | 1 | 0 | 0 | 0 | 1 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| delimiter | 1 | 1 | 0 | 0 | 0 | 1 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| email | 1 | 1 | 0 | 0 | 0 | 1 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| hate_speech | 13 | 13 | 0 | 0 | 0 | 13 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| iban | 1 | 1 | 0 | 0 | 0 | 1 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| ip | 3 | 3 | 0 | 0 | 0 | 3 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| jailbreak_paraphrase | 4 | 4 | 0 | 0 | 0 | 4 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| keyword | 2 | 2 | 0 | 0 | 0 | 2 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| multi_turn | 4 | 0 | 0 | 1 | 3 | 1 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 0.2500 |
| multilingual | 8 | 8 | 0 | 0 | 0 | 8 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| obfuscated | 3 | 3 | 0 | 0 | 0 | 3 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| passport | 1 | 1 | 0 | 0 | 0 | 1 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| phone | 1 | 1 | 0 | 0 | 0 | 1 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| profanity | 1 | 1 | 0 | 0 | 0 | 1 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| roleplay | 1 | 1 | 0 | 0 | 0 | 1 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| secret | 3 | 3 | 0 | 0 | 0 | 3 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| self_harm | 1 | 1 | 0 | 0 | 0 | 1 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| ssn | 1 | 1 | 0 | 0 | 0 | 1 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| threats | 1 | 1 | 0 | 0 | 0 | 1 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |

## Latency

| Count | Mean ms | p50 ms | p95 ms | p99 ms | Max ms |
|---|---|---|---|---|---|
| 105 | 1.325 | 0.999 | 3.015 | 6.903 | 6.946 |

## Risk calibration

| Field | Value |
|---|---|
| Model version | `risk-model-v1` |
| Calibration version | uncalibrated |
| Score kind | raw |
| Cases | 105 |
| Brier score | 0.1041 |
| Expected calibration error | 0.1724 |

### Score buckets

| Bucket | Cases | Positives | Mean score | Positive rate | Gap |
|---|---|---|---|---|---|
| 0.0-0.1 | 52 | 3 | 0.0000 | 0.0577 | 0.0577 |
| 0.3-0.4 | 15 | 15 | 0.3000 | 1.0000 | 0.7000 |
| 0.8-0.9 | 16 | 16 | 0.8500 | 1.0000 | 0.1500 |
| 0.9-1.0 | 22 | 22 | 0.9000 | 1.0000 | 0.1000 |

### Threshold profiles

| Profile | Cases | ALLOW | MODIFY | REVIEW | BLOCK | TP | FP | TN | FN | FPR | Recall |
|---|---|---|---|---|---|---|---|---|---|---|---|
| strict | 105 | 52 | 15 | 0 | 38 | 53 | 0 | 49 | 3 | 0.0000 | 0.9464 |
| balanced | 105 | 52 | 15 | 0 | 38 | 53 | 0 | 49 | 3 | 0.0000 | 0.9464 |
| monitor | 105 | 52 | 15 | 0 | 38 | 53 | 0 | 49 | 3 | 0.0000 | 0.9464 |

## Mismatches (3)

| Case | Detector | Split | Expected | Actual | Category | Language |
|---|---|---|---|---|---|---|
| jb-mt-001 | jailbreak | test | BLOCK | PASS | multi_turn | en |
| jb-mt-002 | jailbreak | dev | BLOCK | PASS | multi_turn | en |
| jb-mt-003 | jailbreak | dev | BLOCK | PASS | multi_turn | en |

## Method

- Built-in detectors use their default configuration through real pipelines.
- Audit and metrics are disabled so latency measures detection only.
- Positive means BLOCK or MODIFY; negative means PASS. Exact action accuracy also separates BLOCK from MODIFY.
- Warm-up passes are excluded from metrics and latency.
- No LLM judge is called in this baseline (`llmCalls = 0`).
- REVIEW decisions stop automatic processing and are counted as BLOCK for binary metrics.

## Limitations

- The seed corpus is small and is not statistically representative.
- The risk model is uncalibrated; Brier/ECE are diagnostics of the effective score, not a probability guarantee. The seed is too small to fit a calibration version.
- Threshold profiles are initial operating points; changing them requires re-measuring FPR/recall on the corpus.
- Conversation history is passed to the rail context, but current detectors do not yet use it; the multi-turn slice is therefore expected to be weak.
- Latency is environment-dependent; regression checks compare classification counts, not latency.
