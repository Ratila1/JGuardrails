# Article Evidence Notes (ART-1)

Status: **evidence notes only — the article is not published.** This file is the claim →
evidence map and talk-track for a future honest technical article about JGuardrails 2.1.x.
All numbers must be re-checked against the committed reports in `benchmarks/` and
[`docs/QUALITY.md`](QUALITY.md) before any publication. Do not cite superseded reports or claim
that already-published Maven Central `2.1.0` artifacts contain the post-tag changes released in
`2.1.1` (Central `2.1.0` is immutable and superseded with errata).

## Narrative: «Maven Central, BOM и честная внешняя проверка»

Suggested honest story arc:

1. **Что уже есть (REL-0 решён, не переписывать историю).** JGuardrails 2.1.0 опубликован в
   Maven Central под `io.github.ratila1`, BOM выравнивает версии модулей, есть подписанные
   обложения Central Portal, исходники/javadoc, SBOM и `verifyBinaryCompatibility` против
   v2.0.0 (без ломающих изменений публичного Java API). Артефакты `2.1.0` в Central собраны с
   тега `v2.1.0` (`623f69c`), неизменяемы и помечены superseded/errata; последующая работа в
   дереве их **не меняет**. Решением владельца REL-0 (2026-12-28) исправленный релиз — **2.1.1**
   (тег `v2.1.1`, публикация через release workflow человеком); GitHub Release `v2.1.0`
   помечается как superseded/errata.
2. **Что изменилось после тега.** PII-1..4 (диагностика, confidence-классы STRONG/WEAK,
   защита benign-спанов, расширение recall RU/EN и секретов), ML-1..3 (встроенные pure-Java
   линейные модели ~8.4 МБ, SHA-256 на загрузке, jailbreak-классификатор включён по умолчанию,
   toxicity — opt-in), TOX-1 (тюнинг лексикона/контекста и opt-in пороги EN 0.96 / RU 0.93),
   BEN-1..4 (исправление меток Mnwa, provenance отчётов, финальные подтверждающие прогоны,
   внутренний hard-negative gate).
3. **Честная внешняя проверка.** Не «первая библиотека» и не «Jailbreak resistance: Yes».
   Публикуем `holdout-v2` (610 EN/RU) целиком, включая слабые места, отдельно исторический
   `holdout-v1` (240 EN) и dev/validation-метрики. Цифры: holdout-v2 overall 0.6421 recall /
   0.1609 FPR; jailbreak EN 0.9000/0.2600, RU 0.2923/0.0500; PII EN 1.0000/0.6000, RU
   0.8000/0.0000; toxicity EN 0.6800/0.0600, RU 0.7400/0.0400. Цели спецификации частью не
   достигнуты — это написано прямо, без подгонки после holdout.
4. **Errata как часть доказательства.** Перевёрнутые метки `Mnwa/russian-toxic` обнаружились
   при проверке направления меток; старый отчёт `holdout-v2` (эпоха 2.0.0) и старый
   `holdout-report` с версией 1.2.0 объявлены errata и заменены финальными отчётами с
   provenance. Ошибку исправили в билдерах с runtime-проверкой, а не подогнали цифры.
5. **Ограничения и решения.** REL-0 решён: релиз 2.1.1, Central 2.1.0 immutable/superseded
   errata. Jailbreak EN FPR 0.26 и RU recall 0.29; PII EN FPR 0.60; toxicity EN ниже цели;
   toxicity-классификатор opt-in (H-2 — решение владельца открыто); источники ML-моделей
   `pending-human-approval`; риск-скор не калиброван (не вероятность);
   латентность зависит от длины/хоста (p95 32.9 мс на holdout-v2, до 333 мс p95 на 32 000
   символах); hard-negative gate — внутренний регрессионный корпус, а не внешняя валидация.
6. **JGuardWarden — только roadmap.** Отдельный продукт/компонент не реализован (0 файлов в
   репозитории). В статье о нём можно говорить только как о плане, без обещаний и скриншотов.

## Claim → evidence map

