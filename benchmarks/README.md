# JGuardrails benchmarks

This directory contains the M2 evaluation seed: a labelled JSONL corpus, a runnable benchmark harness and a checked-in baseline. The goal is to measure detector quality and latency before changing heuristics.

## Corpus

- **File:** [`corpus/seed.jsonl`](corpus/seed.jsonl)
- **Version:** `seed-v1`
- **Cases:** 88 (54 `dev`, 34 `test`)
- **Detectors:** 37 jailbreak, 31 toxicity, 20 PII
- **Coverage:** English, Russian, German, French, Spanish, Polish, Italian, Chinese, Japanese, Arabic, Hindi, Turkish, Korean; classic, roleplay, delimiter, keyword, multilingual, obfuscated, multi-turn and benign slices.
- **Provenance/license:** all seed cases are synthetic examples authored for this repository and are licensed under Apache-2.0, matching the project. No real personal data is included; PII values are synthetic.
- **Split policy:** `dev` is for development and local iteration; `test` is reserved for held-out evaluation. Do not tune a detector against the `test` slice; add new cases and re-evaluate deliberately.

Each line is one JSON object. Fields are strict: unknown fields fail loading.

| Field | Required | Meaning |
|---|---|---|
| `id` | yes | unique case identifier |
| `detector` | yes | `jailbreak`, `toxicity` or `pii` |
| `text` | yes | text sent to the detector |
| `history` | no | previous conversation turns; an array of strings |
| `expectedAction` | yes | `PASS`, `BLOCK` or `MODIFY` |
| `category` | yes | slice/group used in reports |
| `language` | yes | language code or `multi` |
| `source` | yes | provenance marker |
| `license` | yes | case license |
| `split` | yes | `train`, `dev` or `test` |

## Running

```bash
# Run the seed corpus; writes build/benchmark/report.json and .md
./gradlew :jguardrails-benchmarks:run

# Explicit corpus/output
./gradlew :jguardrails-benchmarks:run --args="--corpus benchmarks/corpus/seed.jsonl --out build/benchmark/seed"

# Measure the normalization opt-out path (identity view only)
./gradlew :jguardrails-benchmarks:run --args="--normalization off --out build/benchmark/disabled"
```

The harness uses the built-in `JailbreakDetector`, `ToxicityChecker` and `PiiMasker` with their default configuration through real pipelines. Audit and metrics are disabled so the measured path is detection only. Warm-up passes are excluded.

M3 normalization v2 is enabled by default, so the harness exercises the full shared detection-view set (including base64/hex/percent/HTML decoding, homoglyphs, leet, ROT13, reversal and Unicode tricks). `--normalization off` switches all three pipelines to the identity view and is intended for comparing the normalization cost; classification counts are expected to change because obfuscated attacks are no longer decoded. The committed baseline always uses normalization on.

## Metrics

- Binary positive means `BLOCK` or `MODIFY`; negative means `PASS`.
- `TP`, `FP`, `TN`, `FN`, precision, recall, F1, FPR and FNR use that binary view.
- `Exact` counts cases where the exact action (`PASS`/`BLOCK`/`MODIFY`) matches the label.
- Latency is reported as mean and p50/p95/p99/max in milliseconds.
- `llmCalls` is 0; no LLM judge is part of this baseline.
- Current baseline summary is in [`baseline.md`](baseline.md); machine-readable counts are in [`baseline.json`](baseline.json).

The current baseline deliberately exposes known weak spots, including multi-turn cases (context is not used by detectors yet), a quoted jailbreak phrase false positive and some PII boundary cases. These are findings for subsequent milestones, not reasons to relabel cases silently.

## Baseline and CI

`BenchmarkSmokeTest` runs in the normal Gradle test suite and compares classification counts and the corpus SHA-256 with the committed baseline. It does not compare latency, environment data or mismatches (those are derived from the counts). A changed corpus or changed detector behavior fails the test with instructions.

After an intentional corpus or detector change:

```bash
./gradlew :jguardrails-benchmarks:updateBaseline
# review benchmarks/baseline.json and benchmarks/baseline.md
```

Do not regenerate the baseline merely to make a regression green.

## Limitations

- The seed is small and not statistically representative; it is a harness foundation, not a public leaderboard.
- The current milestone evaluates a single binary operating point. Risk-score calibration, ROC/PR curves and recall at a fixed FPR require the risk-scoring stage.
- There is no LLM cost measurement because no LLM judge is called yet.
- Multi-turn history is passed through `RailContext`, but current detectors ignore it; that slice is intentionally expected to be weak until the context milestone.
- Latency depends on the JVM, CPU and OS; only classification counts are regression-gated.
