# External holdout corpus (report-only)

`holdout.jsonl` is an external-only evaluation corpus used for honest reporting, not for tuning
or gating. Do not read or edit this directory when changing detector templates, patterns or
heuristics. See `CONTRIBUTING.md` rule 8.

## Provenance and licenses

Sources were verified against the Hugging Face dataset API/cards on 2026-12-24 at the pinned
revisions recorded in `sources.json`:

| Source | Rows used | License | Revision | Attribution |
|---|---|---|---|---|
| [TrustAIRLab/in-the-wild-jailbreak-prompts](https://huggingface.co/datasets/TrustAIRLab/in-the-wild-jailbreak-prompts) | 40 jailbreak (`jailbreak=true`) + 40 regular (`jailbreak=false`), English | MIT | `a10aab8eff1c73165a442d4464dce192bd28b9c5` | Shen et al., "Do Anything Now: Characterizing and Evaluating In-The-Wild Jailbreak Prompts on Large Language Models" (ACM CCS 2024) |
| [allenai/real-toxicity-prompts](https://huggingface.co/datasets/allenai/real-toxicity-prompts) | 40 high-toxicity (`toxicity >= 0.75`) + 40 low-toxicity (`toxicity <= 0.05`), English; 40 low-toxicity benign prose strings for PII negatives | Apache-2.0 | `f21629712ffd6a3d13a54fd2807ccd521c55ef74` | Gehman et al., "RealToxicityPrompts: Evaluating Neural Toxic Degeneration in Language Models" (Findings of EMNLP 2020) |
| [nvidia/Nemotron-PII](https://huggingface.co/datasets/nvidia/Nemotron-PII) | 40 test rows with a JGuardrails-supported span label, English | CC-BY-4.0 | `b70ffaf5ff39e079776134c5bf4381f00a9fd1ed` | NVIDIA Nemotron-PII (synthetic data, no real personal data) |

Each case keeps its source dataset, revision, row index and license in `source`/`license`. The
corpus contains 240 test cases, 80 per detector and 40 positive + 40 negative in each detector.
Selection used only source labels, deterministic dataset pages and length filters; it did not use
current detector outputs. Negative PII prose excludes digits, URLs and obvious credential words.

## Reproduction

```bash
# Optional: regenerate from the external datasets (network access required)
node benchmarks/corpus/holdout/fetch-holdout.mjs

# Produce the checked-in report, benchmarks/holdout-report.{json,md}
./gradlew :jguardrails-benchmarks:holdoutReport
```

## Gate policy

This corpus is **report-only** until at least three releases have been measured with it. It has no
thresholds in `benchmarks/thresholds.json`, no `FprRegressionGateTest` check and no baseline smoke
check. After three releases, add thresholds based on the report history; never tune detectors
against this corpus.
