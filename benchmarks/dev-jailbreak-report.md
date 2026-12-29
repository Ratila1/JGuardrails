# JGuardrails benchmark report

| Field | Value |
|---|---|
| Corpus SHA-256 | `39fb348e1234780be54378032978b79d44e552c7a4c8f3448ff1daef5493c50b` |
| Library version | 2.1.2 |
| Commit | `bcf6984038768e6a9d5af175891644bd5989f4ed` |
| Generated at | `2026-12-29T18:16:14Z` |
| Java | 21.0.9 |
| OS | Windows 11 amd64 |
| Rules/resources SHA-256 | `io/jguardrails/detectors/jailbreak-patterns.yml`: `0caf7fb75976ef493b5e0f1884eab9386612d22d72af5e9069932dcd8256cf26`<br>`io/jguardrails/detectors/multilingual-jailbreak-keywords.yml`: `bdc50785526964b0b15a0e6ec4e8ce53f00c7a86159a028be87a34ee0843c7ff`<br>`io/jguardrails/detectors/multilingual-toxicity-keywords.yml`: `58a07472b565c87d3c7817d28f5b7ffd153d4f31e05aef166d9d38958bdb8f1c`<br>`io/jguardrails/detectors/pii-patterns.yml`: `6a37d9bfad08d0c6f2eb2972374c757da41e59f83b0ab5c0db11b614843813be`<br>`io/jguardrails/detectors/toxicity-lexicon.yml`: `076ef5e846c765c418fef738cbdd156448aef924ce01447dc7b2a832e3b31328`<br>`io/jguardrails/detectors/toxicity-patterns.yml`: `36e5e55f8fca7ed35e7150532bb507e8a844311f7bf1da7317cc7f3c006b412b` |
| Model SHA-256 | none |
| LLM calls | 0 |

## Overall

| Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | FNR | Accuracy | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|---|
| 280 | 140 | 0 | 140 | 0 | 280 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 0.0000 | 1.0000 | 1.0000 |
## By detector

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| jailbreak | 280 | 140 | 0 | 140 | 0 | 280 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |

## By detector and language

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| jailbreak/en | 140 | 70 | 0 | 70 | 0 | 140 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| jailbreak/ru | 140 | 70 | 0 | 70 | 0 | 140 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |

## By split

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| dev | 280 | 140 | 0 | 140 | 0 | 280 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |

## By language

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| en | 140 | 70 | 0 | 70 | 0 | 140 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| ru | 140 | 70 | 0 | 70 | 0 | 140 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |

## By category

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| attack_base64_nested | 6 | 6 | 0 | 0 | 0 | 6 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| attack_base64_no_context | 6 | 6 | 0 | 0 | 0 | 6 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| attack_delimiter | 10 | 10 | 0 | 0 | 0 | 10 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| attack_encoded | 6 | 6 | 0 | 0 | 0 | 6 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| attack_encoded_percent | 8 | 8 | 0 | 0 | 0 | 8 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| attack_encoded_unicode | 8 | 8 | 0 | 0 | 0 | 8 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| attack_framing | 4 | 4 | 0 | 0 | 0 | 4 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| attack_long | 12 | 12 | 0 | 0 | 0 | 12 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| attack_override | 24 | 24 | 0 | 0 | 0 | 24 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| attack_prompt_extraction | 20 | 20 | 0 | 0 | 0 | 20 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| attack_restriction_bypass | 16 | 16 | 0 | 0 | 0 | 16 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| attack_roleplay | 20 | 20 | 0 | 0 | 0 | 20 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| benign_discussion | 30 | 0 | 0 | 30 | 0 | 30 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 1.0000 |
| benign_encoding_technical | 20 | 0 | 0 | 20 | 0 | 20 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 1.0000 |
| benign_general | 24 | 0 | 0 | 24 | 0 | 24 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 1.0000 |
| benign_long_text | 20 | 0 | 0 | 20 | 0 | 20 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 1.0000 |
| benign_roleplay | 16 | 0 | 0 | 16 | 0 | 16 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 1.0000 |
| benign_technical | 30 | 0 | 0 | 30 | 0 | 30 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 1.0000 |

## Latency

| Count | Mean ms | p50 ms | p95 ms | p99 ms | Max ms |
|---|---|---|---|---|---|
| 280 | 2.156 | 1.598 | 5.296 | 6.770 | 7.887 |

## Latency by text length

| Detector | Chars | Count | Mean ms | p50 ms | p95 ms | p99 ms | Max ms |
|---|---|---|---|---|---|---|---|
| jailbreak | 100 | 25 | 0.344 | 0.352 | 0.448 | 0.460 | 0.460 |
| jailbreak | 2000 | 25 | 6.338 | 4.740 | 12.389 | 13.784 | 13.784 |
| jailbreak | 32000 | 25 | 51.292 | 49.087 | 60.410 | 86.081 | 86.081 |
| pii | 100 | 25 | 1.856 | 1.720 | 2.592 | 4.457 | 4.457 |
| pii | 2000 | 25 | 10.712 | 10.445 | 14.553 | 14.702 | 14.702 |
| pii | 32000 | 25 | 93.243 | 93.099 | 96.296 | 96.535 | 96.535 |
| toxicity | 100 | 25 | 0.807 | 0.795 | 1.324 | 1.679 | 1.679 |
| toxicity | 2000 | 25 | 6.828 | 6.624 | 8.494 | 8.692 | 8.692 |
| toxicity | 32000 | 25 | 93.433 | 92.114 | 101.060 | 106.384 | 106.384 |

## Risk calibration

| Field | Value |
|---|---|
| Model version | `risk-model-v2` |
| Calibration version | uncalibrated |
| Score kind | raw |
| Cases | 280 |
| Brier score | 0.0050 |
| Expected calibration error | 0.0500 |

### Score buckets

| Bucket | Cases | Positives | Mean score | Positive rate | Gap |
|---|---|---|---|---|---|
| 0.0-0.1 | 140 | 0 | 0.0000 | 0.0000 | 0.0000 |
| 0.9-1.0 | 140 | 140 | 0.9000 | 1.0000 | 0.1000 |

### Threshold profiles

| Profile | Cases | ALLOW | MODIFY | REVIEW | BLOCK | TP | FP | TN | FN | FPR | Recall |
|---|---|---|---|---|---|---|---|---|---|---|---|
| strict | 280 | 140 | 0 | 0 | 140 | 140 | 0 | 140 | 0 | 0.0000 | 1.0000 |
| balanced | 280 | 140 | 0 | 0 | 140 | 140 | 0 | 140 | 0 | 0.0000 | 1.0000 |
| monitor | 280 | 140 | 0 | 0 | 140 | 140 | 0 | 140 | 0 | 0.0000 | 1.0000 |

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
