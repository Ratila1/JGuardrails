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
}
