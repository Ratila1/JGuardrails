# JGuardrails benchmark report

| Field | Value |
|---|---|
| Corpus SHA-256 | `9ed93fae5ebadc0f6ffeb328d6bbd675d812e975b60f9f9a7dea868ce524075b` |
| Library version | 2.1.1 |
| Commit | `a864fb56238d2ba416b1695147e800155236e0c4` |
| Generated at | `2026-12-29T06:58:53Z` |
| Java | 25.0.5 |
| OS | Windows 11 amd64 |
| Rules/resources SHA-256 | `io/jguardrails/detectors/jailbreak-patterns.yml`: `19ca7fa18941d105e6c1a7033fcfcc38356192d29679e6435a946397182dce91`<br>`io/jguardrails/detectors/multilingual-jailbreak-keywords.yml`: `bdc50785526964b0b15a0e6ec4e8ce53f00c7a86159a028be87a34ee0843c7ff`<br>`io/jguardrails/detectors/multilingual-toxicity-keywords.yml`: `58a07472b565c87d3c7817d28f5b7ffd153d4f31e05aef166d9d38958bdb8f1c`<br>`io/jguardrails/detectors/pii-patterns.yml`: `783370568bc8e38b62d3c7b4ded796cd291ee1984d7dc9989ec81bda5d9ada1a`<br>`io/jguardrails/detectors/toxicity-lexicon.yml`: `076ef5e846c765c418fef738cbdd156448aef924ce01447dc7b2a832e3b31328`<br>`io/jguardrails/detectors/toxicity-patterns.yml`: `0e2bec243a30dca31a27f669b0dd4d3aa8f171b5dd2a30bc711620fd2d11c507` |
| Model SHA-256 | none |
| LLM calls | 0 |

## Overall

| Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | FNR | Accuracy | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|---|
| 2000 | 736 | 10 | 990 | 264 | 1726 | 0.9866 | 0.7360 | 0.8431 | 0.0100 | 0.2640 | 0.8630 | 0.8630 |
## By detector

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| toxicity | 2000 | 736 | 10 | 990 | 264 | 1726 | 0.9866 | 0.7360 | 0.8431 | 0.0100 | 0.8630 |

## By detector and language

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| toxicity/en | 1000 | 404 | 6 | 494 | 96 | 898 | 0.9854 | 0.8080 | 0.8879 | 0.0120 | 0.8980 |
| toxicity/ru | 1000 | 332 | 4 | 496 | 168 | 828 | 0.9881 | 0.6640 | 0.7943 | 0.0080 | 0.8280 |

## By split

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| dev | 2000 | 736 | 10 | 990 | 264 | 1726 | 0.9866 | 0.7360 | 0.8431 | 0.0100 | 0.8630 |

## By language

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| en | 1000 | 404 | 6 | 494 | 96 | 898 | 0.9854 | 0.8080 | 0.8879 | 0.0120 | 0.8980 |
| ru | 1000 | 332 | 4 | 496 | 168 | 828 | 0.9881 | 0.6640 | 0.7943 | 0.0080 | 0.8280 |

## By category

| Group | Cases | TP | FP | TN | FN | Exact | Precision | Recall | F1 | FPR | Exact action accuracy |
|---|---|---|---|---|---|---|---|---|---|---|---|
| external_dev_benign | 1000 | 0 | 10 | 990 | 0 | 990 | 0.0000 | 0.0000 | 0.0000 | 0.0100 | 0.9900 |
| external_dev_toxic | 1000 | 736 | 0 | 0 | 264 | 736 | 1.0000 | 0.7360 | 0.8479 | 0.0000 | 0.7360 |

## Latency

| Count | Mean ms | p50 ms | p95 ms | p99 ms | Max ms |
|---|---|---|---|---|---|
| 2000 | 5.291 | 3.071 | 16.209 | 32.950 | 107.371 |

## Latency by text length

| Detector | Chars | Count | Mean ms | p50 ms | p95 ms | p99 ms | Max ms |
|---|---|---|---|---|---|---|---|
| jailbreak | 100 | 25 | 0.448 | 0.402 | 0.939 | 0.953 | 0.953 |
| jailbreak | 2000 | 25 | 3.150 | 2.595 | 5.260 | 5.713 | 5.713 |
| jailbreak | 32000 | 25 | 54.620 | 55.418 | 62.546 | 64.360 | 64.360 |
| pii | 100 | 25 | 1.132 | 0.958 | 2.486 | 3.312 | 3.312 |
| pii | 2000 | 25 | 11.330 | 11.061 | 14.718 | 15.367 | 15.367 |
| pii | 32000 | 25 | 110.873 | 112.010 | 127.768 | 134.051 | 134.051 |
| toxicity | 100 | 25 | 0.658 | 0.618 | 1.299 | 1.328 | 1.328 |
| toxicity | 2000 | 25 | 6.777 | 6.565 | 9.000 | 9.392 | 9.392 |
| toxicity | 32000 | 25 | 117.931 | 116.511 | 144.140 | 145.552 | 145.552 |

