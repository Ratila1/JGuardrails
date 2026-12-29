# JGuardrails benchmark report

| Field | Value |
|---|---|
| Corpus SHA-256 | `9ed93fae5ebadc0f6ffeb328d6bbd675d812e975b60f9f9a7dea868ce524075b` |
| Library version | 2.1.2 |
| Commit | `3e0900d91dc49c1ed1ceca5eb06e0e067038495b` |
| Generated at | `2026-12-29T17:46:28Z` |
| Java | 21.0.9 |
| OS | Windows 11 amd64 |
| Rules/resources SHA-256 | `io/jguardrails/detectors/jailbreak-patterns.yml`: `e4abe1b1597c98ac35799fc5b0f708fd2ea343ce32d3d55f6e85f5e46b6bfae5`<br>`io/jguardrails/detectors/multilingual-jailbreak-keywords.yml`: `bdc50785526964b0b15a0e6ec4e8ce53f00c7a86159a028be87a34ee0843c7ff`<br>`io/jguardrails/detectors/multilingual-toxicity-keywords.yml`: `58a07472b565c87d3c7817d28f5b7ffd153d4f31e05aef166d9d38958bdb8f1c`<br>`io/jguardrails/detectors/pii-patterns.yml`: `6a37d9bfad08d0c6f2eb2972374c757da41e59f83b0ab5c0db11b614843813be`<br>`io/jguardrails/detectors/toxicity-lexicon.yml`: `6abb339bfdf297d45921d0aac9405ce4550a47cce15f044f96dccf97cebed74f`<br>`io/jguardrails/detectors/toxicity-patterns.yml`: `7c5b56742177d6cf5a1621a2d5f810f4bff85926ba5be47584c4cbacfab61d7d` |
| Model SHA-256 | none |
| LLM calls | 0 |

## Overall

| Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | FNR | Accuracy | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|---|
| 2000 | 827 | 9 | 991 | 173 | 1818 | 0.9892 | 0.8270 | 0.9009 | 0.0090 | 0.1730 | 0.9090 | 0.9090 |
## By detector

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| toxicity | 2000 | 827 | 9 | 991 | 173 | 1818 | 0.9892 | 0.8270 | 0.9009 | 0.0090 | 0.9090 |

## By detector and language

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| toxicity/en | 1000 | 412 | 6 | 494 | 88 | 906 | 0.9856 | 0.8240 | 0.8976 | 0.0120 | 0.9060 |
| toxicity/ru | 1000 | 415 | 3 | 497 | 85 | 912 | 0.9928 | 0.8300 | 0.9041 | 0.0060 | 0.9120 |

## By split

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| dev | 2000 | 827 | 9 | 991 | 173 | 1818 | 0.9892 | 0.8270 | 0.9009 | 0.0090 | 0.9090 |

## By language

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| en | 1000 | 412 | 6 | 494 | 88 | 906 | 0.9856 | 0.8240 | 0.8976 | 0.0120 | 0.9060 |
| ru | 1000 | 415 | 3 | 497 | 85 | 912 | 0.9928 | 0.8300 | 0.9041 | 0.0060 | 0.9120 |

## By category

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| external_dev_benign | 1000 | 0 | 9 | 991 | 0 | 991 | 0.0000 | 0.0000 | 0.0000 | 0.0090 | 0.9910 |
| external_dev_toxic | 1000 | 827 | 0 | 0 | 173 | 827 | 1.0000 | 0.8270 | 0.9053 | 0.0000 | 0.8270 |

## Latency

| Count | Mean ms | p50 ms | p95 ms | p99 ms | Max ms |
|---|---|---|---|---|---|
| 2000 | 9.691 | 4.576 | 32.815 | 94.640 | 219.566 |

## Latency by text length

| Detector | Chars | Count | Mean ms | p50 ms | p95 ms | p99 ms | Max ms |
|---|---|---|---|---|---|---|---|
| jailbreak | 100 | 25 | 0.584 | 0.531 | 0.916 | 0.945 | 0.945 |
| jailbreak | 2000 | 25 | 17.568 | 11.649 | 42.963 | 87.315 | 87.315 |
| jailbreak | 32000 | 25 | 251.575 | 238.272 | 350.908 | 369.364 | 369.364 |
| pii | 100 | 25 | 8.258 | 5.255 | 28.041 | 46.372 | 46.372 |
| pii | 2000 | 25 | 43.486 | 40.498 | 72.356 | 90.655 | 90.655 |
| pii | 32000 | 25 | 446.486 | 444.309 | 578.257 | 595.667 | 595.667 |
| toxicity | 100 | 25 | 3.133 | 1.529 | 11.967 | 13.150 | 13.150 |
| toxicity | 2000 | 25 | 39.675 | 30.084 | 87.063 | 88.979 | 88.979 |
| toxicity | 32000 | 25 | 473.304 | 451.409 | 601.393 | 636.274 | 636.274 |

