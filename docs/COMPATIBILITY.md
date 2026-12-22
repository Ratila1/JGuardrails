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

The 1.0.x release line remains the place for the milestone/0.x integrations; this 1.1.x tree
does not claim or test support for Spring AI `1.0.0-M6` or LangChain4j `0.32.0`. If your
application cannot upgrade, pin JGuardrails 1.0.x until migration is complete.
