# Compatibility Matrix

## Java and build

| Component | Supported | Tested in CI |
|---|---|---|
| JDK | 17+ (`options.release=17`) | 17, 21, 25 |
| Gradle | Wrapper in repository | 9.x wrapper |
| Jackson | 3.x (`tools.jackson.*`) | 3.1.4 |
| JUnit | 5.x | 5.10.2 |

## Framework integrations

| Module | Required upstream line | Tested against | Old line |
|---|---|---|---|
| `jguardrails-spring-ai` | Spring AI 1.0+ | 1.1.8 | 1.0.0-M6 is **not** supported (API renamed) |
| `jguardrails-langchain4j` | LangChain4j 1.0+ | 1.25.0 | 0.32.0 is **not** supported (`ChatModel.chat` API) |

`jguardrails-langchain4j` also provides native `InputGuardrail`/`OutputGuardrail` wrappers
(`GuardrailInputGuardrail`/`GuardrailOutputGuardrail`) over the shared `GuardrailPipeline`.
They are compiled against `langchain4j-core` only and are wired into AI Services with
`AiServices.inputGuardrails(...)`/`outputGuardrails(...)` from the `dev.langchain4j:langchain4j`
module (LangChain4j 1.25.0). Synchronous AI Service calls are supported; asynchronous/reactive
modes follow LangChain4j's default `validateAsync` behavior.

### Spring AI API mapping (1.x)

| 0.x / milestone API | 1.x API used |
|---|---|
| `CallAroundAdvisor` | `CallAdvisor` |
| `StreamAroundAdvisor` | `StreamAdvisor` |
| `AdvisedRequest` | `ChatClientRequest` (with `Prompt`) |
| `AdvisedResponse` | `ChatClientResponse` |
| `aroundCall` / `aroundStream` | `adviseCall` / `adviseStream` |
| `nextAroundCall` / `nextAroundStream` | `nextCall` / `nextStream` |

Context factory signature is now `Function<ChatClientRequest, RailContext>`.

### LangChain4j API mapping (1.x)

| 0.x API | 1.x API used |
|---|---|
| `ChatLanguageModel.generate(List<ChatMessage>)` | `ChatModel.chat(ChatRequest)` |
| `StreamingChatLanguageModel.generate(List, handler)` | `StreamingChatModel.chat(ChatRequest, StreamingChatResponseHandler)` |
| `Response<AiMessage>` | `ChatResponse` (`aiMessage()`, `toBuilder()`) |
| `StreamingResponseHandler<AiMessage>` | `StreamingChatResponseHandler` |

### Old versions

The 1.1.0 release is the place for the milestone/0.x integrations; this 2.3.0 tree does not
claim or test support for Spring AI `1.0.0-M6` or LangChain4j `0.32.0`. If your application
cannot upgrade, pin JGuardrails 1.1.0 until migration is complete.
