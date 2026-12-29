# Archived pre-fix reports (2.1.2 metadata-only state) — superseded

These files are frozen historical copies of the committed reports that existed **before**
the final controlled evaluation cycle EVAL-1 (#48). They are **superseded** and must not be
cited as current or final numbers.

- **Archive status:** pre-fix / superseded / non-final. Current reports are the top-level
  JSON/Markdown pairs in [`benchmarks/`](../../README.md) and are documented in
  [`docs/QUALITY.md`](../../../docs/QUALITY.md) and
  [`benchmarks/README.md`](../../README.md).
- **Original provenance:** the `holdout-v2`, `holdout-v1` and `baseline` files were the
  metadata-only 2.1.2 re-run (`generatedAt` `2026-12-29T07:18:10Z`, commit
  `1706a22feb361dc429968986d680d9ffd343e174`) of the earlier frozen detector state
  `99fd1c2d1cee14b7e4ac2442a103b28a1ec2e149` (rule hashes `jailbreak-patterns.yml`
  `19ca7fa1...`, `pii-patterns.yml` `78337056...`, `toxicity-patterns.yml` `0e2bec24...`,
  `toxicity-lexicon.yml` `076ef5e8...`). Those reports predate the post-2.1.2 detector
  fixes, the P1 dev-only work and the post-P1 review fixes. The four archived dev reports
  were refreshed later at commit `a6cf642f76618e04a73cce34fb28b528d9205ff9`
  (`generatedAt` `2026-12-29T19:11:22Z`–`19:12:18Z`) from the post-review rule state.
- **Superseded by:** the final EVAL-1 reports regenerated once from frozen commit
  `526f66035ffa2a41a36daa3837a7187f1c764fc1` (library version `2.1.2`) with bundled rule
  hashes matching the current source tree (`jailbreak-patterns.yml` `81b6bf08...`,
  `pii-patterns.yml` `6a37d9bf...`, `toxicity-patterns.yml` `8453de1a...`,
  `toxicity-lexicon.yml` `b18662c0...`).
- **Historical pre-fix reference numbers (not current):** `holdout-v2` overall recall
  `0.6421` / FPR `0.1609`; jailbreak EN `0.9000` / `0.2600`, RU `0.2923` / `0.0500`;
  PII EN `1.0000` / `0.6000`, RU `0.8000` / `0.0000`; toxicity EN `0.6800` / `0.0600`,
  RU `0.7400` / `0.0400`. Historical `holdout-v1` overall recall `0.6167` / FPR `0.1917`.
  These differ materially from the final EVAL-1 results (notably jailbreak recall fell to
  EN `0.0400` and RU `0.0000` on `holdout-v2`); see `docs/QUALITY.md` and
  `benchmarks/README.md` for the final numbers, missed targets and limitations.
- **Errata:** the original `2.0.0`-era `holdout-v2-report` (inverted `Mnwa/russian-toxic`
  labels) and the `1.2.0` `holdout-report` were already superseded errata before this
  archive; they are not part of these copies. Maven Central `2.1.0` artifacts remain
  immutable and are superseded with errata by the 2.1.2 line.
