rootProject.name = "archtests"

dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
}

include("java-arch-tests", "kotlin-arch-tests", "coupling-scanner")
