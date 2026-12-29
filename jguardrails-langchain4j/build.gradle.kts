dependencies {
    implementation(platform(libs.jackson.bom))
    api(project(":jguardrails-core"))
    api(project(":jguardrails-detectors"))
    compileOnly(libs.langchain4j.core)
    testImplementation(libs.langchain4j.core)
    testImplementation(libs.langchain4j)
    testImplementation(libs.logback.classic)
    testImplementation(libs.jackson.databind)
}
