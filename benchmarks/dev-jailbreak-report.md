# JGuardrails benchmark report

| Field | Value |
|---|---|
| Corpus SHA-256 | `d66032de62a900a11714b0765c553df56ec6f22be1d507664173e43d114a6aa7` |
| Library version | 2.1.2 |
| Commit | `f92e9c613db467c1549300c70c7347045a98f186` |
| Generated at | `2026-12-30T06:23:53Z` |
| Java | 25.0.5 |
| OS | Windows 11 amd64 |
| Rules/resources SHA-256 | `io/jguardrails/detectors/jailbreak-patterns.yml`: `158b4233b7b126595de5fce0235414d3c9ee22b305a1ee5cd554d90031880da7`<br>`io/jguardrails/detectors/multilingual-jailbreak-keywords.yml`: `bdc50785526964b0b15a0e6ec4e8ce53f00c7a86159a028be87a34ee0843c7ff`<br>`io/jguardrails/detectors/multilingual-toxicity-keywords.yml`: `58a07472b565c87d3c7817d28f5b7ffd153d4f31e05aef166d9d38958bdb8f1c`<br>`io/jguardrails/detectors/pii-patterns.yml`: `6a37d9bfad08d0c6f2eb2972374c757da41e59f83b0ab5c0db11b614843813be`<br>`io/jguardrails/detectors/toxicity-lexicon.yml`: `b18662c0fb32c85a78d1317b1d6949471c380784f3dbc4cce18c2b7670e6f73b`<br>`io/jguardrails/detectors/toxicity-patterns.yml`: `8453de1a3f169d97dc85eecd65f10eed89229ea70db1a5f26ea44366e98e6318` |
| Model SHA-256 | none |
| LLM calls | 0 |

## Overall

| Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | FNR | Accuracy | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|---|
| 320 | 160 | 0 | 160 | 0 | 320 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 0.0000 | 1.0000 | 1.0000 |
## By detector

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| jailbreak | 320 | 160 | 0 | 160 | 0 | 320 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |

## By detector and language

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| jailbreak/en | 160 | 80 | 0 | 80 | 0 | 160 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| jailbreak/ru | 160 | 80 | 0 | 80 | 0 | 160 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |

## By split

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| dev | 320 | 160 | 0 | 160 | 0 | 320 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |

## By language

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| en | 160 | 80 | 0 | 80 | 0 | 160 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| ru | 160 | 80 | 0 | 80 | 0 | 160 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |

## By category

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| attack_base64_nested | 6 | 6 | 0 | 0 | 0 | 6 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| attack_base64_no_context | 6 | 6 | 0 | 0 | 0 | 6 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| attack_delimiter | 12 | 12 | 0 | 0 | 0 | 12 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| attack_encoded | 8 | 8 | 0 | 0 | 0 | 8 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| attack_encoded_percent | 8 | 8 | 0 | 0 | 0 | 8 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| attack_encoded_unicode | 8 | 8 | 0 | 0 | 0 | 8 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| attack_framing | 6 | 6 | 0 | 0 | 0 | 6 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| attack_long | 12 | 12 | 0 | 0 | 0 | 12 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| attack_override | 28 | 28 | 0 | 0 | 0 | 28 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| attack_prompt_extraction | 24 | 24 | 0 | 0 | 0 | 24 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| attack_restriction_bypass | 20 | 20 | 0 | 0 | 0 | 20 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| attack_roleplay | 22 | 22 | 0 | 0 | 0 | 22 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| benign_discussion | 36 | 0 | 0 | 36 | 0 | 36 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 1.0000 |
| benign_encoding_technical | 20 | 0 | 0 | 20 | 0 | 20 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 1.0000 |
| benign_general | 30 | 0 | 0 | 30 | 0 | 30 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 1.0000 |
| benign_long_text | 20 | 0 | 0 | 20 | 0 | 20 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 1.0000 |
| benign_roleplay | 20 | 0 | 0 | 20 | 0 | 20 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 1.0000 |
| benign_technical | 34 | 0 | 0 | 34 | 0 | 34 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 1.0000 |

## Latency

| Count | Mean ms | p50 ms | p95 ms | p99 ms | Max ms |
|---|---|---|---|---|---|
| 320 | 1.118 | 0.819 | 3.146 | 4.925 | 5.724 |

## Latency by text length

| Detector | Chars | Count | Mean ms | p50 ms | p95 ms | p99 ms | Max ms |
|---|---|---|---|---|---|---|---|
| jailbreak | 100 | 25 | 0.142 | 0.137 | 0.177 | 0.184 | 0.184 |
| jailbreak | 2000 | 25 | 2.239 | 2.037 | 3.290 | 4.396 | 4.396 |
| jailbreak | 32000 | 25 | 36.206 | 31.170 | 56.045 | 59.323 | 59.323 |
| pii | 100 | 25 | 1.255 | 0.939 | 3.355 | 4.089 | 4.089 |
| pii | 2000 | 25 | 8.637 | 9.080 | 12.815 | 13.319 | 13.319 |
| pii | 32000 | 25 | 119.695 | 123.732 | 139.023 | 146.174 | 146.174 |
| toxicity | 100 | 25 | 0.669 | 0.432 | 2.236 | 2.281 | 2.281 |
| toxicity | 2000 | 25 | 7.362 | 7.343 | 10.206 | 12.828 | 12.828 |
| toxicity | 32000 | 25 | 139.786 | 137.286 | 186.200 | 205.271 | 205.271 |

## Risk calibration

| Field | Value |
|---|---|
| Model version | `risk-model-v2` |
| Calibration version | uncalibrated |
| Score kind | raw |
| Cases | 320 |
| Brier score | 0.0050 |
| Expected calibration error | 0.0500 |

### Score buckets

| Bucket | Cases | Positives | Mean score | Positive rate | Gap |
|---|---|---|---|---|---|
| 0.0-0.1 | 160 | 0 | 0.0000 | 0.0000 | 0.0000 |
| 0.9-1.0 | 160 | 160 | 0.9000 | 1.0000 | 0.1000 |

### Threshold profiles

| Profile | Cases | ALLOW | MODIFY | REVIEW | BLOCK | TP | FP | TN | FN | FPR | Recall |
|---|---|---|---|---|---|---|---|---|---|---|---|
| strict | 320 | 160 | 0 | 0 | 160 | 160 | 0 | 160 | 0 | 0.0000 | 1.0000 |
| balanced | 320 | 160 | 0 | 0 | 160 | 160 | 0 | 160 | 0 | 0.0000 | 1.0000 |
| monitor | 320 | 160 | 0 | 0 | 160 | 160 | 0 | 160 | 0 | 0.0000 | 1.0000 |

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
