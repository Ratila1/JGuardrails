# Releasing

Releases are published from CI on tags matching `v<version>` (for example `v2.1.2`). The tag
must equal the project version printed by `./gradlew -q printVersion`.

The current release is `2.1.2` (owner decision REL-0, 2026-12-28). Maven Central `2.1.0`
artifacts were built from tag `v2.1.0` and are immutable and superseded with errata; the
`v2.1.0` tag is not moved. `v2.1.2` is published on Maven Central and GitHub Release; the
remaining external release step is marking the `v2.1.0` GitHub Release as superseded/errata with
a pointer to `2.1.2` (verified 2026-12-29: Central metadata/artifacts and clean consumer builds
from Central on JDK 17 and 21 passed; the `v2.1.0` Release body is not marked yet).

## Required GitHub secrets

| Secret | Purpose |
|---|---|
| `SIGNING_KEY` | ASCII-armored GPG private key used to sign all Maven publications |
| `SIGNING_PASSWORD` | Passphrase for the GPG key |
| `MAVEN_CENTRAL_USERNAME` | Central Portal user token username |
| `MAVEN_CENTRAL_PASSWORD` | Central Portal user token password |

`GITHUB_TOKEN` is provided automatically and needs the job permissions `contents: write`,
`id-token: write` and `attestations: write`.

## What the release workflow does

1. Verifies the tag matches the Gradle version.
2. Runs `./gradlew build` (tests, hard-negative FPR gate, `checkNoJackson2` and
   `verifyBinaryCompatibility` via japicmp against the pinned previous-version `v2.1.2` and
   historical `v2.0.0` baselines under `gradle/binary-compatibility/`).
3. Fails if any signing or publishing secret is missing.
4. Runs `publishAllToStaging bundleCentralPortal generateCycloneDxSbom`:
   - publication group is `io.github.ratila1`;
   - all library modules get sources, javadoc and full POM metadata (SCM, developers,
     license, URL);
   - the `jguardrails-bom` platform POM and Gradle metadata are published with the same
     metadata and signing;
   - every artifact is GPG-signed when `SIGNING_KEY`/`SIGNING_PASSWORD` are present;
   - `build/distributions/jguardrails-<version>-central-portal.zip` contains the Maven
     repository layout for Central Portal;
   - `build/reports/cyclonedx-bom.json` is a CycloneDX 1.5 SBOM.
5. Collects module jars, SBOM, Central Portal bundle and `checksums.txt` (SHA-256).
6. Attests build provenance with GitHub's artifact attestation action.
7. Uploads the bundle to `https://central.sonatype.com/api/v1/publisher/upload`
   with automatic publishing, authenticating with the Central Portal user token as a Bearer
   credential. It records the returned deployment UUID and polls
   `POST /api/v1/publisher/status?id=<deploymentId>` until `deploymentState` is `PUBLISHED`.
   A `FAILED` state or timeout fails the job; the job does not treat a successful upload as a
   completed publication.
8. Creates the GitHub release with all assets and checksums only after Central Portal reports
   `PUBLISHED`.

## Local dry run

```bash
./gradlew build --no-daemon --console=plain
./gradlew publishAllToStaging bundleCentralPortal generateCycloneDxSbom

# Optional signed dry run (no upload):
SIGNING_KEY="$(cat release-key.asc)" SIGNING_PASSWORD=... \
  ./gradlew publishAllToStaging --no-daemon
```

Without a signing key, local builds still work but the release workflow refuses to publish; a
local dry run without a signing key produces unsigned artifacts (no `.asc` signatures) in the
staging repository and Central Portal bundle. Do not commit private keys or tokens. The local
staging repository is written to `build/staging-repository/`; the bundle is
`build/distributions/jguardrails-2.1.2-central-portal.zip` and the SBOM is
`build/reports/cyclonedx-bom.json`.

## Release checklist for 2.1.2 (human steps after local verification)

| Step | Status | Owner |
|---|---|---|
| Version `2.1.2` in `build.gradle.kts`, docs, BOM snippets and reports | Done locally in REL-1 | Agent |
| Full build on JDK 17/21/25, `verifyBinaryCompatibility`, `checkNoJackson2`, hard-negative gate, docs/provenance tests | Done locally in REL-1 | Agent |
| Local dry run: staging repo, Central Portal bundle, CycloneDX SBOM, checksums | Done locally in REL-1 (unsigned without signing key) | Agent |
| Tag `v2.1.2` on merged release commit and push (do not move `v2.1.0`) | Done (tag and Release exist) | Human |
| `Release` workflow signs, uploads to Central Portal, waits for `PUBLISHED`, creates GitHub Release `v2.1.2` | Done (Central and Release `v2.1.2` exist) | Human |
| Verify Maven Central metadata/artifacts for `io.github.ratila1:*:2.1.2` and GitHub Release assets/checksums | Done (verified 2026-12-29; artifact hashes match Release `checksums.txt`) | Agent/human |
| Mark GitHub Release `v2.1.0` superseded/errata with pointer to `2.1.2` | **Outstanding** — Release body is not marked yet | Human |
| Clean consumer build/install from Maven Central with BOM `2.1.2` on JDK 17 and 21 | Done (fresh Maven repo, JDK 17 and 21 compile; JDK 21 runtime check passed, 2026-12-29) | Agent/human |
