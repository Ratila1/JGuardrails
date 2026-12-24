# Contributing

Thank you for improving JGuardrails.

## Development setup

- Use JDK 17 or newer (CI runs 17, 21 and 25).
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

## Pull requests

- Branch from `dev`; `main` is release-only and governed by the branch-policy workflow.
- Keep pull requests focused and describe the behavior change, tests run and benchmark impact.
- Run `./gradlew build --no-daemon --console=plain` before requesting review.
- By contributing you agree that your contributions are licensed under Apache-2.0.

## Reporting security issues

Follow [`SECURITY.md`](SECURITY.md) and do not open public issues for vulnerabilities.
