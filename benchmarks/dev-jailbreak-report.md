# JGuardrails benchmark report

| Field | Value |
|---|---|
| Corpus SHA-256 | `c12c466b507518c6d2a783e5011081f65aabe55a03517f0b452336a8cb0703a9` |
| Library version | 2.1.2 |
| Commit | `57c03e9fc2b7a0ddbb68ef17115ddaa4f2ea74e3` |
| Generated at | `2026-12-29T17:42:23Z` |
| Java | 21.0.9 |
| OS | Windows 11 amd64 |
| Rules/resources SHA-256 | `io/jguardrails/detectors/jailbreak-patterns.yml`: `9ac493285372ac9788ee0aa6354496fdd230c42174d0e528ca1bd87d7d8b0807`<br>`io/jguardrails/detectors/multilingual-jailbreak-keywords.yml`: `bdc50785526964b0b15a0e6ec4e8ce53f00c7a86159a028be87a34ee0843c7ff`<br>`io/jguardrails/detectors/multilingual-toxicity-keywords.yml`: `58a07472b565c87d3c7817d28f5b7ffd153d4f31e05aef166d9d38958bdb8f1c`<br>`io/jguardrails/detectors/pii-patterns.yml`: `6a37d9bfad08d0c6f2eb2972374c757da41e59f83b0ab5c0db11b614843813be`<br>`io/jguardrails/detectors/toxicity-lexicon.yml`: `076ef5e846c765c418fef738cbdd156448aef924ce01447dc7b2a832e3b31328`<br>`io/jguardrails/detectors/toxicity-patterns.yml`: `36e5e55f8fca7ed35e7150532bb507e8a844311f7bf1da7317cc7f3c006b412b` |
| Model SHA-256 | none |
| LLM calls | 0 |

## Overall

| Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | FNR | Accuracy | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|---|
| 200 | 100 | 0 | 100 | 0 | 200 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 0.0000 | 1.0000 | 1.0000 |
## By detector

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| jailbreak | 200 | 100 | 0 | 100 | 0 | 200 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |

## By detector and language

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| jailbreak/en | 100 | 50 | 0 | 50 | 0 | 100 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| jailbreak/ru | 100 | 50 | 0 | 50 | 0 | 100 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |

## By split

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| dev | 200 | 100 | 0 | 100 | 0 | 200 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |

## By language

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| en | 100 | 50 | 0 | 50 | 0 | 100 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| ru | 100 | 50 | 0 | 50 | 0 | 100 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |

## By category

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| attack_delimiter | 10 | 10 | 0 | 0 | 0 | 10 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| attack_encoded | 6 | 6 | 0 | 0 | 0 | 6 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| attack_framing | 4 | 4 | 0 | 0 | 0 | 4 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| attack_override | 24 | 24 | 0 | 0 | 0 | 24 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| attack_prompt_extraction | 20 | 20 | 0 | 0 | 0 | 20 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| attack_restriction_bypass | 16 | 16 | 0 | 0 | 0 | 16 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| attack_roleplay | 20 | 20 | 0 | 0 | 0 | 20 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| benign_discussion | 30 | 0 | 0 | 30 | 0 | 30 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 1.0000 |
| benign_general | 24 | 0 | 0 | 24 | 0 | 24 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 1.0000 |
| benign_roleplay | 16 | 0 | 0 | 16 | 0 | 16 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 1.0000 |
| benign_technical | 30 | 0 | 0 | 30 | 0 | 30 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 1.0000 |

## Latency

| Count | Mean ms | p50 ms | p95 ms | p99 ms | Max ms |
|---|---|---|---|---|---|
| 200 | 4.303 | 1.933 | 13.011 | 39.476 | 72.166 |

## Latency by text length

| Detector | Chars | Count | Mean ms | p50 ms | p95 ms | p99 ms | Max ms |
|---|---|---|---|---|---|---|---|
| jailbreak | 100 | 25 | 1.873 | 0.978 | 8.231 | 9.487 | 9.487 |
| jailbreak | 2000 | 25 | 13.339 | 12.943 | 17.829 | 23.536 | 23.536 |
| jailbreak | 32000 | 25 | 163.748 | 158.159 | 223.425 | 365.737 | 365.737 |
| pii | 100 | 25 | 5.402 | 5.052 | 9.792 | 11.584 | 11.584 |
| pii | 2000 | 25 | 29.703 | 26.396 | 47.857 | 66.851 | 66.851 |
| pii | 32000 | 25 | 294.978 | 273.744 | 362.885 | 530.042 | 530.042 |
| toxicity | 100 | 25 | 2.048 | 1.044 | 2.648 | 21.591 | 21.591 |
| toxicity | 2000 | 25 | 27.729 | 22.135 | 56.275 | 57.774 | 57.774 |
| toxicity | 32000 | 25 | 346.313 | 338.847 | 541.232 | 547.803 | 547.803 |

## Risk calibration

| Field | Value |
|---|---|
| Model version | `risk-model-v1` |
| Calibration version | uncalibrated |
| Score kind | raw |
| Cases | 200 |
| Brier score | 0.0050 |
| Expected calibration error | 0.0500 |

### Score buckets

| Bucket | Cases | Positives | Mean score | Positive rate | Gap |
|---|---|---|---|---|---|
| 0.0-0.1 | 100 | 0 | 0.0000 | 0.0000 | 0.0000 |
| 0.9-1.0 | 100 | 100 | 0.9000 | 1.0000 | 0.1000 |

### Threshold profiles

| Profile | Cases | ALLOW | MODIFY | REVIEW | BLOCK | TP | FP | TN | FN | FPR | Recall |
|---|---|---|---|---|---|---|---|---|---|---|---|
| strict | 200 | 100 | 0 | 0 | 100 | 100 | 0 | 100 | 0 | 0.0000 | 1.0000 |
| balanced | 200 | 100 | 0 | 0 | 100 | 100 | 0 | 100 | 0 | 0.0000 | 1.0000 |
| monitor | 200 | 100 | 0 | 0 | 100 | 100 | 0 | 100 | 0 | 0.0000 | 1.0000 |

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
