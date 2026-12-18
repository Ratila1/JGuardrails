# Release notes — M5: policy engine

Статус: реализовано поверх M0–M4 (ветка `dev`).

## Изменения

### Декларативный policy engine
- Добавлен пакет `io.jguardrails.policy`: `PolicyLoader`, `PolicySet`, `PolicyRule`, `PolicyCondition` (sealed typed AST), `PolicyOperator`, `PolicyAction`, `PolicyFacts`, `PolicyEngine`, `PolicyEvaluation`, `PolicyRuleMatch`, `PolicyFactMatch`, `PolicyException`.
- `PolicyLoader` читает YAML v1 (`version: 1`, `rules: [...]`, `when`, `then`) строго через общий Jackson 3 YAML-mapper. Неизвестные поля, факты, операторы, действия, профили, дубли id, дубли priority, несовместимые оператор/тип значения и слишком глубокая вложенность условий (`>32`) отклоняются при загрузке с `PolicyException`.
- Условия: `all`, `any`, `not` и сравнения `fact` + `op` + `value`; операторы `eq`, `neq`, `gt`, `gte`, `lt`, `lte`, `in`, `contains`, `exists`. Никакого SpEL/MVEL/eval: значения сравниваются как данные.
- Действия: `DENY`, `ALLOW`, `REQUIRE_REVIEW`, `REQUIRE_EXTRA_MODERATION`, `SET_THRESHOLD_PROFILE` (с `profile: strict|balanced|monitor`).
- Факты: `user.role`, `tenant`, `topic`, `conversation.length`, `document.type`, `channel`, `risk.*` и `signal.*` (`risk.score`, `risk.rawScore`, `risk.calibratedScore`, `risk.hardDeny`, `risk.sanitizer`, `risk.modelVersion`, `risk.bucket`, `risk.groupCount`, `signal.count`, `signal.hardDeny`, `signal.sanitizer`, `signal.categories`, `signal.sources`, `signal.labels`).

### Доверенный контекст и разрешение конфликтов
- `user.role`, `tenant`, `topic`, `document.type`, `channel` берутся только из `PolicyFacts`, который приложение прикрепляет к `RailContext` через `PolicyFacts.attach(...)`. Библиотека не парсит роль из текста сообщения и не использует произвольные `RailContext`-атрибуты. `conversation.length` берётся из `PolicyFacts` override или из размера истории контекста.
- Приоритеты правил должны быть уникальными; `PolicySet` сортирует правила по убыванию priority. Это делает разрешение конфликтов детерминированным и ловит конфликт на загрузке.
- hard-deny сигналы всегда дают BLOCK; policy `DENY` также всегда перекрывает `ALLOW`. Sanitizer даёт MODIFY; `REQUIRE_REVIEW`/`REQUIRE_EXTRA_MODERATION` могут эскалировать sanitizer до REVIEW, но `ALLOW` не может его отключить. Для soft-решений высший приоритет имеют: правило `SET_THRESHOLD_PROFILE`, затем правило действия `ALLOW`/`REQUIRE_REVIEW`/`REQUIRE_EXTRA_MODERATION`.
- `REQUIRE_EXTRA_MODERATION` в M5 маппится в REVIEW; отдельного extra-moderation/human-review контура пока нет.
- `Decision.appliedPolicies` содержит ссылки `ruleId@v<policyVersion>`; причины включают id, версию, priority, действие и reason правила.

