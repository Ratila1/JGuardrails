# JGuardWarden Decision (WDN-1 / #40)

> **Status: accepted owner decision, 2026-12-29.** JGuardWarden is a **separate project in a
> separate repository** and stays **outside the JGuardrails 2.1 line**. This repository contains
> no Warden code, modules, services or artifacts.

## Decision

The owner decided on 2026-12-29 that JGuardWarden is a separate project in its own repository,
[`Ratila1/JGuardWarden`](https://github.com/Ratila1/JGuardWarden), described as a standalone
guardrails service powered by JGuardrails core. It remains outside the JGuardrails 2.1 line and
is not part of this repository's modules, BOM, release process, compatibility promise or
evaluation results.

In this repository JGuardWarden is documented only as a separate project and plan. No Warden
implementation is added by this decision (WDN-1 #40); the repository has 0 Warden files. The
absence of Warden code in this repository is intentional, not an unfinished 2.1 feature.

## Context

- The removed specifications placed Warden W01–W08 / T16 in the JGuardrails scope and listed
  Warden in their out-of-scope notes (issue #13).
- W01 (model selection) failed or was incomplete in local work, and W02–W08 have no
  implementation in this repository.
- The 2.1 line is in release/evidence stabilization (REL-0/REL-2, pending PII/quality work) and
  should not absorb a new service surface with no verified implementation.

## Rationale

- **Honest documentation.** Keeping an unimplemented service component inside the 2.1 roadmap
  invites claims that it exists or ships with the library. A separate project makes the boundary
  explicit and testable.
- **Independent scope and cadence.** Warden is a standalone HTTP service with its own API,
  deployment, authentication/limits, ONNX models, client and starter; these need their own
  versioning, release and security process rather than the library's 2.1.x line.
- **No speculative cost in 2.1.** Without a completed W01 model decision there is no justified
  dependency, model packaging or service code to add to this library release.
- **Core reuse stays deliberate.** The separate project can depend on released JGuardrails core
  artifacts (`io.github.ratila1`) and contribute generic core fixes here through normal scoped
  issues instead of coupling both codebases.

## Alternatives, cost and risks

| Option | Cost / consequence | Decision |
|---|---|---|
| Keep Warden in the 2.1 line and implement it here (monorepo/modules) | Needs new service modules, HTTP API v1, auth, request limits, Docker image, ONNX model handling, client/Spring Boot starter, tests and release documentation; couples library and service releases; W01 is not settled so the work would be speculative | **Rejected** — no Warden code in this repository |
| Leave Warden as a vague roadmap bullet in this repository | Low immediate cost, but keeps an unclear ownership/status and invites assumptions that 2.1 will deliver it | **Rejected** — the question is closed by the owner decision |
| Separate project in its own repository (selected) | Separate CI, security/threat model, release process and support matrix; risk of documentation or dependency drift between the two repositories | **Selected** — boundaries and next steps below contain the risk |

Risks and mitigations for the selected option:

- **Split documentation / duplicate claims:** link to this decision from this repository and keep
  Warden implementation claims only in the Warden repository once backed by its own evidence.
- **Core compatibility drift:** the Warden repository pins and documents the JGuardrails core
  version it supports; this repository makes no Warden compatibility promise.
- **Security and operations gap:** API keys, TLS/reverse proxy, body limits, overload behavior,
  model supply chain and release signing are Warden-owned concerns, not covered by JGuardrails
  2.1 documentation.
- **Scope creep back into 2.1:** changes here remain library fixes under the existing 2.1
  process; Warden features are not added to this repository's BOM or modules.

## Boundaries

| In this repository (JGuardrails 2.1.x) | Separate project (`Ratila1/JGuardWarden`) |
|---|---|
| Core library, detectors, LLM clients, adapters, BOM and 2.1.x docs/tests | Standalone guardrails service, HTTP API v1, local ONNX models |
| Documentation of this decision and a factual "separate project" status | Service deployment (e.g. Docker), API-key auth, body limits, health/metrics |
| Normal library fixes and releases on the 2.1 line | `jguardwarden-client` / Spring Boot starter and Warden-owned operational docs |
| No Warden code, module, artifact or dependency in this repository/BOM | W01–W08 planning, model selection, implementation, tests, evaluation and release |

## Next steps for the separate project (no code here)

1. In [`Ratila1/JGuardWarden`](https://github.com/Ratila1/JGuardWarden), define the product scope,
   target version and owner/roadmap for W01–W08; complete W01 model selection with a recorded
   decision and evaluation evidence.
2. Document the service architecture and boundary: standalone guardrails service powered by
   JGuardrails core, the pinned supported `io.github.ratila1` version(s), and a compatibility
   policy for upgrading core.
3. Specify and implement Warden-owned deliverables there: HTTP API v1 (`/v1/check/input`,
   `/v1/check/output`, `/v1/check/tool-call`), health/metrics endpoints, API-key configuration,
   request limits and fail-closed error behavior, Docker packaging, and client/Spring Boot
   starter if still required.
4. Establish that repository's CI, tests, security/threat model, dependency/model supply chain
   and release process before making implementation or availability claims.
5. Track W01–W08 and all Warden issues in the Warden repository. If a generic JGuardrails core
   change is needed, open a scoped library issue/PR here without Warden code; update this
   repository's docs only when there is external released evidence to reference.
6. Close WDN-1 #40 as the documentation/decision record; no Warden implementation work remains
   on the JGuardrails 2.1 roadmap.
