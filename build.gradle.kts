import org.gradle.api.publish.PublishingExtension
import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import org.gradle.api.tasks.testing.logging.TestLogEvent
import org.gradle.plugins.signing.SigningExtension

val versionCatalog = libs

val publishableProjects = listOf(
    "jguardrails-core",
    "jguardrails-detectors",
    "jguardrails-llm",
    "jguardrails-spring-ai",
    "jguardrails-langchain4j",
    "jguardrails-micrometer"
)
val bomProjectName = "jguardrails-bom"

plugins {
    java
    `java-library`
    `maven-publish`
}

allprojects {
    group = "io.github.ratila1"
    version = "2.1.2"

    repositories {
        mavenCentral()
        maven { url = uri("https://repo.spring.io/milestone") }
    }
}

subprojects {
    val isBom = name == bomProjectName

    if (isBom) {
        apply(plugin = "java-platform")
    } else {
        apply(plugin = "java-library")
    }
    apply(plugin = "maven-publish")

    publishing {
        repositories {
            maven {
                name = "staging"
                url = uri(rootProject.layout.buildDirectory.dir("staging-repository").get().asFile)
            }
        }
        publications {
            create<MavenPublication>("maven") {
                if (isBom) {
                    from(components["javaPlatform"])
                } else {
                    from(components["java"])
                }
                pom {
                    name.set(project.name)
                    description.set("JGuardrails - LLM guardrails library for Java")
                    url.set("https://github.com/Ratila1/JGuardrails")
                    licenses {
                        license {
                            name.set("Apache License 2.0")
                            url.set("https://www.apache.org/licenses/LICENSE-2.0")
                            distribution.set("repo")
                        }
                    }
                    developers {
                        developer {
                            id.set("Ratila1")
                            name.set("JGuardrails Maintainers")
                            url.set("https://github.com/Ratila1/JGuardrails")
                        }
                    }
                    scm {
                        connection.set("scm:git:git://github.com/Ratila1/JGuardrails.git")
                        developerConnection.set("scm:git:ssh://git@github.com/Ratila1/JGuardrails.git")
                        url.set("https://github.com/Ratila1/JGuardrails")
                        tag.set("v${project.version}")
                    }
                }
            }
        }
    }

    val signingKey = providers.gradleProperty("signingKey")
        .orElse(providers.environmentVariable("SIGNING_KEY")).orNull
    if (!signingKey.isNullOrBlank()) {
        apply(plugin = "signing")
        val signingPassword = providers.gradleProperty("signingPassword")
            .orElse(providers.environmentVariable("SIGNING_PASSWORD")).orNull ?: ""
        configure<SigningExtension> {
            useInMemoryPgpKeys(signingKey, signingPassword)
            sign(the<PublishingExtension>().publications["maven"])
        }
    }

    if (!isBom) {
    java {
        withJavadocJar()
        withSourcesJar()
    }

    dependencies {
        testImplementation(platform(versionCatalog.junit.bom))
        testImplementation(versionCatalog.junit.jupiter)
        testImplementation(versionCatalog.junit.jupiter.params)
        testRuntimeOnly(versionCatalog.junit.platform.launcher)
        testImplementation(versionCatalog.assertj.core)
        testImplementation(versionCatalog.mockito.core)
        testImplementation(versionCatalog.mockito.junit.jupiter)
        testImplementation(versionCatalog.logback.classic)
    }

    tasks.withType<JavaCompile> {
        options.encoding = "UTF-8"
        // Compile against the Java 17 API surface, not only Java 17 bytecode.
        options.release.set(17)
        options.compilerArgs.addAll(listOf("-Xlint:unchecked", "-Xlint:deprecation"))
    }

    val checkNoJackson2 by tasks.registering {
        group = "verification"
        description = "Fails if any module still imports Jackson 2 databind/core packages"
        doLast {
            val forbidden = listOf("com.fasterxml.jackson.databind", "com.fasterxml.jackson.core")
            val offenders = rootProject.fileTree(rootProject.rootDir) {
                include("**/src/**/*.java")
                exclude("**/build/**", "**/.gradle/**")
            }.filter { file ->
                file.readText().lines().any { line ->
                    val trimmed = line.trim()
                    trimmed.startsWith("import ") && forbidden.any { trimmed.contains(it + ".") }
                }
            }.map { it.relativeTo(rootProject.rootDir).path.replace('\\', '/') }
            if (offenders.isNotEmpty()) {
                throw org.gradle.api.GradleException(
                    "Jackson 2 databind/core imports are forbidden after M1:\n" +
                        offenders.joinToString("\n"))
            }
        }
    }

    tasks.named("check") { dependsOn(checkNoJackson2) }

    tasks.register("generateSbomFragment") {
        group = "release"
        description = "Writes runtime dependency coordinates for the CycloneDX SBOM"
        val runtimeClasspath = configurations.named("runtimeClasspath")
        inputs.files(runtimeClasspath)
        val fragment = layout.buildDirectory.file("sbom-components.txt")
        outputs.file(fragment)
        doLast {
            val lines = runtimeClasspath.get().resolvedConfiguration.resolvedArtifacts
                .map { artifact ->
                    val id = artifact.moduleVersion.id
                    "${id.group}|${id.name}|${id.version}"
                }
                .distinct()
                .sorted()
            val file = fragment.get().asFile
            file.parentFile.mkdirs()
            file.writeText(lines.joinToString("\n"))
        }
    }

    tasks.withType<Test> {
        useJUnitPlatform()
        testLogging {
            events(TestLogEvent.PASSED, TestLogEvent.FAILED, TestLogEvent.SKIPPED)
            exceptionFormat = TestExceptionFormat.FULL
        }
    }

    tasks.withType<Javadoc> {
        options.encoding = "UTF-8"
        (options as StandardJavadocDocletOptions).apply {
            addBooleanOption("html5", true)
            addStringOption("Xdoclint:none", "-quiet")
        }
    }
    }
}

