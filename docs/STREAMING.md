# Streaming Guardrails

Spring AI `.stream()` and LangChain4j `StreamingChatModel` are guarded by buffering the
complete model response before anything reaches the caller.

## Spring AI

- `jguardrails.streaming=buffered` is the default. `GuardrailStreamAroundAdvisor` runs input
  guardrails off the event loop, consumes the upstream stream, aggregates text and tool calls,
  applies output guardrails to the complete response, and emits exactly one guarded response.
  When a reversible PII masker rail is active, model output is re-identified after output
  rails only from the explicit non-secret allow-list (Spring property
  `jguardrails.reidentify-entities`, empty by default; secret entities are rejected). Missing
  or blank `sessionId` fails processing before the chain is called.
- No partial upstream chunk is delivered before validation.
- `jguardrails.streaming-max-chars` defaults to `100000`. If the buffered response exceeds the
  limit, the upstream stream is cancelled and one configured blocked response is emitted.
  Usage metadata and finish reason are preserved for valid aggregated responses.
- Provider errors are forwarded unchanged to the subscriber.
- Set `jguardrails.streaming=reject` to restore the legacy fail-closed refusal: `adviseStream`
  throws `GuardrailException` before the chain is called.
- Invalid `jguardrails.streaming` values or non-positive `streaming-max-chars` fail startup.

```yaml
jguardrails:
  streaming: buffered      # or reject
  streaming-max-chars: 100000
```

## LangChain4j

`GuardrailStreamingChatModelFilter` wraps a `StreamingChatModel`, buffers every partial
response token internally (bounded by `maxChars`, default `100000`), and validates the complete
response text and output tool-call arguments in `onCompleteResponse`. Only the guarded text is
emitted downstream, after validation; blocked responses emit no partial tokens. Provider errors
are forwarded unchanged. The buffer limit fails closed with the configured blocked response.
When a reversible PII masker rail is active, accepted output is re-identified after output
rails only from the explicit non-secret allow-list passed to the filter (empty by default;
secret entities are rejected). Missing or blank `sessionId` fails processing before the
delegate is called.

## Operations

- Buffering trades first-token latency for output-rail correctness; guardrails that need the
  complete response cannot safely pass early tokens.
- Keep request timeouts sized for the complete generation plus guardrail evaluation.
- Never remove the streaming advisor/filter from a guarded `ChatClient`; use `reject` if the
  application cannot tolerate buffering.
