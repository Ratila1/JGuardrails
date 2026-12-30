# jguardrails-ml — personal ML judge: planning notes for the future spec

**Status:** pre-development / backlog. The owner confirmed that the issue #13 spec is closed.
These notes preserve ideas from the independent third-party comment by
`ldc861117` (not affiliated with JGuardrails; suggestion only; the linked external gist
is unverified and is not a dependency or an accepted specification) for the future
personal ML judge spec. No implementation, model selection, or release commitment is
made here.

## Existing context

- The default JGuardrails pipeline uses deterministic rules/lexicons and does not
  include a personal ML judge. The library already exposes a generic optional
  LLM-judge interface (`LlmJudge`, `JudgeOrchestrator`, `EscalationConfig`); the
  Qwen3Guard adapter lives in the lab, not in the core default detectors.
- Candidate directions recorded earlier: Prompt Guard 2 22M/86M, Qwen3Guard-Gen-0.6B,
  or a custom model. No decision has been made.
- Constraints: local-first, no unintended cloud calls, explicit opt-in for external
  providers, and owner approval for any new model download (size/license must be
  checked first). Do not tune on the frozen `holdout-v2` corpus; keep evaluation
  provenance and versioned report artifacts.
- The semantic layer and a custom LLM judge remain in the backlog; see
  `docs/QUALITY.md` and `docs/RESEARCH.md`.

## Ideas to include in the personal ML judge spec

Source: independent third-party comment `ldc861117` on issue #13 (owner confirmed
the issue is closed; recorded here for future planning). The comment also points to
an external MIT schema/shadow-scoring gist at
`https://gist.github.com/ldc861117/a65b34ec456ad4ff4ce8192d75b76522` — external,
unverified, not adopted.

1. **Confidence gating / two-tier decision**
   - Use a deterministic fast-block path for unambiguous patterns/URLs at high
     confidence (reference threshold `>= 0.90`), and route borderline items
     (reference `confidence < 0.85`) to `REVIEW` instead of auto-blocking.
   - Use shadow-scoring before promoting a classifier/scorer so small models do not
     over-flag domain-specific text.
   - Map this onto the existing `ALLOW` / `REVIEW` / `BLOCK` decisions and threshold
     profiles; thresholds are reference points to calibrate on dev data, not
     hard-coded constants.
   - Open questions: how confidence is produced (rules vs classifier vs judge),
     calibration method, per-language/slice thresholds, and how `REVIEW` is handled
     by applications.

2. **Scorer metadata on every evaluation row**
   - Store `scorer_id`, `scorer_version`, and `scorerComparable` on each evaluation
     row/result; mark records `scorerComparable: false` when swapping models/scorers
     or replacing an external scorer (for example Google Perspective API) so
     cross-version comparisons are explicit.
   - Relevant for shadow-scoring and controlled eval cycles; the current repo is
     local-first and does not use Perspective API, but the metadata contract is still
     useful for any future model-based scorer.
   - Open questions: field schema and placement in benchmark/result artifacts,
     versioning rules for prompts/calibration, and migration of existing reports.

## Decisions still needed before implementation

- Scope and placement: input/output/both; jailbreak/PII/toxicity; CPU/GPU; latency and
  memory budget; model license/download approval.
- Architecture: deterministic prefilter + classifier/LLM judge cascade, abstention
  behavior, threshold profiles, default policy.
- Evaluation protocol: independent dev/calibration/blind splits, shadow-mode
  comparison, scorer metadata and provenance, no holdout-v2 tuning.
- Security/privacy: PII policy before any model call, local-only guarantees, explicit
  opt-in for external providers, and logging/redaction rules.
- Required tests and quality gates before the spec can be approved.
