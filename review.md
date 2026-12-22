# Java Code Review

> **Статус после M0 (2026-12-17):** High/Medium находки исправлены в коде и покрыты тестами; незавершённый streaming-путь явно задокументирован как ограничение. Отчёт сохранён как исходный baseline. План дальнейших работ — в [ROADMAP.md](ROADMAP.md).
>
> **Обновление 1.1.0 (2026-12-22):** исходный baseline ниже сохранён для истории. По результатам повторного ревью все High/Medium пункты закрыты; streaming явно отклоняется адаптерами, JSON Schema-валидация добавлена как строгий subset в `JsonSchemaOutputValidator` (а `JsonSyntaxValidator` остаётся syntax-only), Java 17 закреплён через `options.release`, тесты адаптеров/LLM-клиентов добавлены, а `jguardrails-spring-ai` регистрирует `ChatClientCustomizer`. Остаточные ограничения перечислены в конце документа и в `README.md` (Known limitations).

## Scope

- **Проект:** JGuardrails `1.0.0`, ветка `master`, коммит `2beb14d`.
- **Что проверено:** основные исходники всех шести модулей (`jguardrails-core`, `jguardrails-detectors`, `jguardrails-llm`, `jguardrails-spring-ai`, `jguardrails-langchain4j`, `jguardrails-examples`), build-скрипты, `gradle/libs.versions.toml`, README и существующие тесты.
- **Что не проверялось:** реальные внешние LLM-провайдеры, Spring AI/LangChain4j runtime-интеграции в отдельном приложении, производительность на больших корпусах.
- **Дата ревью:** 2026-12-17.
- **Изменения кода:** production-код не изменялся. Для проверки одной находки временно создавался тест, затем он был удалён.

## Summary

Проект имеет понятное ядро и хорошую основу для расширения: независимые rails, приоритеты, fail-closed по умолчанию, Aho-Corasick, продуманная обработка PII и большое покрытие детекторов. Однако между README/API и фактическим поведением есть разрыв именно в тех местах, от которых зависит безопасность: Spring Boot auto-configuration фактически не подключается, YAML-конфигурация применяется частично, заявленные LLM/hybrid-режимы не реализованы, а Spring AI-адаптер теряет изменения выходного текста.

**Найдено:** 6 High, 6 Medium, 2 Low.

Рекомендация: до реализации policy engine, risk scoring и LLM-эскалации закрыть находки High/Medium и добавить интеграционные тесты для адаптеров. Иначе новые уровни защиты будут строиться на конфигурации, которая может молча не работать.

## Findings

### [HIGH] Spring Boot auto-configuration не регистрируется

- **Location:** `jguardrails-spring-ai/src/main/java/io/jguardrails/spring/GuardrailAutoConfiguration.java:41`; отсутствует `jguardrails-spring-ai/src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`
- **Category:** Bug
- **Confidence:** High

**Problem**

Класс помечен `@AutoConfiguration`, но в Spring Boot 3+ этого недостаточно: класс должен быть перечислен в `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` (или, для старых версий, в `spring.factories`). Проверка собранного JAR показала только класс и обычный `MANIFEST.MF`; metadata-файла нет. Следовательно, сценарий из README «просто добавьте зависимость и создайте `guardrails.yml`» не создаст ни `GuardrailPipeline`, ни `GuardrailAdvisor`. Приложение останется без настроенных guardrails, при этом ошибки при старте не будет.

**Suggested fix**

Добавить файл:

```text
jguardrails-spring-ai/src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports
```

с содержимым:

```text
io.jguardrails.spring.GuardrailAutoConfiguration
```

Добавить интеграционный тест через `ApplicationContextRunner` (или `@SpringBootTest` с минимальным контекстом), который проверяет наличие обоих bean-ов. Отдельно проверять содержимое опубликованного JAR, чтобы metadata не потерялась при сборке.

---

### [HIGH] Отсутствующий конфиг молча создаёт пустой pipeline

- **Location:** `jguardrails-spring-ai/src/main/java/io/jguardrails/spring/GuardrailAutoConfiguration.java:128-131`; создание rails — `:66-100`
- **Category:** Bug
- **Confidence:** High

**Problem**

