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
