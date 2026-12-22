dependencies {
    implementation(platform(libs.jackson.bom))
    api(project(":jguardrails-core"))
    api(project(":jguardrails-detectors"))
    implementation(project(":jguardrails-llm"))
    compileOnly(libs.spring.ai.core)
    compileOnly(libs.spring.boot.autoconfigure)
    testImplementation(libs.spring.ai.core)
    testImplementation(libs.spring.boot.autoconfigure)
    testImplementation(libs.spring.boot.test)
    testImplementation(libs.logback.classic)
}