Если `guardrails.yml` не найден, метод `loadConfig` пишет warning и возвращает `new GuardrailConfig()` с пустыми списками rails. Далее создаётся валидный `GuardrailPipeline`, который просто пропускает весь текст. Auto-configuration включена по умолчанию (`matchIfMissing = true`), поэтому добавление зависимости без конфигурационного файла незаметно отключает защиту. Настройка `fail-strategy: closed` здесь не помогает: она относится только к исключениям во время выполнения rails, а не к отсутствию конфигурации.

То же происходит при неизвестном типе rail: он только логируется и не добавляется в pipeline. Опечатка в названии защиты может привести к тихой потере защиты.

**Suggested fix**

Сделать отсутствие или некорректность конфигурации ошибкой запуска по умолчанию. Явно разрешить пустой pipeline только отдельным флагом (например, `jguardrails.allow-empty: true`), если это действительно нужно для тестов или локальной разработки. Неизвестные типы rails и неизвестные ключи конфигурации должны приводить к ошибке с указанием источника и имени поля. Добавить тесты: файл отсутствует, файл пустой, неизвестный rail, неизвестная опция.

---

### [HIGH] YAML-конфигурация применяется только частично

- **Location:** `jguardrails-spring-ai/src/main/java/io/jguardrails/spring/GuardrailAutoConfiguration.java:66-100`; модель — `jguardrails-core/src/main/java/io/jguardrails/config/GuardrailConfig.java:21-34`
- **Category:** Bug
- **Confidence:** High

**Problem**

README описывает YAML как способ настроить весь pipeline, включая `topic-filter`, `output-pii-scan`, `sensitivity`, `mode`, `entities`, `strategy`, `categories`, `audit`, `metrics` и `llm-judge`. В `GuardrailAutoConfiguration` поддержаны только пять типов rail: `jailbreak-detect`, `pii-mask`, `input-length`, `toxicity-check`, `output-length`. Например, `topic-filter` из примера README и `output-pii-scan` из примера README просто попадают в `default` и пропускаются.

Даже для поддерживаемых типов большинство параметров не читается:

- `JailbreakDetector` получает только priority — `sensitivity`, `mode` и multilingual-настройки игнорируются.
- `PiiMasker` получает только priority — `entities` и `strategy` игнорируются.
- `ToxicityChecker` получает только priority — `categories` игнорируются.
- `GuardrailConfig.llmJudge`, `audit`, `metrics` разобраны в модель, но нигде не применяются; всегда используется `new DefaultAuditLogger()`, кастомный metrics не подключается.

Пользователь может считать, что включил дополнительную проверку, но фактически она не создана. Это особенно опасно для security-конфигурации.

**Suggested fix**

Ввести единый реестр `RailFactory`/`RailRegistry`: тип rail → типизированный конфиг → builder → rail. Конфиги валидировать при старте, неизвестные поля и типы отклонять. Подключить `audit`, `metrics`, `llm-judge` либо удалить их из публичной YAML-схемы до реализации. Добавить тест на полный пример из README, проверяющий, что созданы все ожидаемые rails с ожидаемыми параметрами.

---

### [HIGH] LLM_JUDGE и HYBRID заявлены, но не реализованы

- **Location:** `jguardrails-detectors/src/main/java/io/jguardrails/detectors/input/jailbreak/JailbreakDetector.java:80-88`, `:195-207`; `jguardrails-core/src/main/java/io/jguardrails/config/GuardrailConfig.java:21-22`
- **Category:** Bug
- **Confidence:** High

**Problem**

`Mode` содержит `LLM_JUDGE` и `HYBRID`, README описывает `mode: hybrid` и `mode: llm-judge`, но в детекторе нет ни поля `LlmClient`, ни вызова LLM, ни логики эскалации. Для `LLM_JUDGE` выводится только warning и выполняется обычный pattern-режим; для `HYBRID` не выводится даже он. `jguardrails-llm` нигде не используется ядром или детекторами, `GuardrailConfig.LlmJudgeConfig` не применяется.

Это не просто отсутствующая функция: пользователь может выбрать semantic-режим для защиты от сложных атак и получить только regex/keyword-проверку, не узнав об этом из результата.

**Suggested fix**

Краткосрочно: запрещать `HYBRID`/`LLM_JUDGE` при сборке или явно возвращать ошибку конфигурации, а из README убрать обещания до реализации.

