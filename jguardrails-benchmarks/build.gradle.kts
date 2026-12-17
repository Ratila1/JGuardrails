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

tasks.named<JavaExec>("run") {
    workingDir = rootProject.projectDir
    jvmArgs("-Djguardrails.version=${project.version}")
}

tasks.register<JavaExec>("updateBaseline") {
    group = "verification"
    description = "Regenerates benchmarks/baseline.json and benchmarks/baseline.md"
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("io.jguardrails.benchmarks.BenchmarkMain")
    workingDir = rootProject.projectDir
    jvmArgs("-Djguardrails.version=${project.version}")
    args("--corpus", "benchmarks/corpus/seed.jsonl", "--out", "benchmarks/baseline")
}

tasks.withType<Test> {
    systemProperty("jguardrails.projectRoot", rootProject.projectDir.absolutePath)
    systemProperty("jguardrails.version", project.version.toString())
}