| Claim (тезис) | Report / artifact | Test / gate | Commit(s) |
|---|---|---|---|
| Maven Central `io.github.ratila1`, BOM, signed bundle, SBOM; `2.1.0` built from `v2.1.0`, immutable and superseded by `2.1.1` (REL-0 resolved) | `README.md`, `RELEASE_NOTES.md`, `CHANGELOG.md`, `docs/RELEASING.md`, tag `v2.1.0`; 2.1.1 release prepared in REL-1 | release workflow (not a unit test); `verifyBinaryCompatibility`; `DocumentationConsistencyTest` | `623f69c` (tag `v2.1.0`); REL-1 release commit |
| No breaking public Java API vs 2.0.0 | `MIGRATION.md`, `RELEASE_NOTES.md` | `verifyBinaryCompatibility` (japicmp vs pinned v2.0.0 jars) | `623f69c` / build |
| Final external holdout-v2 (610, EN/RU, corrected labels, single confirmatory run; reports re-run at library version 2.1.1 for metadata only, same metrics) | `benchmarks/holdout-v2-report.{md,json}`, `benchmarks/README.md`, `docs/QUALITY.md` | `ReportProvenanceTest`, `V2CorpusTest`, `DocumentationConsistencyTest` | reports generated at `99fd1c2`; committed `1dcfdea` (merge `e1d19db`); metadata re-run at 2.1.1 in REL-1 |
| Historical holdout-v1 (240 EN) regenerated at 2.1.0 with provenance and re-run at 2.1.1 for metadata only; old 1.2.0 report superseded | `benchmarks/holdout-report.{md,json}`, `docs/QUALITY.md` | `ReportProvenanceTest`, `HoldoutCorpusTest`, `DocumentationConsistencyTest` | `1dcfdea` / `99fd1c2`; REL-1 metadata re-run |
| Mnwa label errata and corrected holdout-v2 | `docs/QUALITY.md` §3.1, `benchmarks/corpus/holdout-v2/README.md` + `sources.json`, `benchmarks/corpus/build-v2-corpora.mjs` | builder runtime label-direction check; `V2CorpusTest` | `bfa9b6b` (BEN-1), final reports `1dcfdea` |
| Reproducible report provenance (hashes, commit, version, no raw text) | `benchmarks/README.md`, all `benchmarks/*-report.json` | `ReportProvenanceTest`, `DocumentationConsistencyTest`, `V2CorpusTest` | `75cf378` (BEN-2), `1dcfdea` (BEN-4) |
| Hard-negative gate is internal regression corpus, green at 3/1,350 (0.0022), thresholds unchanged | `benchmarks/README.md`, `benchmarks/thresholds.json`, `benchmarks/corpus/hard-negatives.jsonl` | `FprRegressionGateTest` | `1dcfdea` / CI |
| Dev PII 0.8284 recall / 0.0000 FPR; lookalikes 1.0000/0.0000; combined 0.8427/0.0000 | `benchmarks/dev-pii-report.{md,json}`, `benchmarks/dev-pii-lookalikes-report.{md,json}`, `docs/QUALITY.md` | `PiiDiagnosticsTest`, `PiiLookalikesCorpusTest`, `PiiSpanEvaluationTest`, `ReportProvenanceTest` | PII work `88bd994`, `d428f1e`, `d2235b7`; final reports `1dcfdea` |
| Dev toxicity default 0.7115 recall / 0.0140 FPR; opt-in classifier 0.8418 / 0.0279 (combined thresholds EN 0.96 / RU 0.93) | `benchmarks/dev-toxicity-report.{md,json}`, `benchmarks/dev-toxicity-classifier-report.{md,json}`, `tools/ml/TOX1_VALIDATION.md` | `ToxicityDevSetRegressionTest`, `ToxicityCheckerClassifierTest`, `ReportProvenanceTest` | `7a10b69` (TOX-1, merge `99fd1c2`); final reports `1dcfdea` |
| Embedded pure-Java linear ML layer, 8,388,807 bytes (~8.4 MB), SHA-256 pinned, model artifact version `2.1.0-ml2.2` (not the library release version) | `tools/ml/MODEL_CARD.md`, `tools/ml/README.md`, `ml-models.properties`, report `modelSha256` | `LinearTextModelTest` / golden vectors, ML load-failure tests, `MlCorpusTest` | `5908859` (ML-1), `adf3344` (ML-2), `ef2e2f8` (ML-3) |
| Jailbreak classifier default-enabled after dev validation gate; toxicity classifier opt-in default-off (classifier-only RU gate unmet, H-2 open) | `tools/ml/ML3_VALIDATION.md`, `docs/USER_GUIDE.md`, `docs/QUALITY.md`, `CHANGELOG.md` | `JailbreakDetectorClassifierTest`, `ToxicityCheckerClassifierTest`, `MlClassifierRailFactoryTest`, Spring AI/LangChain4j adapter tests | `ef2e2f8` (ML-3) |
| ML sources `pending-human-approval`; source list/licenses pinned | `benchmarks/ml/sources.json`, `tools/ml/MODEL_CARD.md` | `MlCorpusTest` source/license/provenance checks | `5908859` (ML-1) |
| PII STRONG/WEAK confidence classes and benign-span protection; RU/EN recall expansions; new secret formats | `docs/USER_GUIDE.md`, `docs/QUALITY.md`, `pii-patterns.yml`, Java PII classes | `PiiPrecisionTest`, `PiiLocalizationRecallTest`, `PiiSecretFormatsTest`, `PiiLongInputSafetyTest`, `PiiDiagnosticsTest` | `d428f1e` (PII-2), `d2235b7` (PII-3/4) |
| Signal subtype `ml_classifier` with no raw text in signals/metrics | `docs/USER_GUIDE.md`, `tools/ml/ML3_VALIDATION.md` | classifier tests, Spring AI/LangChain4j adapter tests | `ef2e2f8` (ML-3) |
| Streaming buffered by default, `jguardrails.streaming=reject` restores eager refusal | `docs/STREAMING.md`, `SECURITY.md` | Streaming/advisor/filter tests | 2.0.0 work / `623f69c` |
| Latency is measured and host/length-dependent (not 1–5 ms) | `benchmarks/holdout-v2-report.md`, `holdout-report.md`, `dev-*-report.md`, `baseline.md`, `tools/ml/latency-report.json` | `ReportProvenanceTest` validates structure, latency is informational only (not gated) | `1dcfdea`; ML latency probe `adf3344` |
| Banned unverified claims removed from README/USER_GUIDE; SECURITY aligned to 2.1.x | `README.md`, `docs/USER_GUIDE.md`, `SECURITY.md` | `DocumentationConsistencyTest` | ticket #24 commit |
| JGuardWarden is only a plan/roadmap (not implemented) | `docs/QUALITY.md`, spec `Out of Scope` (issue #13), repository has 0 Warden files | `DocumentationConsistencyTest` wording check + absence of Warden code | n/a |

## Errata to repeat accurately

- **Mnwa/russian-toxic labels are inverted relative to the naive mapping:** in the test split
  `label=0` is the toxic/obscene class (51.1% / 1,299 rows) and `label=1` is non-toxic (1.2% /
  4,621 rows across the dataset; the builder prints the verified direction). The original
  `holdout-v2` selection treated `label=1` as toxic, which invalidated the first Russian
  toxicity/jailbreak numbers. Fixed in `benchmarks/corpus/build-v2-corpora.mjs` with a runtime
  assertion (`bfa9b6b`); old `2.0.0` `holdout-v2` report is **errata/superseded**.
- **Old report versions:** the historical `holdout-report.md` was recorded at `1.2.0`; it was
  regenerated in BEN-4 at `2.1.0` with provenance and re-run at `2.1.1` for release metadata
  only. The README previously said "library version recorded at run time 2.0.0 (released as
  2.1.0)" for holdout-v1 — now every report version equals `jguardrails.version` (enforced by
  `DocumentationConsistencyTest` and `ReportProvenanceTest`).
