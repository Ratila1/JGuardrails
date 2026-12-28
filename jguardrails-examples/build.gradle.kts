plugins {
    application
}

dependencies {
    implementation(platform(libs.jackson.bom))
    implementation(libs.jackson.databind)
    implementation(project(":jguardrails-core"))
    implementation(project(":jguardrails-detectors"))
    implementation(project(":jguardrails-spring-ai"))
    implementation(libs.spring.boot.starter.web)
    implementation(libs.spring.ai.autoconfigure.model.chat.client)
    implementation(libs.spring.ai.autoconfigure.model.tool)
    implementation(libs.logback.classic)

    testImplementation(libs.spring.boot.starter.test)
    testImplementation(libs.jackson.databind)
}

tasks.withType<JavaCompile>().configureEach {
    options.compilerArgs.add("-parameters")
}

// Позволяет передавать -PmainClass=... при запуске
application {
    mainClass.set(providers.gradleProperty("mainClass").orElse("io.jguardrails.examples.BasicExample"))
}
