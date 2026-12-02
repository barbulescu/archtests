// The rules as a test dependency from Maven Central: nothing is copied into the project.
plugins {
    java
}

dependencies {
    // The rules, and ArchUnit with them.
    testImplementation("ch.barbulescu.archtests:archtests-archunit:0.2.0")
    // ArchUnit's JUnit 5 engine runs the @ArchTest fields; keep its version equal to ArchUnit's.
    testImplementation("com.tngtech.archunit:archunit-junit5:1.5.1")
    testRuntimeOnly(platform("org.junit:junit-bom:5.14.4"))
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    // ArchUnit logs through SLF4J; without a binding it prints a warning on every run.
    testRuntimeOnly("org.slf4j:slf4j-nop:2.0.17")
}

tasks.test {
    useJUnitPlatform()
}
