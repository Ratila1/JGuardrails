dependencies {
    implementation(platform(libs.jackson.bom))
    api(project(":jguardrails-core"))
    api(project(":jguardrails-detectors"))
    implementation(project(":jguardrails-llm"))
    compileOnly(libs.spring.ai.model)
    compileOnly(libs.spring.ai.client.chat)
    compileOnly(libs.spring.boot.autoconfigure)
    testImplementation(libs.spring.ai.model)
    testImplementation(libs.spring.ai.client.chat)
    testImplementation(libs.spring.boot.autoconfigure)
    testImplementation(libs.spring.boot.test)
    testImplementation(libs.logback.classic)
    testImplementation(libs.jackson.databind)
}

// Run the same test sources against Spring AI 2.x while the main artifact stays compiled
// against the 1.x baseline API.
val springAi2Test = sourceSets.create("springAi2Test") {
    java.srcDir("src/test/java")
    resources.srcDir("src/test/resources")
    compileClasspath += sourceSets.main.get().output
    runtimeClasspath += sourceSets.main.get().output
}

configurations[springAi2Test.implementationConfigurationName].extendsFrom(
    configurations.testImplementation.get()
)
configurations[springAi2Test.runtimeOnlyConfigurationName].extendsFrom(
    configurations.testRuntimeOnly.get()
)

dependencies {
    "springAi2TestImplementation"(libs.spring.ai.model.v2)
    "springAi2TestImplementation"(libs.spring.ai.client.chat.v2)
}

tasks.register<Test>("springAi2Test") {
    description = "Runs the Spring AI 2.x compatibility test suite"
    group = "verification"
    testClassesDirs = springAi2Test.output.classesDirs
    classpath = springAi2Test.runtimeClasspath
    useJUnitPlatform()
    shouldRunAfter(tasks.test)
}

tasks.named("check") {
    dependsOn("springAi2Test")
}
