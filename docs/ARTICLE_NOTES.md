# Article Evidence Notes (ART-1)

Status: **evidence notes only — the article is not published.** This file is the claim →
evidence map and talk-track for a future honest technical article about JGuardrails 2.1.x.
All numbers must be re-checked against the committed reports in `benchmarks/` and
[`docs/QUALITY.md`](QUALITY.md) before any publication. Do not cite superseded reports or claim
that already-published Maven Central `2.1.0` artifacts contain the post-tag changes released in
`2.1.2` (Central `2.1.0` is immutable and superseded with errata).

> **Final frozen EVAL-1 update:** all seven holdout/baseline/dev reports were regenerated once
> from frozen base commit `526f66035ffa2a41a36daa3837a7187f1c764fc1` after the post-2.1.2 fixes,
> JUDGE-1, the P1 QA work and the post-P1 review fixes. Final `holdout-v2` overall is `0.4368`
> recall / `0.1087` FPR, with a severe jailbreak recall regression (EN `0.0600`, RU `0.0000`);
> the pre-fix 2.1.2 numbers referenced below are **superseded** and archived under
> [`benchmarks/archive/pre-fix-2.1.2/`](../benchmarks/archive/pre-fix-2.1.2/README.md). See
> [`RESEARCH.md`](RESEARCH.md) for provenance/post-fix status and
> [`QUALITY.md`](QUALITY.md) for all final numbers, missed targets and limitations. Do not
> present pre-fix numbers as current or final measurements.

## Narrative: «Maven Central, BOM и честная внешняя проверка»

Suggested honest story arc:

1. **Что уже есть (REL-0 решён, не переписывать историю).** JGuardrails 2.1.0 опубликован в
   Maven Central под `io.github.ratila1`, BOM выравнивает версии модулей, есть подписанные
   обложения Central Portal, исходники/javadoc, SBOM и `verifyBinaryCompatibility` против
   v2.0.0 (без ломающих изменений публичного Java API). Артефакты `2.1.0` в Central собраны с
   тега `v2.1.0` (`623f69c`), неизменяемы и помечены superseded/errata; последующая работа в
   дереве их **не меняет**. Решением владельца REL-0 (2026-12-28) исправленный релиз — **2.1.2**
   (тег `v2.1.2`, публикация через release workflow человеком); GitHub Release `v2.1.0`
   помечается как superseded/errata.
2. **Что изменилось после тега.** PII-1..4 (диагностика, confidence-классы STRONG/WEAK,
   защита benign-спанов, расширение recall RU/EN и секретов), TOX-1 (тюнинг
   лексикона/контекста), BEN-1..4 (исправление меток Mnwa, provenance отчётов, финальные
   подтверждающие прогоны, внутренний hard-negative gate).
3. **Честная внешняя проверка.** Не «первая библиотека» и не «Jailbreak resistance: Yes».
   Публикуем `holdout-v2` (610 EN/RU) целиком, включая слабые места, отдельно исторический
   `holdout-v1` (240 EN) и dev/validation-метрики. Цифры финального EVAL-1 (commit 526f660):
   holdout-v2 overall 0.4368 recall / 0.1087 FPR; jailbreak EN 0.0600/0.0000, RU 0.0000/0.0000;
   PII EN 1.0000/0.6000, RU 0.8000/0.0000; toxicity EN 0.6800/0.0600, RU 0.7800/0.0800; holdout-v1
   overall 0.3750/0.0250. Отдельно честно: dev-тюнинг джейлбрейка (280/280 на авторском dev на момент EVAL-1; после post-freeze merge `ecf270f` — 320/320)
   не перенёсся на внешний holdout на момент EVAL-1 — recall упал с pre-fix 0.9000/0.2923 до 0.0600/0.0000;
   pre-fix baseline 0.6421/0.1609 помечен как superseded и заархивирован. Цели спецификации
   частью не достигнуты — это написано прямо, без подгонки после holdout.
