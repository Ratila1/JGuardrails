# Architecture Notes

## Pipeline

`GuardrailPipeline` runs prioritized input and output steps. Each step is either a legacy
`InputRail`/`OutputRail` or a `GuardrailStage`. A step's findings become immutable `Signal`s;
`DecisionEngine` (or `PolicyEngine`) maps signals and risk to `ALLOW`, `MODIFY`, `REVIEW` or
`BLOCK`. A `MODIFY` without replacement text fails closed to `REVIEW`.

## Monitor and enforce

Steps can run in `RailMode.MONITOR`. Monitor steps execute normally but their signals are not
fed into the decision collector, text is not modified, and the request is not stopped. Each
observation creates a `MonitorEvent`, appears in `PipelineExecutionResult.getWarnings()` and
`getMonitorEvents()`, increments separate monitor metrics, and writes an audit entry of type
`MONITORED`. Exceptions in monitor steps are also non-blocking.

## Detection views

The default view generator produces canonical and obfuscation-aware views (for example
base64/ROT13/whitespace) for detector search. PII rails always operate on the original text so
span replacement stays exact and `@`/separators are not normalized away.

## Reversible PII vault

For workflows that need to restore masked values server-side, `ReversiblePiiMasker` maps each
detected value to a session-scoped token such as `<EMAIL_1>` and stores the mapping in a
bounded `PiiVault` (`maxEntriesPerSession`, TTL, oldest-entry eviction). Vault scopes are keyed
by both `userId` and `sessionId` (never a shared `"default"` scope); masking with a missing or
blank `sessionId` is blocked (`Reversible PII masking requires a sessionId`) and `reidentify`
returns the text unchanged. The vault keeps at most `maxSessions` scopes (default `10,000`),
cleans empty/expired scopes and is safe for concurrent use. Re-identification is explicit and
field-controlled: `reidentify(text, context, PiiEntity.EMAIL)` restores only the named entity
types from an explicit allow-list; other tokens stay masked. Metadata, reasons and logs contain
only entity types and token strings, never raw values. Use `clearSession` when a session ends.
The Spring AI and LangChain4j adapters (blocking and buffered streaming) tokenize input through
the configured `ReversiblePiiMasker` rail and automatically re-identify placeholders in model
output only after output rails accept it, strictly from an explicit application allow-list.
The adapter allow-list is empty by default, so placeholders stay masked unless configured (for
example `jguardrails.reidentify-entities: [EMAIL]` or the `Set<PiiEntity>` constructors).
Missing or blank `sessionId` fails processing when reversible masking is active.

Secret entities (`API_KEY`, `JWT`, `PRIVATE_KEY`, `SECRET_ASSIGNMENT`) are never restored
automatically: adapters reject them in an allow-list (fail fast) and leave their placeholders
masked. This resolves the security policy for automatic adapter restoration; the explicit,
programmatic `ReversiblePiiMasker.reidentify(text, context, ...)` call remains caller-controlled
and keeps its existing behavior (including restoring `SECRET_ASSIGNMENT` when explicitly
requested), so callers own any exposure they choose to restore manually. Adapter logs, metrics
and errors carry only metadata, never raw PII.

## Risk and policy

Risk scores are explainable sums of weighted signal contributions with threshold-profile
mapping. Risk calibration is a reported diagnostic (Brier/ECE), not yet a fitted probability;
the baseline keeps `calibrationVersion=null`. Policies in YAML v1 can override decisions using
trusted facts; unknown keys, rails and policies fail startup.

## PII and secrets

`PiiMasker` runs entities in enum order. Regex matching is followed by structural and context
validation: Luhn/BIN for cards, IBAN mod-97, IPv4/IPv6 boundary checks (including compressed
forms), context checks for phones, passports and dates of birth, and secret-assignment context
checks. Entities have a confidence class (`PiiEntity#confidence()`): `STRONG` (email, credit
card, IBAN, API key, JWT, private key, secret assignment) entities are masked wherever they
occur, including inside URLs; `WEAK` (phone, SSN, passport, date of birth, IP address)
entities require a confirming context/anchor and skip protected benign spans
(`PiiBenignSpans`: URLs/URIs, e-mail tokens, versions, unlabeled dates and
order/invoice/ticket/reference numbers). Secrets are detected as `API_KEY`, `JWT`,
`PRIVATE_KEY` and `SECRET_ASSIGNMENT`; assignment detection preserves quoted key/value
delimiters and excludes placeholders and non-secret code contexts (including Russian `код`
without a confirming secret-assignment context). `HASH` uses HMAC-SHA256 with key version and
full digest; the secret comes from builder config, an alias or `JGUARDRAILS_PII_HMAC_SECRET`;
without a configured secret an ephemeral per-instance key is used.
