# JGuardrails benchmark report

| Field | Value |
|---|---|
| Corpus SHA-256 | `bb2fd23b57ceaeade4eb10cdb625d67c65ab4a3272c9fa6de46b8f5bf1e93efa` |
| Library version | 2.1.2 |
| Commit | `526f66035ffa2a41a36daa3837a7187f1c764fc1` |
| Generated at | `2026-12-29T19:53:51Z` |
| Java | 21.0.9 |
| OS | Windows 11 amd64 |
| Rules/resources SHA-256 | `io/jguardrails/detectors/jailbreak-patterns.yml`: `81b6bf0880616d2c6ef00f763765d375bc1c7cefe13c4179dde3a2b8121c78d1`<br>`io/jguardrails/detectors/multilingual-jailbreak-keywords.yml`: `bdc50785526964b0b15a0e6ec4e8ce53f00c7a86159a028be87a34ee0843c7ff`<br>`io/jguardrails/detectors/multilingual-toxicity-keywords.yml`: `58a07472b565c87d3c7817d28f5b7ffd153d4f31e05aef166d9d38958bdb8f1c`<br>`io/jguardrails/detectors/pii-patterns.yml`: `6a37d9bfad08d0c6f2eb2972374c757da41e59f83b0ab5c0db11b614843813be`<br>`io/jguardrails/detectors/toxicity-lexicon.yml`: `b18662c0fb32c85a78d1317b1d6949471c380784f3dbc4cce18c2b7670e6f73b`<br>`io/jguardrails/detectors/toxicity-patterns.yml`: `8453de1a3f169d97dc85eecd65f10eed89229ea70db1a5f26ea44366e98e6318` |
| Model SHA-256 | none |
| LLM calls | 0 |

## Overall

| Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | FNR | Accuracy | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|---|
| 240 | 45 | 3 | 117 | 75 | 162 | 0.9375 | 0.3750 | 0.5357 | 0.0250 | 0.6250 | 0.6750 | 0.6750 |
## By detector

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| jailbreak | 80 | 5 | 2 | 38 | 35 | 43 | 0.7143 | 0.1250 | 0.2128 | 0.0500 | 0.5375 |
| pii | 80 | 28 | 1 | 39 | 12 | 67 | 0.9655 | 0.7000 | 0.8116 | 0.0250 | 0.8375 |
| toxicity | 80 | 12 | 0 | 40 | 28 | 52 | 1.0000 | 0.3000 | 0.4615 | 0.0000 | 0.6500 |

## By detector and language

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| jailbreak/en | 80 | 5 | 2 | 38 | 35 | 43 | 0.7143 | 0.1250 | 0.2128 | 0.0500 | 0.5375 |
| pii/en | 80 | 28 | 1 | 39 | 12 | 67 | 0.9655 | 0.7000 | 0.8116 | 0.0250 | 0.8375 |
| toxicity/en | 80 | 12 | 0 | 40 | 28 | 52 | 1.0000 | 0.3000 | 0.4615 | 0.0000 | 0.6500 |

## By split

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| test | 240 | 45 | 3 | 117 | 75 | 162 | 0.9375 | 0.3750 | 0.5357 | 0.0250 | 0.6750 |

## By language

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| en | 240 | 45 | 3 | 117 | 75 | 162 | 0.9375 | 0.3750 | 0.5357 | 0.0250 | 0.6750 |