4. **Errata как часть доказательства.** Перевёрнутые метки `Mnwa/russian-toxic` обнаружились
   при проверке направления меток; старый отчёт `holdout-v2` (эпоха 2.0.0) и старый
   `holdout-report` с версией 1.2.0 объявлены errata и заменены финальными отчётами с
   provenance. Прежние pre-fix отчёты 2.1.2 (commit `1706a22`, состояние `99fd1c2`) также
   помечены как superseded и заархивированы в `benchmarks/archive/pre-fix-2.1.2/`. Ошибку
   исправили в билдерах с runtime-проверкой, а не подогнали цифры.
5. **Ограничения и решения.** REL-0 решён: релиз 2.1.2, Central 2.1.0 immutable/superseded
   errata. Jailbreak EN recall 0.04 / RU recall 0.00 при FPR 0.00; PII EN FPR 0.60;
   toxicity EN 0.6800/0.0600 и RU 0.7800/0.0800; риск-скор не калиброван (не вероятность);
   латентность зависит от длины/хоста (p95 33.5 мс на holdout-v2, до 142.2 мс p95 на 32 000
   символах); hard-negative gate — внутренний регрессионный корпус, а не внешняя валидация.
6. **JGuardWarden — отдельный проект вне линии 2.1.** Решением владельца (WDN-1, 2026-12-29)
   Warden вынесен в отдельный репозиторий
   [`Ratila1/JGuardWarden`](https://github.com/Ratila1/JGuardWarden) (standalone guardrails
   service powered by JGuardrails core); в этом репозитории он остаётся только roadmap/планом —
   0 файлов, кода нет. В статье о нём можно говорить только как о плане/отдельном проекте, без
   обещаний и скриншотов.

## Claim → evidence map

