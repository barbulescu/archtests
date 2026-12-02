# minimal-gradle

The rules as a test dependency instead of copied sources: `build.gradle.kts` adds
`ch.barbulescu.archtests:archtests-archunit:0.2.0`, and one test class applies three rules to the root package.

```bash
./gradlew test
```

The rules are fields annotated with `@ArchTest`; ArchUnit's JUnit 5 engine (`archunit-junit5`) imports the
classes once and checks each field as a test. Upgrading the dependency brings rule changes with it, which is the
trade-off against copying: the copied rules in [`shop-gradle`](../shop-gradle) are the project's to edit.