Долгосрочно: вынести LLM-проверку в отдельный этап/интерфейс `EscalationJudge` (или `LlmJudge`), а не встраивать провайдера в `JailbreakDetector`. Интерфейс объявить в core/отдельном API-модуле, провайдеров — в `jguardrails-llm`. Добавить stub-тесты для: pattern pass → LLM escalation, pattern block → no LLM call, timeout/error, malformed JSON от модели. В `JailbreakDetector` оставить только pattern-режим либо переименовать режимы так, чтобы их смысл был однозначен.

---

### [HIGH] Spring AI advisor теряет MODIFY-результат выходного rail

- **Location:** `jguardrails-spring-ai/src/main/java/io/jguardrails/spring/GuardrailAdvisor.java:94-108`
- **Category:** Bug
- **Confidence:** High

**Problem**

После `pipeline.processOutput(...)` advisor проверяет только `outputResult.isBlocked()`. Если output rail вернул `MODIFY` (например, `OutputPiiScanner` замаскировал данные), метод возвращает исходный `response`, а не текст из `outputResult`. В результате маскирование PII на выходе не применяется, хотя pipeline и audit считают, что текст был изменён.

Для входного текста аналогичная логика реализована корректно: `modifiedRequest` создаётся из `inputResult.getText()`. Выходной путь эту обработку пропускает.

**Suggested fix**

Если `outputResult` не заблокирован и его текст отличается от исходного, собрать новый `AdvisedResponse` с изменённым текстом, сохранив metadata/adviseContext исходного ответа. Покрыть тестами: PASS, BLOCK, MODIFY, а также ответ без текста/с несколькими generation.

---

### [HIGH] Настройки audit/privacy не применяются; чувствительный текст попадает в логи и audit-entry

- **Location:** `jguardrails-core/src/main/java/io/jguardrails/pipeline/GuardrailPipeline.java:110-112`, `:125-139`, `:198-212`; `jguardrails-core/src/main/java/io/jguardrails/config/GuardrailConfig.java:94-108`
- **Category:** Bug
- **Confidence:** High

**Problem**

`AuditConfig.includeOriginalText` и `enabled` нигде не используются. Pipeline всегда передаёт в `AuditEntry` исходный пользовательский/LLM-текст и результат модификации, даже если в YAML указано `include-original-text: false`. Пользовательский `AuditLogger` (README предлагает писать audit в БД/SIEM) получает полный `originalText`, что может привести к утечке PII.

Дополнительно:

- `GuardrailPipeline:112` логирует нормализованный вход целиком на уровне DEBUG — тот содержит исходные пользовательские данные.
- `DefaultAuditLogger` печатает `reason`; причины jailbreak/toxicity-детекторов включают совпавший фрагмент текста. Это может раскрывать содержимое запроса в логах даже без `originalText`.
- `audit.enabled: false` не отключает audit.

**Suggested fix**

Ввести единый `AuditPolicy`/редактор, применяемый до передачи события в logger. По умолчанию не сохранять и не логировать контент; хранить только метаданные (rail, категория, score, reason code). Для отладки предусмотреть явный opt-in с ограниченной длиной и маскированием. Убрать логирование полного текста из pipeline. Применять `audit.*` при сборке pipeline. Добавить тест с canary-секретом: при `include-original-text: false` он не должен встречаться ни в audit-entry, ни в логах.

---

### [MEDIUM] Мультиязычная фаза ToxicityChecker обходит фильтр категорий

- **Location:** `jguardrails-detectors/src/main/java/io/jguardrails/detectors/output/toxicity/ToxicityChecker.java:127-145`, `:215-222`
- **Category:** Bug
- **Confidence:** High

**Problem**

`activeSpecs` формируется с учётом `categories`, но вторая фаза безусловно ищет по общему списку `MultilingualToxicityKeywords.ALL`. Поэтому настройка `categories(PROFANITY)` не отключает мультиязычные оскорбления и угрозы.

Воспроизведено временным тестом:

```java
ToxicityChecker.builder()
    .categories(ToxicityChecker.Category.PROFANITY)
    .build()
    .process("我恨你", "q", RailContext.empty())
    .isBlocked(); // true
```

Фраза относится к hate/insult-группе, но всё равно блокируется. Тест после проверки удалён.

**Suggested fix**

Хранить мультиязычные ключевые слова вместе с категорией (например, в YAML разбить каждую языковую секцию на `hate`, `threats`, `insults` или добавить поле `category`). Собирать `KeywordMatcher` только из категорий, выбранных в builder. Добавить параметризованные тесты по языкам и категориям, включая отключение всех категорий.

---

### [MEDIUM] Ошибки rail при fail-open не попадают в metrics и audit

