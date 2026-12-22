# План развития JGuardrails после M8 и повторного ревью

Дата: 2026-12-22. Основано на повторном ревью после M0–M8 (`review.md`).
Текущее состояние: M0–M8 реализованы; находки исходного и повторного ревью (Critical/High/Medium/Low) исправлены в коде и покрыты тестами; сборка `./gradlew build --no-daemon --console=plain` проходит.

## Закрыто после повторного ревью (2026-12-22)

| Находка | Исправление | Проверка |
|---|---|---|
| Critical: метки LLM-вердикта как управляющие (`sanitizer`, `hard-deny`) позволяли обойти проверку | `LlmJudge` отклоняет зарезервированные метки; `JudgeOrchestrator` хранит метки вердикта только в metadata; `Signal.REQUIRE_REVIEW_LABEL` даёт floor `REVIEW` в `DecisionEngine` и `PolicyEngine`; `MODIFY` без replacement text переводится в `REVIEW` fail-closed | `JudgeReviewHardeningTest`, `LlmJudgeTest`, `ReviewHardeningTest` |
| High: spoofing provenance по совпадению текста с документом | `ContextualProvenanceStage` по умолчанию считает input пользовательским; документный режим только явный `InputProvenance.DOCUMENT` | `ContextualProvenanceStageTest` (anti-spoof + document mode) |
| High: существующий `ChatClientCustomizer` приложения отключал guardrail-customizer | убран `@ConditionalOnMissingBean` у аддитивного `guardrailChatClientCustomizer` | `GuardrailAutoConfigurationTest` |
| High: fallback `REVIEW` открывал доступ под `monitor`/мягкими профилями и policy `ALLOW` | `require-review` floor действует до порогов и policy overrides | `JudgeReviewHardeningTest` |
| Medium: `RedTeamMain --incident` не использовал `loadIncident` | разделены режимы `--corpus`/`--incident`, `--incident` читает pretty JSON/JSONL | `RedTeamTest` (CLI-level) |
| Medium: HTTP-клиенты не ограничивали чтение тела/async-буфер | `BoundedHttp`: общий deadline, отмена, bounded streaming subscriber для OpenAI и Ollama | `OpenAiClientTest`, `OllamaClientTest` |
| Medium: гонка check-then-act в дневном cost budget | атомарная резервация worst-case стоимости с последующей сверкой/освобождением | `JudgeReviewHardeningTest` (concurrent) |
| Medium: блокировки `ToolCallGuard` не попадали в audit/metrics | `evaluateAdditionalSignals` проходит полный путь решения, метрик и audit; `ToolCallGuard` использует его при подключённом pipeline | `ToolCallGuardTest` |
| Medium: накопленный риск диалога не учитывал текущий рискованный ввод | текущий несвязанный risky input учитывается в счётчике | `ContextualProvenanceStageTest` |
| Medium: auto-configuration без Spring AI классов мог падать `NoClassDefFoundError` | `@ConditionalOnClass` для Spring AI advisor/chat client классов | `GuardrailAutoConfigurationTest` (`FilteredClassLoader`) |
| Medium: fail-closed ошибка rail не давала block metric/BLOCKED audit | ошибка rail пишет ERROR и BLOCKED audit + `recordBlock` для input/output | `ReviewHardeningTest` |
| Medium: Spring AI advisor проверял только первую `Generation` | проверяются все generations; модификация применяется ко всем, стоп в любой блокирует ответ | `GuardrailAdvisorTest` |
| Low: `MODIFIED`/`ERROR` audit не содержали risk/action | добавлены overloads `AuditEntry.modified/error` с decision metadata; pipeline передаёт decision | `ReviewHardeningTest` |
| Low: решения приписывались `llm-judge` даже без изменения action | `decisionSource` использует `llm-judge` только если вердикт изменил action (`judgeChanged`) | `HybridPipelineJudgeTest` |

## Закрыто после M8: оставшиеся явные проблемы (2026-12-22)

| Проблема | Исправление | Проверка |
|---|---|---|
| Адаптеры проверяли только `userText`/последнее `UserMessage` и финальный ответ | `GuardrailAdvisor` и `GuardrailChatModelFilter` проверяют system-сообщения, всю историю user/assistant, аргументы assistant tool-call, tool responses/results, все output generations и output tool-call arguments; MODIFY возвращается в сообщения, BLOCK/REVIEW останавливает до делегата; неизвестные/multimodal случаи при модификации fail-closed | `GuardrailAdvisorFullCoverageTest`, `GuardrailChatModelFilterFullCoverageTest`, существующие adapter-тесты |
| `ConversationContext`/`PolicyFacts` не заполнялись адаптерами | По умолчанию адаптеры строят `ConversationContext` из ролей/источников/trust; добавлены context-factory хуки для доверенных `PolicyFacts`, tenant/role, correlation/session ids | тесты policy `conversation.length` и `user.role` в обоих adapter full-coverage тестах |
| `ToolCallGuard`/`RagContextGuard` не были подключены к YAML/Spring | `GuardrailConfig` (`tool-guard`, `rag-guard`), fail-closed валидация и auto-config beans `ToolCallGuard`/`RagContextGuard`; по умолчанию неизвестные инструменты запрещены, RAG-документы untrusted | `GuardrailAutoConfigurationTest` (`guardrails-m9-tools-rag.yml`, invalid config, safe defaults) |
| `correlationId` не попадал в MDC | `GuardrailPipeline` выставляет `correlationId`/`sessionId` в SLF4J MDC на время фазы и восстанавливает предыдущие значения | `AuditCorrelationTest` |
| Точное распределение risk score не писалось pipeline | `recordDecision` вызывает `recordRiskScore`; `DefaultMetrics` больше не дублирует bucket в `recordDecision` | `MetricsM8Test` |

