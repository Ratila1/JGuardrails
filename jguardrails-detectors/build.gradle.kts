dependencies {
    implementation(platform(libs.jackson.bom))
    api(project(":jguardrails-core"))
    implementation(libs.snakeyaml)
    implementation(libs.jackson.databind)
}