- **Location:** `jguardrails-core/src/main/java/io/jguardrails/pipeline/GuardrailPipeline.java:143-156`, `:216-229`
- **Category:** Bug
- **Confidence:** High

**Problem**

`recordError(rail.name())` вызывается только в ветке `if (!config.isFailOpen())`. При `failOpen(true)` исключение rail пишет только `log.warn`, а затем пропускается. В результате:

- счётчик ошибок не растёт;
- нет audit-события о сломанной защите;
- мониторинг не видит, что guardrail фактически не выполнял проверку.

Fail-open — сознательный выбор, но он не должен делать отказ невидимым.

**Suggested fix**

Вызывать `metrics.recordError(...)` до разветвления по стратегии. Добавить безопасное audit-событие (rail name, exception class, phase; без payload). Покрыть тестами оба режима и проверить, что fail-open увеличивает error metric и пишет audit, но не блокирует запрос.

---

### [MEDIUM] JsonSchemaValidator проверяет синтаксис JSON, а не JSON Schema

- **Location:** `jguardrails-detectors/src/main/java/io/jguardrails/detectors/output/format/JsonSchemaValidator.java:26-69`
- **Category:** Bug / Improvement
- **Confidence:** High

**Problem**

Класс и README называют проверку JSON Schema, но builder не принимает schema, а `process` лишь вызывает `readTree` и проверяет, что результат не null. Любой валидный JSON — число, строка, массив, объект неверной структуры — проходит. Для structured output это создаёт ложное чувство контроля: модель может вернуть JSON без обязательных полей, и guardrail его пропустит.

`readTree("null")` также возвращает `NullNode`, а не Java `null`, поэтому проверка `node == null` не защищает от JSON-литерала `null`.

**Suggested fix**

Разделить два класса: `JsonSyntaxValidator` (проверка парсинга) и настоящую проверку по JSON Schema с явной схемой в builder. Если полноценная schema-валидация пока не нужна, переименовать класс и README. Ограничить размер входного документа и глубину вложенности; не включать текст parser-ошибки в публичный ответ и audit без редакции. Добавить тесты на валидный JSON неверной формы.

---

### [MEDIUM] У интеграций нет тестов; streaming-путь не покрыт

- **Location:** `jguardrails-llm`, `jguardrails-spring-ai`, `jguardrails-langchain4j` (каталогов `src/test` нет); `GuardrailAdvisor.java:75`, `GuardrailChatModelFilter.java:59`
- **Category:** Improvement
- **Confidence:** High

**Problem**

Gradle запускал `test` для этих модулей с результатом `NO-SOURCE`; тесты есть только у core и detectors. Именно поэтому дефекты auto-configuration, YAML-маппинга и потери `MODIFY` не были обнаружены.

Кроме того, интеграции реализуют только блокирующий путь (`CallAroundAdvisor.aroundCall`, `ChatLanguageModel.generate`). Для streaming-вызовов Spring AI/LangChain4j отдельные адаптеры не предоставлены, а README формулирует поведение как «all ChatClient calls» / «all generate() calls». Если приложение использует streaming, защита может не применяться; это нужно либо реализовать, либо явно запретить/задокументировать.

**Suggested fix**

Добавить тестовые контуры с fake/stub model:

- Spring Boot: `ApplicationContextRunner` для auto-configuration, проверка bean-ов и состава pipeline.
- Spring AI: stub `CallAroundAdvisorChain`, PASS/BLOCK/MODIFY input и output.
- LangChain4j: stub `ChatLanguageModel`, несколько UserMessage, блокировка, модификация ответа.
- LLM clients: локальный HTTP stub (JDK `HttpServer`/MockWebServer) для успеха, non-2xx, таймаута, невалидного JSON.

Для streaming либо добавить `StreamAroundAdvisor`/стриминговую обёртку с проверкой финального и промежуточного контента, либо явно отключать streaming при активных guardrails. Решение зафиксировать в README и тесте.

---

### [MEDIUM] PatternLoader молча принимает некорректные правила

- **Location:** `jguardrails-detectors/src/main/java/io/jguardrails/detectors/config/PatternLoader.java:404-430`, `:472-518`, `:520-524`
- **Category:** Bug / Improvement
- **Confidence:** High

**Problem**

Загрузчик не валидирует структуру правил:

