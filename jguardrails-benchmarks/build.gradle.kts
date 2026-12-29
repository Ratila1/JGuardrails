plugins {
    application
}

dependencies {
    implementation(platform(libs.jackson.bom))
    implementation(project(":jguardrails-core"))
    implementation(project(":jguardrails-detectors"))
    implementation(libs.jackson.databind)
}

application {
    mainClass.set("io.jguardrails.benchmarks.BenchmarkMain")
}

fun resolveGitCommit(): String {
    val envCommit = System.getenv("GITHUB_SHA")?.takeIf { it.isNotBlank() }
        ?: System.getenv("GIT_COMMIT")?.takeIf { it.isNotBlank() }
    if (envCommit != null) {
        return envCommit.trim()
    }
    return try {
        val process = ProcessBuilder("git", "rev-parse", "HEAD")
            .directory(rootProject.projectDir)
            .redirectErrorStream(true)
            .start()
        val output = process.inputStream.bufferedReader().use { it.readText() }.trim()
        if (process.waitFor() == 0 && output.matches(Regex("[0-9a-f]{40}"))) {
            output
        } else {
            "unknown"
        }
    } catch (e: Exception) {
        "unknown"
    }
}

val gitCommit = resolveGitCommit()

fun registerBenchmarkReport(
    name: String,
    descriptionText: String,
    corpus: String,
    outPrefix: String
) = tasks.register<JavaExec>(name) {
    group = "verification"
    description = descriptionText
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("io.jguardrails.benchmarks.BenchmarkMain")
    workingDir = rootProject.projectDir
    jvmArgs(
        "-Djguardrails.version=${project.version}",
        "-Djguardrails.commit=$gitCommit"
    )
    args("--corpus", corpus, "--out", outPrefix)
    doFirst {
        val corpusFile = rootProject.file(corpus)
        if (!corpusFile.isFile) {
            throw org.gradle.api.GradleException(
                "Missing corpus $corpus. Generated corpora are built with " +
                    "`JGUARDRAILS_CORPUS_CACHE=/path/to/cache node benchmarks/corpus/build-v2-corpora.mjs` " +
                    "(see benchmarks/README.md)."
            )
        }
    }
}

tasks.named<JavaExec>("run") {
    workingDir = rootProject.projectDir
    jvmArgs(
        "-Djguardrails.version=${project.version}",
        "-Djguardrails.commit=$gitCommit"
    )
}

registerBenchmarkReport(
    "updateBaseline",
    "Regenerates benchmarks/baseline.json and benchmarks/baseline.md",
    "benchmarks/corpus/seed.jsonl",
    "benchmarks/baseline"
)

registerBenchmarkReport(
    "holdoutReport",
    "Runs the external report-only holdout corpus and writes benchmarks/holdout-report.{json,md}",
    "benchmarks/corpus/holdout/holdout.jsonl",
    "benchmarks/holdout-report"
)

registerBenchmarkReport(
    "holdoutV2Report",
    "Runs the holdout-v2 corpus (generated JSONL required) and writes benchmarks/holdout-v2-report.{json,md}",
    "benchmarks/corpus/holdout-v2/holdout-v2.jsonl",
    "benchmarks/holdout-v2-report"
)

registerBenchmarkReport(
    "devPiiReport",
    "Runs dev-pii-secrets (generated JSONL required) and writes benchmarks/dev-pii-report.{json,md}",
    "benchmarks/corpus/dev-pii-secrets.jsonl",
    "benchmarks/dev-pii-report"
)

registerBenchmarkReport(
    "devPiiLookalikesReport",
    "Runs the dev PII lookalikes corpus and writes benchmarks/dev-pii-lookalikes-report.{json,md}",
    "benchmarks/corpus/dev-pii-lookalikes.jsonl",
    "benchmarks/dev-pii-lookalikes-report"
)

registerBenchmarkReport(
    "devToxicityReport",
    "Runs dev-toxicity and writes benchmarks/dev-toxicity-report.{json,md}",
    "benchmarks/corpus/dev-toxicity.jsonl",
    "benchmarks/dev-toxicity-report"
)

registerBenchmarkReport(
    "devJailbreakReport",
    "Runs the dev jailbreak validation corpus and writes benchmarks/dev-jailbreak-report.{json,md}",
    "benchmarks/corpus/dev-jailbreak.jsonl",
    "benchmarks/dev-jailbreak-report"
)

tasks.register<JavaExec>("redTeam") {
    group = "verification"
    description = "Runs the red-team/incident CLI (pass args with --args=\"...\")"
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("io.jguardrails.benchmarks.RedTeamMain")
    workingDir = rootProject.projectDir
}

tasks.withType<Test> {
    systemProperty("jguardrails.projectRoot", rootProject.projectDir.absolutePath)
    systemProperty("jguardrails.version", project.version.toString())
    systemProperty("jguardrails.commit", gitCommit)
    inputs.files(rootProject.fileTree("benchmarks") {
        include("*.json", "*.md", "corpus/**/*.jsonl", "corpus/**/*.json")
    })
}
