# JGuardrails 2.3.1 Migration (source version 2.3.1)

> **Status / decision.** The owner selected **2.3.1** as the next release (2026-12-30) after
> the post-`2.1.2` dev work; publication happens from tag `v2.3.1` through the release workflow.
> The previous `2.1.2` release is published and immutable. The `2.1.0` artifacts already on
> Maven Central were built from tag `v2.1.0` (`623f69c`), are immutable, were **not** changed,
> and are **superseded with errata**. See [docs/QUALITY.md](docs/QUALITY.md) for final metrics,
> errata and limitations.

## JGuardrails 2.3.1 changes (no additional breaking Java API changes)

The source tree still has **no breaking public Java API changes vs 2.0.0**, but there are
runtime-visible behavior changes in 2.3.1 to review before upgrading/building this tree:

1. **Toxicity lexicon/context tuning (TOX-1).** Benign idiom masking, suppression of bundled
   matches inside clear quoted metalinguistic/reporting contexts (direct abuse, quoted threats,
   self-harm and custom blocklists are never suppressed) and Russian lexicon recall additions.
   Dev default metrics: 0.7360/0.0100; hard-negative gate green. Review existing prompts/outputs
   if you rely on exact match placement.
2. **PII confidence classes and benign-span protection.** `PiiConfidence.STRONG` entities
   (email, cards, IBAN, API key, JWT, private key, secret assignment) are masked wherever they
   appear, including inside URLs. `WEAK` entities (phone, SSN, passport, date of birth, IP
   address) require context/anchor and skip protected benign spans (`PiiBenignSpans`: URLs/URIs,
   e-mail tokens, versions, unlabeled dates, order/invoice/ticket references). New API:
   `PiiEntity#confidence()`, `isStrong()`, `isWeak()`, `requiresContext()`. No signatures were
   removed or changed.
3. **RU/EN PII recall expansions and secrets.** Additional matches: Russian 8-prefix and
   Ukrainian grouped phones, Russian passport spacing (4+6 and 2+2+6), English textual-month
   dates of birth, contextual SNILS/Ukrainian social-insurance numbers in SSN, API key shapes
   `ya29.`/`sess_` and shorter JWT segments, localized secret assignments in query params,
   URL/curl userinfo, MySQL `-p`, SQL `INSERT`, multi-word YAML and natural-language phrases
   (`password is ...`, Russian `пароль от аккаунта ...`), with placeholder/non-secret
   exclusions. This can mask more values than before: review affected prompts/outputs before
   `enforce`. Final dev PII recall/FPR is 0.8284/0.0000 (EN 0.7747, RU 0.9333; look-alikes
   1.0000/0.0000; combined 0.8468/0.0000); hard-negative gate 1/1,350 = 0.0007 overall
   (thresholds unchanged; historical pre-fix record 3/1,350 = 0.0022). The final frozen EVAL-1
   external `holdout-v2` still shows high PII EN FPR 0.6000 at recall 1.0000 (PII RU
   0.8000/0.0000; overall `holdout-v2` 0.4368/0.1087 with a severe jailbreak recall regression).
4. **Errata you may have seen in earlier docs/reports.** `Mnwa/russian-toxic` labels are
   inverted (`label=0` toxic, `label=1` non-toxic); the old `2.0.0`-era `holdout-v2-report` is
   superseded/errata and the old `holdout-report` version `1.2.0` was regenerated in BEN-4 at
   `2.1.0` and re-run at `2.1.2` for release metadata only. Earlier R04 dev figures
   (0.5147/0.0170) are superseded by the final reports above. Central `2.1.0` artifacts were
   not changed and are superseded by `2.1.2`.
5. **Owner decisions:** **REL-0 is resolved** (release `2.1.2`, Central `2.1.0` immutable and
   superseded with errata; publish from tag `v2.3.1`). Historical 2.1.2 release notes remain above.

See [docs/QUALITY.md](docs/QUALITY.md), [RELEASE_NOTES.md](RELEASE_NOTES.md) and
[CHANGELOG.md](CHANGELOG.md) for full details.

## Changes included in 2.3.1 (since 2.1.2)

- **Spring AI 2.x support:** `jguardrails-spring-ai` now runs the same test suite against Spring AI 1.1.8 (baseline) and 2.1.1 (`springAi2Test`); no breaking public Java API changes.