### Интеграция с pipeline и explain/dry-run
- `PipelineBuilder` получил `policy(PolicySet)` и `policyEngine(PolicyEngine)`. `GuardrailPipeline` применяет policy engine на каждом шаге; `PipelineExecutionResult#getPolicyEvaluation()` отдаёт `PolicyEvaluation` (все правила, matched-статус, проверки фактов, snapshot фактов, baseDecision и decision). `DecisionEngine#decide(RiskAssessment, ThresholdProfile)` выделен для пересчёта решения при `SET_THRESHOLD_PROFILE`.
- Добавлены `PolicyEngine#dryRun` и `#explain`: возвращают `PolicyEvaluation` с флагом `dryRun=true`, не применяя результат в pipeline.
- Исправлен финальный путь pipeline: policy-решения, возникающие после последнего шага (например, в pipeline без rails/stages по фактам `user.role`/`conversation.length`), теперь корректно останавливают выполнение с BLOCK/REVIEW, blocked-response, audit, метриками и `policy` как источником решения.
- Policy по-прежнему не отменяет mandatory rails и не заменяет authentication/authorization.

### Документация
- Обновлены README (раздел «Policy Engine», доверенные факты, формат, конфликты, dry-run/explain), ROADMAP (M0–M5 выполнены, следующий M6).

## Проверка

```bash
./gradlew build --no-daemon --console=plain
./gradlew :jguardrails-core:test --tests "io.jguardrails.policy.*" --no-daemon --console=plain
```

Добавлены тесты загрузчика (валидный пример roadmap, все операторы/логика, unknown field/fact/op/action/profile, type mismatch, duplicate id/priority, глубина условий), `PolicyEngine` (ALLOW/REVIEW/DENY, hard-deny и sanitizer precedence, priority, SET_THRESHOLD_PROFILE, risk/signal-факты, dry-run/explain, literal вместо исполняемого выражения) и pipeline-интеграции (роль только из `PolicyFacts`, conversation.length из истории, policy ALLOW поверх soft REVIEW, policy profile override).

## Ограничения

- Policy YAML не подключён к Spring Boot properties автоматически — это остаётся в M8; в M5 используется `PolicyLoader` + `PipelineBuilder.policy(...)`.
- `REQUIRE_EXTRA_MODERATION` не имеет отдельного DecisionAction: он маппится в REVIEW и отражается в applied rule/reason.
- `SET_THRESHOLD_PROFILE` поддерживает только встроенные `strict`/`balanced`/`monitor`.
- Контекст истории всё ещё `List<String>`; структурированный `ConversationContext` и provenance документов/tool calls относятся к M6. Policy-факты `document.type` и `channel` предоставляет приложение.

---

# Release notes — M4: risk scoring и Decision Engine

Статус: реализовано поверх M0–M3 (ветка `dev`).

## Изменения

### Risk scoring
- Добавлен пакет `io.jguardrails.risk`: `RiskModel`, `RiskScorer`, `RiskAssessment`, `RiskContribution`, `RiskGroup`, `RiskBuckets`.
- Каждый сигнал даёт вклад `score × categoryWeight × severityFactor` (clamp в `[0, 1]`). Семейство — `source|category`; внутри семейства берётся максимум, а не сумма паттернов. Независимые семейства комбинируются saturating-формулой `1 - Π(1 - familyScore)`.
- `RiskAssessment` содержит `rawScore`, опциональный `calibratedScore`/`calibrationVersion`, версию модели, вклады, группы и флаги `hardDeny`/`sanitizer`. `effectiveScore()` использует калиброванный score только если он есть; иначе возвращается raw score.
- Сигналы дедуплицируются по `Signal#dedupKey()`; одинаковый паттерн из нескольких views не увеличивает риск многократно.
- Веса по умолчанию: `prompt_injection=0.90`, `toxicity=0.85`, `pii=0.60`, `topic=0.50`, `length=0.40`, `format=0.40`, `error=1.00`, default `0.50`; severity factors LOW `0.50`, MEDIUM `0.75`, HIGH/CRITICAL `1.00`. Модель помечена `risk-model-v1` и считается **некалиброванной**.

