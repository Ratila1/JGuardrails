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
bounded `PiiVault` (`maxEntriesPerSession`, TTL, oldest-entry eviction). Re-identification is
explicit and field-controlled: `reidentify(text, context, PiiEntity.EMAIL)` restores only the
named entity types; other tokens stay masked. Metadata, reasons and logs contain only entity
types and token strings, never raw values. Use `clearSession` when a session ends.

## Risk and policy

Risk scores are explainable sums of weighted signal contributions with threshold-profile
mapping. Risk calibration is a reported diagnostic (Brier/ECE), not yet a fitted probability;
the baseline keeps `calibrationVersion=null`. Policies in YAML v1 can override decisions using
trusted facts; unknown keys, rails and policies fail startup.

## PII and secrets

`PiiMasker` runs entities in enum order. Regex matching is followed by structural validation:
Luhn/BIN for cards, IBAN mod-97, context checks for phones/passports/date-of-birth, and
IPv4/IPv6 boundary checks. Secrets are detected as `API_KEY`, `JWT`, `PRIVATE_KEY`. HASH uses
HMAC-SHA256 with key version and full digest; the secret comes from builder config, an alias or
`JGUARDRAILS_PII_HMAC_SECRET`.
