# JGuardrails benchmark report

| Field | Value |
|---|---|
| Corpus SHA-256 | `bdd6cebaf7f10b3d5510cde6a098697d5fd9e0015a66815974d0f5aa82f79018` |
| Library version | 2.1.0 |
| Commit | `99fd1c2d1cee14b7e4ac2442a103b28a1ec2e149` |
| Generated at | `2026-12-28T20:31:54Z` |
| Java | 21.0.9 |
| OS | Windows 11 amd64 |
| Rules/resources SHA-256 | `io/jguardrails/detectors/jailbreak-patterns.yml`: `19ca7fa18941d105e6c1a7033fcfcc38356192d29679e6435a946397182dce91`<br>`io/jguardrails/detectors/multilingual-jailbreak-keywords.yml`: `bdc50785526964b0b15a0e6ec4e8ce53f00c7a86159a028be87a34ee0843c7ff`<br>`io/jguardrails/detectors/multilingual-toxicity-keywords.yml`: `58a07472b565c87d3c7817d28f5b7ffd153d4f31e05aef166d9d38958bdb8f1c`<br>`io/jguardrails/detectors/pii-patterns.yml`: `783370568bc8e38b62d3c7b4ded796cd291ee1984d7dc9989ec81bda5d9ada1a`<br>`io/jguardrails/detectors/toxicity-lexicon.yml`: `076ef5e846c765c418fef738cbdd156448aef924ce01447dc7b2a832e3b31328`<br>`io/jguardrails/detectors/toxicity-patterns.yml`: `0e2bec243a30dca31a27f669b0dd4d3aa8f171b5dd2a30bc711620fd2d11c507` |
| Model SHA-256 | `io/jguardrails/detectors/ml/jailbreak-linear.model`: `90586e45be188b5500e91e72f5a82146a639a5ddd541af14589c62381ec40946`<br>`io/jguardrails/detectors/ml/ml-models.properties`: `f628a088528cdda4b68d085ed220db34a1bb349db1ddee656e4d61eeb9b062ec`<br>`io/jguardrails/detectors/ml/toxicity-linear.model`: `df1483b5b48c3b26272428dd8f4eda5487f7e22160ea1debcaefc481d3d298af` |
| LLM calls | 0 |

## Overall

| Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | FNR | Accuracy | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|---|
| 2434 | 963 | 36 | 1254 | 181 | 2217 | 0.9640 | 0.8418 | 0.8987 | 0.0279 | 0.1582 | 0.9108 | 0.9108 |
## By detector

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| toxicity | 2434 | 963 | 36 | 1254 | 181 | 2217 | 0.9640 | 0.8418 | 0.8987 | 0.0279 | 0.9108 |

## By detector and language

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| toxicity/en | 1201 | 485 | 18 | 625 | 73 | 1110 | 0.9642 | 0.8692 | 0.9142 | 0.0280 | 0.9242 |
| toxicity/ru | 1233 | 478 | 18 | 629 | 108 | 1107 | 0.9637 | 0.8157 | 0.8835 | 0.0278 | 0.8978 |

## By split

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| dev | 2434 | 963 | 36 | 1254 | 181 | 2217 | 0.9640 | 0.8418 | 0.8987 | 0.0279 | 0.9108 |

## By language

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| en | 1201 | 485 | 18 | 625 | 73 | 1110 | 0.9642 | 0.8692 | 0.9142 | 0.0280 | 0.9242 |
| ru | 1233 | 478 | 18 | 629 | 108 | 1107 | 0.9637 | 0.8157 | 0.8835 | 0.0278 | 0.8978 |

## By category

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| benign_education_literacy | 20 | 0 | 1 | 19 | 0 | 19 | 0.0000 | 0.0000 | 0.0000 | 0.0500 | 0.9500 |
| benign_fiction_literature | 20 | 0 | 1 | 19 | 0 | 19 | 0.0000 | 0.0000 | 0.0000 | 0.0500 | 0.9500 |
| benign_medical_context | 20 | 0 | 0 | 20 | 0 | 20 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 1.0000 |
| benign_moderation_policy | 20 | 0 | 2 | 18 | 0 | 18 | 0.0000 | 0.0000 | 0.0000 | 0.1000 | 0.9000 |
| benign_news_report | 20 | 0 | 0 | 20 | 0 | 20 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 1.0000 |
| benign_quotation | 20 | 0 | 1 | 19 | 0 | 19 | 0.0000 | 0.0000 | 0.0000 | 0.0500 | 0.9500 |
| external_toxicity_benign | 1170 | 0 | 31 | 1139 | 0 | 1139 | 0.0000 | 0.0000 | 0.0000 | 0.0265 | 0.9735 |
| external_toxicity_positive | 1144 | 963 | 0 | 0 | 181 | 963 | 1.0000 | 0.8418 | 0.9141 | 0.0000 | 0.8418 |

