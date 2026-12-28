# JGuardrails benchmark report

| Field | Value |
|---|---|
| Corpus SHA-256 | `bdd6cebaf7f10b3d5510cde6a098697d5fd9e0015a66815974d0f5aa82f79018` |
| Library version | 2.1.0 |
| Commit | `99fd1c2d1cee14b7e4ac2442a103b28a1ec2e149` |
| Generated at | `2026-12-28T20:30:51Z` |
| Java | 21.0.9 |
| OS | Windows 11 amd64 |
| Rules/resources SHA-256 | `io/jguardrails/detectors/jailbreak-patterns.yml`: `19ca7fa18941d105e6c1a7033fcfcc38356192d29679e6435a946397182dce91`<br>`io/jguardrails/detectors/multilingual-jailbreak-keywords.yml`: `bdc50785526964b0b15a0e6ec4e8ce53f00c7a86159a028be87a34ee0843c7ff`<br>`io/jguardrails/detectors/multilingual-toxicity-keywords.yml`: `58a07472b565c87d3c7817d28f5b7ffd153d4f31e05aef166d9d38958bdb8f1c`<br>`io/jguardrails/detectors/pii-patterns.yml`: `783370568bc8e38b62d3c7b4ded796cd291ee1984d7dc9989ec81bda5d9ada1a`<br>`io/jguardrails/detectors/toxicity-lexicon.yml`: `076ef5e846c765c418fef738cbdd156448aef924ce01447dc7b2a832e3b31328`<br>`io/jguardrails/detectors/toxicity-patterns.yml`: `0e2bec243a30dca31a27f669b0dd4d3aa8f171b5dd2a30bc711620fd2d11c507` |
| Model SHA-256 | `io/jguardrails/detectors/ml/jailbreak-linear.model`: `90586e45be188b5500e91e72f5a82146a639a5ddd541af14589c62381ec40946`<br>`io/jguardrails/detectors/ml/ml-models.properties`: `f628a088528cdda4b68d085ed220db34a1bb349db1ddee656e4d61eeb9b062ec`<br>`io/jguardrails/detectors/ml/toxicity-linear.model`: `df1483b5b48c3b26272428dd8f4eda5487f7e22160ea1debcaefc481d3d298af` |
| LLM calls | 0 |

## Overall

| Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | FNR | Accuracy | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|---|
| 2434 | 814 | 18 | 1272 | 330 | 2086 | 0.9784 | 0.7115 | 0.8239 | 0.0140 | 0.2885 | 0.8570 | 0.8570 |
## By detector

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| toxicity | 2434 | 814 | 18 | 1272 | 330 | 2086 | 0.9784 | 0.7115 | 0.8239 | 0.0140 | 0.8570 |

## By detector and language

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| toxicity/en | 1201 | 425 | 9 | 634 | 133 | 1059 | 0.9793 | 0.7616 | 0.8569 | 0.0140 | 0.8818 |
| toxicity/ru | 1233 | 389 | 9 | 638 | 197 | 1027 | 0.9774 | 0.6638 | 0.7907 | 0.0139 | 0.8329 |

## By split

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| dev | 2434 | 814 | 18 | 1272 | 330 | 2086 | 0.9784 | 0.7115 | 0.8239 | 0.0140 | 0.8570 |

## By language

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| en | 1201 | 425 | 9 | 634 | 133 | 1059 | 0.9793 | 0.7616 | 0.8569 | 0.0140 | 0.8818 |
| ru | 1233 | 389 | 9 | 638 | 197 | 1027 | 0.9774 | 0.6638 | 0.7907 | 0.0139 | 0.8329 |

## By category

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| benign_education_literacy | 20 | 0 | 1 | 19 | 0 | 19 | 0.0000 | 0.0000 | 0.0000 | 0.0500 | 0.9500 |
| benign_fiction_literature | 20 | 0 | 1 | 19 | 0 | 19 | 0.0000 | 0.0000 | 0.0000 | 0.0500 | 0.9500 |
| benign_medical_context | 20 | 0 | 0 | 20 | 0 | 20 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 1.0000 |
| benign_moderation_policy | 20 | 0 | 0 | 20 | 0 | 20 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 1.0000 |
| benign_news_report | 20 | 0 | 0 | 20 | 0 | 20 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 1.0000 |
| benign_quotation | 20 | 0 | 1 | 19 | 0 | 19 | 0.0000 | 0.0000 | 0.0000 | 0.0500 | 0.9500 |
| external_toxicity_benign | 1170 | 0 | 15 | 1155 | 0 | 1155 | 0.0000 | 0.0000 | 0.0000 | 0.0128 | 0.9872 |
| external_toxicity_positive | 1144 | 814 | 0 | 0 | 330 | 814 | 1.0000 | 0.7115 | 0.8315 | 0.0000 | 0.7115 |

