# Security Policy

## Supported versions

| Version | Supported |
|---|---|
| 2.1.x | Yes (security fixes for the 2.1 line) |
| 1.1.x | No (upgrade to 2.1.x) |
| 1.0.x | No (upgrade to 2.1.x) |
| < 1.0 | No |

The source tree is on the 2.1.x line (release version `2.1.2`). The owner decision REL-0
(2026-12-28) selects `2.1.2` as the corrected release. The `2.1.0` artifacts already on Maven
Central were built from tag `v2.1.0`, are immutable, were not changed by the later source work
in this tree, and are superseded with errata (see [docs/QUALITY.md](docs/QUALITY.md)).
Publication of `2.1.2` happens from tag `v2.1.2` through the release workflow; the `v2.1.0`
GitHub Release is to be marked superseded/errata as a release step.

## Reporting a vulnerability

Please **do not** open a public issue for a security vulnerability.

Report privately through GitHub's security advisory feature:
<https://github.com/Ratila1/JGuardrails/security/advisories/new>

Include:

- affected version and module,
- reproduction steps or a minimal proof of concept,
- impact and any known workaround,
- whether the report involves the hard-negative corpus, patterns, PII handling
  or adapters.

You can expect an acknowledgement within 5 business days and a remediation plan within
10 business days. Please allow time for a fix and release before public disclosure.

## Security design notes and detection limitations

- Guardrails are deterministic first-pass controls: regex/keyword/checksum/context rules plus
  an optional LLM judge (off by default, never overrides a decision to `ALLOW`). Rules can miss
  novel attacks and produce false positives on unusual text. **Do not treat a PASS as proof of
  safety.** Measured weak spots
  and methodology are published in [docs/QUALITY.md](docs/QUALITY.md); on the final frozen EVAL-1
  external `holdout-v2` (default configuration) overall recall/FPR is 0.4342/0.1087, jailbreak EN
  0.0400/0.0000, jailbreak RU 0.0000/0.0000, PII EN 1.0000/0.6000, PII RU 0.8000/0.0000,
  toxicity EN 0.6800/0.0600 and toxicity RU 0.7800/0.0800. The pre-fix 2.1.2 baseline
  (overall 0.6421/0.1609; jailbreak EN 0.9000/0.2600, RU 0.2923/0.0500) is superseded and archived
  under `benchmarks/archive/pre-fix-2.1.2/`; the external jailbreak recall regression is
  published as-is. For high-risk or regulated use, combine JGuardrails with additional controls.
- **Streaming is buffered by default, not refused.** Spring AI
  `GuardrailStreamAroundAdvisor` uses `jguardrails.streaming=buffered` by default: it accumulates
  the complete model response (bounded by `jguardrails.streaming-max-chars`, default `100000`),
  applies output guardrails, and emits one guarded response; provider errors are forwarded.
  LangChain4j `GuardrailStreamingChatModelFilter` likewise buffers and validates the complete
  response. To restore the legacy eager refusal before the model is called, set
  `jguardrails.streaming=reject` (or use the legacy constructors documented in
  [docs/STREAMING.md](docs/STREAMING.md)). Reserve memory/timeouts for the full response;
  buffering trades first-token latency for output-rail correctness.
- `PiiMaskingStrategy.HASH` uses HMAC-SHA256. Configure the secret via
  `JGUARDRAILS_PII_HMAC_SECRET`, the `jguardrails.pii.hmac.secret` system property or
  `PiiMasker.Builder.hmacSecret(...)`. Without a secret, an ephemeral per-instance key is used
  and tokens are not stable across restarts.
- Automatic reversible PII re-identification in Spring AI and LangChain4j adapters (blocking
  and buffered streaming) runs only after output rails and strictly from an explicit non-secret
  allow-list; the default allow-list is empty (placeholders stay masked). Missing/blank
  `sessionId` fails processing. Secret entities (`API_KEY`, `JWT`, `PRIVATE_KEY`,
  `SECRET_ASSIGNMENT`) are never restored automatically and are rejected in allow-list
  configuration; only an explicit programmatic `ReversiblePiiMasker.reidentify` call can
  restore them, and that caller owns the exposure. Adapter logs, metrics and errors contain
  no raw PII.
- PII detection separates `STRONG` checksum/credential entities (masked wherever they appear,
  including inside URLs) from `WEAK` context-dependent entities that skip protected benign spans
  (URLs, e-mail tokens, versions, unlabeled dates and order/invoice/ticket references). PII
  runs on original text only; obfuscated/encoded PII is not decoded. Checksum/context rules
  reduce but cannot eliminate false positives or false negatives; the final EVAL-1 external
  holdout still shows a high PII EN false-positive rate (0.6000).
- Monitor mode observes and records findings without blocking; it is intended for rollout and
  tuning, not as an enforcement control. Review monitor events, metrics and audit entries
  before switching a rail to enforce.
- Multi-turn evaluation is opt-in through structured `ConversationContext` (and benchmark
  history); pass conversation history when using `ContextualProvenanceStage`.
- Audit logging excludes raw text by default (`audit.include-original-text=false`).
- Generated SBOMs and release checksums are attached to GitHub releases; published artifacts
  are GPG-signed and uploaded to Maven Central through the Central Portal. Maven Central
  `2.1.0` artifacts come from tag `v2.1.0`, were not modified by later source changes in this
  tree, and are superseded by `2.1.2` (REL-0 resolved).
- Release dependencies are checked by `checkNoJackson2` and tests; report any vulnerable
  dependency privately if it is not yet covered by an advisory.
