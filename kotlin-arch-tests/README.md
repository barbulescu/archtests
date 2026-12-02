# kotlin-arch-tests

Reusable rules for Kotlin source: Konsist rule groups in `src/main/kotlin/ch/barbulescu/archtests/` (run as tests)
and detekt configuration fragments in `src/main/resources/detekt/` (run by detekt).

The [`architecture-tests` skill](../skills/architecture-tests/SKILL.md) copies the files a project selects;
projects can instead depend on the published `ch.barbulescu.archtests:archtests-konsist:0.2.0`. Fixtures are uncompiled sources in `src/test/fixtures/<group>/<variant>/`.
The detekt fragments are tested by running the detekt CLI in a separate JVM: detekt 1.23 bundles its own Kotlin
compiler, which would clash with this build's.

Each Konsist rule passes a fixed id (`RULE_ID`, the rule group's name) to Konsist as the test name. Failure messages
show it, and existing offenders are suppressed with it: `@Suppress("konsist.kotlin-immutability")`. Renaming a test
therefore keeps its suppressions. Without it, Konsist would look for the test name at a fixed stack depth, which
the rule's own function shifts.