tasks.register("publishAllToStaging") {
    group = "publishing"
    description = "Publishes all library modules and the BOM to the local Central Portal staging repository"
    dependsOn((publishableProjects + bomProjectName).map { ":$it:publishMavenPublicationToStagingRepository" })
}

tasks.register<Zip>("bundleCentralPortal") {
    group = "publishing"
    description = "Builds the Maven Central Central Portal upload bundle"
    dependsOn("publishAllToStaging")
    from(layout.buildDirectory.dir("staging-repository"))
    archiveFileName.set("jguardrails-${project.version}-central-portal.zip")
    destinationDirectory.set(layout.buildDirectory.dir("distributions"))
}

tasks.register("generateCycloneDxSbom") {
    group = "release"
    description = "Generates a CycloneDX 1.5 JSON SBOM for published modules"
    dependsOn(publishableProjects.map { ":$it:generateSbomFragment" })
    val outputFile = layout.buildDirectory.file("reports/cyclonedx-bom.json")
    outputs.file(outputFile)
    doLast {
        val components = linkedMapOf<String, Triple<String, String, String>>()
        publishableProjects.forEach { path ->
            val fragment = rootProject.layout.projectDirectory
                .dir(path).file("build/sbom-components.txt").asFile
            if (fragment.exists()) {
                fragment.readLines().filter { it.isNotBlank() }.forEach { line ->
                    val parts = line.split("|")
                    if (parts.size == 3) {
                        components[line] = Triple(parts[0], parts[1], parts[2])
                    }
                }
            }
        }
        fun esc(value: String): String = value
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
        val json = buildString {
            appendLine("{")
            appendLine("  \"bomFormat\": \"CycloneDX\",")
            appendLine("  \"specVersion\": \"1.5\",")
            appendLine("  \"version\": 1,")
            appendLine("  \"metadata\": {")
            appendLine("    \"component\": {")
            appendLine("      \"type\": \"library\",")
            appendLine("      \"group\": \"io.github.ratila1\",")
            appendLine("      \"name\": \"jguardrails\",")
            appendLine("      \"version\": \"${esc(project.version.toString())}\"")
            appendLine("    }")
            appendLine("  },")
            appendLine("  \"components\": [")
            val sorted = components.values.sortedWith(compareBy({ it.first }, { it.second }, { it.third }))
            sorted.forEachIndexed { index, (group, name, version) ->
                val comma = if (index == sorted.lastIndex) "" else ","
                appendLine("    {")
                appendLine("      \"type\": \"library\",")
                appendLine("      \"group\": \"${esc(group)}\",")
                appendLine("      \"name\": \"${esc(name)}\",")
                appendLine("      \"version\": \"${esc(version)}\",")
                appendLine("      \"purl\": \"pkg:maven/${esc(group)}/${esc(name)}@${esc(version)}\"")
                appendLine("    }$comma")
            }
            appendLine("  ]")
            appendLine("}")
        }
        val file = outputFile.get().asFile
        file.parentFile.mkdirs()
        file.writeText(json)
        println("Wrote CycloneDX SBOM with ${components.size} components: ${file}")
    }
}

