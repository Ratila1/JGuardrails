# Security Policy

## Supported versions

| Version | Supported |
|---|---|
| 1.1.x | Yes (security fixes until the next minor release) |
| 1.0.x | No (upgrade to 1.1.x) |
| < 1.0 | No |

## Reporting a vulnerability

Please **do not** open a public issue for a security vulnerability.

Report privately through GitHub's security advisory feature:
<https://github.com/Ratila1/JGuardrails/security/advisories/new>

Include:

- affected version and module,
- reproduction steps or a minimal proof of concept,
- impact and any known workaround,
- whether the report involves the hard-negative corpus, patterns, PII handling or adapters.

You can expect an acknowledgement within 5 business days and a remediation plan within
10 business days. Please allow time for a fix and release before public disclosure.

## Security design notes

- Guardrails are deterministic first-pass controls; regex/keyword detection can miss novel
  attacks and can produce false positives on unusual text. Do not treat a PASS as proof of safety.
- Streaming is refused while guardrails are active to avoid token streams bypassing output
  checks. Use blocking calls or an application-level buffered validation pipeline.
- `PiiMaskingStrategy.HASH` uses HMAC-SHA256. Configure the secret via
  `JGUARDRAILS_PII_HMAC_SECRET`, the `jguardrails.pii.hmac.secret` system property or
  `PiiMasker.Builder.hmacSecret(...)`. Without a secret, an ephemeral per-instance key is used
  and tokens are not stable across restarts.
- Monitor mode observes and records findings without blocking; it is intended for rollout and
  tuning, not as an enforcement control. Review monitor events, metrics and audit entries
  before switching a rail to enforce.
- Multi-turn evaluation is opt-in through structured `ConversationContext` (and benchmark
  history); pass conversation history when using `ContextualProvenanceStage`.
- Audit logging excludes raw text by default (`audit.include-original-text=false`).
- Generated SBOMs and release checksums are attached to GitHub releases; published artifacts
  are GPG-signed and uploaded to Maven Central through the Central Portal.
- Release dependencies are checked by `checkNoJackson2` and tests; report any vulnerable
  dependency privately if it is not yet covered by an advisory.