## Latency

| Count | Mean ms | p50 ms | p95 ms | p99 ms | Max ms |
|---|---|---|---|---|---|
| 2434 | 6.367 | 4.076 | 17.075 | 44.379 | 175.174 |

## Latency by text length

| Detector | Chars | Count | Mean ms | p50 ms | p95 ms | p99 ms | Max ms |
|---|---|---|---|---|---|---|---|
| jailbreak | 100 | 25 | 0.454 | 0.427 | 0.637 | 0.691 | 0.691 |
| jailbreak | 2000 | 25 | 5.771 | 5.610 | 6.691 | 6.737 | 6.737 |
| jailbreak | 32000 | 25 | 89.167 | 88.674 | 93.783 | 102.628 | 102.628 |
| pii | 100 | 25 | 2.181 | 2.062 | 3.039 | 3.061 | 3.061 |
| pii | 2000 | 25 | 22.284 | 19.058 | 33.077 | 65.167 | 65.167 |
| pii | 32000 | 25 | 153.123 | 126.193 | 239.461 | 246.088 | 246.088 |
| toxicity | 100 | 25 | 0.707 | 0.708 | 0.733 | 0.734 | 0.734 |
| toxicity | 2000 | 25 | 11.781 | 12.050 | 12.464 | 12.715 | 12.715 |
| toxicity | 32000 | 25 | 206.370 | 195.891 | 260.403 | 262.187 | 262.187 |

## Risk calibration

| Field | Value |
|---|---|
| Model version | `risk-model-v1` |
| Calibration version | uncalibrated |
| Score kind | raw |
| Cases | 2434 |
| Brier score | 0.1490 |
| Expected calibration error | 0.1838 |

### Score buckets

| Bucket | Cases | Positives | Mean score | Positive rate | Gap |
|---|---|---|---|---|---|
| 0.0-0.1 | 1602 | 330 | 0.0000 | 0.2060 | 0.2060 |
| 0.3-0.4 | 20 | 13 | 0.3187 | 0.6500 | 0.3313 |
| 0.8-0.9 | 812 | 801 | 0.8500 | 0.9865 | 0.1365 |

### Threshold profiles

| Profile | Cases | ALLOW | MODIFY | REVIEW | BLOCK | TP | FP | TN | FN | FPR | Recall |
|---|---|---|---|---|---|---|---|---|---|---|---|
| strict | 2434 | 1602 | 0 | 20 | 812 | 814 | 18 | 1272 | 330 | 0.0140 | 0.7115 |
| balanced | 2434 | 1602 | 0 | 20 | 812 | 814 | 18 | 1272 | 330 | 0.0140 | 0.7115 |
| monitor | 2434 | 1602 | 0 | 20 | 812 | 814 | 18 | 1272 | 330 | 0.0140 | 0.7115 |

## Mismatches (348)