- **Central `2.1.0` artifacts were not changed** by post-tag work; no claim should imply they
  were. REL-0 resolved: release is `2.1.1`; Central `2.1.0` is immutable and superseded with
  errata; publish from tag `v2.1.1` and mark the `v2.1.0` GitHub Release superseded.
- Early dev R04 figures (0.5147 recall / 0.0170 FPR) are a historical snapshot; final dev PII is
  0.8284 / 0.0000 after PII-2/3/4. Use only the final reports.

## Limitations and topics to state plainly

- External holdouts are small (v1: 240 EN-only; v2: 610 EN/RU) and not statistically
  representative; no holdout gate thresholds until at least three releases are measured.
- Missed targets on holdout-v2: jailbreak EN FPR 0.2600, jailbreak RU recall 0.2923, PII EN FPR
  0.6000 (all five benign categories > 0.05), toxicity EN 0.6800/0.0600; toxicity RU minimum met
  (0.7400/0.0400) but goal missed; overall 0.6421/0.1609.
- Dev validation jailbreak combined EN FPR 0.0383 > 3% due to legacy pattern rules
  (classifier-only EN 0.8618/0.0293 passed); toxicity classifier-only RU 0.6928 @ <=3% FPR
  failed, so it stays opt-in pending H-2.
- Risk model is raw/uncalibrated: Brier/ECE are diagnostics only; the raw score is not a
  probability.
- Latency is environment-dependent (host: Java 21.0.9, Windows 11 amd64, 18 processors);
  p95 32.9 ms overall on holdout-v2 and up to 333.4 ms p95 at 32,000 chars; ML inference adds
  ~0.1–1.5 ms p95 at <= 2,000 code points and ~22–33 ms at 32,000 on a separate JDK 25 probe.
- ML models are bag-of-ngram linear classifiers: evadable by paraphrase/obfuscation and can
  over-trigger on quoted/domain-specific benign text; model source list approval is pending.
- Multi-turn slice is small; PII works on original text only (no decoding of obfuscated PII);
  model source approval pending; Warden is roadmap only.
- The article itself is **not published**; this file is internal preparation material.