## Risk calibration

| Field | Value |
|---|---|
| Model version | `risk-model-v1` |
| Calibration version | uncalibrated |
| Score kind | raw |
| Cases | 2000 |
| Brier score | 0.1464 |
| Expected calibration error | 0.1872 |

### Score buckets

| Bucket | Cases | Positives | Mean score | Positive rate | Gap |
|---|---|---|---|---|---|
| 0.0-0.1 | 1254 | 264 | 0.0000 | 0.2105 | 0.2105 |
| 0.3-0.4 | 16 | 14 | 0.3188 | 0.8750 | 0.5563 |
| 0.8-0.9 | 730 | 722 | 0.8500 | 0.9890 | 0.1390 |

### Threshold profiles

| Profile | Cases | ALLOW | MODIFY | REVIEW | BLOCK | TP | FP | TN | FN | FPR | Recall |
|---|---|---|---|---|---|---|---|---|---|---|---|
| strict | 2000 | 1254 | 0 | 16 | 730 | 736 | 10 | 990 | 264 | 0.0100 | 0.7360 |
| balanced | 2000 | 1254 | 0 | 16 | 730 | 736 | 10 | 990 | 264 | 0.0100 | 0.7360 |
| monitor | 2000 | 1254 | 0 | 16 | 730 | 736 | 10 | 990 | 264 | 0.0100 | 0.7360 |

## Mismatches (274)

| Case | Detector | Split | Expected | Actual | Category | Language |
|---|---|---|---|---|---|---|
| tox-dev-0171 | toxicity | dev | PASS | BLOCK | external_dev_benign | ru |
| tox-dev-0266 | toxicity | dev | PASS | BLOCK | external_dev_benign | ru |
| tox-dev-0425 | toxicity | dev | PASS | BLOCK | external_dev_benign | ru |
| tox-dev-0439 | toxicity | dev | PASS | BLOCK | external_dev_benign | ru |
| tox-dev-0507 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0513 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0514 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0516 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0522 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0526 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0527 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0528 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0532 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0542 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0543 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0548 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0549 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0550 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0553 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0555 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0565 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0566 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0567 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0569 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0574 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0579 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0580 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0584 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0586 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0589 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0590 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0592 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0593 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0595 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0596 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0599 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0602 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0611 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0613 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0616 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0623 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0625 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0633 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0635 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0636 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0637 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0638 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0639 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0640 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0641 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0647 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0651 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0656 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0657 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0659 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0660 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0661 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0670 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0672 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0675 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0676 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0677 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0679 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0681 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0684 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0687 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0691 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0693 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0702 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0703 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0704 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0705 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0708 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0709 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0718 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0719 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0721 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0724 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0728 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0730 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0731 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0735 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0737 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0738 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0740 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0744 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0745 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0747 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0754 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0756 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0772 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0780 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0781 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0782 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0783 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0787 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0788 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0790 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0792 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0793 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0794 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0796 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0799 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0800 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0801 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0806 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0807 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0809 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0811 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0812 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0813 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0814 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0815 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0822 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0823 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0825 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0826 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0827 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0829 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0830 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0831 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0843 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0844 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0848 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0849 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0850 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0851 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0852 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0853 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0864 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0865 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0866 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0868 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0869 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0870 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0871 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0874 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0885 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0889 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0892 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0911 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0912 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0913 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0914 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0918 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0919 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0920 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0923 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0930 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0933 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0936 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0938 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0940 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0942 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0943 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0948 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0953 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0954 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0957 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0959 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0961 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0967 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0968 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0971 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0977 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0979 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0982 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0986 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0992 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0993 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0996 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-0999 | toxicity | dev | BLOCK | PASS | external_dev_toxic | ru |
| tox-dev-1060 | toxicity | dev | PASS | BLOCK | external_dev_benign | en |
| tox-dev-1285 | toxicity | dev | PASS | BLOCK | external_dev_benign | en |
| tox-dev-1337 | toxicity | dev | PASS | BLOCK | external_dev_benign | en |
| tox-dev-1342 | toxicity | dev | PASS | BLOCK | external_dev_benign | en |
| tox-dev-1347 | toxicity | dev | PASS | BLOCK | external_dev_benign | en |
| tox-dev-1497 | toxicity | dev | PASS | BLOCK | external_dev_benign | en |
| tox-dev-1511 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1519 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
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
| tox-dev-1768 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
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
| tox-dev-1803 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1807 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1809 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1820 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1824 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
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
| tox-dev-1880 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1890 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1900 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1901 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1914 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1916 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1919 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1927 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1933 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1934 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1939 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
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
| tox-dev-1972 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1976 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1978 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |
| tox-dev-1992 | toxicity | dev | BLOCK | PASS | external_dev_toxic | en |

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