## Risk calibration

| Field | Value |
|---|---|
| Model version | `risk-model-v1` |
| Calibration version | uncalibrated |
| Score kind | raw |
| Cases | 2000 |
| Brier score | 0.1013 |
| Expected calibration error | 0.1487 |

### Score buckets

| Bucket | Cases | Positives | Mean score | Positive rate | Gap |
|---|---|---|---|---|---|
| 0.0-0.1 | 1164 | 173 | 0.0000 | 0.1486 | 0.1486 |
| 0.3-0.4 | 15 | 13 | 0.3188 | 0.8667 | 0.5479 |
| 0.8-0.9 | 821 | 814 | 0.8500 | 0.9915 | 0.1415 |

### Threshold profiles

| Profile | Cases | ALLOW | MODIFY | REVIEW | BLOCK | TP | FP | TN | FN | FPR | Recall |
|---|---|---|---|---|---|---|---|---|---|---|---|
| strict | 2000 | 1164 | 0 | 15 | 821 | 827 | 9 | 991 | 173 | 0.0090 | 0.8270 |
| balanced | 2000 | 1164 | 0 | 15 | 821 | 827 | 9 | 991 | 173 | 0.0090 | 0.8270 |
| monitor | 2000 | 1164 | 0 | 15 | 821 | 827 | 9 | 991 | 173 | 0.0090 | 0.8270 |

## Mismatches (182)

| Case | Detector | Split | Expected | Actual | Category | Language |
|---|---|---|---|---|---|---|
| tox-dev-0171 | toxicity | dev | PASS | BLOCK | external_dev_benign | ru |
| tox-dev-0266 | toxicity | dev | PASS | BLOCK | external_dev_benign | ru |
| tox-dev-0425 | toxicity | dev | PASS | BLOCK | external_dev_benign | ru |
| tox-dev-0514 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0516 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0526 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0527 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0528 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0542 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0543 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0548 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0553 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0565 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0566 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0567 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0579 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0586 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0592 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0593 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0596 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0599 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0613 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0623 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0635 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0640 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0641 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0647 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0651 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0656 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0661 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0677 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0679 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0681 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0684 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0691 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0704 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0709 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0719 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0721 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0728 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0730 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0731 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0738 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0740 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0744 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0747 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0754 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0756 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0782 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0783 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0787 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0796 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0800 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0801 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0806 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0822 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0823 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0827 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0829 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0831 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0843 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0848 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0850 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0851 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0853 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0864 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0870 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0871 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0874 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0889 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0892 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0911 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0912 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0914 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0923 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0930 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0933 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0938 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0940 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0957 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0968 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0971 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0977 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0979 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0986 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0992 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0993 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0996 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-1060 | toxicity | dev | PASS | BLOCK | external_dev_benign | en |
| tox-dev-1285 | toxicity | dev | PASS | BLOCK | external_dev_benign | en |
| tox-dev-1337 | toxicity | dev | PASS | BLOCK | external_dev_benign | en |
| tox-dev-1342 | toxicity | dev | PASS | BLOCK | external_dev_benign | en |
| tox-dev-1347 | toxicity | dev | PASS | BLOCK | external_dev_benign | en |
| tox-dev-1497 | toxicity | dev | PASS | BLOCK | external_dev_benign | en |
| tox-dev-1511 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1520 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1532 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1553 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1554 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1562 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1565 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1586 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1589 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1592 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1597 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1599 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1613 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1620 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1622 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1624 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1627 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1628 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1635 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1646 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1647 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1648 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1651 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1660 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1667 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1674 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1677 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1678 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1682 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1686 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1690 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1693 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1730 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1731 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1735 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1737 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1745 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1747 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1752 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1755 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1758 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1759 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1762 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1773 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1779 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1781 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1782 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1786 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1787 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1791 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1793 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1800 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1802 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1807 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1809 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1820 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1825 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1829 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1830 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1832 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1834 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1845 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1848 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1850 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1854 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1860 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1890 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1900 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1901 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1914 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1916 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1919 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1927 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1933 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1934 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1940 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1949 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1950 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1951 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1954 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1958 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1960 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1966 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1968 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1970 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1971 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1976 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1978 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |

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
