import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import org.gradle.api.tasks.testing.logging.TestLogEvent

plugins {
    java
    `java-library`
    `maven-publish`
}

allprojects {
    group = "io.jguardrails"
    version = "1.0.0"

    repositories {
        mavenCentral()
        maven { url = uri("https://repo.spring.io/milestone") }
    }
}

subprojects {
    apply(plugin = "java-library")
    apply(plugin = "maven-publish")

    publishing {
        publications {
            create<MavenPublication>("maven") {
                from(components["java"])
                pom {
                    name.set(project.name)
                    description.set("JGuardrails - LLM guardrails library for Java")
                    url.set("https://github.com/Ratila1/JGuardrails")
                    licenses {
                        license {
                            name.set("Apache License 2.0")
                            url.set("https://www.apache.org/licenses/LICENSE-2.0")
                        }
                    }
                }
            }
        }
    }

    java {
        withJavadocJar()
        withSourcesJar()
    }

    dependencies {
        testImplementation(platform("org.junit:junit-bom:5.10.2"))
        testImplementation("org.junit.jupiter:junit-jupiter")
        testImplementation("org.junit.jupiter:junit-jupiter-params")
        testRuntimeOnly("org.junit.platform:junit-platform-launcher")
        testImplementation("org.assertj:assertj-core:3.25.3")
        testImplementation("org.mockito:mockito-core:5.11.0")
        testImplementation("org.mockito:mockito-junit-jupiter:5.11.0")
        testImplementation("ch.qos.logback:logback-classic:1.5.6")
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

tasks.register("printVersion") {
    doLast {
        println(project.version)
    }
}