### Decision Engine и профили порогов
- Добавлен пакет `io.jguardrails.decision`: `DecisionAction` (ALLOW/MODIFY/REVIEW/BLOCK), `Decision`, `DecisionEngine`, `ThresholdProfile`, `ThresholdProfiles`.
- Порядок решения: hard-deny → BLOCK; sanitizer без hard-deny → MODIFY; иначе score маппится через профиль в ALLOW/REVIEW/BLOCK.
- Профили: `strict` (ALLOW < 0.15, REVIEW [0.15,0.45), BLOCK >= 0.45), `balanced` (ALLOW < 0.30, REVIEW [0.30,0.70), BLOCK >= 0.70), `monitor` (ALLOW < 0.50, REVIEW [0.50,1.00), BLOCK >= 1.00). Пороги — начальные operating points, не вероятности.
- `Decision` содержит action, `RiskAssessment`, имя профиля, причины с весами/вкладами и `appliedPolicies` (пока пустой — policy engine относится к M5).

### Pipeline и stage-интеграция
- `GuardrailPipeline` теперь выполняет legacy rails и явные `GuardrailStage` в одном priority-порядке; добавлены `PipelineBuilder#addInputStage`/`#addOutputStage` и varargs-варианты.
- После каждого шага сигналы агрегируются и прогоняются через `DecisionEngine`; `PipelineExecutionResult` получил `getDecision()`, `isReviewRequired()`, `isStopped()`.
- `isBlocked()` остаётся `true` только для BLOCK; REVIEW останавливает автоматическую обработку (fail-closed), возвращает blocked-response и должен обрабатываться приложением как ручная проверка. `execute()`, Spring AI advisor и LangChain4j-обёртки проверяют `isStopped()`.
- Legacy mapping сохранён: `PASS` → ALLOW (если нет накопленного MODIFY), `BLOCK` → hard-deny BLOCK, `MODIFY` → sanitizer MODIFY. Старые тесты не менялись.
- `GuardrailMetrics` расширен default-методами `recordDecision(action, profile, bucket)` и `recordReview(stepName)`; `MetricsSnapshot` получил `decisions`, `riskScoreBuckets`, `totalReviews`, `reviewsByRail`. Старые конструкторы `MetricsSnapshot` сохранены.
- Добавлен `AuditEntry.Type.REVIEW` и `AuditEntry#review(...)`; REVIEW пишется в audit на уровне WARN.
- Добавлено debug-логирование решения с action, профилем, score и бакетом (без исходного текста).

### Benchmark и калибровка
- `PipelineBenchmarkEvaluator` реализует `DecisionAwareBenchmarkEvaluator`; `BenchmarkOutcome` несёт `RiskAssessment` и `DecisionAction`. REVIEW в benchmark-метриках считается BLOCK (fail-closed).
- Добавлен `RiskCalibration`: Brier score, ECE, 10 score-бакетов и метрики `strict`/`balanced`/`monitor` (ALLOW/MODIFY/REVIEW/BLOCK, TP/FP/TN/FN, FPR, recall). Секция добавлена в JSON/Markdown отчёт.
- Seed-прогон M4: классификационные метрики не изменились (TP=43, FP=4, TN=37, FN=4, exact=80; overall FPR=0.0976, recall=0.9149). Raw score: Brier `0.1140`, ECE `0.1443`; все три профиля на seed дают одинаковые counts (41 ALLOW, 12 MODIFY, 35 BLOCK, 0 REVIEW), поскольку legacy detections — hard-deny, а PII — sanitizer. Это измерено, а не предположено; отчёт сохранён в baseline.
- Benchmark CLI по-прежнему поддерживает `--normalization on|off`.

### Документация
- Обновлены README (раздел «Risk Scoring and Decisions», `isStopped()` в примерах, новые метрики), ROADMAP (M0–M4 выполнены, следующий M5), `benchmarks/README.md` (калибровка и профили).

## Проверка

```bash
./gradlew build --no-daemon --console=plain
./gradlew :jguardrails-benchmarks:run --no-daemon --console=plain
```

