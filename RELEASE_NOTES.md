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
