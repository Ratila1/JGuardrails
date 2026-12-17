dependencies {
    implementation(platform(libs.jackson.bom))
    api(libs.slf4j.api)
    // Public config models use Jackson annotations, but no databind type is part of the API.
    api(libs.jackson.annotations)
    implementation(libs.jackson.databind)
    implementation(libs.jackson.dataformat.yaml)
    implementation(libs.snakeyaml)
}
