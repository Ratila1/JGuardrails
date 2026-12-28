# Releasing

Releases are published from CI on tags matching `v<version>` (for example `v2.1.0`). The tag
must equal the project version printed by `./gradlew -q printVersion`.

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
   `verifyBinaryCompatibility` via japicmp against the pinned v2.0.0 baseline under
   `gradle/binary-compatibility/v2.0.0`).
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

Without a signing key, local builds still work but the release workflow refuses to publish.
Do not commit private keys or tokens. The local staging repository is written to
`build/staging-repository/`.