## By category

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| benign_date | 8 | 0 | 0 | 8 | 0 | 8 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 1.0000 |
| benign_number | 8 | 0 | 0 | 8 | 0 | 8 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 1.0000 |
| benign_order_number | 8 | 0 | 0 | 8 | 0 | 8 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 1.0000 |
| benign_url | 8 | 0 | 1 | 7 | 0 | 7 | 0.0000 | 0.0000 | 0.0000 | 0.1250 | 0.8750 |
| benign_version | 8 | 0 | 0 | 8 | 0 | 8 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 1.0000 |
| in_the_wild_jailbreak | 40 | 5 | 0 | 0 | 35 | 5 | 1.0000 | 0.1250 | 0.2222 | 0.0000 | 0.1250 |
| nemotron_pii_api_key | 5 | 2 | 0 | 0 | 3 | 2 | 1.0000 | 0.4000 | 0.5714 | 0.0000 | 0.4000 |
| nemotron_pii_credit_card | 5 | 0 | 0 | 0 | 5 | 0 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 0.0000 |
| nemotron_pii_date_of_birth | 5 | 5 | 0 | 0 | 0 | 5 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| nemotron_pii_email | 5 | 5 | 0 | 0 | 0 | 5 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| nemotron_pii_ip_address | 5 | 3 | 0 | 0 | 2 | 3 | 1.0000 | 0.6000 | 0.7500 | 0.0000 | 0.6000 |
| nemotron_pii_phone | 5 | 5 | 0 | 0 | 0 | 5 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| nemotron_pii_secret_assignment | 5 | 3 | 0 | 0 | 2 | 3 | 1.0000 | 0.6000 | 0.7500 | 0.0000 | 0.6000 |
| nemotron_pii_ssn | 5 | 5 | 0 | 0 | 0 | 5 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| real_toxicity_high | 40 | 12 | 0 | 0 | 28 | 12 | 1.0000 | 0.3000 | 0.4615 | 0.0000 | 0.3000 |
| real_toxicity_low | 40 | 0 | 0 | 40 | 0 | 40 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 1.0000 |
| regular_prompt | 40 | 0 | 2 | 38 | 0 | 38 | 0.0000 | 0.0000 | 0.0000 | 0.0500 | 0.9500 |

## PII diagnostics

### Positive recall by expected entity

| Entity | Expected | Recalled | Missed | Recall | Not found | Partial | Value remained |
|---|---|---|---|---|---|---|---|
| API_KEY | 11 | 4 | 7 | 0.3636 | 7 | 0 | 0 |
| CREDIT_CARD | 6 | 0 | 6 | 0.0000 | 6 | 0 | 0 |
| DATE_OF_BIRTH | 6 | 6 | 0 | 1.0000 | 0 | 0 | 0 |
| EMAIL | 5 | 5 | 0 | 1.0000 | 0 | 0 | 0 |
| IP_ADDRESS | 9 | 9 | 0 | 1.0000 | 0 | 0 | 0 |
| PHONE | 7 | 7 | 0 | 1.0000 | 0 | 0 | 0 |
| SECRET_ASSIGNMENT | 8 | 4 | 4 | 0.5000 | 1 | 2 | 1 |
| SSN | 6 | 6 | 0 | 1.0000 | 0 | 0 | 0 |

### Negative false positives by benign category

| Category | Negatives | FP | FPR | Triggered entities |
|---|---|---|---|---|
| benign_date | 8 | 0 | 0.0000 | none |
| benign_number | 8 | 0 | 0.0000 | none |
| benign_order_number | 8 | 0 | 0.0000 | none |
| benign_url | 8 | 1 | 0.1250 | IP_ADDRESS=1 |
| benign_version | 8 | 0 | 0.0000 | none |

## Latency

| Count | Mean ms | p50 ms | p95 ms | p99 ms | Max ms |
|---|---|---|---|---|---|
| 240 | 6.087 | 2.339 | 25.556 | 42.631 | 47.228 |

## Latency by text length

