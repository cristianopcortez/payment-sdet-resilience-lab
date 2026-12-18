plugins {
    java
    alias(libs.plugins.spring.boot)
}

group = "com.lab.payments"
version = "0.1.0-SNAPSHOT"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

repositories {
    mavenCentral()
}

dependencies {
    implementation(platform(org.springframework.boot.gradle.plugin.SpringBootPlugin.BOM_COORDINATES))
    implementation(libs.spring.boot.starter.web)
    implementation(libs.spring.boot.starter.validation)

    testImplementation(libs.spring.boot.starter.test)
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.mockito.core)
    testImplementation(libs.mockito.junit.jupiter)
    testImplementation(libs.assertj.core)
    testImplementation(libs.rest.assured)
    testImplementation(libs.wiremock.standalone)
    testImplementation(libs.json.unit.assertj)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.withType<JavaCompile> {
    options.compilerArgs.add("-parameters")
}

tasks.test {
    useJUnitPlatform {
        // Usage: ./gradlew test -PincludeTags=smoke,contract  |  -PexcludeTags=regression
        (findProperty("includeTags") as String?)?.split(',')?.map(String::trim)?.filter(String::isNotEmpty)
            ?.takeIf { it.isNotEmpty() }?.let { includeTags(*it.toTypedArray()) }
        (findProperty("excludeTags") as String?)?.split(',')?.map(String::trim)?.filter(String::isNotEmpty)
            ?.takeIf { it.isNotEmpty() }?.let { excludeTags(*it.toTypedArray()) }
    }

    // JUnit 5 parallel execution (see src/test/resources/junit-platform.properties for defaults)
    systemProperty("junit.jupiter.execution.parallel.enabled", "true")
    systemProperty("junit.jupiter.execution.parallel.mode.default", "concurrent")
    systemProperty("junit.jupiter.execution.parallel.mode.classes.default", "concurrent")
    systemProperty("junit.jupiter.execution.parallel.config.strategy", "dynamic")

    testLogging {
        events("passed", "skipped", "failed")
        showStandardStreams = false
    }
}