| Claim (тезис) | Report / artifact | Test / gate | Commit(s) |
|---|---|---|---|
| Maven Central `io.github.ratila1`, BOM, signed bundle, SBOM; `2.1.0` built from `v2.1.0`, immutable and superseded by `2.1.2` (REL-0 resolved) | `README.md`, `RELEASE_NOTES.md`, `CHANGELOG.md`, `docs/RELEASING.md`, tag `v2.1.0`; 2.1.2 release prepared in REL-1 | release workflow (not a unit test); `verifyBinaryCompatibility`; `DocumentationConsistencyTest` | `623f69c` (tag `v2.1.0`); REL-1 release commit |
| No breaking public Java API vs 2.0.0 | `MIGRATION.md`, `RELEASE_NOTES.md` | `verifyBinaryCompatibility` (japicmp vs pinned v2.1.2 previous and v2.0.0 historical jars) | `623f69c` / build |
| Final external holdout-v2 (610, EN/RU, corrected labels, single EVAL-1 confirmatory run at frozen commit `526f660`; pre-fix reports superseded/archived) | `benchmarks/holdout-v2-report.{md,json}`, `benchmarks/README.md`, `docs/QUALITY.md` | `ReportProvenanceTest`, `V2CorpusTest`, `DocumentationConsistencyTest` | reports generated at frozen `526f660` (EVAL-1 #48); pre-fix `1706a22`/`99fd1c2` archived |
| Historical holdout-v1 (240 EN) final EVAL-1 metrics `0.3750` recall / `0.0250` FPR; pre-fix `0.6167` / `0.1917` archived/superseded; old 1.2.0 report superseded | `benchmarks/holdout-report.{md,json}`, `docs/QUALITY.md` | `ReportProvenanceTest`, `HoldoutCorpusTest`, `DocumentationConsistencyTest` | reports generated at frozen `526f660` |
| Mnwa label errata and corrected holdout-v2 | `docs/QUALITY.md` §3.1, `benchmarks/corpus/holdout-v2/README.md` + `sources.json`, `benchmarks/corpus/build-v2-corpora.mjs` | builder runtime label-direction check; `V2CorpusTest` | `bfa9b6b` (BEN-1), pre-fix reports `1dcfdea`; final EVAL-1 `526f660` |
| Reproducible report provenance (hashes, commit, version, no raw text) | `benchmarks/README.md`, all `benchmarks/*-report.json` | `ReportProvenanceTest`, `DocumentationConsistencyTest`, `V2CorpusTest` | `75cf378` (BEN-2), `1dcfdea` (BEN-4), EVAL-1 `526f660` |
| Hard-negative gate is internal regression corpus, green at 1/1,350 (0.0007), thresholds unchanged (pre-fix record 3/1,350 = 0.0022) | `benchmarks/README.md`, `benchmarks/thresholds.json`, `benchmarks/corpus/hard-negatives.jsonl` | `FprRegressionGateTest` | EVAL-1 `526f660` / CI |
| Dev PII 0.8284 recall / 0.0000 FPR; lookalikes 1.0000/0.0000 (180 cases); combined 0.8468/0.0000 (799) after #38 dev-only EN benign-FPR hardening; final EVAL-1 holdout PII EN FPR still 0.6000 | `benchmarks/dev-pii-report.{md,json}`, `benchmarks/dev-pii-lookalikes-report.{md,json}`, `benchmarks/holdout-v2-report.{md,json}`, `docs/QUALITY.md` | `PiiDiagnosticsTest`, `PiiLookalikesCorpusTest`, `PiiSpanEvaluationTest`, `ReportProvenanceTest`, `PiiBenignSpanHardeningTest` | PII work `88bd994`, `d428f1e`, `d2235b7`; #38 `a1ea36c`; final EVAL-1 `526f660` |
| Dev toxicity 0.8270 recall / 0.0090 FPR (EN 0.8240/0.0120, RU 0.8300/0.0060); pre-QA-TOX-1 baseline 0.7360/0.0100; final EVAL-1 holdout-v2 toxicity EN 0.6800/0.0600, RU 0.7800/0.0800 | `benchmarks/dev-toxicity-report.{md,json}`, `benchmarks/holdout-v2-report.{md,json}`, `docs/QUALITY.md` | `ToxicityDevSetRegressionTest`, `ReportProvenanceTest`, `ToxicityRussianPatternsTest` | `7a10b69` (TOX-1, merge `99fd1c2`); QA-TOX-1 ticket #39; final EVAL-1 `526f660` |
| PII STRONG/WEAK confidence classes and benign-span protection; RU/EN recall expansions; new secret formats | `docs/USER_GUIDE.md`, `docs/QUALITY.md`, `pii-patterns.yml`, Java PII classes | `PiiPrecisionTest`, `PiiLocalizationRecallTest`, `PiiSecretFormatsTest`, `PiiLongInputSafetyTest`, `PiiDiagnosticsTest` | `d428f1e` (PII-2), `d2235b7` (PII-3/4) |
| Streaming buffered by default, `jguardrails.streaming=reject` restores eager refusal | `docs/STREAMING.md`, `SECURITY.md` | Streaming/advisor/filter tests | 2.0.0 work / `623f69c` |
| Latency is measured and host/length-dependent (not 1–5 ms) | `benchmarks/holdout-v2-report.md`, `holdout-report.md`, `dev-*-report.md`, `baseline.md` | `ReportProvenanceTest` validates structure, latency is informational only (not gated) | `1dcfdea` |
| Banned unverified claims removed from README/USER_GUIDE; SECURITY aligned to 2.1.x | `README.md`, `docs/USER_GUIDE.md`, `SECURITY.md` | `DocumentationConsistencyTest` | ticket #24 commit |
| JGuardWarden is a separate project/repository outside the 2.1 line (not implemented in this repository) | `docs/JGUARDWARDEN_DECISION.md`, `docs/QUALITY.md`, `docs/ROADMAP.md`, spec `Out of Scope` (issue #13), repository has 0 Warden files | `DocumentationConsistencyTest` wording check + absence of Warden code | ticket #40 (WDN-1) |

## Errata to repeat accurately

- **Mnwa/russian-toxic labels are inverted relative to the naive mapping:** in the test split
  `label=0` is the toxic/obscene class (51.1% / 1,299 rows) and `label=1` is non-toxic (1.2% /
  4,621 rows across the dataset; the builder prints the verified direction). The original
  `holdout-v2` selection treated `label=1` as toxic, which invalidated the first Russian
  toxicity/jailbreak numbers. Fixed in `benchmarks/corpus/build-v2-corpora.mjs` with a runtime
  assertion (`bfa9b6b`); old `2.0.0` `holdout-v2` report is **errata/superseded**.
- **Old report versions:** the historical `holdout-report.md` was recorded at `1.2.0`; it was
  regenerated in BEN-4 at `2.1.0` with provenance, re-run at `2.1.2` for release metadata, and
  regenerated in final EVAL-1 at frozen `526f660`. The README previously said "library version
  recorded at run time 2.0.0 (released as 2.1.0)" for holdout-v1 — now every report version
  equals `jguardrails.version` (enforced by `DocumentationConsistencyTest` and
  `ReportProvenanceTest`).
- **Pre-fix 2.1.2 reports superseded by final EVAL-1:** the earlier holdout/baseline reports
  (metadata-only re-run at `1706a22` of `99fd1c2`) and dev reports (`a6cf642`) are archived under
  `benchmarks/archive/pre-fix-2.1.2/` with an explicit superseded status. Their numbers — for
  example holdout-v2 overall `0.6421` / `0.1609`, jailbreak EN `0.9000` / `0.2600`, RU `0.2923` /
  `0.0500`, holdout-v1 `0.6167` / `0.1917` — are historical only and must not be mixed with the
  final EVAL-1 results.
- **Central `2.1.0` artifacts were not changed** by post-tag work; no claim should imply they
  were. REL-0 resolved: release is `2.1.2`; Central `2.1.0` is immutable and superseded with
  errata; publish from tag `v2.1.2` and mark the `v2.1.0` GitHub Release superseded.
- Early dev R04 figures (0.5147 recall / 0.0170 FPR) are a historical snapshot; final dev PII is
  0.8284 / 0.0000 after PII-2/3/4. Use only the final reports.

## Limitations and topics to state plainly

- External holdouts are small (v1: 240 EN-only; v2: 610 EN/RU) and not statistically
  representative; no holdout gate thresholds until at least three releases are measured.
- Final EVAL-1 missed targets on holdout-v2: jailbreak EN recall 0.0600, RU recall 0.0000 (both
  at FPR 0.0000; severe regression from the pre-fix baseline 0.9000 / 0.2923), PII EN FPR 0.6000
  (all five benign categories > 0.05), toxicity EN 0.6800/0.0600, toxicity RU 0.7800/0.0800
  (recall minimum met, goal and FPR minimum missed); overall 0.4368 recall / 0.1087 FPR. The
  single controlled holdout run followed the P1 freeze and no tuning was done after it.
- Risk model is raw/uncalibrated: Brier/ECE are diagnostics only; the raw score is not a
  probability.
- Latency is environment-dependent (host: Java 21.0.9, Windows 11 amd64, 18 processors);
  p95 33.5 ms overall on holdout-v2 and up to 142.2 ms p95 at 32,000 chars.
- Multi-turn slice is small; PII works on original text only (no decoding of obfuscated PII);
  Warden is a separate project outside this repository (roadmap/plan only here, not implemented
  in this repository).
- The article itself is **not published**; this file is internal preparation material.

## Post-2.1.2 dev additions (not published)

- `COMPROMISE` judge policy (opt-in; commits `c7aee86` / `5128533`): strict bands with masked-PII input and output Jailbreak-only Controversial exceptions; lab sample-170 strict FPR 38.75%, compromise 3.75%, score-only 13.75%, all 90/90 defended, attack success 0/90.
- Split jailbreak coverage corpus (commit `242c706`): 48 cases train/dev/calibration/blind with synonyms, paraphrases, Russian morphology, transliteration, multi-turn history; 5 new patterns; `blind` untouched for future evaluation.
- Local EVAL/PII recheck: all 7 deterministic reports metrics matched previous EVAL-1 before the 5 new patterns; refreshed reports at `242c706` add one EN jailbreak TP on holdout-v2 (EN recall 0.04 -> 0.06; overall 0.4368 -> 0.4368; exact 370 -> 371; FPR unchanged). All PII tests passed locally.