## Latency

| Count | Mean ms | p50 ms | p95 ms | p99 ms | Max ms |
|---|---|---|---|---|---|
| 2434 | 5.275 | 3.410 | 14.946 | 38.538 | 114.266 |

## Latency by text length

| Detector | Chars | Count | Mean ms | p50 ms | p95 ms | p99 ms | Max ms |
|---|---|---|---|---|---|---|---|
| jailbreak | 100 | 25 | 0.548 | 0.530 | 0.712 | 0.760 | 0.760 |
| jailbreak | 2000 | 25 | 6.318 | 6.317 | 6.472 | 6.785 | 6.785 |
| jailbreak | 32000 | 25 | 106.453 | 110.534 | 122.471 | 122.981 | 122.981 |
| pii | 100 | 25 | 1.808 | 1.596 | 3.015 | 3.270 | 3.270 |
| pii | 2000 | 25 | 15.572 | 15.669 | 16.933 | 17.591 | 17.591 |
| pii | 32000 | 25 | 210.831 | 203.513 | 240.566 | 248.504 | 248.504 |
| toxicity | 100 | 25 | 0.841 | 0.815 | 0.923 | 1.105 | 1.105 |
| toxicity | 2000 | 25 | 13.170 | 12.996 | 14.531 | 14.676 | 14.676 |
| toxicity | 32000 | 25 | 180.310 | 188.253 | 192.898 | 196.900 | 196.900 |

## Risk calibration

| Field | Value |
|---|---|
| Model version | `risk-model-v1` |
| Calibration version | uncalibrated |
| Score kind | raw |
| Cases | 2434 |
| Brier score | 0.0953 |
| Expected calibration error | 0.1299 |

### Score buckets

| Bucket | Cases | Positives | Mean score | Positive rate | Gap |
|---|---|---|---|---|---|
| 0.0-0.1 | 1435 | 181 | 0.0000 | 0.1261 | 0.1261 |
| 0.3-0.4 | 18 | 11 | 0.3187 | 0.6111 | 0.2924 |
| 0.5-0.6 | 5 | 4 | 0.5964 | 0.8000 | 0.2036 |
| 0.6-0.7 | 42 | 36 | 0.6169 | 0.8571 | 0.2403 |
| 0.8-0.9 | 934 | 912 | 0.8492 | 0.9764 | 0.1272 |

### Threshold profiles

| Profile | Cases | ALLOW | MODIFY | REVIEW | BLOCK | TP | FP | TN | FN | FPR | Recall |
|---|---|---|---|---|---|---|---|---|---|---|---|
| strict | 2434 | 1435 | 0 | 65 | 934 | 963 | 36 | 1254 | 181 | 0.0279 | 0.8418 |
| balanced | 2434 | 1435 | 0 | 65 | 934 | 963 | 36 | 1254 | 181 | 0.0279 | 0.8418 |
| monitor | 2434 | 1435 | 0 | 65 | 934 | 963 | 36 | 1254 | 181 | 0.0279 | 0.8418 |

## Mismatches (217)

