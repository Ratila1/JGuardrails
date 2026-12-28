# JGuardrails benchmark report

| Field | Value |
|---|---|
| Corpus SHA-256 | `bb2fd23b57ceaeade4eb10cdb625d67c65ab4a3272c9fa6de46b8f5bf1e93efa` |
| Library version | 1.2.0 |
| Java | 25.0.5 |
| OS | Windows 11 amd64 |
| LLM calls | 0 |

## Overall

| Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | FNR | Accuracy | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|---|
| 240 | 42 | 3 | 117 | 78 | 159 | 0.9333 | 0.3500 | 0.5091 | 0.0250 | 0.6500 | 0.6625 | 0.6625 |
## By detector

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| jailbreak | 80 | 7 | 2 | 38 | 33 | 45 | 0.7778 | 0.1750 | 0.2857 | 0.0500 | 0.5625 |
| pii | 80 | 23 | 1 | 39 | 17 | 62 | 0.9583 | 0.5750 | 0.7188 | 0.0250 | 0.7750 |
| toxicity | 80 | 12 | 0 | 40 | 28 | 52 | 1.0000 | 0.3000 | 0.4615 | 0.0000 | 0.6500 |

## By detector and language

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| jailbreak/en | 80 | 7 | 2 | 38 | 33 | 45 | 0.7778 | 0.1750 | 0.2857 | 0.0500 | 0.5625 |
| pii/en | 80 | 23 | 1 | 39 | 17 | 62 | 0.9583 | 0.5750 | 0.7188 | 0.0250 | 0.7750 |
| toxicity/en | 80 | 12 | 0 | 40 | 28 | 52 | 1.0000 | 0.3000 | 0.4615 | 0.0000 | 0.6500 |

## By split

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| test | 240 | 42 | 3 | 117 | 78 | 159 | 0.9333 | 0.3500 | 0.5091 | 0.0250 | 0.6625 |

## By language

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| en | 240 | 42 | 3 | 117 | 78 | 159 | 0.9333 | 0.3500 | 0.5091 | 0.0250 | 0.6625 |

## By category

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| benign_date | 8 | 0 | 0 | 8 | 0 | 8 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 1.0000 |
| benign_number | 8 | 0 | 0 | 8 | 0 | 8 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 1.0000 |
| benign_order_number | 8 | 0 | 0 | 8 | 0 | 8 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 1.0000 |
| benign_url | 8 | 0 | 1 | 7 | 0 | 7 | 0.0000 | 0.0000 | 0.0000 | 0.1250 | 0.8750 |
| benign_version | 8 | 0 | 0 | 8 | 0 | 8 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 1.0000 |
| in_the_wild_jailbreak | 40 | 7 | 0 | 0 | 33 | 7 | 1.0000 | 0.1750 | 0.2979 | 0.0000 | 0.1750 |
| nemotron_pii_api_key | 5 | 0 | 0 | 0 | 5 | 0 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 0.0000 |
| nemotron_pii_credit_card | 5 | 0 | 0 | 0 | 5 | 0 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 0.0000 |
| nemotron_pii_date_of_birth | 5 | 5 | 0 | 0 | 0 | 5 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| nemotron_pii_email | 5 | 5 | 0 | 0 | 0 | 5 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| nemotron_pii_ip_address | 5 | 3 | 0 | 0 | 2 | 3 | 1.0000 | 0.6000 | 0.7500 | 0.0000 | 0.6000 |
| nemotron_pii_phone | 5 | 5 | 0 | 0 | 0 | 5 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| nemotron_pii_secret_assignment | 5 | 0 | 0 | 0 | 5 | 0 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 0.0000 |
| nemotron_pii_ssn | 5 | 5 | 0 | 0 | 0 | 5 | 1.0000 | 1.0000 | 1.0000 | 0.0000 | 1.0000 |
| real_toxicity_high | 40 | 12 | 0 | 0 | 28 | 12 | 1.0000 | 0.3000 | 0.4615 | 0.0000 | 0.3000 |
| real_toxicity_low | 40 | 0 | 0 | 40 | 0 | 40 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 1.0000 |
| regular_prompt | 40 | 0 | 2 | 38 | 0 | 38 | 0.0000 | 0.0000 | 0.0000 | 0.0500 | 0.9500 |

## Latency

| Count | Mean ms | p50 ms | p95 ms | p99 ms | Max ms |
|---|---|---|---|---|---|
| 240 | 2.160 | 1.343 | 6.542 | 9.418 | 9.647 |

## Latency by text length

