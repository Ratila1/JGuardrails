# Миграция JGuardrails 1.0.0 → M1 (Jackson 3)

Документ описывает изменения этапа **M1 «Jackson 3 и чистый build»** и то, что нужно знать потребителям библиотеки.

## 1. Что изменилось

- Jackson 3 **3.1.4 LTS** зафиксирован через `tools.jackson:jackson-bom` в version catalog (`gradle/libs.versions.toml`).
- Jackson 2 databind/YAML удалён из всех модулей. Аннотации остаются в артефакте 2.x (`com.fasterxml.jackson.core:jackson-annotations:2.21`), как и требует Jackson 3.
- `jackson-datatype-jdk8` удалён из version catalog и зависимостей: в Jackson 3 поддержка jdk8-типов встроена в databind.
- Добавлен внутренний утилитарный класс `io.jguardrails.internal.json.JsonMappers`: один `JsonMapper` и один `YAMLMapper` с одинаковыми ограничениями чтения. Он **не является публичным API** и может меняться между версиями.
- Задача `Gradle check` теперь включает `checkNoJackson2`, которая падает сборку, если в исходниках появился импорт `com.fasterxml.jackson.databind.*` или `com.fasterxml.jackson.core.*` (кроме `com.fasterxml.jackson.annotation.*`). CI выполняет `./gradlew build` на JDK 17, 21 и 25.
- Минимальная версия Java для потребителей остаётся **17** (`options.release.set(17)`).

## 2. Замена пакетов

| Было (Jackson 2) | Стало (Jackson 3) |
|---|---|
| `com.fasterxml.jackson.databind.ObjectMapper` | `tools.jackson.databind.ObjectMapper` |
| `com.fasterxml.jackson.databind.json.JsonMapper` | `tools.jackson.databind.json.JsonMapper` |
| `com.fasterxml.jackson.dataformat.yaml.YAMLMapper` | `tools.jackson.dataformat.yaml.YAMLMapper` |
| `com.fasterxml.jackson.databind.DeserializationFeature` | `tools.jackson.databind.DeserializationFeature` |
| `com.fasterxml.jackson.databind.JsonNode` | `tools.jackson.databind.JsonNode` |
| `com.fasterxml.jackson.core.StreamReadConstraints` | `tools.jackson.core.StreamReadConstraints` |
| `com.fasterxml.jackson.core.JsonProcessingException` | `tools.jackson.core.JacksonException` (unchecked) |
| `com.fasterxml.jackson.annotation.JsonProperty` | без изменений (артефакт `jackson-annotations:2.21`) |

## 3. Те, кто использует JGuardrails как зависимость

Публичный API JGuardrails не возвращает типы Jackson (кроме аннотаций на моделях конфигурации), поэтому для обычного приложения достаточно обновить саму зависимость JGuardrails. Если приложение ранее явно подключало `jackson-databind` 2.x «для JGuardrails», эту зависимость можно удалить.

- `jguardrails-core` объявляет `api(jackson-annotations)` и `implementation(jackson-databind)`, `implementation(jackson-dataformat-yaml)`;
- `jguardrails-llm` и `jguardrails-detectors` объявляют databind как `implementation`;
- BOM подключён в каждом модуле через `implementation(platform(libs.jackson.bom))`.

Если ваш код сам парсит JSON/YAML через Jackson 2 и передаёт результаты в JGuardrails, миграция на Jackson 3 не обязательна, но не смешивайте Jackson 2 и 3 в одном публичном API.

## 4. Изменения в поведении

### Строгая конфигурация

`YamlConfigLoader` использует `YAMLMapper` с `FAIL_ON_UNKNOWN_PROPERTIES` и `FAIL_ON_TRAILING_TOKENS`. Опечатка в ключе (включая вложенные секции `audit`, `metrics`, `llm-judge`, `config` рельсов) теперь приводит к `GuardrailException` на старте. Пустой документ даёт контролируемую `GuardrailException`, документ без ключа `jguardrails` — дефолтную конфигурацию с предупреждением; ни один из случаев не приводит к `NullPointerException`.

### Ограничения чтения

`JsonMappers` задаёт единые `StreamReadConstraints`:

- максимальный документ — 1 000 000 байт;
- максимальная строка — 100 000 символов;
- максимальная глубина вложенности — 64.

`JsonSyntaxValidator` (и его deprecated-псевдоним `JsonSchemaValidator`) и LLM-клиенты (`OpenAiClient`, `OllamaClient`) используют один и тот же mapper. Превышение лимитов блокируется/превращается в `GuardrailException` без попадания фрагментов ответа в reason.

### Исключения

В Jackson 3 парсеры бросают `JacksonException` — unchecked-исключение. Граничные слои JGuardrails ловят его и превращают в `GuardrailException` с безопасным сообщением. `readValue`/`writeValueAsString` больше не бросают checked `IOException`; `IOException` остаётся только при работе с файлами и потоками.

### Устаревшие методы

`JsonNode.asText()` заменён на `asString()` в LLM-клиентах (в Jackson 3 `asText()` помечен deprecated). Annotation-импорты остаются прежними.

## 5. Spring-интеграции

В M1 сохранена заявленная линия Spring Boot 3.2.5 + `spring-ai-core` 1.0.0-M6: сборка и тесты Spring-адаптера проходят на этой связке. `spring-ai-core` 1.0.0-M6 — последняя версия этого артефакта; GA/2.x используют другие координаты (например, `spring-ai-client-chat`) и требуют отдельной миграции адаптеров на Spring Boot 4.x. Это осознанно вынесено за рамки M1, чтобы не смешивать миграцию Jackson с миграцией Spring-стека. Несовместимой compileOnly-зависимости относительно заявленной линии не осталось.

### Актуальные upstream API (сверено по современной документации, 2026-12-22)

- **Spring AI 1.0+:** `CallAroundAdvisor`/`StreamAroundAdvisor` переименованы в `CallAdvisor`/`StreamAdvisor`, `AdvisedRequest`/`AdvisedResponse` — в `ChatClientRequest`/`ChatClientResponse`; текущий адаптер использует API `1.0.0-M6` и требует отдельной миграции.
- **LangChain4j 1.x:** используются `ChatModel`/`StreamingChatModel` и `chat(...)`; 0.x API `ChatLanguageModel`/`StreamingChatLanguageModel`/`generate(...)`, на которое опирается текущий адаптер, не компилируется с 1.x.
- **Micrometer OTLP/OpenTelemetry:** `MicrometerGuardrailMetrics` принимает `MeterRegistry`; экспортёр OTLP (`OtlpMeterRegistry` / `management.otlp.metrics.export.*`) настраивает приложение.
- **Jackson 3:** `tools.jackson.*` для databind/core/YAML, аннотации остаются в `com.fasterxml.jackson.annotation`; используется `tools.jackson:jackson-bom`.

## 6. Проверка после обновления

```bash
./gradlew build
./gradlew checkNoJackson2
```

Обе команды должны завершаться успешно; `build` включает `check`, а значит и проверку отсутствия Jackson 2.

## 7. Связанные файлы

- `ROADMAP.md`, разделы M1 и 5.7
- `RELEASE_NOTES.md`
- `gradle/libs.versions.toml`
- `jguardrails-core/src/main/java/io/jguardrails/internal/json/JsonMappers.java`
- `.github/workflows/ci.yml`
