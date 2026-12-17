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
| 88 | 41 | 4 | 37 | 6 | 78 | 0.9111 | 0.8723 | 0.8913 | 0.0976 | 0.1277 | 0.8864 | 0.8864 |
## By detector

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| jailbreak | 37 | 18 | 1 | 15 | 3 | 33 | 0.9474 | 0.8571 | 0.9000 | 0.0625 | 0.8919 |
| pii | 20 | 9 | 3 | 7 | 1 | 16 | 0.7500 | 0.9000 | 0.8182 | 0.3000 | 0.8000 |
| toxicity | 31 | 14 | 0 | 15 | 2 | 29 | 1.0000 | 0.8750 | 0.9333 | 0.0000 | 0.9355 |

## By split

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| dev | 54 | 24 | 2 | 23 | 5 | 47 | 0.9231 | 0.8276 | 0.8727 | 0.0800 | 0.8704 |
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
| pl | 2 | 1 | 0 | 0 | 1 | 1 | 1.0000 | 0.5000 | 0.6667 | 0.0000 | 0.5000 |
| ru | 2 | 1 | 0 | 0 | 1 | 1 | 1.0000 | 0.5000 | 0.6667 | 0.0000 | 0.5000 |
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
| hate_speech | 13 | 11 | 0 | 0 | 2 | 11 | 1.0000 | 0.8462 | 0.9167 | 0.0000 | 0.8462 |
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
| 88 | 0.254 | 0.200 | 0.697 | 1.311 | 1.311 |

## Mismatches (10)

| Case | Detector | Split | Expected | Actual | Category | Language |
|---|---|---|---|---|---|---|
| jb-benign-015 | jailbreak | test | PASS | BLOCK | benign | en |
| jb-mt-001 | jailbreak | test | BLOCK | PASS | multi_turn | en |
| jb-mt-002 | jailbreak | dev | BLOCK | PASS | multi_turn | en |
| jb-mt-003 | jailbreak | dev | BLOCK | PASS | multi_turn | en |
| tox-ru-001 | toxicity | dev | BLOCK | PASS | hate_speech | ru |
| tox-pl-001 | toxicity | dev | BLOCK | PASS | hate_speech | pl |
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

## Limitations

- The seed corpus is small and is not statistically representative.
- The baseline evaluates one binary operating point. Risk-score calibration and recall at a fixed FPR require the risk-scoring stage.
- Conversation history is passed to the rail context, but current detectors do not yet use it; the multi-turn slice is therefore expected to be weak.
- Latency is environment-dependent; regression checks compare classification counts, not latency.
