# Streaming Positioning

JGuardrails 1.1.0 is **blocking-only** when guardrails are active.

## Behavior

- Spring AI: `GuardrailStreamAroundAdvisor` implements `StreamAdvisor` and throws
  `GuardrailException` from `adviseStream` before the model is invoked.
- LangChain4j: `GuardrailStreamingChatModelFilter` implements `StreamingChatModel` and throws
  `GuardrailException` from `chat(ChatRequest, StreamingChatResponseHandler)` /
  `doChat(...)` before the delegate is invoked.
- No partial token is ever emitted and no mid-stream cancellation/rollback is needed because
  the stream is refused eagerly. Adapters are registered by default in Spring Boot
  auto-configuration so a streaming call cannot silently bypass blocking guardrails.

## Why

Output rails (toxicity, PII, schema, length) and policy decisions need the complete response.
Passing tokens through as they arrive would let unsafe or PII-bearing content reach the caller
before detection. A future opt-in streaming guard would need sentence/chunk buffering, bounded
buffer/time limits, fail-closed stop semantics and cancellation of upstream generation.

## Tests and operations

- `GuardrailStreamAroundAdvisor` is tested by `GuardrailAutoConfigurationTest`: the stream
  advisor bean is wired and `adviseStream` throws before any chain call.
- `GuardrailStreamingChatModelFilterTest`: the delegate is never invoked and no handler
  callbacks run.
- If your application needs streaming, keep streaming endpoints outside the guarded call path
  and apply JGuardrails to complete messages at a buffered boundary, or track the streaming
  guard work as a feature request. Do not disable the advisors on a streaming ChatClient.
- Client timeouts and cancellation do not apply to guardrail refusal itself; they continue to
  apply normally to blocking model calls.