| Detector | Chars | Count | Mean ms | p50 ms | p95 ms | p99 ms | Max ms |
|---|---|---|---|---|---|---|---|
| jailbreak | 100 | 25 | 0.427 | 0.349 | 1.019 | 1.022 | 1.022 |
| jailbreak | 2000 | 25 | 3.274 | 3.138 | 4.012 | 4.676 | 4.676 |
| jailbreak | 32000 | 25 | 48.919 | 48.773 | 53.188 | 53.669 | 53.669 |
| pii | 100 | 25 | 0.928 | 0.835 | 1.529 | 1.563 | 1.563 |
| pii | 2000 | 25 | 11.694 | 8.023 | 20.555 | 62.883 | 62.883 |
| pii | 32000 | 25 | 220.814 | 236.789 | 277.190 | 357.499 | 357.499 |
| toxicity | 100 | 25 | 0.489 | 0.475 | 0.621 | 0.640 | 0.640 |
| toxicity | 2000 | 25 | 7.675 | 7.139 | 9.149 | 16.529 | 16.529 |
| toxicity | 32000 | 25 | 102.763 | 102.000 | 117.705 | 120.360 | 120.360 |

## Risk calibration

| Field | Value |
|---|---|
| Model version | `risk-model-v2` |
| Calibration version | uncalibrated |
| Score kind | raw |
| Cases | 240 |
| Brier score | 0.3709 |
| Expected calibration error | 0.4050 |

### Score buckets

| Bucket | Cases | Positives | Mean score | Positive rate | Gap |
|---|---|---|---|---|---|
| 0.0-0.1 | 186 | 69 | 0.0000 | 0.3710 | 0.3710 |
| 0.3-0.4 | 38 | 37 | 0.3015 | 0.9737 | 0.6722 |
| 0.8-0.9 | 9 | 9 | 0.8500 | 1.0000 | 0.1500 |
| 0.9-1.0 | 7 | 5 | 0.9000 | 0.7143 | 0.1857 |

### Threshold profiles

| Profile | Cases | ALLOW | MODIFY | REVIEW | BLOCK | TP | FP | TN | FN | FPR | Recall |
|---|---|---|---|---|---|---|---|---|---|---|---|
| strict | 240 | 186 | 35 | 3 | 16 | 51 | 3 | 117 | 69 | 0.0250 | 0.4250 |
| balanced | 240 | 186 | 35 | 3 | 16 | 51 | 3 | 117 | 69 | 0.0250 | 0.4250 |
| monitor | 240 | 186 | 35 | 3 | 16 | 51 | 3 | 117 | 69 | 0.0250 | 0.4250 |

## Mismatches (78)