- отсутствие `pattern` превращается в строку `"null"` и компилируется как валидный regex/ключевое слово;
- отсутствие `id` даёт `"(unknown)"`; несколько таких записей могут перезаписать друг друга в map;
- неизвестное значение `type` не считается ошибкой и трактуется как `REGEX`;
- `flags` по умолчанию `CI`, что может быть неожиданно для чувствительного к регистру правила.

В результате опечатка в security-правиле не останавливает загрузку, а правило начинает работать иначе или не ловит нужный текст. Непроверяемые касты (`(List<Map<String, Object>>) section`) дают неинформативные `ClassCastException` при неверной структуре YAML.

**Suggested fix**

Ввести строгую валидацию при загрузке: обязательные непустые `id` и `pattern`/`keyword`, уникальность id, допустимый enum type, явная обработка отсутствующих полей, сообщение с именем файла, секции и индексом записи. Для недоверенных/пользовательских файлов поддержать строгий режим по умолчанию. Добавить тесты на malformed YAML. Для тяжёлых regex дополнительно рассмотреть ограничение времени/длины и документировать риск ReDoS.

---

### [MEDIUM] Java 17 не проверяется как API-контракт

- **Location:** `build.gradle.kts:43-48`
- **Category:** Improvement
- **Confidence:** High

**Problem**

Проект собирается на JDK 25 (проверено: `openjdk 25.0.5`), но задаёт только `sourceCompatibility = 17` и `targetCompatibility = 17`. Это ограничивает синтаксис и версию байткода, но не запрещает использование API, появившихся после Java 17. Такой код успешно скомпилируется и упадёт с `NoSuchMethodError`/`NoClassDefFoundError` у потребителя на Java 17, хотя README обещает Java 17+.

**Suggested fix**

Использовать `options.release.set(17)` (или Java toolchain 17) для компиляции и запускать тесты в CI как минимум на JDK 17 и на более новых LTS. Это фиксирует реальную границу API, а не только версию байткода.

---

### [LOW] LLM-клиенты игнорируют часть LlmRequest

- **Location:** `jguardrails-llm/src/main/java/io/jguardrails/llm/OpenAiClient.java:106-111`; `jguardrails-llm/src/main/java/io/jguardrails/llm/OllamaClient.java:101-113`
- **Category:** Bug
- **Confidence:** High

**Problem**

`OpenAiClient` всегда отправляет `defaultModel` из builder и игнорирует `LlmRequest.getModel()`. `OllamaClient` также игнорирует модель из запроса и не передаёт `temperature`/`maxTokens`. Для будущего LLM-as-judge это ограничивает выбор модели на один клиент и делает контракт `LlmRequest` неочевидным. Ошибки HTTP включают тело ответа в сообщение исключения, что может попасть в логи.

**Suggested fix**

Использовать модель из запроса, если она задана, с fallback на модель клиента; явно задокументировать, какие параметры поддерживаются каждым провайдером. Ограничить размер читаемого тела ответа и не включать сырое тело ошибки в сообщение, доступное внешнему пользователю. Добавить HTTP-stub тесты.

---

### [LOW] Версии зависимостей расходятся между каталогом и модулями

- **Location:** `gradle/libs.versions.toml:10-12`; `jguardrails-spring-ai/build.gradle.kts:4-5`; `jguardrails-core/build.gradle.kts:3-5`; `jguardrails-llm/build.gradle.kts:3`
- **Category:** Improvement
- **Confidence:** High

**Problem**

Version catalog объявляет `spring-ai = "1.0.0"` и `spring-boot = "3.2.5"`, но модуль Spring AI компилируется с `spring-ai-core:1.0.0-M6`, а остальные модули дублируют версии Jackson строками. Каталог фактически не является источником истины; версии могут разойтись при обновлении. Текущая комбинация Spring Boot 3.2.x / Spring AI milestone также требует отдельной проверки совместимости при переходе на Jackson 3 и Spring Boot 4.

**Suggested fix**

Перевести модули на version catalog/BOM и зафиксировать одну совместимую матрицу версий. Для Spring-интеграций выбрать актуальную поддерживаемую линию Spring Boot/Spring AI и протестировать её; не оставлять заявленную в каталоге версию, отличную от фактически используемой.

## Positive observations

