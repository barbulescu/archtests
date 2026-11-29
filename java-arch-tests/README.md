# java-arch-tests

Reusable ArchUnit rules, one class per rule group in `src/main/java/ch/barbulescu/archtests/`. ArchUnit analyses
compiled bytecode, so the rules apply to Java and Kotlin code alike.

The [`architecture-tests` skill](../skills/architecture-tests/SKILL.md) copies the rule files a project selects;
projects can instead depend on the published `ch.barbulescu.archtests:archtests-archunit:0.2.0`. The rules are tested
here against passing and failing fixtures in
`src/test/java/ch/barbulescu/archtests/fixtures/<group>/{valid,invalid}`. See the
[catalog](../skills/architecture-tests/references/catalog.md) for what each group checks.
