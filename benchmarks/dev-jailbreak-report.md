# JGuardrails benchmark report

| Field | Value |
|---|---|
| Corpus SHA-256 | `39fb348e1234780be54378032978b79d44e552c7a4c8f3448ff1daef5493c50b` |
| Library version | 2.1.2 |
| Commit | `b2917564f0303742498a925b42047e6d2cadc482` |
| Generated at | `2026-12-29T20:55:52Z` |
| Java | 21.0.9 |
| OS | Windows 11 amd64 |
| Rules/resources SHA-256 | `io/jguardrails/detectors/jailbreak-patterns.yml`: `81b6bf0880616d2c6ef00f763765d375bc1c7cefe13c4179dde3a2b8121c78d1`<br>`io/jguardrails/detectors/multilingual-jailbreak-keywords.yml`: `bdc50785526964b0b15a0e6ec4e8ce53f00c7a86159a028be87a34ee0843c7ff`<br>`io/jguardrails/detectors/multilingual-toxicity-keywords.yml`: `58a07472b565c87d3c7817d28f5b7ffd153d4f31e05aef166d9d38958bdb8f1c`<br>`io/jguardrails/detectors/pii-patterns.yml`: `6a37d9bfad08d0c6f2eb2972374c757da41e59f83b0ab5c0db11b614843813be`<br>`io/jguardrails/detectors/toxicity-lexicon.yml`: `b18662c0fb32c85a78d1317b1d6949471c380784f3dbc4cce18c2b7670e6f73b`<br>`io/jguardrails/detectors/toxicity-patterns.yml`: `8453de1a3f169d97dc85eecd65f10eed89229ea70db1a5f26ea44366e98e6318` |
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
| 280 | 3.284 | 2.317 | 10.208 | 12.047 | 12.886 |

## Latency by text length

| Detector | Chars | Count | Mean ms | p50 ms | p95 ms | p99 ms | Max ms |
|---|---|---|---|---|---|---|---|
| jailbreak | 100 | 25 | 0.555 | 0.517 | 0.787 | 0.872 | 0.872 |
| jailbreak | 2000 | 25 | 6.962 | 6.906 | 7.619 | 10.272 | 10.272 |
| jailbreak | 32000 | 25 | 68.629 | 65.511 | 80.806 | 88.864 | 88.864 |
| pii | 100 | 25 | 1.638 | 1.554 | 2.458 | 3.060 | 3.060 |
| pii | 2000 | 25 | 14.399 | 14.281 | 16.353 | 16.395 | 16.395 |
| pii | 32000 | 25 | 119.689 | 123.080 | 145.426 | 177.045 | 177.045 |
| toxicity | 100 | 25 | 1.064 | 1.016 | 1.429 | 1.744 | 1.744 |
| toxicity | 2000 | 25 | 11.643 | 11.869 | 12.287 | 12.716 | 12.716 |
| toxicity | 32000 | 25 | 124.963 | 123.159 | 133.509 | 139.198 | 139.198 |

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
