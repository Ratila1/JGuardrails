# PII Storage and Protection Review (PRIV-1)

Status: **agent review complete — conditional human sign-off recorded 2026-12-29**.

This document records the repository-side review required by the 2.1 readiness checklist
("human review of how PII is stored and protected: vault/TTL, logs, reports, adapters").
It does not replace the human sign-off block at the end.

## Review scope and evidence

| Area | What was checked | Evidence / result |
|---|---|---|
| Reversible vault | Values are held only in a bounded in-memory `PiiVault`; scopes are keyed by `userId + '\0' + sessionId` (missing/blank `sessionId` is rejected); per-session entry cap evicts oldest entries; global `maxSessions` cap evicts oldest sessions; TTL cleanup runs on access and via `cleanupExpired()`; tokens/metadata contain no raw values. | `PiiVault`, `ReversiblePiiMasker`, `ReversiblePiiMaskerTest` and adapter tests. Residual: in-memory values remain until TTL, entry eviction, session clear or process exit; the vault is not encrypted at rest because it is not persisted. |
| Logging | `PiiMasker` logs only entity types/counts; `ReversiblePiiMasker` and vault do not log raw values; startup/audit logger reports rail names/modes, not text; `DefaultAuditLogger` omits raw text unless `includeAuditText(true)` is explicitly enabled. | `PiiMasker`, `PiiVault`, `ReversiblePiiMasker`, audit tests and `SECURITY.md`. Residual: applications enabling `includeAuditText(true)` or logging restored text outside the library own that exposure. |
| Reports and benchmarks | Reports contain aggregate metrics, entity names, case IDs and hashes; raw case text is forbidden in reports/repositories; reports are checked for forbidden fields and authored corpus text by `DocumentationConsistencyTest`; generated corpora and raw lab data remain ignored/local. | `DocumentationConsistencyTest`, `ReportProvenanceTest`, `.gitignore`, `docs/QUALITY.md`. |
| Adapters | Spring AI and LangChain4j adapters pass a `RailContext` (including `GuardrailContextFactory`) through masking/output scanning; blocking and buffered streaming paths tokenize input via `ReversiblePiiMasker` and automatically re-identify model output only after output rails accept it, strictly from an explicit non-secret entity allow-list (empty by default); missing/blank `sessionId` fails processing; secret entities (`API_KEY`, `JWT`, `PRIVATE_KEY`, `SECRET_ASSIGNMENT`) are never restored automatically and are rejected in allow-list configuration; no raw PII is logged by adapter helpers, metrics or error messages. | `GuardrailAdvisor`, `GuardrailStreamAroundAdvisor`, `GuardrailChatModelFilter`, `GuardrailStreamingChatModelFilter`, `GuardrailAiServiceInterceptor`, `ReversiblePiiAdapterSupport`, `ReversiblePiiAdapterTest` (both adapters), `ReversiblePiiAdapterSupportTest`, `GuardrailAiServiceInterceptorTest`, `GuardrailContextFactory*Test`, `GuardrailStreaming*Test`. Residual: applications that explicitly configure a non-secret allow-list intentionally receive restored values server-side and own their subsequent handling/logging; direct programmatic `ReversiblePiiMasker.reidentify` can still restore any explicitly requested entity type, including `SECRET_ASSIGNMENT`, because that is an explicit caller-controlled API. |
| Hashing strategy | `PiiMaskingStrategy.HASH` uses keyed HMAC-SHA256 with key version and full digest; configured secret from builder/env/system property; without a secret an ephemeral per-instance key is used and tokens are not stable across restarts. | `PiiMasker`, `PiiMaskerTest`, `SECURITY.md`. |
| Default configuration | PII masking uses REDACT by default; `PiiMasker`/`OutputPiiScanner` log metadata entities/tokens only; test fixtures use synthetic PII. | `PiiMasker`, `OutputPiiScanner`, test fixtures. |

## Open items found during review

- No code defect requiring a new blocker was found within the reviewed scope.
- P1 `[PII-ADAPT-1]` (#35) is implemented in the source tree: both adapters automatically
  re-identify accepted model output only after output rails, strictly from an explicit
  non-secret allow-list (empty default), fail processing when `sessionId` is missing/blank,
  and never automatically restore secrets. Tests cover all four blocking/streaming paths and
  raw-PII leak checks for logs/metrics/errors.
- The human reviewer must confirm the operational controls around logs/telemetry/backups and
  the deployment's choice of in-memory vault (which is not durable across restarts).

## Secret restoration policy decision (PII-ADAPT-1, #35)

The specification's "never restore secrets (`API_KEY`, `JWT`, `PRIVATE_KEY`,
`SECRET_ASSIGNMENT`)" conflicted with existing vault tests that allowed restoring
`SECRET_ASSIGNMENT` through `ReversiblePiiMasker.reidentify`. Resolution, chosen fail-closed:

- **Adapters never restore secret entities automatically.** The automatic allow-list applies
  only to non-secret entities; listing `API_KEY`, `JWT`, `PRIVATE_KEY` or `SECRET_ASSIGNMENT`
  in an adapter allow-list fails fast (constructor `IllegalArgumentException`; Spring property
  `jguardrails.reidentify-entities` fails startup). Secret placeholders stay masked.
- **Explicit programmatic `reidentify` keeps existing behavior.** Calling
  `ReversiblePiiMasker.reidentify(text, context, PiiEntity...)` directly is an explicit
  caller-controlled API and can restore `SECRET_ASSIGNMENT` (and other entities) as before;
  tests for that low-level contract remain valid. Applications using it directly own the
  exposure and must not log restored secret text.
- **Adapters fail closed on missing scope.** When a reversible masker is active, a missing or
  blank `sessionId` fails processing before the model call and on the output path. Adapter
  logs, metrics and error messages contain no raw PII.

## Human sign-off (required before the next release)

- Reviewer (name/role): Owner (`Ratila1`)
- Date: 2026-12-29
- Decision: **Approved with conditions**
- Condition: P1 `[PII-ADAPT-1]` (#35, automatic reversible masking/re-identification
  in Spring AI and LangChain4j adapters) must be completed before the next release.
  **Status:** completed in the source tree by #35; final release verification remains a human
  step.
- Residual risks accepted: in-memory vault values live until TTL/eviction/clear/process exit
  and are not persisted/encrypted at rest; applications enabling audit raw text, configuring
  sensitive adapter allow-lists, or logging restored text outside the library own that
  exposure; adapters restore only explicit non-secret allow-lists, with empty default.
