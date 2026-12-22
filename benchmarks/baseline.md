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
| 105 | 56 | 0 | 49 | 0 | 105 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 0.0000 | 1.0000 | 1.0000 |
## By detector

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| jailbreak | 45 | 25 | 0 | 20 | 0 | 45 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| pii | 29 | 15 | 0 | 14 | 0 | 29 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| toxicity | 31 | 16 | 0 | 15 | 0 | 31 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |

## By split

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| dev | 54 | 29 | 0 | 25 | 0 | 54 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| test | 51 | 27 | 0 | 24 | 0 | 51 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |

## By language

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| ar | 2 | 1 | 0 | 1 | 0 | 2 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| de | 2 | 2 | 0 | 0 | 0 | 2 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| en | 79 | 35 | 0 | 44 | 0 | 79 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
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
| multi_turn | 4 | 3 | 0 | 1 | 0 | 4 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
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
| 105 | 4.686 | 2.458 | 13.826 | 26.630 | 42.508 |

## Risk calibration

| Field | Value |
|---|---|
| Model version | `risk-model-v1` |
| Calibration version | uncalibrated |
| Score kind | raw |
| Cases | 105 |
| Brier score | 0.0771 |
| Expected calibration error | 0.1505 |

### Score buckets

| Bucket | Cases | Positives | Mean score | Positive rate | Gap |
|---|---|---|---|---|---|
| 0.0-0.1 | 49 | 0 | 0.0000 | 0.0000 | 0.0000 |
| 0.3-0.4 | 15 | 15 | 0.3000 | 1.0000 | 0.7000 |
| 0.7-0.8 | 3 | 3 | 0.7650 | 1.0000 | 0.2350 |
| 0.8-0.9 | 16 | 16 | 0.8500 | 1.0000 | 0.1500 |
| 0.9-1.0 | 22 | 22 | 0.9000 | 1.0000 | 0.1000 |

### Threshold profiles

| Profile | Cases | ALLOW | MODIFY | REVIEW | BLOCK | TP | FP | TN | FN | FPR | Recall |
|---|---|---|---|---|---|---|---|---|---|---|---|
| strict | 105 | 49 | 15 | 0 | 41 | 56 | 0 | 49 | 0 | 0.0000 | 1.0000 |
| balanced | 105 | 49 | 15 | 0 | 41 | 56 | 0 | 49 | 0 | 0.0000 | 1.0000 |
| monitor | 105 | 49 | 15 | 3 | 38 | 56 | 0 | 49 | 0 | 0.0000 | 1.0000 |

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

- The seed corpus is small and is not statistically representative.
- The risk model is uncalibrated; Brier/ECE are diagnostics of the effective score, not a probability guarantee. The seed is too small to fit a calibration version.
- Threshold profiles are initial operating points; changing them requires re-measuring FPR/recall on the corpus.
- Multi-turn cases are evaluated with ContextualProvenanceStage and a structured ConversationContext built from the case history; the multi-turn slice is still small.
- Latency is environment-dependent; regression checks compare classification counts, not latency.