val japicmpClasspath by configurations.creating
dependencies {
    japicmpClasspath("com.github.siom79.japicmp:japicmp:1.1.0")
}

val binaryCompatibilityBaselines = linkedMapOf(
    "v2.1.2" to layout.projectDirectory.dir("gradle/binary-compatibility/v2.1.2"),
    "v2.0.0" to layout.projectDirectory.dir("gradle/binary-compatibility/v2.0.0")
)
val verifyBinaryCompatibility = tasks.register("verifyBinaryCompatibility") {
    group = "verification"
    description = "Checks binary compatibility of published modules against all pinned baselines " +
        "(${binaryCompatibilityBaselines.keys.joinToString()}) with japicmp"
}

publishableProjects.forEach { module ->
    val taskSuffix = module.removePrefix("jguardrails-")
        .replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
        .replace("-", "")
    binaryCompatibilityBaselines.forEach { (baselineVersion, baselineDir) ->
        val baselineSuffix = "AgainstV" + baselineVersion.removePrefix("v").replace(".", "")
        val verifyModuleTask = tasks.register<JavaExec>(
            "verifyBinaryCompatibility$taskSuffix$baselineSuffix"
        ) {
            group = "verification"
            description = "Checks binary compatibility of $module against $baselineVersion"
            dependsOn(":$module:jar")
            classpath = japicmpClasspath
            mainClass.set("japicmp.JApiCmp")
            val oldJar = baselineDir.file("$module.jar")
            val newJar = project(":$module").tasks.named<Jar>("jar").flatMap { it.archiveFile }
            val dependencyClasspath = project(":$module").configurations.named("compileClasspath").map { it.asPath }
            inputs.file(oldJar)
            inputs.file(newJar)
            inputs.files(project(":$module").configurations.named("compileClasspath"))
            outputs.cacheIf { true }
            doFirst {
                val extraClasspath = dependencyClasspath.get()
                args(
                    "--old", oldJar.asFile.absolutePath,
                    "--new", newJar.get().asFile.absolutePath,
                    "--old-classpath", extraClasspath,
                    "--new-classpath", extraClasspath,
                    "--only-modified",
                    "--report-only-summary",
                    "--error-on-binary-incompatibility"
                )
            }
        }
        verifyBinaryCompatibility.configure { dependsOn(verifyModuleTask) }
    }
}

tasks.named("check") { dependsOn(verifyBinaryCompatibility) }

val checkRepoHygiene by tasks.registering(Exec::class) {
    group = "verification"
    description = "Scans staged and tracked files for secrets, internal endpoints, local paths and local artifacts (#47)"
    workingDir(rootProject.projectDir)
    commandLine("node", "scripts/check-repo-hygiene.mjs", "--all", "--staged")
    outputs.upToDateWhen { false }
}

val checkRepoHygieneSelfTest by tasks.registering(Exec::class) {
    group = "verification"
    description = "Runs planted-secret/endpoint/local-path/artifact tests for the repository hygiene checker (#47)"
    workingDir(rootProject.projectDir)
    commandLine("node", "--test", "scripts/check-repo-hygiene.test.mjs")
    outputs.upToDateWhen { false }
}

tasks.named("check") {
    dependsOn(checkRepoHygiene, checkRepoHygieneSelfTest)
}

tasks.register("printVersion") {
    doLast {
        println(project.version)
    }
}