Добавлены тесты для risk-агрегации (family max, saturating combination, dedupe, веса, severity, модель), порогов и профилей, `DecisionEngine` (hard-deny/sanitizer/ALLOW/REVIEW/BLOCK, калиброванный score, объяснимость), pipeline-интеграции (legacy mapping, soft stages, REVIEW fail-closed, порядок rails/stages, audit/metrics для review), а также `RiskCalibration` (Brier/ECE, buckets, профили, FPR/recall).

## Ограничения

- Модель некалибрована; Brier/ECE — диагностика raw score. Для `calibratedScore` нужен размеченный корпус достаточного размера.
- На seed нет soft-сигналов вне hard-deny/sanitizer, поэтому профили порогов на нём не различаются; их влияние проверяется синтетическими стадиями и должно перепроверяться на расширенном корпусе.
- Policy engine, контекст, LLM judge и экосистемные интеграции остаются M5–M8.
- `REVIEW` не реализует очередь ручной проверки: библиотека только останавливает автоматическую обработку и отдаёт решение/контекст приложению.

---

# Release notes — M3: stage model, DetectionViews и нормализация v2

Статус: реализовано поверх M0–M2 (ветка `dev`).

## Изменения

### Stage-модель и сигналы
- Добавлены `Signal`, `SignalSpan`, `Severity` и `SignalCollector` в `io.jguardrails.signal`. Сигнал описывает наблюдение детектора (`source`, `category`, `score`, `severity`, `labels`, `span`, `view`, `metadata`) и не принимает финальное решение `BLOCK`.
- `SignalCollector` дедуплицирует одинаковые находки из разных views по `source/category/labels`: дубликат не умножает риск, остаётся самый сильный сигнал.
- Добавлен контракт `GuardrailStage` (`StageInput`, `StageResult`, `StagePhase`): стадия возвращает сигналы и/или предлагает модифицированный текст, но не решает `BLOCK`.
- `RailStageAdapter` оборачивает существующие `InputRail`/`OutputRail`: `PASS` → нет сигнала, `BLOCK` → сигнал с метками `hard-deny`/`legacy-block`, `MODIFY` → `sanitizer`-сигнал и proposed text. Исходные reason, confidence и metadata сохраняются; `view`/`matchedStart`/`matchedEnd` поднимаются в `Signal`.
- `Rail#signalCategory()` (default `guardrail`) позволяет rails сообщать стабильную категорию сигнала; встроенные rails возвращают `prompt_injection`, `toxicity`, `pii`, `topic`, `length`, `format`.
- `PipelineExecutionResult#getSignals()` возвращает дедуплицированные сигналы фазы, `getDetectionViews()` — использованный набор views. В M3 сигналы носят наблюдательный характер: маршрутизация PASS/BLOCK/MODIFY по-прежнему выполняется legacy rails; M4 подключит decision engine.

### Нормализация v2 и DetectionViews
- Добавлены `DetectionViews`, `DetectionView`, `DetectionViewKind`, `DetectionViewLimits`, `DetectionViewGenerator`, `DefaultDetectionViewGenerator`, `SingleViewDetectionViewGenerator`.
- Канонический view совпадает с прежним `DefaultTextNormalizer` (теперь дополнительно удаляются bidi-контролы, supplementary variation selectors и Unicode tags).
- Дополнительные views: NFKD + удаление диакритик, свёртка распространённых кириллических/греческих гомоглифов, расширенный leet, свёртка пунктуации и spaced letters, пунктуация→пробел, ROT13, реверс, hex, base64/base64url, percent-encoding, HTML entities, emoji-stripped.
- Каждый view хранит id, kind, цепочку трансформаций, глубину декодирования и span исходного текста; исходный текст сохраняется в `DetectionViews#originalText()`.
- Добавлены наблюдения mixed-script (скрипты и span-ы токенов со смешанными алфавитами) и emoji-маркеры; это данные для объяснения, а не финальное решение.
- `DefaultDetectionViewGenerator` ограничивает вход, число views, глубину декодирования, размер view и время необязательной генерации. При срабатывании лимита причина попадает в `DetectionViews#limitsReached()` и в метрику `viewLimits`. Бюджет времени отсчитывается после канонической нормализации, чтобы холодная загрузка классов не отключала декодеры.
- PII-rail-ы по-прежнему работают с оригинальным текстом. Embedded-токены base64/hex по умолчанию не декодируются: seed-корпус содержит benign-предложение, цитирующее base64-пример.
- `JailbreakDetector` больше не генерирует кандидатов сам: генерация вынесена в shared layer, детектор использует `DetectionViewSearch` и пишет provenance в metadata.
- `ToxicityChecker` использует тот же shared views layer, поэтому обфусцированный output (leet, zero-width, base64 и т.п.) проверяется теми же views, что и input.
- `TopicFilter` продолжает получать канонический текст через `TextNormalizer.CONTEXT_KEY`.

