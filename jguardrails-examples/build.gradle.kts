plugins {
    application
}

dependencies {
    implementation(platform(libs.jackson.bom))
    implementation(project(":jguardrails-core"))
    implementation(project(":jguardrails-detectors"))
    implementation(libs.logback.classic)
}

// Позволяет передавать -PmainClass=... при запуске
application {
    mainClass.set(providers.gradleProperty("mainClass").orElse("io.jguardrails.examples.BasicExample"))
}