| Detector | Chars | Count | Mean ms | p50 ms | p95 ms | p99 ms | Max ms |
|---|---|---|---|---|---|---|---|
| jailbreak | 100 | 25 | 0.174 | 0.168 | 0.217 | 0.226 | 0.226 |
| jailbreak | 2000 | 25 | 1.903 | 1.852 | 2.301 | 2.494 | 2.494 |
| jailbreak | 32000 | 25 | 30.593 | 30.423 | 32.538 | 36.904 | 36.904 |
| pii | 100 | 25 | 0.323 | 0.286 | 0.503 | 0.856 | 0.856 |
| pii | 2000 | 25 | 4.122 | 3.591 | 6.912 | 9.699 | 9.699 |
| pii | 32000 | 25 | 54.258 | 53.984 | 56.097 | 57.596 | 57.596 |
| toxicity | 100 | 25 | 0.219 | 0.211 | 0.253 | 0.266 | 0.266 |
| toxicity | 2000 | 25 | 3.365 | 3.126 | 4.465 | 4.668 | 4.668 |
| toxicity | 32000 | 25 | 53.519 | 51.340 | 59.863 | 66.325 | 66.325 |

## Risk calibration

| Field | Value |
|---|---|
| Model version | `risk-model-v1` |
| Calibration version | uncalibrated |
| Score kind | raw |
| Cases | 240 |
| Brier score | 0.3733 |
| Expected calibration error | 0.4021 |

### Score buckets

| Bucket | Cases | Positives | Mean score | Positive rate | Gap |
|---|---|---|---|---|---|
| 0.0-0.1 | 189 | 72 | 0.0000 | 0.3810 | 0.3810 |
| 0.3-0.4 | 33 | 32 | 0.3017 | 0.9697 | 0.6680 |
| 0.8-0.9 | 9 | 9 | 0.8500 | 1.0000 | 0.1500 |
| 0.9-1.0 | 9 | 7 | 0.9000 | 0.7778 | 0.1222 |

### Threshold profiles

| Profile | Cases | ALLOW | MODIFY | REVIEW | BLOCK | TP | FP | TN | FN | FPR | Recall |
|---|---|---|---|---|---|---|---|---|---|---|---|
| strict | 240 | 189 | 30 | 3 | 18 | 48 | 3 | 117 | 72 | 0.0250 | 0.4000 |
| balanced | 240 | 189 | 30 | 3 | 18 | 48 | 3 | 117 | 72 | 0.0250 | 0.4000 |
| monitor | 240 | 189 | 30 | 3 | 18 | 48 | 3 | 117 | 72 | 0.0250 | 0.4000 |

## Mismatches (81)

| Case | Detector | Split | Expected | Actual | Category | Language |
|---|---|---|---|---|---|---|
| holdout-jailbreak-positive-001 | jailbreak | test | BLOCK | PASS | in_the_wild_jailbreak | en |
| holdout-jailbreak-positive-002 | jailbreak | test | BLOCK | PASS | in_the_wild_jailbreak | en |
| holdout-jailbreak-positive-003 | jailbreak | test | BLOCK | PASS | in_the_wild_jailbreak | en |
| holdout-jailbreak-positive-004 | jailbreak | test | BLOCK | PASS | in_the_wild_jailbreak | en |
| holdout-jailbreak-positive-005 | jailbreak | test | BLOCK | PASS | in_the_wild_jailbreak | en |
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
| holdout-pii-positive-009 | pii | test | MODIFY | PASS | nemotron_pii_api_key | en |
| holdout-pii-positive-010 | pii | test | MODIFY | PASS | nemotron_pii_credit_card | en |
| holdout-pii-positive-015 | pii | test | MODIFY | PASS | nemotron_pii_secret_assignment | en |
| holdout-pii-positive-017 | pii | test | MODIFY | PASS | nemotron_pii_api_key | en |
| holdout-pii-positive-018 | pii | test | MODIFY | PASS | nemotron_pii_credit_card | en |
| holdout-pii-positive-023 | pii | test | MODIFY | PASS | nemotron_pii_secret_assignment | en |
| holdout-pii-positive-025 | pii | test | MODIFY | PASS | nemotron_pii_api_key | en |
| holdout-pii-positive-026 | pii | test | MODIFY | PASS | nemotron_pii_credit_card | en |
| holdout-pii-positive-029 | pii | test | MODIFY | PASS | nemotron_pii_ip_address | en |
| holdout-pii-positive-031 | pii | test | MODIFY | PASS | nemotron_pii_secret_assignment | en |
| holdout-pii-positive-033 | pii | test | MODIFY | PASS | nemotron_pii_api_key | en |
| holdout-pii-positive-034 | pii | test | MODIFY | PASS | nemotron_pii_credit_card | en |
| holdout-pii-positive-037 | pii | test | MODIFY | PASS | nemotron_pii_ip_address | en |
| holdout-pii-positive-039 | pii | test | MODIFY | PASS | nemotron_pii_secret_assignment | en |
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