### Pipeline и метрики
- `PipelineBuilder#detectionViews(DetectionViewGenerator)` — подключить свой генератор; `#detectionViewLimits(DetectionViewLimits)` — настроить default-генератор; `#normalizationEnabled(false)` — отключить нормализацию полностью (identity view).
- `.normalizer(TextNormalizer)` сохраняет legacy-поведение: ровно один view от указанного normalizer-а.
- Views генерируются отдельно для input и output фаз и сохраняются в `RailContext` под `DetectionViews.INPUT_CONTEXT_KEY`/`OUTPUT_CONTEXT_KEY`.
- `GuardrailMetrics` расширен default-методами (бинарная совместимость с пользовательскими реализациями): `recordDetectionViewGenerated`, `recordDetectionViewEvaluated`, `recordDetectionViewMatched`, `recordDetectionViewLimit`, `recordDetectionViewGeneration`. `DefaultMetrics`/`MetricsSnapshot` хранят `viewsGenerated`, `viewEvaluations`, `viewMatches`, `viewEvaluationNanos`, `viewLimits`, `viewGenerationNanos`; старый 7-аргументный конструктор `MetricsSnapshot` сохранён.
- Метрики по view доступны для анализа стоимости и ложных срабатываний без изменения старого контракта метрик.

### Benchmark
- В benchmark CLI добавлен флаг `--normalization on|off` для измерения opt-out пути (identity view); baseline по-прежнему снимается с normalization on.
- Seed-бенчмарк по классификационным метрикам не изменился относительно M2 (TP/FP/TN/FN и exact-action совпадают), поэтому `benchmarks/baseline.json` обновлять не потребовалось.
- Ориентировочные прогоны на Windows 11 / JDK 25.0.5 (seed, warmup 2 и 5): normalization on — mean 0.974–1.523 ms, p50 0.638–0.832 ms, p95 2.727–6.815 ms, p99 7.873–9.970 ms; normalization off — mean 0.213–0.326 ms, p50 0.143–0.250 ms, p95 0.488–0.653 ms, p99 1.739–3.539 ms. M2 baseline latency был mean 0.267 ms, p50 0.158 ms, p95 0.714 ms, p99 1.252 ms; у opt-out пути p95/p99 ниже baseline, а mean/p50 зависят от прогрева JVM. Латентность зависит от среды и не является regression-gate.

## Проверка

```bash
./gradlew build --no-daemon --console=plain
./gradlew :jguardrails-benchmarks:test --no-daemon --console=plain
./gradlew :jguardrails-benchmarks:run --args="--normalization on --out build/benchmark/m3-on" --no-daemon --console=plain
./gradlew :jguardrails-benchmarks:run --args="--normalization off --out build/benchmark/m3-off" --no-daemon --console=plain
```

Добавлены тесты для всех новых трансформаций, лимитов, provenance, mixed-script/emoji-наблюдений, benign-текста с base64/кодом/URL, дедупликации сигналов, pipeline-интеграции, stage-адаптера и метрик по view.

