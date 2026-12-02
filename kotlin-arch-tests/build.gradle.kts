import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinVersion

// Reusable Kotlin source-level rules: Konsist checks (run as tests) and detekt config fragments (run by detekt).
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.maven.publish)
}

kotlin {
    jvmToolchain(21)
    // Usable from projects on Java 17 or newer with Kotlin 2.0 or newer, not only in this build's versions.
    // CI runs the tests on Java 17 as well.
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

// detekt 1.23 bundles its own Kotlin compiler (2.0.x), which clashes with this build's Kotlin and Konsist's.
// The fragment tests therefore run the detekt CLI in a separate JVM with this isolated classpath.
val detektCli by configurations.creating

dependencies {
    api(libs.konsist)

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(kotlin("test"))
    testRuntimeOnly(libs.junit.platform.launcher)
    detektCli(libs.detekt.cli)
}

tasks.test {
    useJUnitPlatform()
    inputs.files(detektCli)
    inputs.dir("src/test/fixtures")
    jvmArgumentProviders.add(CommandLineArgumentProvider { listOf("-Ddetekt.cli.classpath=${detektCli.asPath}") })
}

mavenPublishing {
    coordinates(artifactId = "archtests-konsist")
    pom {
        name = "archtests Konsist rules"
        description = "Reusable Konsist rules for Kotlin immutability, framework-free domains and file layout, plus a detekt config fragment for domain imports."
    }
}