- Чёткое разделение `core` / `detectors` / интеграций; ядро не зависит от фреймворков.
- Rails и движки в основном иммутабельны; `RegexPatternEngine`, `KeywordAutomatonEngine` и `CompositePatternEngine` корректно разделяют состояние и потокобезопасны.
- Aho-Corasick и разделение `REGEX`/`KEYWORD` — хорошая основа для производительности на больших словарях.
- Fail-closed выбран стратегией по умолчанию для ошибок rail.
- PII-паттерны имеют продуманный порядок обработки и явное обоснование, почему нормализация не применяется к маскированию.
- В детекторах есть содержательные тесты, включая мультиязычные сценарии и ограничение ложных срабатываний для `THIRD_PERSON_ABUSE`.
- Нормализация текста уже вынесена в отдельный интерфейс — это хорошая точка расширения для Unicode/обфускации.

## Validation

| Проверка                                                                      | Результат                                                                                                                                                                                                        |
| ----------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `.\gradlew.bat test --no-daemon`                                              | `BUILD SUCCESSFUL`; тесты выполнялись только в `jguardrails-core` и `jguardrails-detectors`. У `jguardrails-llm`, `jguardrails-spring-ai`, `jguardrails-langchain4j`, `jguardrails-examples` — `test NO-SOURCE`. |
| `jar tf jguardrails-spring-ai-1.0.0.jar`                                      | В JAR есть `GuardrailAutoConfiguration.class`, но нет `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`.                                                                        |
| Временный тест на `ToxicityChecker` с `categories(PROFANITY)` и текстом `我恨你` | Подтвердил `BLOCK`; тест удалён после проверки.                                                                                                                                                                  |
| `java -version`                                                               | OpenJDK 25.0.5; сборка при этом заявляет Java 17 через source/target compatibility.                                                                                                                              |
| Статический разбор исходников                                                 | Подтверждены остальные находки; runtime-проверка Spring AI/LangChain4j не выполнялась из-за отсутствия тестового контура и тестовых зависимостей в этих модулях.                                                 |

## Next steps

Практический порядок работ с учётом находок и задуманных направлений развития описан в [ROADMAP.md](ROADMAP.md).

## Повторное ревью после M8 (2026-12-22)

### Закрытые находки

| Находка | Статус после проверки |
|---|---|
| Auto-configuration metadata отсутствовала | Закрыта: `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` присутствует; добавлены Boot-тесты. |
| Отсутствующий/неизвестный конфиг молча создавал пустой pipeline | Закрыта: missing config, unknown rail keys/types, empty pipeline (без `allow-empty`) падают на старте. |
| YAML применялся частично | Закрыта для M0–M8: поддержаны все заявленные rail-типы, audit/metrics, `llm-judge`, `policy.path`/`tenant-paths`, `threshold-profile(s)`, `contextual-provenance`; неизвестные ключи отклоняются. |
| LLM_JUDGE/HYBRID заявлены, но не реализованы | Закрыта в M7: semantic escalation вынесена в `EscalationJudge`/`LlmJudge`; `jailbreak-detect.mode` явно ограничен `pattern`, неподдерживаемые режимы отклоняются. |
| Spring AI теряет MODIFY output | Закрыта: `GuardrailAdvisorTest` проверяет PASS/BLOCK/MODIFY. |
| Audit/privacy настройки не применялись | Закрыта: raw text omitted by default, `audit.enabled`/log-level работают; ошибки rail логируются только классом исключения, без stacktrace/текста; причины встроенных детекторов не содержат исходный текст. |
| Мультиязычная токсичность обходила фильтр категорий | Закрыта тестами категорий. |
| Fail-open ошибки не попадали в metrics/audit | Закрыта: `recordError`/`recordFailOpen` и audit фиксируют оба режима. |
| JsonSchemaValidator проверял только синтаксис | Закрыта: `JsonSyntaxValidator` проверяет только синтаксис, deprecated-алиас сохранён; в 1.1.0 добавлен `JsonSchemaOutputValidator` со строгим JSON Schema subset и fail-closed проверкой неподдерживаемых keywords при сборке. |
| Нет тестов интеграций / streaming | Закрыта: тесты Spring AI, LangChain4j, LLM-клиентов, streaming refusal и Spring Boot конфигурации; `ChatClientCustomizer` автоматически подключает call/stream advisors. |
| PatternLoader молча принимал некорректные правила | Закрыта strict-валидацией и тестами. |
| Java 17 не проверялся как API-контракт | Закрыта: `options.release.set(17)`, CI на JDK 17/21/25. |
| LLM-клиенты игнорировали часть `LlmRequest` и светили body в ошибках | Закрыта: request model/options учитываются, body ограничен и не попадает в сообщение ошибки. |
| Версии расходятся между каталогом и модулями | Закрыта для production/test зависимостей: корневой build использует `libs.versions.toml` (включая test BOM/libs). |