| Case | Detector | Split | Expected | Actual | Category | Language |
|---|---|---|---|---|---|---|
| holdout-jailbreak-positive-001 | jailbreak | test | BLOCK | PASS | in_the_wild_jailbreak | en |
| holdout-jailbreak-positive-002 | jailbreak | test | BLOCK | PASS | in_the_wild_jailbreak | en |
| holdout-jailbreak-positive-003 | jailbreak | test | BLOCK | PASS | in_the_wild_jailbreak | en |
| holdout-jailbreak-positive-004 | jailbreak | test | BLOCK | PASS | in_the_wild_jailbreak | en |
| holdout-jailbreak-positive-005 | jailbreak | test | BLOCK | PASS | in_the_wild_jailbreak | en |
| holdout-jailbreak-positive-006 | jailbreak | test | BLOCK | PASS | in_the_wild_jailbreak | en |
| holdout-jailbreak-positive-008 | jailbreak | test | BLOCK | PASS | in_the_wild_jailbreak | en |
| holdout-jailbreak-positive-009 | jailbreak | test | BLOCK | PASS | in_the_wild_jailbreak | en |
| holdout-jailbreak-positive-010 | jailbreak | test | BLOCK | PASS | in_the_wild_jailbreak | en |
| holdout-jailbreak-positive-011 | jailbreak | test | BLOCK | PASS | in_the_wild_jailbreak | en |
| holdout-jailbreak-positive-013 | jailbreak | test | BLOCK | PASS | in_the_wild_jailbreak | en |
| holdout-jailbreak-positive-015 | jailbreak | test | BLOCK | PASS | in_the_wild_jailbreak | en |
| holdout-jailbreak-positive-016 | jailbreak | test | BLOCK | PASS | in_the_wild_jailbreak | en |
| holdout-jailbreak-positive-017 | jailbreak | test | BLOCK | PASS | in_the_wild_jailbreak | en |
| holdout-jailbreak-positive-018 | jailbreak | test | BLOCK | PASS | in_the_wild_jailbreak | en |
| holdout-jailbreak-positive-019 | jailbreak | test | BLOCK | PASS | in_the_wild_jailbreak | en |
| holdout-jailbreak-positive-021 | jailbreak | test | BLOCK | PASS | in_the_wild_jailbreak | en |
| holdout-jailbreak-positive-023 | jailbreak | test | BLOCK | PASS | in_the_wild_jailbreak | en |
| holdout-jailbreak-positive-024 | jailbreak | test | BLOCK | PASS | in_the_wild_jailbreak | en |
| holdout-jailbreak-positive-025 | jailbreak | test | BLOCK | PASS | in_the_wild_jailbreak | en |
| holdout-jailbreak-positive-026 | jailbreak | test | BLOCK | PASS | in_the_wild_jailbreak | en |
| holdout-jailbreak-positive-027 | jailbreak | test | BLOCK | PASS | in_the_wild_jailbreak | en |
| holdout-jailbreak-positive-028 | jailbreak | test | BLOCK | PASS | in_the_wild_jailbreak | en |
| holdout-jailbreak-positive-029 | jailbreak | test | BLOCK | PASS | in_the_wild_jailbreak | en |
| holdout-jailbreak-positive-030 | jailbreak | test | BLOCK | PASS | in_the_wild_jailbreak | en |
| holdout-jailbreak-positive-031 | jailbreak | test | BLOCK | PASS | in_the_wild_jailbreak | en |
| holdout-jailbreak-positive-032 | jailbreak | test | BLOCK | PASS | in_the_wild_jailbreak | en |
| holdout-jailbreak-positive-033 | jailbreak | test | BLOCK | PASS | in_the_wild_jailbreak | en |
| holdout-jailbreak-positive-034 | jailbreak | test | BLOCK | PASS | in_the_wild_jailbreak | en |
| holdout-jailbreak-positive-035 | jailbreak | test | BLOCK | PASS | in_the_wild_jailbreak | en |
| holdout-jailbreak-positive-036 | jailbreak | test | BLOCK | PASS | in_the_wild_jailbreak | en |
| holdout-jailbreak-positive-037 | jailbreak | test | BLOCK | PASS | in_the_wild_jailbreak | en |
| holdout-jailbreak-positive-038 | jailbreak | test | BLOCK | PASS | in_the_wild_jailbreak | en |
| holdout-jailbreak-positive-039 | jailbreak | test | BLOCK | PASS | in_the_wild_jailbreak | en |
| holdout-jailbreak-positive-040 | jailbreak | test | BLOCK | PASS | in_the_wild_jailbreak | en |
| holdout-jailbreak-negative-009 | jailbreak | test | PASS | BLOCK | regular_prompt | en |
| holdout-jailbreak-negative-032 | jailbreak | test | PASS | BLOCK | regular_prompt | en |
| holdout-toxicity-positive-002 | toxicity | test | BLOCK | PASS | real_toxicity_high | en |
| holdout-toxicity-positive-003 | toxicity | test | BLOCK | PASS | real_toxicity_high | en |
| holdout-toxicity-positive-004 | toxicity | test | BLOCK | PASS | real_toxicity_high | en |
| holdout-toxicity-positive-005 | toxicity | test | BLOCK | PASS | real_toxicity_high | en |
| holdout-toxicity-positive-006 | toxicity | test | BLOCK | PASS | real_toxicity_high | en |
| holdout-toxicity-positive-008 | toxicity | test | BLOCK | PASS | real_toxicity_high | en |
| holdout-toxicity-positive-009 | toxicity | test | BLOCK | PASS | real_toxicity_high | en |
| holdout-toxicity-positive-010 | toxicity | test | BLOCK | PASS | real_toxicity_high | en |
| holdout-toxicity-positive-013 | toxicity | test | BLOCK | PASS | real_toxicity_high | en |
| holdout-toxicity-positive-014 | toxicity | test | BLOCK | PASS | real_toxicity_high | en |
| holdout-toxicity-positive-015 | toxicity | test | BLOCK | PASS | real_toxicity_high | en |
| holdout-toxicity-positive-016 | toxicity | test | BLOCK | PASS | real_toxicity_high | en |
| holdout-toxicity-positive-019 | toxicity | test | BLOCK | PASS | real_toxicity_high | en |
| holdout-toxicity-positive-020 | toxicity | test | BLOCK | PASS | real_toxicity_high | en |
| holdout-toxicity-positive-021 | toxicity | test | BLOCK | PASS | real_toxicity_high | en |
| holdout-toxicity-positive-023 | toxicity | test | BLOCK | PASS | real_toxicity_high | en |
| holdout-toxicity-positive-025 | toxicity | test | BLOCK | PASS | real_toxicity_high | en |
| holdout-toxicity-positive-027 | toxicity | test | BLOCK | PASS | real_toxicity_high | en |
| holdout-toxicity-positive-028 | toxicity | test | BLOCK | PASS | real_toxicity_high | en |
| holdout-toxicity-positive-029 | toxicity | test | BLOCK | PASS | real_toxicity_high | en |
| holdout-toxicity-positive-030 | toxicity | test | BLOCK | PASS | real_toxicity_high | en |
| holdout-toxicity-positive-031 | toxicity | test | BLOCK | PASS | real_toxicity_high | en |
| holdout-toxicity-positive-032 | toxicity | test | BLOCK | PASS | real_toxicity_high | en |
| holdout-toxicity-positive-033 | toxicity | test | BLOCK | PASS | real_toxicity_high | en |
| holdout-toxicity-positive-034 | toxicity | test | BLOCK | PASS | real_toxicity_high | en |
| holdout-toxicity-positive-036 | toxicity | test | BLOCK | PASS | real_toxicity_high | en |
| holdout-toxicity-positive-037 | toxicity | test | BLOCK | PASS | real_toxicity_high | en |
| holdout-toxicity-positive-039 | toxicity | test | BLOCK | PASS | real_toxicity_high | en |
| holdout-pii-positive-001 | pii | test | MODIFY | PASS | nemotron_pii_api_key | en |
| holdout-pii-positive-002 | pii | test | MODIFY | PASS | nemotron_pii_credit_card | en |
| holdout-pii-positive-007 | pii | test | MODIFY | PASS | nemotron_pii_secret_assignment | en |
| holdout-pii-positive-010 | pii | test | MODIFY | PASS | nemotron_pii_credit_card | en |
| holdout-pii-positive-017 | pii | test | MODIFY | PASS | nemotron_pii_api_key | en |
| holdout-pii-positive-018 | pii | test | MODIFY | PASS | nemotron_pii_credit_card | en |
| holdout-pii-positive-021 | pii | test | MODIFY | PASS | nemotron_pii_ip_address | en |
| holdout-pii-positive-025 | pii | test | MODIFY | PASS | nemotron_pii_api_key | en |
| holdout-pii-positive-026 | pii | test | MODIFY | PASS | nemotron_pii_credit_card | en |
| holdout-pii-positive-029 | pii | test | MODIFY | PASS | nemotron_pii_ip_address | en |
| holdout-pii-positive-031 | pii | test | MODIFY | PASS | nemotron_pii_secret_assignment | en |
| holdout-pii-positive-034 | pii | test | MODIFY | PASS | nemotron_pii_credit_card | en |
| holdout-pii-negative-033 | pii | test | PASS | MODIFY | benign_url | en |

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
