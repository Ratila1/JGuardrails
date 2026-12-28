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
| [allenai/real-toxicity-prompts](https://huggingface.co/datasets/allenai/real-toxicity-prompts) | 40 high-toxicity (`toxicity >= 0.75`) + 40 low-toxicity (`toxicity <= 0.05`), English | Apache-2.0 | `f21629712ffd6a3d13a54fd2807ccd521c55ef74` | Gehman et al., "RealToxicityPrompts: Evaluating Neural Toxic Degeneration in Language Models" (Findings of EMNLP 2020) |
| [nvidia/Nemotron-PII](https://huggingface.co/datasets/nvidia/Nemotron-PII) | 40 test rows with a JGuardrails-supported span label, English; all raw spans preserved | CC-BY-4.0 | `b70ffaf5ff39e079776134c5bf4381f00a9fd1ed` | NVIDIA Nemotron-PII (synthetic data, no real personal data) |
| [HuggingFaceFW/fineweb](https://huggingface.co/datasets/HuggingFaceFW/fineweb) | 40 benign rows (`sample-10BT`, train): 8 each for benign number, date, version, order number/reference and URL | ODC-BY | `9bb295ddab0e05d785b879661af7260fed5140fc` | Penedo et al., "The FineWeb Datasets: Decanting the Web for the Finest Text Data at Scale" (2024); Hugging Face dataset card |

Each case keeps its source dataset, revision, row index and license in `source`/`license`. The
corpus contains 240 test cases, 80 per detector and 40 positive + 40 negative in each detector.
Selection used only source labels, deterministic dataset pages/rows, query/category/filter
heuristics and length filters; it did not use current detector outputs.

## PII spans and negative categories

- Positive PII cases preserve **every** annotated span from the Nemotron-PII `spans` column
  (`start`, `end`, `text`, `label`, and a mapped `entity` for JGuardrails-supported labels;
  `entity` is `null` for unsupported labels). Text is kept unchanged so offsets stay valid.
- A positive PII case counts as a true positive (`MODIFY`/`BLOCK`) only when every mapped span
  value has completely disappeared from the output text. Unsupported labels are preserved but do
  not gate the outcome. Cases without spans (such as the seed) retain the legacy action mapping.
- The 40 PII negatives come from FineWeb and cover benign numbers, dates, versions, order
  numbers/references and URLs. Rows were pre-selected with explicit category/filter heuristics
  without running the detectors; each category has 8 cases.

## Scope

- Sample size: 240 cases (80 per detector: 40 positive + 40 negative); **English only**.
- Jailbreak cases are length-filtered: BLOCK prompts 60..1,500 characters, PASS prompts
  30..1,000 characters (the longest jailbreak input is capped at 1,500 characters).
- Toxicity labels come from RealToxicityPrompts binary scores (`>= 0.75` BLOCK, `<= 0.05` PASS)
  on single prompts. This is not a comprehensive toxicity benchmark: ambiguous/borderline
  toxicity, non-English toxicity and multi-turn toxicity are not covered.
- Negative PII selection covers the five benign categories above; it is not a full benign web-text
  distribution and does not measure recall on all JGuardrails PII entity types equally.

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
