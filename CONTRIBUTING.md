# Contributing

Thank you for improving JGuardrails.

## Development setup

- Use JDK 17 or newer (CI runs 17, 21 and 25).
- Use Node.js 18 or newer for the repository hygiene check and the `.mjs` corpus scripts.
- Build and verify with the Gradle wrapper:

```bash
./gradlew build --no-daemon --console=plain
```

- Run the focused adapter tests:

```bash
./gradlew :jguardrails-spring-ai:test :jguardrails-langchain4j:test
```

- Run the hard-negative FPR gate:

```bash
./gradlew :jguardrails-benchmarks:test --tests "*FprRegressionGateTest"
```

## Repository hygiene

Keep generated corpora, raw lab prompts/responses, local databases, model caches, `.env`/key
material, and the local `jguardrails-lab/` and `nemo-bench/` workspaces out of git. Lab and NeMo
data stays local (only documented aggregates and case IDs belong in `docs/RESEARCH.md`); the
ignore rules are in `.gitignore`. `build/` and `.gradle/` are ignored as well.

Before committing or pushing, run the staged scan:

```bash
node scripts/check-repo-hygiene.mjs --staged
```

It scans staged blobs and fails with `file:line:column` diagnostics (secret values are redacted)
for secrets/tokens (cloud/provider keys, private keys, JWTs, secret assignments), internal or
instance endpoints (private/loopback addresses, `*.internal`/`*.local` hosts, metadata URLs,
embedded URL credentials), local absolute paths (Windows drive/UNC and POSIX home paths) and
forbidden local artifact paths (lab/NeMo workspaces, raw lab prompts/responses, generated
corpora, local databases, model caches/weights, `build/`, `.gradle/`, `.env` and key files).

Other useful commands:

```bash
node scripts/check-repo-hygiene.mjs --all          # scan all tracked files
node scripts/check-repo-hygiene.mjs --self-test    # planted secret/endpoint/path/artifact demo
node scripts/check-repo-hygiene.mjs                # staged + tracked (used by Gradle)
./gradlew checkRepoHygiene                         # same scan via Gradle wrapper
./gradlew checkRepoHygieneSelfTest                 # checker tests via Gradle wrapper
```

`./gradlew build` runs both hygiene tasks as part of `check`. Exemptions are deliberately
narrow: committed synthetic evaluation corpora under `benchmarks/corpus/` (they intentionally
contain synthetic PII/secrets/private-IP fixtures), unit-test fixtures under `src/test/` for
endpoint/URL rules only, the documented local-first Ollama default `http://localhost:11434`, and
one documented IP-masking example in `docs/USER_GUIDE.md`. Use synthetic fixtures in tests and
never commit real secrets, raw lab prompts/responses, instance endpoints or local paths.

## Rules for changes

1. **Tests first.** Add or update a failing test before production code, especially for
   detection patterns, PII validation, FP fixes and adapter behavior.
2. **Keep false positives visible.** New detector patterns must keep the hard-negative FPR gate
   green. Add benign counterexamples to `benchmarks/corpus/hard-negatives.jsonl` (and the
   generator script when appropriate) when changing patterns.
3. **Do not widen a pattern to make one test pass.** Prefer structural validation or context
   checks, and add both positive and negative tests. Quoted attack phrases must remain blocked;
   any narrow exception (such as pure definition questions) must be anchored to the whole input.
4. **No Jackson 2 databind/core imports.** The build task `checkNoJackson2` enforces this.
5. **Update docs.** User-visible changes need README/docs updates and a `CHANGELOG.md` entry.
6. **Streaming stays fail-closed** unless a complete buffered design with cancellation/timeout
   tests is provided.
7. **Do not commit secrets or real PII.** Use synthetic fixtures.
8. **Never read or edit the holdout when changing templates.** Anyone changing detector
   templates, patterns or heuristics must not read or edit `benchmarks/corpus/holdout/`. The
   external holdout is report-only for at least three releases; it has no gate thresholds and must
   not be used to tune detector behavior. Holdout maintenance is a separate change that cites
   verified external sources and compatible licenses, and selects rows without looking at current
   detector outputs. Quality numbers quoted in `README.md` must come only from the checked-in
   holdout report (`benchmarks/holdout-report.md`).

## Pull requests

- Branch from `dev`; `main` is release-only and governed by the branch-policy workflow.
- Keep pull requests focused and describe the behavior change, tests run and benchmark impact.
- Run `./gradlew build --no-daemon --console=plain` before requesting review.
- By contributing you agree that your contributions are licensed under Apache-2.0.

## Reporting security issues

Follow [`SECURITY.md`](SECURITY.md) and do not open public issues for vulnerabilities.
