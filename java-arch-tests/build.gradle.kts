// Reusable ArchUnit rules. ArchUnit reads bytecode, so these rules apply to Java and Kotlin projects alike.
plugins {
    `java-library`
    alias(libs.plugins.maven.publish)
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(21)
}

// Usable from projects on Java 17 or newer, not only on this build's JDK. CI runs the tests on 17 as well.
tasks.withType<JavaCompile>().configureEach {
    options.release = 17
}

dependencies {
    // Consumers write their own ArchUnit tests on top of these rules, so ArchUnit is part of the API.
    api(libs.archunit)

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    // Only for ArchTestUsageTest: the @AnalyzeClasses/@ArchTest style the README shows.
    testImplementation(libs.archunit.junit5)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.test {
    useJUnitPlatform()
}

mavenPublishing {
    coordinates(artifactId = "archtests-archunit")
    pom {
        name = "archtests ArchUnit rules"
        description = "Reusable ArchUnit rules for layers, hexagonal architecture, package cycles, coding, naming, test presence and Spring conventions, each scoped to a root package, and presets that combine them."
    }
}
