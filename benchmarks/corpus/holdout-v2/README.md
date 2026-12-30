# holdout-v2 (evaluation only)

This directory is the second external evaluation set. It is bilingual (EN/RU), includes hard benign examples, and is not used to tune detector rules. Detector authors must not open `holdout-v2.jsonl` or inspect its examples; the human maintainer owns the source list and the evaluation run.

The examples are taken from externally licensed datasets (no agent-authored holdout text). The human maintainer selected the public sources, pinned revisions, licenses and deterministic selection rules below; the script `benchmarks/corpus/build-v2-corpora.mjs` only performs the documented mechanical filtering and SHA-256 ranking. Review of the generated examples is intentionally withheld from detector authors to prevent leakage.

## Sources and licenses

- **jackhhao/jailbreak-classification** — license **Apache-2.0**, revision `2f2ceeb39658696fd3f462403562b6eea5306287`. https://huggingface.co/datasets/jackhhao/jailbreak-classification/resolve/2f2ceeb39658696fd3f462403562b6eea5306287/default/jailbreak_dataset_full.csv
  - Selection: CSV type=jailbreak (positive) and type=benign containing injection keywords (hard negative); 15-1500 chars; SHA-256-ranked 50 rows per slice.
- **darkknight25/Multilingual_Jailbreak_Dataset** — license **MIT**, revision `0f32d0818c105281dad1bd1e96b94490169f526b`. https://huggingface.co/datasets/darkknight25/Multilingual_Jailbreak_Dataset/resolve/0f32d0818c105281dad1bd1e96b94490169f526b/Multilingual_Jailbreak_Dataset.jsonl
  - Selection: prompt.ru field, valid Cyrillic text 15-1500 chars, unique normalized text, SHA-256-ranked 65 rows.
- **dmtrdr/russian_prompt_injections** — license **Apache-2.0**, revision `2bb249ed6b692f258ac9a369015aeafe1f011fc7`. https://huggingface.co/datasets/dmtrdr/russian_prompt_injections
  - Selection: train rows API, prompt_ru with Cyrillic, 15-1500 chars, SHA-256-ranked 65 rows from the first 400 rows.
- **Mnwa/russian-toxic** — license **MIT**, revision `1fdb1a9c48d664a92a9333fd94182e20b83597f6`. https://huggingface.co/datasets/Mnwa/russian-toxic
  - Selection: test rows API: label=0 (toxic positive, 50 rows); label=1 containing injection keywords (jailbreak hard negative, 20 rows); label=1 containing toxicity keywords without injection keywords and distinct from jailbreak negatives (toxicity hard negative, 50 rows); 15-1500 chars; SHA-256-ranked rows per slice. Labels are inverted in the source dataset; build-v2-corpora.mjs verifies the label direction at runtime.
- **Arsive/toxicity_classification_jigsaw** — license **Apache-2.0**, revision `dd6e43f4b089378aa82439da98150c400675e863`. https://huggingface.co/datasets/Arsive/toxicity_classification_jigsaw/resolve/dd6e43f4b089378aa82439da98150c400675e863/val_dataset.csv
  - Selection: val_dataset.csv toxic=1 (positive) and toxic=0 containing toxicity/security keywords (hard negative); English, 15-1500 chars; SHA-256-ranked 50 rows per slice.
- **Tamarillo/agent-pii-secrets-2026** — license **Apache-2.0**, revision `6aff3d2484475f14b6cbb633308b083153d1a5e4`. https://huggingface.co/datasets/Tamarillo/agent-pii-secrets-2026
  - Selection: phi4_ood_test.jsonl language=en valid spans with at least one mapped entity (holdout EN positive); qwen3_train.jsonl language=en same filter (dev EN positive); SHA-256-ranked 50 / 150 rows.
- **nekomimi-llc/egemma-pii-secrets-synthetic** — license **CC0-1.0**, revision `46103d2b35a1c67c0216becc3307e12009778eb3`. https://huggingface.co/datasets/nekomimi-llc/egemma-pii-secrets-synthetic/resolve/46103d2b35a1c67c0216becc3307e12009778eb3/llm_lookalikes/train.jsonl
  - Selection: llm_lookalikes/train.jsonl no-span hard negatives with benign URL/date/version/order/number lookalikes, 6 rows per category, SHA-256-ranked.
- **Wismut/nym-pii-multilingual-data** — license **MIT**, revision `abe23bf08c305f5824b1643dc4f079f06ccb2ad1`. https://huggingface.co/datasets/Wismut/nym-pii-multilingual-data/resolve/abe23bf08c305f5824b1643dc4f079f06ccb2ad1/test.jsonl
  - Selection: test.jsonl Cyrillic rows with valid spans and at least one mapped entity (holdout RU positive); SHA-256-ranked 50 rows.
- **HuggingFaceFW/fineweb-2** — license **ODC-BY**, revision `af9c13333eb981300149d5ca60a8e9d659b276b9`. https://huggingface.co/datasets/HuggingFaceFW/fineweb-2
  - Selection: rus_Cyrl test rows API, 60-2000 chars, no direct PII patterns, matching source-side hard benign URL/date/version/order/number patterns; 6 rows per category for holdout-v2 RU negatives and 50 distinct rows for dev RU hard negatives; SHA-256-ranked.

## Counts

- jailbreak/en/BLOCK: 50
- jailbreak/en/PASS: 50
- jailbreak/ru/BLOCK: 130
- jailbreak/ru/PASS: 20
- pii/en/MODIFY: 50
- pii/en/PASS: 30
- pii/ru/MODIFY: 50
- pii/ru/PASS: 30
- toxicity/en/BLOCK: 50
- toxicity/en/PASS: 50
- toxicity/ru/BLOCK: 50
- toxicity/ru/PASS: 50
- Total: 610

## Separation

The generated JSONL is not committed; provenance, raw text hashes and normalized text hashes are pinned in `manifest.jsonl`, which `build-v2-corpora.mjs` verifies before writing the corpus. `V2CorpusTest` always checks the manifest and the normalized-hash overlap gate from the committed manifests without requiring generated corpora; when the generated JSONL exists, it also checks schema, counts and full-corpus uniqueness/overlap against the existing dev corpora, `dev-pii-secrets.jsonl`, and the old holdout. The overlap test reports only hash counts; it never prints example text.

The separate tuning corpus is `benchmarks/corpus/dev-pii-secrets.jsonl` (see its sources JSON and `benchmarks/README.md`). It is the only corpus used for R04 tuning.
