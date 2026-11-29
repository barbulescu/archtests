# kotlin-arch-tests

Reusable rules for Kotlin source: Konsist rule groups in `src/main/kotlin/ch/barbulescu/archtests/` (run as tests)
and detekt configuration fragments in `src/main/resources/detekt/` (run by detekt).

The [`architecture-tests` skill](../skills/architecture-tests/SKILL.md) copies the files a project selects;
projects can instead depend on the published `ch.barbulescu.archtests:archtests-konsist:0.1.0`. Fixtures are uncompiled sources in `src/test/fixtures/<group>/<variant>/`.
The detekt fragments are tested by running the detekt CLI in a separate JVM: detekt 1.23 bundles its own Kotlin
compiler, which would clash with this build's.

Konsist finds the calling test's name at a fixed stack depth, which a helper function shifts. Each rule therefore
works out its caller's name itself and passes it on, so `@Suppress("konsist.<test name>")` and the failure
messages refer to the project's test method.
