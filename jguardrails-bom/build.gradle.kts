plugins {
    `java-platform`
}

dependencies {
    constraints {
        api(project(":jguardrails-core"))
        api(project(":jguardrails-detectors"))
        api(project(":jguardrails-llm"))
        api(project(":jguardrails-spring-ai"))
        api(project(":jguardrails-langchain4j"))
        api(project(":jguardrails-micrometer"))
    }
}
