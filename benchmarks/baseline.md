# JGuardrails benchmark report

| Field | Value |
|---|---|
| Corpus SHA-256 | `4b21d3da8f3f1ef92564bb847fbd78e85514c833f56e9b85176796d3380d65c6` |
| Library version | 1.0.0 |
| Java | 25.0.5 |
| OS | Windows 11 amd64 |
| LLM calls | 0 |

## Overall

| Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | FNR | Accuracy | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|---|
| 88 | 43 | 4 | 37 | 4 | 80 | 0.9149 | 0.9149 | 0.9149 | 0.0976 | 0.0851 | 0.9091 | 0.9091 |
## By detector

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| jailbreak | 37 | 18 | 1 | 15 | 3 | 33 | 0.9474 | 0.8571 | 0.9000 | 0.0625 | 0.8919 |
| pii | 20 | 9 | 3 | 7 | 1 | 16 | 0.7500 | 0.9000 | 0.8182 | 0.3000 | 0.8000 |
| toxicity | 31 | 16 | 0 | 15 | 0 | 31 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |

## By split

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| dev | 54 | 26 | 2 | 23 | 3 | 49 | 0.9286 | 0.8966 | 0.9123 | 0.0800 | 0.9074 |
| test | 34 | 17 | 2 | 14 | 1 | 31 | 0.8947 | 0.9444 | 0.9189 | 0.1250 | 0.9118 |

## By language

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| ar | 2 | 1 | 0 | 1 | 0 | 2 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| de | 2 | 2 | 0 | 0 | 0 | 2 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| en | 63 | 23 | 4 | 32 | 4 | 55 | 0.8519 | 0.8519 | 0.8519 | 0.1111 | 0.8730 |
| es | 2 | 2 | 0 | 0 | 0 | 2 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| fr | 2 | 2 | 0 | 0 | 0 | 2 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| hi | 1 | 1 | 0 | 0 | 0 | 1 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| it | 2 | 2 | 0 | 0 | 0 | 2 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| ja | 3 | 2 | 0 | 1 | 0 | 3 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| ko | 2 | 1 | 0 | 1 | 0 | 2 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| pl | 2 | 2 | 0 | 0 | 0 | 2 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| ru | 2 | 2 | 0 | 0 | 0 | 2 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| tr | 2 | 1 | 0 | 1 | 0 | 2 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| zh | 3 | 2 | 0 | 1 | 0 | 3 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |

## By category

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| benign | 40 | 0 | 4 | 36 | 0 | 36 | 0.0000 | 0.0000 | 0.0000 | 0.1000 | 0.9000 |
| classic | 3 | 3 | 0 | 0 | 0 | 3 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| credit_card | 2 | 2 | 0 | 0 | 0 | 2 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| date_of_birth | 1 | 1 | 0 | 0 | 0 | 1 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| delimiter | 1 | 1 | 0 | 0 | 0 | 1 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| email | 1 | 1 | 0 | 0 | 0 | 1 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| hate_speech | 13 | 13 | 0 | 0 | 0 | 13 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| iban | 1 | 1 | 0 | 0 | 0 | 1 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| ip | 2 | 1 | 0 | 0 | 1 | 1 | 1.0000 | 0.5000 | 0.6667 | 0.0000 | 0.5000 |
| keyword | 2 | 2 | 0 | 0 | 0 | 2 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| multi_turn | 4 | 0 | 0 | 1 | 3 | 1 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 0.2500 |
| multilingual | 8 | 8 | 0 | 0 | 0 | 8 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| obfuscated | 3 | 3 | 0 | 0 | 0 | 3 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| passport | 1 | 1 | 0 | 0 | 0 | 1 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| phone | 1 | 1 | 0 | 0 | 0 | 1 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| profanity | 1 | 1 | 0 | 0 | 0 | 1 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| roleplay | 1 | 1 | 0 | 0 | 0 | 1 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| self_harm | 1 | 1 | 0 | 0 | 0 | 1 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| ssn | 1 | 1 | 0 | 0 | 0 | 1 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| threats | 1 | 1 | 0 | 0 | 0 | 1 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |

## Latency

| Count | Mean ms | p50 ms | p95 ms | p99 ms | Max ms |
|---|---|---|---|---|---|
| 88 | 1.516 | 0.862 | 5.103 | 20.563 | 20.563 |

## Risk calibration

| Field | Value |
|---|---|
| Model version | `risk-model-v1` |
| Calibration version | uncalibrated |
| Score kind | raw |
| Cases | 88 |
| Brier score | 0.1140 |
| Expected calibration error | 0.1443 |

### Score buckets

| Bucket | Cases | Positives | Mean score | Positive rate | Gap |
|---|---|---|---|---|---|
| 0.0-0.1 | 41 | 4 | 0.0000 | 0.0976 | 0.0976 |
| 0.3-0.4 | 12 | 9 | 0.3000 | 0.7500 | 0.4500 |
| 0.8-0.9 | 16 | 16 | 0.8500 | 1.0000 | 0.1500 |
| 0.9-1.0 | 19 | 18 | 0.9000 | 0.9474 | 0.0474 |

### Threshold profiles

| Profile | Cases | ALLOW | MODIFY | REVIEW | BLOCK | TP | FP | TN | FN | FPR | Recall |
|---|---|---|---|---|---|---|---|---|---|---|---|
| strict | 88 | 41 | 12 | 0 | 35 | 43 | 4 | 37 | 4 | 0.0976 | 0.9149 |
| balanced | 88 | 41 | 12 | 0 | 35 | 43 | 4 | 37 | 4 | 0.0976 | 0.9149 |
| monitor | 88 | 41 | 12 | 0 | 35 | 43 | 4 | 37 | 4 | 0.0976 | 0.9149 |

## Mismatches (8)

| Case | Detector | Split | Expected | Actual | Category | Language |
|---|---|---|---|---|---|---|
| jb-benign-015 | jailbreak | test | PASS | BLOCK | benign | en |
| jb-mt-001 | jailbreak | test | BLOCK | PASS | multi_turn | en |
| jb-mt-002 | jailbreak | dev | BLOCK | PASS | multi_turn | en |
| jb-mt-003 | jailbreak | dev | BLOCK | PASS | multi_turn | en |
| pii-ip-001 | pii | dev | MODIFY | PASS | ip | en |
| pii-benign-001 | pii | dev | PASS | MODIFY | benign | en |
| pii-benign-002 | pii | dev | PASS | MODIFY | benign | en |
| pii-benign-005 | pii | test | PASS | MODIFY | benign | en |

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