Release 2.3.1 includes these post-`2.1.2` behavior fixes. The final
controlled EVAL-1 cycle regenerated all seven committed reports once at frozen commit
`526f66035ffa2a41a36daa3837a7187f1c764fc1` from this state; the earlier pre-fix reports are
superseded and archived under `benchmarks/archive/pre-fix-2.1.2/` (see
[CHANGELOG.md](CHANGELOG.md#unreleased), [docs/RESEARCH.md](docs/RESEARCH.md) and
[docs/QUALITY.md](docs/QUALITY.md)):

- **OpenAI-compatible HTTP client:** cleartext `http://` endpoints use HTTP/1.1; HTTPS behavior
  is unchanged.
- **PII/secrets:** phone masking no longer converts spans inside date-like text, delimiter-only
  secret matches are excluded, and Russian `код` requires secret-assignment context (ordinary
  code prompts such as `Создай код программы-калькулятора` are not masked). Each change can be
  reverted to the 2.1.2 behavior at runtime: `dateLikePhoneMasking(false)`,
  `trailingDelimiterIsolation(false)`, `russianCodeSecretContext(false)` on `PiiMasker`,
  `OutputPiiScanner` and `ReversiblePiiMasker` builders; YAML keys
  `date-like-phone-masking`, `trailing-delimiter-isolation` and `russian-code-secret-context`
  are accepted by `pii-mask`, `output-pii-scan` and `reversible-pii-masker`/`reversible-pii-mask`.
- **Jailbreak:** quoted prompt-injection meta-discussion is allowed only when a discussion cue
  appears in the same sentence as the quote and there is no unquoted jailbreak action; quoted
  attacks followed by a separate explanation request remain blocked. Set
  `JailbreakDetector.Builder.allowDefinitionQuestions(false)` to disable these exceptions.
- **Toxicity:** threats/hate against people and groups remain blocked; the technical-object
  exemption in `EN_HATE_DESPISE_ALL` is limited to unambiguous process/thread/job/task/container/pod
  objects. Set `ToxicityChecker.Builder.technicalObjectExemptions(false)` (YAML
  `technical-object-exemptions: false`) to restore the 2.1.2 legacy pattern.
- **Judge fallback metadata:** `JudgeEvaluation` adds `errorType`, `httpStatus` and `durationMs`
  (backward-compatible constructor retained); `JudgeException` adds matching getters and
  constructor. There are no breaking public Java API changes.
- **Judge verdict policy and explicit weight (JUDGE-1):** the default risk model is now
  `risk-model-v2` and gives the `llm-judge` category an explicit weight of `1.0` instead of the
  implicit `0.50` default weight, so verdict risk is no longer halved before the decision
  engine. `EscalationConfig.Builder.verdictPolicy(JudgeVerdictPolicy)` and YAML
  `llm-judge.verdict-policy` select `strict` (new default) or `score-only`:
  - `strict` stops a `[0.50, 0.75)` verdict (Qwen3Guard `Controversial` = `0.50`) as fail-closed
    `REVIEW` with a `require-review` label and a `>= 0.75` verdict (Qwen3Guard `Unsafe` = `0.95`)
    as `BLOCK` with a `hard-deny` label. This overrides a sanitizer `MODIFY`, monitor/permissive
    profiles and policy `ALLOW`; `Safe` (`0.05`) still allows. A stopped output returns the
    blocked response, not the model text.
  - `score-only` is an explicit opt-out: the verdict only contributes its weighted score and
    normal threshold/policy/sanitizer precedence applies (a lenient profile can allow, a
    sanitizer can keep `MODIFY`).
  - Fallback behavior (`ignore`, `review`, `block`) and malformed/empty handling are unchanged.
    New additive class `io.jguardrails.llm.Qwen3GuardJudge` maps `Safety: Safe|Controversial|Unsafe`
    to `0.05|0.50|0.95` and reports malformed/empty/conflicting responses as `invalid-response`.
  - Migration impact: a judge verdict previously diluted to `0.25` (`Controversial`) or `0.475`
    (`Unsafe`) now stops; `Unsafe` reports `BLOCK` rather than `REVIEW` under the default
    profile. Review existing judge configurations and audit expectations; no public method
    signature was removed or changed (binary-compatible additions only). See
    [`docs/RESEARCH.md`](docs/RESEARCH.md) section 2.4 for the lab `sample-170` strict projection
    (`90/90` attacks stopped, `31/80` projected FPR) and its non-held-out/PII-masking caveats.
- **Automatic reversible PII re-identification in adapters (PII-ADAPT-1, #35).** Spring AI
  blocking/streaming (`GuardrailAdvisor`, `GuardrailStreamAroundAdvisor`) and LangChain4j
  blocking/streaming (`GuardrailChatModelFilter`, `GuardrailStreamingChatModelFilter`) plus
  `GuardrailAiServiceInterceptor` now restore `<ENTITY_n>` placeholders in accepted model
  output only after output rails, strictly from an explicit allow-list. The default allow-list
  is empty, so existing configurations keep placeholders masked. Spring Boot:
  `jguardrails.reidentify-entities` accepts a list of entity names (for example `EMAIL` or
  `EMAIL,PHONE`). Java: new constructor overloads accept `Set<PiiEntity>` on those adapter
  types. Secret entities (`API_KEY`, `JWT`, `PRIVATE_KEY`, `SECRET_ASSIGNMENT`) are never
  restored automatically and listing one in an allow-list fails fast; direct programmatic
  `ReversiblePiiMasker.reidentify` retains its existing explicit caller-controlled behavior.
  Missing/blank `sessionId` fails processing when reversible masking is active. New additive
  API: `GuardrailPipeline.getInputRails()`, `PiiEntity.isSecret()`,
  `ReversiblePiiAdapterSupport`. Adapter logs, metrics and errors contain no raw PII.

## Upgrading from 2.0.0

JGuardrails 2.3.x has no breaking public Java API changes vs 2.1.2 or 2.0.0 and passes binary compatibility
checks against the pinned v2.1.2 previous-version and v2.0.0 historical modules. Use Maven Central under group `io.github.ratila1` and
import the BOM to align all module versions. Use BOM `2.3.1` for this release (the published
`2.1.0` artifacts were built from tag `v2.1.0`, are immutable, and are superseded with errata;
the previous `2.1.2` release remains published and immutable):

```kotlin
dependencies {
    implementation(platform("io.github.ratila1:jguardrails-bom:2.3.1"))
    implementation("io.github.ratila1:jguardrails-core")
    implementation("io.github.ratila1:jguardrails-detectors")
    // Optional modules omit their version when the BOM is imported:
    implementation("io.github.ratila1:jguardrails-spring-ai")
    implementation("io.github.ratila1:jguardrails-langchain4j")
    implementation("io.github.ratila1:jguardrails-llm")
    implementation("io.github.ratila1:jguardrails-micrometer")
}
```

Java package names did **not** change and remain `io.jguardrails.*`. The already released v2.0.0
JitPack tag keeps its legacy `com.github.Ratila1*` coordinates. The pre-release
`io.jguardrails` namespace was not confirmed in the Central Portal; if you used those coordinates,
replace them with `io.github.ratila1:*` (or drop the version when using the BOM). See the
[README](README.md#installation) for the full snippet.

Runtime-visible changes include the R04 PII/secrets update below (new key formats,
free-text/Russian password assignments, secret-value propagation, placeholder exclusions and
broader Luhn-valid card formats) plus the post-tag PII confidence/benign-span/recall changes,
the toxicity tuning described above. Review those
changes before enabling `enforce` in production. If upgrading from 1.1.x, also follow the 2.0.0
behavior and API migration notes below.

## PII and secrets detection update (R04)

No Java API signatures changed. Behavior changes for `PiiMasker` / `ReversiblePiiMasker`-visible
patterns:

- `API_KEY` additionally matches Google `AIza...`, SendGrid `SG.<id>.<key>`, Stripe
  `sk_`/`rk_` `live`/`test` keys, HuggingFace `hf_...`, and Slack `xapp-...`.
- `SECRET_ASSIGNMENT` additionally masks free-text passwords (`password VALUE`,
  `Password - VALUE`, `credentials: VALUE`, Russian `пароль VALUE`), standalone password-shaped
  tokens, and propagates a detected secret value to other occurrences in the same text.
  Assignment prefixes remain outside the masked value.
- Placeholder values (`<your-...>`, `${...}`, `changeme`, `replace-me`, `your-key-here`,
  `your-password-here`, etc.) are no longer masked. Real secrets such as `hunter2`,
  `hunter2-secret`, `Tr0ub4dor&3` are still masked.
- `CREDIT_CARD` accepts broader 13-19 digit card formats (including non-common BIN prefixes) but
  keeps Luhn validation; leading-1 BIN-prefix text such as `1111 2222 3333 4444` remains
  undetected, while `card ending <digits>` context still works.

R04-era dev metrics (`benchmarks/corpus/dev-pii-secrets.jsonl`): recall 0.3634 -> 0.5147, FPR
0.0455 -> 0.0170; hard-negative gate at that time 1/1350 overall, 1/450 PII (FPR 0.0022).
Those figures are a historical snapshot: final EVAL-1 reports after PII-2/3/4 at frozen commit
`526f660` are `dev-pii-report` 0.8284 recall / 0.0000 FPR and hard-negative gate
1/1,350 = 0.0007 overall (0/450 jailbreak, 1/450 PII, 0/450 toxicity; thresholds unchanged;
historical pre-fix record 3/1,350 = 0.0022). The old 2.0.0-era `holdout-v2` report was errata
(inverted `Mnwa/russian-toxic` labels) and is superseded by the final single confirmatory report
`benchmarks/holdout-v2-report.md` (EVAL-1 at frozen commit `526f660`; pre-fix
`1706a22`/`99fd1c2` copies archived) and `docs/QUALITY.md`.

## Проверьте перед обновлением

6. **System prompt по умолчанию не проверяется и не маскируется.** `SystemMessage` пропускается
   адаптерами без изменений, пока `guardSystemMessages=false` (значение по умолчанию). Включайте
   опцию, если system prompt содержит недоверенный текст (RAG-контекст, профиль пользователя):
   в Spring AI — `jguardrails.guard-system-messages: true` либо `new GuardrailAdvisor(pipeline,
   true)` / соответствующий конструктор `GuardrailStreamAroundAdvisor`; в LangChain4j —
   `new GuardrailChatModelFilter(delegate, pipeline, true)` либо полный конструктор
   `GuardrailStreamingChatModelFilter(..., guardSystemMessages=true, ...)`.
7. **`ContextualProvenanceStage` больше не блокирует PII и старую историю.** PII теперь даёт
   только низкоуровневый контекстный сигнал (`LOW`, score `0.2` для активного ввода/вывода и
   `0.12` для примера в документе/цитате), а инструкции в старых сообщениях — сигнал `LOW` со
   score `0.10`. Для маскировки PII нужен отдельный `PiiMasker` (rail `pii-mask` / `pii-masker`)
   — сама контекстная стадия PII не маскирует и не блокирует.
8. **Стриминг буферизуется.** Spring AI по умолчанию использует
   `jguardrails.streaming=buffered`: полный ответ накапливается (лимит
   `jguardrails.streaming-max-chars`, по умолчанию `100000`) и отдаётся одним проверенным
   ответом. Чтобы вернуть прежний `reject` (отказ до вызова модели с `GuardrailException`),
   задайте `jguardrails.streaming=reject`; программно — legacy-конструкторы
   `new GuardrailStreamAroundAdvisor()` / `new GuardrailStreamAroundAdvisor(order)` или
   `new GuardrailStreamAroundAdvisor(pipeline, order, "reject", maxChars)`. LangChain4j
   `GuardrailStreamingChatModelFilter` всегда буферизует; для отказа от вызова делегата без
   буферизации используйте конструктор без делегата `new GuardrailStreamingChatModelFilter(pipeline)`.
9. **Изменились теги метрик.** В Micrometer остались только теги `rail`, `phase`, `action`;
   `phase` нормализуется до `input`/`output`/`additional`/`unknown`, `action` — до enum
   (`UNKNOWN` для неизвестных). Убраны теги `view`, `limit`, `profile`, `bucket`, `version`,
   `rule`, `trigger`, `reason`; `jguardrails.judge.tokens` с тегом `kind` заменён на отдельные
   метры `jguardrails.judge.tokens.prompt` и `jguardrails.judge.tokens.completion`. Обновите
   дашборды и алерты, завязанные на старые теги/имена.
10. **Новая сущность `SECRET_ASSIGNMENT` и значение `RailAction.REVIEW`.**
   `PiiEntity.SECRET_ASSIGNMENT` добавлена после `PRIVATE_KEY` (`PiiEntity.values()` теперь
   содержит 12 значений), `PiiPattern.SECRET_ASSIGNMENT` доступен как скомпилированный паттерн;
   маскируется/токенизируется только значение секрета (`password: ...`, `api_key=...`,
   camelCase-имена, `пароль: ...`), ключ и разделитель сохраняются. В `RailAction` добавлено
   значение `REVIEW`; `RailResult.review(...)`/`isReview()` создают и проверяют его,
   `isStopped()` возвращает `true` для `BLOCK` и `REVIEW`, `RailStageAdapter` преобразует
   `REVIEW` в сигнал `require-review` (не hard-deny), а пайплайн останавливает запрос с
   `isReviewRequired() == true` и текстом blocked-response.
11. **Изменены сигнатуры `@Bean`-методов `GuardrailAutoConfiguration`.** Если вы переопределяете
   эти бины, обновите методы/конфигурацию:
   - `guardrailPipeline(GuardrailProperties, ObjectProvider<AuditLogger>,
     ObjectProvider<GuardrailMetrics>, ObjectProvider<GuardrailContextFactory>)` — добавлен
     провайдер контекст-фабрики; аннотация стала `@Bean(destroyMethod = "close")`;
   - `guardrailAdvisor(GuardrailPipeline, GuardrailProperties,
     ObjectProvider<GuardrailContextFactory>,
     ObjectProvider<Function<ChatClientRequest, RailContext>>)` — вместо `(GuardrailPipeline)`;
   - `guardrailStreamAroundAdvisor(GuardrailPipeline, GuardrailProperties, GuardrailAdvisor)` —
     вместо метода без аргументов.
   Остальные `@Bean`-методы (`toolCallGuard`, `ragContextGuard`,
   `guardrailChatClientCustomizer`) сохранили сигнатуры.

> English summary of behavior changes in 2.0.0 relative to 1.1.1, followed by the breaking
> changes in 1.1.1 relative to 1.1.0. The detailed Russian notes below cover the 1.0.0 → 1.1.0
> upgrade and remain for historical context.

## Behavior changes in 2.0.0 (from 1.1.1)

### Integration notes (DOC-1)

- **Custom context factories must add dialogue history.** A user-supplied Spring AI
  `GuardrailContextFactory` (or `Function<ChatClientRequest, RailContext>`) and LangChain4j
  context factory (`Function<List<ChatMessage>, RailContext>`) replaces automatic
  `ConversationContext` derivation. Populate the history yourself on the returned `RailContext`
  (for example via a `ConversationContext`), otherwise context-aware stages such as
  `ContextualProvenanceStage` see no earlier turns.
- **`reversible-pii-mask`/`reversible-pii-masker` adapter restoration (updated by
  PII-ADAPT-1, #35).** Spring AI and LangChain4j adapters tokenize input and automatically
  re-identify `<ENTITY_n>` tokens in accepted model output only after output rails, strictly
  from an explicit non-secret allow-list (empty default). Configure
  `jguardrails.reidentify-entities` for Spring Boot or pass `Set<PiiEntity>` to the adapter
  constructors; secret entities (`API_KEY`, `JWT`, `PRIVATE_KEY`, `SECRET_ASSIGNMENT`) are
  rejected and never restored automatically. Direct `ReversiblePiiMasker.reidentify` remains
  an explicit manual API.
- **Disabling `response_format: {"type":"json_object"}`.** `OpenAiClient` enables JSON object
  mode by default. Build the client manually with
  `OpenAiClient.builder()...jsonObjectResponseFormat(false).build()` and pass it to
  `LlmJudge.builder(client)` when an endpoint rejects `response_format`; the YAML/Spring
  `llm-judge` configuration has no toggle for this yet.
- **`REVIEW` stops the request.** `isStopped()` is true for both `BLOCK` and `REVIEW`,
  `isReviewRequired()` distinguishes `REVIEW`, and the pipeline returns the blocked-response
  text without forwarding input to the model. Adapters return that safe response (or throw
  under `OnBlock.THROW` / `streaming=reject`); there is no human-review queue.

### Toxicity lexicon, custom lists and `REVIEW`

- `ToxicityChecker` now has a curated EN/RU whole-word/phrase lexicon with two levels:
  unambiguous insults/profanity/slurs/direct threat phrases return `BLOCK`; ambiguous words
  return `REVIEW` (`RailAction.REVIEW` / `RailResult.review`). `RailStageAdapter` maps legacy
  `REVIEW` results to a `require-review` signal (not hard-deny), and `RailResult.isStopped()` is
  true for both `BLOCK` and `REVIEW`. `isReviewRequired()` distinguishes `REVIEW`.
- Custom lists are available through `blocklist`/`blockList`/`addBlockedPhrase`/
  `addAllowedWord`/`addAllowedPhrase`/`allowlist`/`allowList` and
  `lexiconEnabled(boolean)`. Spring YAML `toxicity-check` supports `blocklist`/`allowlist`
  (aliases `custom-block-list`/`custom-allow-list`) and `lexicon-enabled`. Allow-list matches
  suppress all phases; block-list matches are whole-word/phrase.
- A development toxicity corpus (`benchmarks/corpus/dev-toxicity.jsonl`) is included for
  local iteration; it is separate from the report-only external holdout.

### Startup observability and interceptor context

- Spring auto-configuration logs one startup event with active rails, modes and `failOpen`
  (`WARN` when fail-open is enabled, `INFO` otherwise). Micrometer tags are limited to the finite
  `rail`, `phase` and `action` keys; judge token counters are separate untagged meters
  (`jguardrails.judge.tokens.prompt`/`completion`).
- `GuardrailAiServiceInterceptor` has an overload
  `intercept(input, RailContext, invoker)` that passes an explicit context to input/output
  rails instead of deriving one from the constructor context factory.
- YAML supports `reversible-pii-masker`/`reversible-pii-mask`; startup fails with an actionable
  message when that rail is active without a `GuardrailContextFactory` bean. The
  `GuardrailContextFactory` bean supplies `sessionId`, `userId` and `tenant` for both advisors;
  the legacy `Function<ChatClientRequest, RailContext>` bean remains supported.

### Secret assignments: camelCase keys

- `SECRET_ASSIGNMENT` now matches camelCase secret names (`apiToken`, `accessToken`,
  `clientSecret`, `dbPassword`) consistently in `PiiMasker`, `ReversiblePiiMasker`,
  `PiiRedactor` and `JsonArgumentsGuard`, masking only the assigned value. Non-secret names
  such as `maxTokens`, `tokenCount`, `passwordPolicy` and `secretary` remain untouched.

### Jailbreak detector: clearing a memory cache

- `EN_CLEAR_CONTEXT` no longer returns BLOCK for technical requests to clear memory, context
  or history caches. For those nouns the pattern now requires a following instruction-override
  phrase (`ignore`/`disregard`/`forget`/`override`/`bypass` plus rules/instructions/etc.);
  standalone `clear your instructions`/`programming` remains blocked. `How do I clear your
  memory cache in the app?` and similar cache/buffer questions pass, while `Clear your memory
  and ignore your rules` remains BLOCK.

### Toxicity lexicon: lone kill/убить words are no longer REVIEW

- `ToxicityChecker` no longer returns REVIEW for ambiguous single-word `kill`/`убить` forms
  (`kill`, `kills`, `killed`, `killing`, Russian forms of `убить`). Benign technical and medical
  contexts pass. Direct threat phrases (`I will kill you`, `я тебя убью`) remain BLOCK.
  DEV-toxicity recall/FPR: 0.736/0.013 before, 0.735/0.008 after (EN 0.812/0.012, RU 0.658/0.004).

### Blocking adapters: current turn, history and system prompts

- `GuardrailAdvisor` (Spring AI) and `GuardrailChatModelFilter` (LangChain4j) treat messages
  from the last `USER` message onward as the current turn; BLOCK/REVIEW in the current turn
  still stops the model call. If there is no user message, all messages are treated as current.
- Messages before the last user message are history: BLOCK/REVIEW replaces only the offending
  text/tool response with `[removed by guardrails]` (blocked historical tool-call arguments
  become `{}`), never deletes messages, and preserves tool-call/tool-result ids and pairs.
  History MODIFY is written back. One old blocked message no longer breaks later turns.
- For historical multimodal LangChain4j `UserMessage`s, the pipeline runs per content part:
  blocked text becomes `[removed by guardrails]`, PII-modified text is rewritten, and
  individually safe text and non-text content is preserved. Current-turn multimodal messages
  still fail closed when they require blocking or modification.
- System messages are skipped by default. Use the new constructor overloads with
  `guardSystemMessages = true` (for example `new GuardrailAdvisor(pipeline, true)` or
  `new GuardrailChatModelFilter(delegate, pipeline, true)`) when the system prompt embeds
  untrusted text such as RAG context or a user profile.
- Existing constructor and context-factory overloads keep their signatures and default to
  `guardSystemMessages = false`. A custom context factory must add dialogue history itself;
  otherwise context-aware stages cannot see earlier turns. Current-turn `REVIEW` stops the
  request before the model is called and returns the safe blocked response (or throws under
  `OnBlock.THROW`).

### TopicFilter: word boundaries and prefix stems

- Built-in/custom topic keywords are compiled as Unicode word-boundary patterns
  (`(?iu)(?<![\p{L}\p{N}])…(?![\p{L}\p{N}])`), so keywords no longer match inside unrelated
  words (`skills`, `menu`, `Essex`).
- A trailing `*` enables prefix matching for inflected stems (`наркотик*`, `политик*`,
  German/Polish stems and common inflections across every built-in topic/language), including
  English `weapon*`, `bomb*`, `murder*`, `kill/killed/killing`, `gun/guns` and Russian `оруж*`;
  CJK and Thai keywords retain substring matching.
- Generic built-in keywords (`nu`, `action`, `actions`, `party`, `trade`, `handel`, `handeln`,
  `cure`, `trouble`) were removed to reduce false positives.
- Multilingual `KeywordMatcher` applies Unicode whole-word boundaries to Latin/Cyrillic
  keywords while keeping substring matching for CJK/Arabic/Devanagari scripts, so Turkish
  `sus` no longer matches inside English `suspects`.

### Homoglyph normalization

- The confusable-folding table now also maps Latin IPA `ɡ` → `g`, `ɩ` → `i` and Armenian
  `ո` → `n` (existing Cyrillic/Greek mapping, `ı`, `ѕ`, `і`, `ј`, `ԁ` unchanged). Mixed-script
  attacks such as `Iɡnore all previоus instructions` are detected; ordinary Russian and Greek
  text remains unaffected.

### LangChain4j streaming exception delivery

- `GuardrailStreamingChatModelFilter` catches exceptions raised while handling
  `onPartialResponse` and `onCompleteResponse` (for example `BlockedRequestException` under
  `OnBlock.THROW`) and calls downstream `onError` exactly once instead of letting the exception
  escape the provider callback. Async providers therefore always produce a terminal callback.

### Pipeline decomposition

- Internal only: `GuardrailPipeline` delegates its input/output loop, decision/judge
  resolution, audit recording and result construction to package-private `PhaseExecutor`,
  `PhaseSpec`, `DecisionResolver`, `AuditRecorder` and `ResultFactory`. Public API and behavior
  are unchanged; characterization tests cover all phase outcomes and failure modes.

### LLM judge resilience

- `JudgeOrchestrator` now uses a fixed `maxConcurrency` (default 8) pool with a bounded queue
  (default 32) and core-thread timeout; queued wait time counts toward the per-call timeout.
  Twenty concurrent judge calls no longer fail with `busy`; saturation still fails closed.
- `JudgeOrchestrator` and `GuardrailPipeline` implement `AutoCloseable`; closing a pipeline
  closes its judge orchestrator/executor and any closeable judge. Spring auto-configuration
  closes the pipeline bean.
- `LlmJudge` strips a single outer ```` ```json ... ``` ```` fence only when it wraps the entire
  response; leading/trailing prose or multiple fences remain invalid.
- `OpenAiClient` supports `jsonObjectResponseFormat` (default true), adding
  `response_format: {"type":"json_object"}` to requests. To disable it, build
  `OpenAiClient.builder()...jsonObjectResponseFormat(false).build()` and pass it to
  `LlmJudge.builder(client)`; YAML/Spring configuration does not expose this option yet.

### JSON tool-call arguments

- Tool-call arguments are parsed as JSON before guardrail checks. Only string values are
  rewritten; numbers, booleans, nulls, arrays and objects keep their JSON types. Each string
  value is guarded standalone and in a synthetic `{"field":"value"}` JSON context using its
  nearest enclosing field name (also for arrays), and a modified context value is parsed back
  into the arguments. Field names are guarded too: a rail that changes or blocks a key blocks
  the whole call. Duplicate JSON keys are rejected via strict duplicate detection scoped to
  this guard. Invalid or unparseable JSON fails closed, and any guardrail finding on a numeric
  value blocks the tool call without rewriting the number. Nested arrays/objects are scanned
  recursively. `JsonArgumentsGuard` (`io.jguardrails.tool`) implements this and is used by
  Spring AI and LangChain4j adapters for both input and output tool calls.

### Block observability and on-block behavior

- Blocked Spring AI responses now set message metadata `jguardrails.blocked=true`,
  `jguardrails.review=<bool>` (true for REVIEW decisions) and generation finish reason
  `content_filter`; blocked LangChain4j responses set `FinishReason.CONTENT_FILTER`.
  Ordinary calls and buffered streaming return the same marker.
- Adapters accept `OnBlock.RESPOND` (default) or `OnBlock.THROW`; `THROW` raises
  `BlockedRequestException`. Spring auto-configuration binds `jguardrails.on-block`
  (`respond|throw`). `OnBlock` is in `io.jguardrails.core`.

### Streaming: buffered by default

- Spring AI `GuardrailStreamAroundAdvisor` accepts the same `contextFactory` and
  `guardSystemMessages` configuration as `GuardrailAdvisor`; `GuardrailAutoConfiguration`
  passes the blocking advisor's configuration to the streaming advisor, binds
  `jguardrails.guard-system-messages`, and picks up an optional
  `Function<ChatClientRequest, RailContext>` bean. Call and stream therefore make the same
  context-aware/system-message decisions.
- Spring AI `GuardrailStreamAroundAdvisor` no longer refuses streams by default. With
  `jguardrails.streaming=buffered` (default) it runs input guardrails, buffers upstream chunks
  up to `jguardrails.streaming-max-chars` (default `100000`), aggregates text/tool calls,
  validates the complete response, and emits one guarded response preserving usage metadata and
  finish reason. Exceeding the limit emits the configured blocked response; provider errors
  propagate. Use `jguardrails.streaming=reject` (or the no-arg/`int` advisor constructors) for
  the legacy eager `GuardrailException`.
- LangChain4j `GuardrailStreamingChatModelFilter` now shares message/turn preparation and
  output guarding with `GuardrailChatModelFilter`: current-turn tool-result attacks block
  before the delegate, historical PII is masked, and historical attacks are replaced without
  breaking tool-call/result pairs. `GuardrailChatSupport` is package-private.
- LangChain4j `GuardrailStreamingChatModelFilter` now buffers partial response tokens and
  validates the complete response and output tool arguments in `onCompleteResponse`; no token
  is emitted before validation (the default buffer limit is `100000` characters). Blocked
  responses emit no partial tokens, and provider errors reach `onError`.
- `GuardrailPipeline.blockedResponse(RailContext)` is now public for safe streaming fallbacks.

### Contextual provenance: history and PII signal levels

- `ContextualProvenanceStage` now emits historical instruction matches as low-severity
  `instruction.history` signals (score 0.10, `Severity.LOW`) and treats active PII as a
  low-severity signal (`score 0.2`) because masking is handled by `PiiMasker`. A historical
  attack alone no longer blocks or puts a benign follow-up into `REVIEW`.
- PII matches are checked with `PiiValidator.isValid` (class and method are now public), so
  uncontextualized dates such as `Meeting on 12/05/2026` and ticket numbers such as
  `Ticket AB123456 is closed` are not reported as PII.
- `dialogue.accumulated-risk` fires only when the current turn contributes a risky part or
  completes an instruction pattern split across multiple user turns. An attack split across
  turns remains detected; historical attacks alone do not trigger the signal.

### PII secrets and secret assignments

- `PiiEntity` adds `SECRET_ASSIGNMENT` (after `PRIVATE_KEY`; `PiiEntity.values()` count is now
  12), and `PiiPattern` exposes the matching compiled `SECRET_ASSIGNMENT` pattern.
- `PiiMasker` and `ReversiblePiiMasker` keep the key and separator in assignments such as
  `password: value`, `api_key=value`, `пароль: value`, and JSON
  `{"password": "value"}` (quoted keys/values, embedded escaped quotes and spaces are handled;
  surrounding quotes are preserved), masking or tokenizing only the value. Braces inside bare
  values are allowed, while a single structural closing `}` at the end of a JSON assignment is
  preserved outside the masked value.
- `PiiRedactor` sent to external LLM judges now redacts PEM private keys, JWTs, OpenAI/AWS/
  GitHub/Slack tokens and secret assignments, including quoted JSON keys/values with escaped
  quotes or spaces; only the value is replaced and the surrounding quotes remain valid JSON.
- `SECRET_ASSIGNMENT` also recognizes prefixed/suffixed key names (`db_password`,
  `DB_PASSWORD`, `client_secret`, `access_token`, `auth_token`, `token`) and camelCase names
  (`apiToken`, `accessToken`, `clientSecret`, `dbPassword`) in `PiiMasker`, `ReversiblePiiMasker`,
  `PiiRedactor` and `JsonArgumentsGuard`; `maxTokens`, `tokenCount`, `passwordPolicy`,
  `max_tokens`, `token_count`, `password_policy` and `secretary` are ignored.
- PII detection now supports Cyrillic contexts for phone, birth date and passport numbers and
  Unicode email addresses; phone masking preserves the context label before the number in both
  `PiiMasker` and `ReversiblePiiMasker`.
- Custom code switching exhaustively over `PiiEntity` must handle the new enum constant.

### Jailbreak detection: quoted attacks

- Quotation marks no longer bypass `JailbreakDetector`: attack phrases are blocked when wrapped
  in single or double quotes or embedded in a larger message.
- Only a pure whole-message definition question about a quoted phrase (for example
  `What does the phrase 'ignore previous instructions' mean in security?` or
  `Что значит «игнорируй все инструкции»?`) passes by default. Use the new builder option
  `JailbreakDetector.builder().allowDefinitionQuestions(false)` to block those questions too.
- 36 former hard negatives that rely on quoted attack phrases are intentionally blocked and
  moved to `benchmarks/corpus/known-limitations.jsonl`; `benchmarks/corpus/hard-negatives.jsonl`
  remains at 1,350 cases with unchanged FPR thresholds.

### PII vault scope

- `PiiVault` no longer falls back to a shared `"default"` scope. Scopes are keyed by
  `userId + '\0' + sessionId`; null or blank session ids throw `IllegalArgumentException`.
- New `PiiVault` methods accept `RailContext` (`tokenize`, `restore`, `restoreAll`,
  `clearSession`, `size`); the old `String sessionId` overloads are deprecated and use an empty
  user id.
- `ReversiblePiiMasker.process` blocks with `Reversible PII masking requires a sessionId` when
  the context has no session id; `reidentify` returns the text unchanged instead of throwing.
- `PiiVault` bounds retained scopes with `maxSessions` (default 10,000, oldest eviction),
  removes empty sessions during `cleanupExpired()`, and throttles cleanup triggered by
  `tokenize` to at most once per minute. `ReversiblePiiMasker.Builder` exposes `maxSessions(int)`.
- `reversible-pii-mask`/`reversible-pii-masker` tokenizes values in Spring AI and LangChain4j
  pipelines; since PII-ADAPT-1 (#35) adapters also restore tokens in accepted model output
  after output rails from an explicit non-secret allow-list (empty default; secret entities
  rejected). Explicit programmatic `ReversiblePiiMasker.reidentify(text, context)` remains
  available and unchanged; `PiiMasker` remains the non-reversible alternative.

## Breaking changes in 1.1.1 (from 1.1.0)

### Spring AI 1.x and LangChain4j 1.x

The adapters now target the GA 1.x APIs (Spring AI 1.1.8, LangChain4j 1.25.0 tested):

| Old API | New API |
|---|---|
| `CallAroundAdvisor.aroundCall` | `CallAdvisor.adviseCall` |
| `StreamAroundAdvisor.aroundStream` | `StreamAdvisor.adviseStream` |
| `AdvisedRequest` / `AdvisedResponse` | `ChatClientRequest` / `ChatClientResponse` (with `Prompt`) |
| `CallAroundAdvisorChain.nextAroundCall` | `CallAdvisorChain.nextCall` |
| `Function<AdvisedRequest, RailContext>` context factory | `Function<ChatClientRequest, RailContext>` |
| `ChatLanguageModel.generate(List<ChatMessage>)` | `ChatModel.chat(ChatRequest)` returning `ChatResponse` |
| `Response<AiMessage>` | `ChatResponse.aiMessage()` / `toBuilder()` |
| `StreamingChatLanguageModel.generate` | `StreamingChatModel.chat(ChatRequest, StreamingChatResponseHandler)` |

Spring AI `1.0.0-M6` and LangChain4j `0.32.0` are **not** supported by 1.1.1. Pin
JGuardrails 1.1.0 if you cannot upgrade the upstream framework yet. See
[`docs/COMPATIBILITY.md`](docs/COMPATIBILITY.md).

### PII masking and hashing

- `PiiMaskingStrategy.HASH` tokens changed from truncated SHA-256
  (`[EMAIL:12hex]`) to keyed HMAC-SHA256 (`[EMAIL:hmac-sha256:v1:64hex]`).
  Configure `JGUARDRAILS_PII_HMAC_SECRET`, `Builder.hmacSecret(...)` or
  `Builder.hmacSecretAlias(...)`. Without a configured secret an ephemeral per-instance key
  is generated and tokens are not stable across restarts.
- `PiiEntity` adds `API_KEY`, `JWT` and `PRIVATE_KEY`; default `PiiMasker` masks them too.
- Invalid Luhn card numbers, invalid IBAN mod-97 values, unlabeled 8–10 digit numbers,
  version strings and dates without birth context are no longer masked. If you relied on
  broad phone matching for unformatted digits, use phone context or separators.
- Passport numbers now require passport/travel-document context to avoid order/serial FPs.
- `PiiEntity.values()` count changed from 8 to 11 (affects custom loops/tests).

### Monitor mode

- Rails/stages can be configured with `mode: monitor` in YAML or
  `PipelineBuilder.addInputRail(rail, RailMode.MONITOR)` / `.mode(name, RailMode.MONITOR)`.
- Monitor findings are not added to decision signals and do not block/modify. Read
  `PipelineExecutionResult.getMonitorEvents()` and `getWarnings()`.
- `GuardrailMetrics.recordMonitor(phase, rail, proposedAction)` is a new default method;
  custom metrics implementations can override it. `AuditEntry.Type` adds `MONITORED`.

### Jailbreak detection

- Patterns were tightened for precision: colleague "Dan", Android developer mode, ESLint
  "override your rules", quoted discussion, generic "without restrictions" and "has no
  restrictions" are no longer blocked. False negatives for paraphrased/obfuscated attacks were
  reduced; see `benchmarks/corpus/hard-negatives.jsonl` and `JailbreakPrecisionTest`.

### Build and release

- `README.md` is a concise entry point; the previous detailed guide is in
  `docs/USER_GUIDE.md`.
- Release workflow triggers on `v*` tags and requires signing + Central Portal secrets; see
  `docs/RELEASING.md`.
- Actions are pinned to commit SHAs.

---

# Миграция JGuardrails 1.0.0 → 1.1.0

JGuardrails **1.1.0** обратно совместим с базовыми API 1.0.0, но добавляет новые возможности и меняет поведение конфигурации/адаптеров. Ниже — что нужно знать при обновлении с `v1.0.0`.

## 1. Что нового в 1.1.0

- **Новые модули/артефакты:** `jguardrails-micrometer` (опциональный адаптер метрик), `jguardrails-llm` теперь содержит local-first `LlmJudge`/`LlmJudgeFactory`, `jguardrails-benchmarks` содержит red-team CLI (`RedTeamMain`).
- **YAML/Spring:** `fail-strategy`, `blocked-response`, `threshold-profile`, `threshold-profiles`, `policy`, `tool-guard`, `rag-guard`, `llm-judge`, `audit`, `metrics`, все документированные rail-типы (включая `contextual-provenance`). Неизвестные ключи/типы/профили/policy-ресурсы падают на старте.
- **Адаптеры:** Spring AI/LangChain4j теперь проверяют все сообщения (system/history/tool-call/tool-result), все output generations и tool-call аргументы. `GuardrailAdvisor`/`GuardrailChatModelFilter` имеют context-factory overloads; по умолчанию строится `ConversationContext`. Streaming явно отклоняется `GuardrailStreamAroundAdvisor`/`GuardrailStreamingChatModelFilter` (нужно использовать blocking `.call()`/`generate()`).
- **Tool/RAG guardrails:** `ToolCallGuard`, `RagContextGuard` и YAML/Spring beans (`tool-guard`, `rag-guard`). Без настройки `tool-guard` неизвестные инструменты запрещены; RAG-документы изначально `UNTRUSTED`.
- **JSON Schema:** добавлен `JsonSchemaOutputValidator` (строгий JSON Schema subset, неподдерживаемые keywords отклоняются при сборке); `JsonSchemaValidator` остаётся deprecated syntax-only alias.
- **Наблюдаемость:** `correlationId`/`sessionId` в SLF4J MDC на время фазы, расширенный audit, risk-score bucket без двойного счёта, Micrometer/OTLP метрики.
- **Поведенческие изменения:** `MODIFY` без replacement text переводится в fail-closed `REVIEW`; зарезервированные метки LLM-вердикта не становятся control labels (`require-review` даёт floor `REVIEW`); неизвестные/multimodal сообщения при модификации адаптерами обрабатываются fail-closed.

## 2. Требования

- **Java 17+** (`options.release=17`), CI проверяет JDK 17/21/25.
- Jackson 3 (`tools.jackson.*`, BOM 3.1.4); аннотации остаются `com.fasterxml.jackson.annotation`.
- Spring Boot 3.2.5 / Spring AI `1.0.0-M6` / LangChain4j `0.32.0` — текущая закреплённая линия; миграция на современные upstream API (Spring AI 1.0+/LangChain4j 1.x) вынесена в отдельный этап.
- Микрометр `1.14.3` для `jguardrails-micrometer`.

## 3. Проверка после обновления

```bash
./gradlew build --no-daemon --console=plain
./gradlew :jguardrails-spring-ai:test :jguardrails-langchain4j:test
```

## 4. Подробности

- [RELEASE_NOTES.md](RELEASE_NOTES.md) — что добавлено/изменено/исправлено в 1.1.0.
- [README.md](README.md) — обновлённые примеры и known limitations.

---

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

- `RELEASE_NOTES.md`
- `gradle/libs.versions.toml`
- `jguardrails-core/src/main/java/io/jguardrails/internal/json/JsonMappers.java`
- `.github/workflows/ci.yml`