---

# Release notes — M1: Jackson 3 и чистый build

Статус: реализовано поверх JGuardrails 1.0.0 (ветка `master`, коммит `2beb14d`).

## Изменения

### Зависимости и сборка
- Зафиксирован Jackson **3.1.4 LTS** через `tools.jackson:jackson-bom` в `gradle/libs.versions.toml`.
- Все модули используют BOM-платформу Jackson: `implementation(platform(libs.jackson.bom))`.
- Удалены зависимости Jackson 2 databind/dataformat-yaml и `jackson-datatype-jdk8` (в Jackson 3 он объединён с databind).
- Аннотации остаются в `com.fasterxml.jackson.core:jackson-annotations:2.21`; `jguardrails-core` объявляет их как `api`, так как они входят в публичные модели конфигурации.
- Добавлена Gradle-задача `checkNoJackson2`, подключённая к `check`: она проверяет отсутствие импортов `com.fasterxml.jackson.databind` / `com.fasterxml.jackson.core` в исходниках всех модулей.
- Добавлен `.github/workflows/ci.yml`: сборка на JDK 17 и 21 через `./gradlew build`, поэтому `checkNoJackson2` выполняется в CI.
- Минимальная версия Java остаётся 17 (`options.release.set(17)`); совместимость с потребителем на Java 17 сохранена.

### Внутренние изменения
- Добавлен внутренний утилитарный класс `io.jguardrails.internal.json.JsonMappers` (не часть публичного API):
  - один `JsonMapper` и один `YAMLMapper` на приложение;
  - единые ограничения чтения: документ до 1 000 000 байт, строка до 100 000 символов, глубина вложенности до 64;
  - `FAIL_ON_UNKNOWN_PROPERTIES` включён только для собственной YAML-конфигурации, `FAIL_ON_TRAILING_TOKENS` — для JSON и YAML;
  - default typing не используется.
- На `JsonMappers` переведены `YamlConfigLoader`, `JsonSyntaxValidator` (и deprecated `JsonSchemaValidator`), `OpenAiClient`, `OllamaClient`.
- Ошибки парсинга Jackson 3 (`tools.jackson.core.JacksonException`, unchecked) перехватываются на границе и превращаются в `GuardrailException` без утечки фрагментов ответа.
- `YamlConfigLoader` теперь не падает с NPE на пустом YAML: пустой документ и отсутствие ключа `jguardrails` приводят к контролируемому поведению; неизвестные ключи, включая вложенные секции (`audit`, `metrics`, `llm-judge`), являются ошибкой старта.
- В LLM-клиентах `asText()` заменён на `asString()` (устаревший API Jackson 2).

### Тесты
- Добавлены тесты миграции:
  - пустой YAML и неизвестное вложенное свойство — `YamlConfigLoaderTest`;
  - слишком большая строка и слишком большой документ JSON — `JsonSyntaxValidatorTest`;
  - некорректный JSON от LLM — `OpenAiClientTest`.
- Существующие тесты core, detectors, llm, spring-ai и langchain4j продолжают проходить.

### Spring-интеграции
- Версии Spring Boot `3.2.5` и `spring-ai-core:1.0.0-M6` оставлены без изменения: это последняя версия артефакта `spring-ai-core`, и текущая связка проходит сборку и тесты, то есть совместима с заявленной линией.
- Переход на Spring Boot 4.x и Spring AI 2.x (другие координаты артефактов, например `spring-ai-client-chat`) требует отдельной миграции адаптеров и в M1 сознательно не выполняется.

## Проверка

```bash
./gradlew build --no-daemon --console=plain
./gradlew checkNoJackson2 --no-daemon --console=plain
```

Обе команды завершаются успешно. Подробности миграции для потребителей — в [MIGRATION.md](MIGRATION.md).
