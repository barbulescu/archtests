import com.vanniktech.maven.publish.MavenPublishBaseExtension

plugins {
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.maven.publish) apply false
}

subprojects {
    group = "ch.barbulescu.archtests"
    version = "0.1.0-SNAPSHOT"
}

// Releases take their version from the tag (see .github/workflows/release.yml), so the
// build files keep the snapshot version and a release needs no version commits.
providers.gradleProperty("releaseVersion").orNull?.let { releaseVersion ->
    subprojects { version = releaseVersion }
}

// The libraries compile for Java 17 but this build runs on 21. To check they really work on an older JDK, run the
// tests on it: ./gradlew test -PtestJavaVersion=17 (CI does). Gradle looks for that JDK among the installed ones.
providers.gradleProperty("testJavaVersion").orNull?.let { testJavaVersion ->
    subprojects {
        plugins.withId("java") {
            val toolchains = extensions.getByType<JavaToolchainService>()
            tasks.withType<Test>().configureEach {
                javaLauncher = toolchains.launcherFor { languageVersion = JavaLanguageVersion.of(testJavaVersion) }
            }
        }
    }
}

// What both published libraries share. Each module sets its own artifactId, name and description.
subprojects {
    plugins.withId("com.vanniktech.maven.publish") {
        extensions.configure<MavenPublishBaseExtension> {
            publishToMavenCentral()
            // Sign only when a key is given (see README, "Releasing"), so CI and local
            // publishing keep working without secrets. Central rejects unsigned uploads.
            if (providers.gradleProperty("signingInMemoryKey").isPresent) {
                signAllPublications()
            }
            pom {
                inceptionYear = "2026"
                url = "https://github.com/barbulescu/archtests"
                licenses {
                    license {
                        name = "The Apache License, Version 2.0"
                        url = "https://www.apache.org/licenses/LICENSE-2.0.txt"
                        distribution = "repo"
                    }
                }
                developers {
                    developer {
                        id = "barbulescu"
                        name = "Marius Barbulescu"
                        url = "https://github.com/barbulescu"
                    }
                }
                scm {
                    url = "https://github.com/barbulescu/archtests"
                    connection = "scm:git:https://github.com/barbulescu/archtests.git"
                    developerConnection = "scm:git:ssh://git@github.com/barbulescu/archtests.git"
                }
            }
        }
    }
}

// The skill installs rules by copying their source, so it carries a copy of them. CI fails if the copy is stale.
tasks.register<Sync>("bundleSkill") {
    group = "build"
    description = "Copies the rule sources into skills/architecture-tests/rules/."
    into("skills/architecture-tests/rules")
    from("java-arch-tests/src/main/java/ch/barbulescu/archtests") { into("java") }
    // Konsist scans every .kt file in a project, and the skill folder lives inside the target project.
    from("kotlin-arch-tests/src/main/kotlin/ch/barbulescu/archtests") { into("kotlin"); rename { "$it.txt" } }
    from("kotlin-arch-tests/src/main/resources/detekt") { into("detekt") }
}
