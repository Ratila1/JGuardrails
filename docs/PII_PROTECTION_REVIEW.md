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
| Adapters | Spring AI and LangChain4j adapters pass a `RailContext` (including `GuardrailContextFactory`) through masking/output scanning; reversible masking requires a context/session in Spring startup checks and blocks missing session ids; no raw PII is logged by adapter helpers. | `GuardrailAdvisor`, `GuardrailStreamAroundAdvisor`, `GuardrailChatModelFilter`, `GuardrailStreamingChatModelFilter`, `GuardrailContextFactory*Test`, `GuardrailStreaming*Test`. Residual: adapters do not automatically re-identify placeholders in responses yet (tracked in P1 `PII-ADAPT-1`); applications using `ReversiblePiiMasker` must call `reidentify` explicitly with an allow-list. |
| Hashing strategy | `PiiMaskingStrategy.HASH` uses keyed HMAC-SHA256 with key version and full digest; configured secret from builder/env/system property; without a secret an ephemeral per-instance key is used and tokens are not stable across restarts. | `PiiMasker`, `PiiMaskerTest`, `SECURITY.md`. |
| Default configuration | PII masking uses REDACT by default; `PiiMasker`/`OutputPiiScanner` log metadata entities/tokens only; test fixtures use synthetic PII. | `PiiMasker`, `OutputPiiScanner`, test fixtures. |

## Open items found during review

- No code defect requiring a new blocker was found within the reviewed scope.
- P1 `[PII-ADAPT-1]` remains open for automatic re-identification in both adapters; this is a
  known limitation, not a hidden default.
- The human reviewer must confirm the operational controls around logs/telemetry/backups and
  the deployment's choice of in-memory vault (which is not durable across restarts).

## Human sign-off (required before the next release)

- Reviewer (name/role): Owner (`Ratila1`)
- Date: 2026-12-29
- Decision: **Approved with conditions**
- Condition: P1 `[PII-ADAPT-1]` (#35, automatic reversible masking/re-identification
  in Spring AI and LangChain4j adapters) must be completed before the next release.
- Residual risks accepted: in-memory vault values live until TTL/eviction/clear/process exit
  and are not persisted/encrypted at rest; applications enabling audit raw text or logging
  restored text outside the library own that exposure; adapters require explicit
  `reidentify` with an entity allow-list until #35 is completed.