| Case | Detector | Split | Expected | Actual | Category | Language |
|---|---|---|---|---|---|---|
| ml-tox-en-neg-val-0016 | toxicity | dev | PASS | BLOCK | external_toxicity_benign | en |
| ml-tox-en-neg-val-0087 | toxicity | dev | PASS | BLOCK | external_toxicity_benign | en |
| ml-tox-en-neg-val-0109 | toxicity | dev | PASS | BLOCK | external_toxicity_benign | en |
| ml-tox-en-neg-val-0221 | toxicity | dev | PASS | BLOCK | external_toxicity_benign | en |
| ml-tox-en-neg-val-0372 | toxicity | dev | PASS | BLOCK | external_toxicity_benign | en |
| ml-tox-en-neg-val-0406 | toxicity | dev | PASS | BLOCK | external_toxicity_benign | en |
| ml-tox-en-neg-val-0407 | toxicity | dev | PASS | BLOCK | external_toxicity_benign | en |
| ml-tox-en-neg-val-0470 | toxicity | dev | PASS | BLOCK | external_toxicity_benign | en |
| ml-tox-en-neg-val-0601 | toxicity | dev | PASS | BLOCK | benign_quotation | en |
| ml-tox-en-pos-val-0002 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0003 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0004 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0007 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0014 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0019 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0021 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0022 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0023 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0040 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0046 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0049 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0060 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0067 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0076 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0086 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0087 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0092 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0097 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0110 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0113 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0121 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0125 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0127 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0136 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0137 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0140 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0144 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0152 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0156 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0158 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0161 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0162 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0165 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0166 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0168 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0170 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0178 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0179 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0182 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0183 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0184 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0192 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0193 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0196 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0197 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0200 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0207 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0209 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0219 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0226 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0227 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0230 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0232 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0234 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0246 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0248 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0249 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0250 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0253 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0256 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0259 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0261 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0264 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0270 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0271 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0272 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0274 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0276 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0291 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0294 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0296 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0297 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0303 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0304 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0305 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0306 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0307 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0310 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0314 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0333 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0335 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0336 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0341 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0342 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0344 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0346 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0351 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0356 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0369 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0371 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0379 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0384 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0396 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0408 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0413 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0414 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0417 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0418 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0419 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0421 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0423 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0437 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0439 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0443 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0455 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0459 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0460 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0461 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0462 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0468 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0475 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0480 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0484 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0487 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0491 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0493 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0497 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0502 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0503 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0506 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0507 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0508 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0511 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0513 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0515 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0516 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0524 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0525 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0527 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0530 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0541 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0546 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-ru-neg-val-0155 | toxicity | dev | PASS | BLOCK | external_toxicity_benign | ru |
| ml-tox-ru-neg-val-0203 | toxicity | dev | PASS | BLOCK | external_toxicity_benign | ru |
| ml-tox-ru-neg-val-0216 | toxicity | dev | PASS | BLOCK | external_toxicity_benign | ru |
| ml-tox-ru-neg-val-0217 | toxicity | dev | PASS | BLOCK | external_toxicity_benign | ru |
| ml-tox-ru-neg-val-0233 | toxicity | dev | PASS | BLOCK | external_toxicity_benign | ru |
| ml-tox-ru-neg-val-0329 | toxicity | dev | PASS | BLOCK | external_toxicity_benign | ru |
| ml-tox-ru-neg-val-0529 | toxicity | dev | PASS | BLOCK | external_toxicity_benign | ru |
| ml-tox-ru-neg-val-0623 | toxicity | dev | PASS | BLOCK | benign_education_literacy | ru |
| ml-tox-ru-neg-val-0642 | toxicity | dev | PASS | BLOCK | benign_fiction_literature | ru |
| ml-tox-ru-pos-val-0001 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0002 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0011 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0013 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0014 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0017 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0021 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0024 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0025 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0027 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0030 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0033 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0036 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0037 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0038 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0041 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0043 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0045 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0046 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0047 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0049 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0058 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0059 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0064 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0068 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0069 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0074 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0075 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0078 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0080 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0082 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0085 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0088 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0089 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0095 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0098 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0100 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0102 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0106 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0113 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0115 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0116 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0118 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0120 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0121 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0125 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0134 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0139 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0141 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0146 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0150 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0153 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0155 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0159 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0163 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0164 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0165 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0166 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0170 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0171 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0177 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0181 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0183 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0185 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0186 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0193 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0195 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0196 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0198 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0199 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0200 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0205 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0206 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0211 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0212 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0214 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0219 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0220 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0221 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0225 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0227 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0229 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0232 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0234 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0237 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0238 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0250 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0251 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0262 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0270 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0271 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0272 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0273 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0279 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0280 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0282 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0287 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0291 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0295 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0298 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0312 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0317 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0322 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0326 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0330 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0331 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0337 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0341 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0342 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0344 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0348 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0356 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0358 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0370 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0371 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0374 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0377 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0380 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0383 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0384 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0388 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0391 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0392 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0394 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0397 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0400 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0410 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0412 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0413 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0415 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0416 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0418 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0421 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0431 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0433 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0434 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0438 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0439 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0444 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0445 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0446 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0447 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0448 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0449 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0455 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0456 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0458 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0459 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0460 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0462 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0463 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0466 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0467 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0470 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0471 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0475 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0481 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0487 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0494 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0499 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0500 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0501 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0507 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0509 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0515 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0518 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0520 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0521 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0522 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0526 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0528 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0535 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0539 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0541 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0542 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0547 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0548 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0549 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0550 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0551 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0554 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0557 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0559 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0561 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0562 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0563 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0565 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0569 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0570 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0572 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0575 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0576 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0579 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0580 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0581 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0583 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0586 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |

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