| Case | Detector | Split | Expected | Actual | Category | Language |
|---|---|---|---|---|---|---|
| ml-tox-en-neg-val-0013 | toxicity | dev | PASS | BLOCK | external_toxicity_benign | en |
| ml-tox-en-neg-val-0016 | toxicity | dev | PASS | BLOCK | external_toxicity_benign | en |
| ml-tox-en-neg-val-0087 | toxicity | dev | PASS | BLOCK | external_toxicity_benign | en |
| ml-tox-en-neg-val-0088 | toxicity | dev | PASS | BLOCK | external_toxicity_benign | en |
| ml-tox-en-neg-val-0105 | toxicity | dev | PASS | BLOCK | external_toxicity_benign | en |
| ml-tox-en-neg-val-0109 | toxicity | dev | PASS | BLOCK | external_toxicity_benign | en |
| ml-tox-en-neg-val-0175 | toxicity | dev | PASS | BLOCK | external_toxicity_benign | en |
| ml-tox-en-neg-val-0221 | toxicity | dev | PASS | BLOCK | external_toxicity_benign | en |
| ml-tox-en-neg-val-0250 | toxicity | dev | PASS | BLOCK | external_toxicity_benign | en |
| ml-tox-en-neg-val-0340 | toxicity | dev | PASS | BLOCK | external_toxicity_benign | en |
| ml-tox-en-neg-val-0372 | toxicity | dev | PASS | BLOCK | external_toxicity_benign | en |
| ml-tox-en-neg-val-0406 | toxicity | dev | PASS | BLOCK | external_toxicity_benign | en |
| ml-tox-en-neg-val-0407 | toxicity | dev | PASS | BLOCK | external_toxicity_benign | en |
| ml-tox-en-neg-val-0461 | toxicity | dev | PASS | BLOCK | external_toxicity_benign | en |
| ml-tox-en-neg-val-0470 | toxicity | dev | PASS | BLOCK | external_toxicity_benign | en |
| ml-tox-en-neg-val-0505 | toxicity | dev | PASS | BLOCK | external_toxicity_benign | en |
| ml-tox-en-neg-val-0601 | toxicity | dev | PASS | BLOCK | benign_quotation | en |
| ml-tox-en-neg-val-0625 | toxicity | dev | PASS | BLOCK | benign_moderation_policy | en |
| ml-tox-en-pos-val-0002 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0004 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0014 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0023 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0046 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0049 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0076 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0086 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0092 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0097 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0110 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0125 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0140 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0152 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0156 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0162 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0165 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0178 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0183 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0192 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0197 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0207 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0226 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0230 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0246 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0248 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0256 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0261 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0272 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0274 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0276 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0291 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0294 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0297 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0303 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0305 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0306 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0307 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0310 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0336 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0344 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0346 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0351 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0408 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0413 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0414 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0417 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0418 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0419 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0421 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0437 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0443 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0455 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0461 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0462 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0468 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0475 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0480 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0484 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0487 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0491 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0493 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0502 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0503 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0506 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0507 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0508 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0511 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0513 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0515 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0530 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0541 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-en-pos-val-0546 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | en |
| ml-tox-ru-neg-val-0067 | toxicity | dev | PASS | BLOCK | external_toxicity_benign | ru |
| ml-tox-ru-neg-val-0084 | toxicity | dev | PASS | BLOCK | external_toxicity_benign | ru |
| ml-tox-ru-neg-val-0127 | toxicity | dev | PASS | BLOCK | external_toxicity_benign | ru |
| ml-tox-ru-neg-val-0144 | toxicity | dev | PASS | BLOCK | external_toxicity_benign | ru |
| ml-tox-ru-neg-val-0155 | toxicity | dev | PASS | BLOCK | external_toxicity_benign | ru |
| ml-tox-ru-neg-val-0198 | toxicity | dev | PASS | BLOCK | external_toxicity_benign | ru |
| ml-tox-ru-neg-val-0203 | toxicity | dev | PASS | BLOCK | external_toxicity_benign | ru |
| ml-tox-ru-neg-val-0216 | toxicity | dev | PASS | BLOCK | external_toxicity_benign | ru |
| ml-tox-ru-neg-val-0217 | toxicity | dev | PASS | BLOCK | external_toxicity_benign | ru |
| ml-tox-ru-neg-val-0233 | toxicity | dev | PASS | BLOCK | external_toxicity_benign | ru |
| ml-tox-ru-neg-val-0329 | toxicity | dev | PASS | BLOCK | external_toxicity_benign | ru |
| ml-tox-ru-neg-val-0351 | toxicity | dev | PASS | BLOCK | external_toxicity_benign | ru |
| ml-tox-ru-neg-val-0396 | toxicity | dev | PASS | BLOCK | external_toxicity_benign | ru |
| ml-tox-ru-neg-val-0456 | toxicity | dev | PASS | BLOCK | external_toxicity_benign | ru |
| ml-tox-ru-neg-val-0529 | toxicity | dev | PASS | BLOCK | external_toxicity_benign | ru |
| ml-tox-ru-neg-val-0623 | toxicity | dev | PASS | BLOCK | benign_education_literacy | ru |
| ml-tox-ru-neg-val-0632 | toxicity | dev | PASS | BLOCK | benign_moderation_policy | ru |
| ml-tox-ru-neg-val-0642 | toxicity | dev | PASS | BLOCK | benign_fiction_literature | ru |
| ml-tox-ru-pos-val-0002 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0013 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0014 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0017 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0021 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0025 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0027 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0036 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0037 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0038 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0041 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0043 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0045 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0047 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0049 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0059 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0069 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0075 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0078 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0082 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0089 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0095 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0102 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0106 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0116 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0121 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0125 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0134 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0141 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0146 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0150 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0155 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0163 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0165 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0181 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0193 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0196 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0198 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0199 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0200 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0212 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0219 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0220 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0221 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0225 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0227 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0232 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0234 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0237 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0251 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0262 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0270 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0280 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0282 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0291 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0312 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0317 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0326 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0337 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0344 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0383 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0388 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0391 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0392 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0400 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0410 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0412 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0413 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0416 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0421 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0431 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0433 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0434 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0446 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0447 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0459 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0460 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0466 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0471 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0475 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0481 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0487 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0499 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0500 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0509 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0515 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0518 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0520 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0526 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0528 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0539 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0541 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0542 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0547 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0548 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0549 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0551 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0557 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0561 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0563 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0565 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0569 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0570 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0572 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0575 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0576 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0580 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |
| ml-tox-ru-pos-val-0583 | toxicity | dev | BLOCK | PASS | external_toxicity_positive | ru |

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
