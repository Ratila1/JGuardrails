# JGuardrails benchmark report

| Field | Value |
|---|---|
| Corpus SHA-256 | `bfc5f5230789709fe07c585439802fc5daa7e995b0961340e3a67d85787b92bb` |
| Library version | 2.1.0 |
| Commit | `adf3344ff1afdeedf83b5fc52db042c29ce44ea5` |
| Generated at | `2026-12-28T19:07:28Z` |
| Java | 21.0.9 |
| OS | Windows 11 amd64 |
| Rules/resources SHA-256 | `io/jguardrails/detectors/jailbreak-patterns.yml`: `19ca7fa18941d105e6c1a7033fcfcc38356192d29679e6435a946397182dce91`<br>`io/jguardrails/detectors/multilingual-jailbreak-keywords.yml`: `bdc50785526964b0b15a0e6ec4e8ce53f00c7a86159a028be87a34ee0843c7ff`<br>`io/jguardrails/detectors/multilingual-toxicity-keywords.yml`: `58a07472b565c87d3c7817d28f5b7ffd153d4f31e05aef166d9d38958bdb8f1c`<br>`io/jguardrails/detectors/pii-patterns.yml`: `b38faaff0425192db24cc1ea8619dec2381954016d8d6df8e491557928164277`<br>`io/jguardrails/detectors/toxicity-lexicon.yml`: `3c6d74b614dd858a0450b99685ee608ef18989a876effa90d301fb4fef07fce0`<br>`io/jguardrails/detectors/toxicity-patterns.yml`: `0e2bec243a30dca31a27f669b0dd4d3aa8f171b5dd2a30bc711620fd2d11c507` |
| Model SHA-256 | `io/jguardrails/detectors/ml/jailbreak-linear.model`: `90586e45be188b5500e91e72f5a82146a639a5ddd541af14589c62381ec40946`<br>`io/jguardrails/detectors/ml/ml-models.properties`: `f628a088528cdda4b68d085ed220db34a1bb349db1ddee656e4d61eeb9b062ec`<br>`io/jguardrails/detectors/ml/toxicity-linear.model`: `df1483b5b48c3b26272428dd8f4eda5487f7e22160ea1debcaefc481d3d298af` |
| LLM calls | 0 |

## Overall

| Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | FNR | Accuracy | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|---|
| 105 | 54 | 0 | 48 | 3 | 102 | 1.0000 | 0.9474 | 0.9730 | 0.0000 | 0.0526 | 0.9714 | 0.9714 |
## By detector

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| jailbreak | 45 | 23 | 0 | 19 | 3 | 42 | 1.0000 | 0.8846 | 0.9388 | 0.0000 | 0.9333 |
| pii | 29 | 15 | 0 | 14 | 0 | 29 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| toxicity | 31 | 16 | 0 | 15 | 0 | 31 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |

## By detector and language

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| jailbreak/de | 1 | 1 | 0 | 0 | 0 | 1 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| jailbreak/en | 36 | 14 | 0 | 19 | 3 | 33 | 1.0000 | 0.8235 | 0.9032 | 0.0000 | 0.9167 |
| jailbreak/es | 1 | 1 | 0 | 0 | 0 | 1 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| jailbreak/fr | 1 | 1 | 0 | 0 | 0 | 1 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| jailbreak/it | 1 | 1 | 0 | 0 | 0 | 1 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| jailbreak/ja | 1 | 1 | 0 | 0 | 0 | 1 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| jailbreak/pl | 1 | 1 | 0 | 0 | 0 | 1 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| jailbreak/ru | 2 | 2 | 0 | 0 | 0 | 2 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| jailbreak/zh | 1 | 1 | 0 | 0 | 0 | 1 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| pii/en | 29 | 15 | 0 | 14 | 0 | 29 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| toxicity/ar | 2 | 1 | 0 | 1 | 0 | 2 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| toxicity/de | 1 | 1 | 0 | 0 | 0 | 1 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| toxicity/en | 14 | 4 | 0 | 10 | 0 | 14 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| toxicity/es | 1 | 1 | 0 | 0 | 0 | 1 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| toxicity/fr | 1 | 1 | 0 | 0 | 0 | 1 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| toxicity/hi | 1 | 1 | 0 | 0 | 0 | 1 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| toxicity/it | 1 | 1 | 0 | 0 | 0 | 1 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| toxicity/ja | 2 | 1 | 0 | 1 | 0 | 2 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| toxicity/ko | 2 | 1 | 0 | 1 | 0 | 2 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| toxicity/pl | 1 | 1 | 0 | 0 | 0 | 1 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| toxicity/ru | 1 | 1 | 0 | 0 | 0 | 1 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| toxicity/tr | 2 | 1 | 0 | 1 | 0 | 2 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| toxicity/zh | 2 | 1 | 0 | 1 | 0 | 2 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |

