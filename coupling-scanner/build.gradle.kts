// Coupling scanner: reads published jars, wars, Spring Boot fat jars or class directories and reports package
// tangles, the cheapest cut through each, and coupling metrics. Needs no build of the scanned project.
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.maven.publish)
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    // analyze(JavaClasses) takes ArchUnit's model, so ArchUnit is part of the API.
    api(libs.archunit)

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(kotlin("test"))
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.test {
    useJUnitPlatform()
}

// The prompt that explains the JSON ships in the jar, so a tool can publish the one matching the scanner it runs.
tasks.processResources {
    from("prompts") { into("ch/barbulescu/archtests/coupling") }
}

mavenPublishing {
    coordinates(artifactId = "archtests-coupling-scanner")
    pom {
        name = "archtests coupling scanner"
        description = "Finds package tangles, the cheapest cut through each, and coupling metrics in compiled JVM code: jars, wars, Spring Boot fat jars or class directories."
    }
}