## Приоритет 0 — расширить покрытие адаптеров (безопасность) — ВЫПОЛНЕНО

Закрыто в разделе «Закрыто после M8»: полное покрытие сообщений/инструментов/RAG-контекста в обоих адаптерах, запись MODIFY обратно, fail-closed для неизвестных/multimodal модификаций, автоматический `ConversationContext` и context-factory хуки.

**Проблема:** Spring AI и LangChain4j адаптеры проверяют `userText`/последнее `UserMessage` и финальный ответ ассистента (включая все generations в Spring AI), но не системные сообщения, историю, RAG-документы и tool-call/tool-result сообщения, если приложение не вызывает `GuardrailPipeline`/`RagContextGuard`/`ToolCallGuard` вручную.

**Задачи:**
1. Единый адаптер «сообщения чата → `ConversationContext`» для Spring AI и LangChain4j (роль, содержимое, источник, trust, timestamp/id; system/history/tool-call/tool-result).
2. Проверять все недоверенные части промпта через input rails/contextual provenance, RAG-контекст через `RagContextGuard`, tool-call аргументы/результаты через `ToolCallGuard`.
3. Возвращать решение/санитизацию в адаптер: блокировка/REVIEW до вызова модели, модификация разрешённых частей, объяснимый результат.
4. Интеграционные тесты с fake-моделями для каждого источника (system/history/RAG/tool) и исходов (BLOCK/REVIEW/MODIFY).

**Критерий готовности:** ни одно сообщение/вложение/результат инструмента, попадающее в модель через адаптер, не обходит guardrails.

## Приоритет 1 — миграция устаревших интеграций

Зафиксированы Spring AI `1.0.0-M6` и LangChain4j `0.32.0`. Современные версии имеют несовместимые API (Spring AI 1.0+: `CallAdvisor`/`StreamAdvisor`, `ChatClientRequest`; LangChain4j 1.x: `ChatModel`/`StreamingChatModel`, `chat(...)`).

1. Выбрать поддерживаемую матрицу Spring Boot + Spring AI + Jackson 3 + Java 17/21/25.
2. Мигрировать Spring AI и LangChain4j адаптеры и тесты.
3. Обновить `gradle/libs.versions.toml`, README compatibility matrix, `MIGRATION.md`.
4. Добавить CI-компиляцию против минимальной/максимальной JDK-линии.

## Приоритет 2 — расширение интеграций

1. ~~Явные хуки передачи `ConversationContext`, `PolicyFacts` и `correlationId` в адаптерах~~ — выполнено в 2026-12-22 (context-factory overloads в обоих адаптерах, автопостроение `ConversationContext`).
2. ~~YAML/Spring auto-config для `ToolCallGuard` и `RagContextGuard`~~ — выполнено в 2026-12-22 (`tool-guard`/`rag-guard`, beans, fail-closed validation).
3. Red-team CLI как отдельный исполняемый distribution/артефакт с конфигурацией пайплайна.
4. Human-in-the-loop: модель результата `REVIEW` с идентификатором очереди/контекстом для приложения.

## Приоритет 3 — наблюдаемость и валидация форматов

1. Прямой OpenTelemetry SDK-адаптер при необходимости; сейчас доступен Micrometer/OTLP путь (`OtlpMeterRegistry`).
2. ~~Schema-aware JSON validator с явной схемой, ограничениями размера/глубины и тестами~~ — выполнено: `JsonSchemaOutputValidator` поддерживает строгий subset (type/properties/required/additionalProperties/items/enum/const/bounds/pattern), неизвестные keywords падают при сборке, ошибки не эхоят ответ; `JsonSyntaxValidator` остаётся syntax-only.
3. ~~Прокидывание `correlationId` в MDC~~ — выполнено: `GuardrailPipeline` выставляет/восстанавливает SLF4J MDC `correlationId`/`sessionId`; OTel baggage/trace attributes остаются на стороне интеграции.
4. ~~Вызов `recordRiskScore` из pipeline~~ — выполнено без двойного счёта bucket.

## Осознанные ограничения (не баги)

- **Streaming явно отклоняется** при активных guardrails (fail-closed выбор Roadmap); полноценный streaming guard требует буферизации/инкрементальной проверки и отдельного дизайна задержки.
- **Приложение обязано передавать `PolicyFacts` и `grantedPermissions`** — библиотека не выводит роли/права из пользовательского текста.
- **`JsonSyntaxValidator` не обещает JSON Schema-валидацию** — документация приведена в соответствие.
- **`REQUIRE_EXTRA_MODERATION` маппится в `REVIEW`** — отдельная очередь модерации не входит в ядро.

## Порядок проверки после каждого этапа

```bash
./gradlew build --no-daemon --console=plain
```

Обязательные проверки: `checkNoJackson2`, Java 17 release contract, все unit/integration-тесты, обновление README/MIGRATION/RELEASE_NOTES/ROADMAP/review.md.