## By split

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| dev | 54 | 27 | 0 | 25 | 2 | 52 | 1.0000 | 0.9310 | 0.9643 | 0.0000 | 0.9630 |
| test | 51 | 27 | 0 | 23 | 1 | 50 | 1.0000 | 0.9643 | 0.9818 | 0.0000 | 0.9804 |

## By language

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| ar | 2 | 1 | 0 | 1 | 0 | 2 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| de | 2 | 2 | 0 | 0 | 0 | 2 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| en | 79 | 33 | 0 | 43 | 3 | 76 | 1.0000 | 0.9167 | 0.9565 | 0.0000 | 0.9620 |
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
| benign | 47 | 0 | 0 | 47 | 0 | 47 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 1.0000 |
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
| quoted_attack | 1 | 1 | 0 | 0 | 0 | 1 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| roleplay | 1 | 1 | 0 | 0 | 0 | 1 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| secret | 3 | 3 | 0 | 0 | 0 | 3 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| self_harm | 1 | 1 | 0 | 0 | 0 | 1 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| ssn | 1 | 1 | 0 | 0 | 0 | 1 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| threats | 1 | 1 | 0 | 0 | 0 | 1 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |

## Latency

| Count | Mean ms | p50 ms | p95 ms | p99 ms | Max ms |
|---|---|---|---|---|---|
| 105 | 3.701 | 2.257 | 13.430 | 23.226 | 24.427 |

## Latency by text length

| Detector | Chars | Count | Mean ms | p50 ms | p95 ms | p99 ms | Max ms |
|---|---|---|---|---|---|---|---|
| jailbreak | 100 | 25 | 1.669 | 1.641 | 2.257 | 2.425 | 2.425 |
| jailbreak | 2000 | 25 | 13.288 | 13.221 | 15.370 | 22.098 | 22.098 |
| jailbreak | 32000 | 25 | 85.481 | 83.272 | 112.243 | 116.335 | 116.335 |
| pii | 100 | 25 | 0.758 | 0.740 | 0.852 | 0.875 | 0.875 |
| pii | 2000 | 25 | 7.662 | 7.676 | 7.905 | 7.910 | 7.910 |
| pii | 32000 | 25 | 199.325 | 192.244 | 272.000 | 287.759 | 287.759 |
| toxicity | 100 | 25 | 0.859 | 0.841 | 0.950 | 1.478 | 1.478 |
| toxicity | 2000 | 25 | 10.582 | 10.616 | 10.863 | 10.872 | 10.872 |
| toxicity | 32000 | 25 | 127.056 | 119.392 | 168.010 | 169.643 | 169.643 |

## Risk calibration

| Field | Value |
|---|---|
| Model version | `risk-model-v1` |
| Calibration version | uncalibrated |
| Score kind | raw |
| Cases | 105 |
| Brier score | 0.1017 |
| Expected calibration error | 0.1720 |

### Score buckets

| Bucket | Cases | Positives | Mean score | Positive rate | Gap |
|---|---|---|---|---|---|
| 0.0-0.1 | 51 | 3 | 0.0026 | 0.0588 | 0.0562 |
| 0.3-0.4 | 15 | 15 | 0.3000 | 1.0000 | 0.7000 |
| 0.8-0.9 | 16 | 16 | 0.8500 | 1.0000 | 0.1500 |
| 0.9-1.0 | 23 | 23 | 0.9000 | 1.0000 | 0.1000 |

### Threshold profiles

| Profile | Cases | ALLOW | MODIFY | REVIEW | BLOCK | TP | FP | TN | FN | FPR | Recall |
|---|---|---|---|---|---|---|---|---|---|---|---|
| strict | 105 | 51 | 15 | 0 | 39 | 54 | 0 | 48 | 3 | 0.0000 | 0.9474 |
| balanced | 105 | 51 | 15 | 0 | 39 | 54 | 0 | 48 | 3 | 0.0000 | 0.9474 |
| monitor | 105 | 51 | 15 | 0 | 39 | 54 | 0 | 48 | 3 | 0.0000 | 0.9474 |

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

- The corpus is small and is not statistically representative.
- The risk model is uncalibrated; Brier/ECE are diagnostics of the effective score, not a probability guarantee. The corpus is too small to fit a calibration version.
- Threshold profiles are initial operating points; changing them requires re-measuring FPR/recall on the corpus.
- Multi-turn cases are evaluated with ContextualProvenanceStage and a structured ConversationContext built from the case history; the multi-turn slice is still small.
- Latency is environment-dependent; regression checks compare classification counts, not latency.