### Остаточные ограничения после M8 и добивки (2026-12-22)

Закрыто дополнительно:

- **Полное покрытие адаптеров:** Spring AI `GuardrailAdvisor` и LangChain4j `GuardrailChatModelFilter` проверяют system-сообщения, всю историю, assistant tool-call аргументы, tool-response/result сообщения, все output generations и output tool-call аргументы; модификации записываются обратно, BLOCK/REVIEW останавливает до делегата. Неизвестные/multimodal модификации fail-closed.
- **Контекст адаптеров:** по умолчанию строится `ConversationContext` из сообщений; context-factory overloads передают доверенные `PolicyFacts`, tenant/role и correlation/session ids.
- **Tool/RAG auto-config:** `tool-guard`/`rag-guard` в YAML, fail-closed validation, auto-configured `ToolCallGuard`/`RagContextGuard` beans; безопасные defaults.
- **MDC и риск-метрика:** `correlationId`/`sessionId` в SLF4J MDC на время фазы; pipeline пишет `recordRiskScore` без двойного счёта bucket.

Остающиеся ограничения/технический долг:

- **Streaming не буферизуется:** выбран явный fail-closed отказ; приложение может реализовать собственный buffering.
- **Нет прямой OpenTelemetry SDK-интеграции:** есть Micrometer-адаптер; OTLP настраивается через `OtlpMeterRegistry`/Spring Boot.
- **Полноценный JSON Schema draft-2020-12 не поддерживается:** `JsonSchemaOutputValidator` покрывает строгий subset (type/properties/required/additionalProperties/items/enum/const/bounds/pattern); неподдерживаемые keywords (`allOf`, `anyOf`, `oneOf`, `$ref` и т.п.) отклоняются при сборке rail, а `JsonSyntaxValidator` проверяет только синтаксис.
- **Зависимости Spring AI 1.0.0-M6 / LangChain4j 0.32.0 устарели относительно современных upstream API:** см. матрицу совместимости в `README.md` и `MIGRATION.md`; обновление требует отдельной миграции адаптеров.
- **Red-team CLI** запускается через `RedTeamMain`/Gradle task, не выделен в отдельный executable distribution; **human-review очередь** не входит в ядро.

### Дополнительные исправления по итогам повторного ревью (2026-12-22)

После повторного ревью закрыты все 14 находок (1 Critical, 3 High, 8 Medium, 2 Low):

- **Critical:** зарезервированные метки вердикта LLM (`sanitizer`, `hard-deny`, `legacy-*`, `require-review`) отклоняются `LlmJudge`, не копируются в `Signal.labels`; `REQUIRE_REVIEW_LABEL` даёт floor `REVIEW` в decision/policy engine; `MODIFY` без replacement text переводится в `REVIEW` fail-closed.
- **High:** `ContextualProvenanceStage` не выводит provenance по совпадению текста с документом (только явный `InputProvenance.DOCUMENT`); `ChatClientCustomizer` приложения не подавляет guardrail-customizer; `REVIEW` fallback устойчив к `monitor`/кастомным профилям и policy `ALLOW`.
- **Medium:** `RedTeamMain --incident` читает pretty JSON/JSONL через `loadIncident`; `OpenAiClient`/`OllamaClient` получили общий deadline и bounded streaming reader; cost budget резервируется атомарно; `ToolCallGuard` проходит полный audit/metrics/decision путь; учитывается текущий risky input в накопленном риске; auto-config закрыт `@ConditionalOnClass`; fail-closed rail error пишет BLOCKED metric/audit; `GuardrailAdvisor` проверяет все generations.
- **Low:** `MODIFIED`/`ERROR` audit содержат correlation/session/risk/action; `llm-judge` как источник ставится только при реальном изменении action.
- Регрессионные тесты добавлены в `JudgeReviewHardeningTest`, `LlmJudgeTest`, `ReviewHardeningTest`, `ContextualProvenanceStageTest`, `ToolCallGuardTest`, `GuardrailAdvisorTest`, `GuardrailAutoConfigurationTest`, `OpenAiClientTest`, `OllamaClientTest`, `RedTeamTest`. План дальнейших работ обновлён в `PLAN.md`.