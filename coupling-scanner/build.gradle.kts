import org.apache.tools.ant.filters.ReplaceTokens
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinVersion

// Coupling scanner: reads published jars, wars, Spring Boot fat jars or class directories and reports package
// tangles, the cheapest cut through each, and coupling metrics. Needs no build of the scanned project.
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.maven.publish)
}

kotlin {
    jvmToolchain(21)
    // Runs in tools on Java 17 or newer with Kotlin 2.0 or newer, not only in this build's versions.
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
        apiVersion = KotlinVersion.KOTLIN_2_0
        languageVersion = KotlinVersion.KOTLIN_2_0
    }
    coreLibrariesVersion = "2.0.21"
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 17
}

dependencies {
    // analyze(JavaClasses) takes ArchUnit's model, so ArchUnit is part of the API.
    api(libs.archunit)

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(kotlin("test"))
    // For the tool integration example only (ToolIntegrationExample.kt): a tool's own JSON library.
    testImplementation(libs.kotlinx.serialization.json)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.test {
    useJUnitPlatform()
}

// The prompt that explains the JSON ships in the jar, so a tool can publish the one matching the scanner it runs.
// scanner.properties carries the version every result records. Releases take it from the tag.
tasks.processResources {
    from("prompts") { into("ch/barbulescu/archtests/coupling") }
    val version = project.version.toString()
    inputs.property("version", version)
    filesMatching("**/scanner.properties") {
        filter<ReplaceTokens>("tokens" to mapOf("version" to version))
    }
}

mavenPublishing {
    coordinates(artifactId = "archtests-coupling-scanner")
    pom {
        name = "archtests coupling scanner"
        description = "Finds package tangles, the cheapest cut through each, and coupling metrics in compiled JVM code: jars, wars, Spring Boot fat jars or class directories."
    }
}
