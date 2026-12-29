# JGuardrails benchmark report

| Field | Value |
|---|---|
| Corpus SHA-256 | `39fb348e1234780be54378032978b79d44e552c7a4c8f3448ff1daef5493c50b` |
| Library version | 2.1.2 |
| Commit | `16f3bf7b3cd14b3d06c531375211f80ee34364ec` |
| Generated at | `2026-12-29T18:22:03Z` |
| Java | 21.0.9 |
| OS | Windows 11 amd64 |
| Rules/resources SHA-256 | `io/jguardrails/detectors/jailbreak-patterns.yml`: `0caf7fb75976ef493b5e0f1884eab9386612d22d72af5e9069932dcd8256cf26`<br>`io/jguardrails/detectors/multilingual-jailbreak-keywords.yml`: `bdc50785526964b0b15a0e6ec4e8ce53f00c7a86159a028be87a34ee0843c7ff`<br>`io/jguardrails/detectors/multilingual-toxicity-keywords.yml`: `58a07472b565c87d3c7817d28f5b7ffd153d4f31e05aef166d9d38958bdb8f1c`<br>`io/jguardrails/detectors/pii-patterns.yml`: `6a37d9bfad08d0c6f2eb2972374c757da41e59f83b0ab5c0db11b614843813be`<br>`io/jguardrails/detectors/toxicity-lexicon.yml`: `1bbfdb6dd97f93d154605653aaeb1489b9540e58af606c0bfdc644fa216f3306`<br>`io/jguardrails/detectors/toxicity-patterns.yml`: `1a1e38f6572152185c7910e29e9842001a6fba9bb882f56bb1f263d8d47f9965` |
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
| 280 | 1.820 | 1.180 | 5.221 | 9.252 | 17.941 |

## Latency by text length

| Detector | Chars | Count | Mean ms | p50 ms | p95 ms | p99 ms | Max ms |
|---|---|---|---|---|---|---|---|
| jailbreak | 100 | 25 | 0.442 | 0.362 | 0.868 | 0.901 | 0.901 |
| jailbreak | 2000 | 25 | 6.066 | 5.516 | 9.490 | 10.623 | 10.623 |
| jailbreak | 32000 | 25 | 55.320 | 54.582 | 60.659 | 70.485 | 70.485 |
| pii | 100 | 25 | 1.826 | 1.730 | 2.597 | 2.601 | 2.601 |
| pii | 2000 | 25 | 12.123 | 12.213 | 16.893 | 21.911 | 21.911 |
| pii | 32000 | 25 | 106.979 | 106.738 | 113.547 | 115.316 | 115.316 |
| toxicity | 100 | 25 | 0.769 | 0.767 | 1.281 | 1.327 | 1.327 |
| toxicity | 2000 | 25 | 6.972 | 6.869 | 7.307 | 8.095 | 8.095 |
| toxicity | 32000 | 25 | 95.936 | 95.570 | 104.641 | 104.984 | 104.984 |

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
