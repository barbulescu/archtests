# Architecture tests with ArchUnit, Konsist and detekt

A tested catalog of architecture rules, an agent skill that picks the ones that fit a project and adds them, and a
scanner that measures coupling in already-built projects. The [rule catalog](skills/architecture-tests/references/catalog.md)
lists every rule, when it fits, how to call it and what its failures look like.

```
.
├── java-arch-tests        ArchUnit rule groups (bytecode, so Java and Kotlin), with fixture tests
├── kotlin-arch-tests      Konsist rule groups and detekt config fragments (Kotlin source), with fixture tests
├── coupling-scanner       finds package tangles and coupling metrics in published jars, no build needed
├── skills
│   └── architecture-tests agent skill: inspects a project, recommends rules, copies them in, generates the tests
├── examples
│   ├── shop-maven         example project (Java + Kotlin domain) set up by the skill, Maven build
│   ├── shop-gradle        the same example, Gradle build
│   └── minimal-gradle     the rules from Maven Central instead of copied, in one test class
└── presentation           live-demo runbook, scenarios and demo.sh
```

## Using the skill

The skill works in GitHub Copilot (VS Code agent mode, Copilot CLI, cloud agent) and in Claude Code. Copy
`skills/architecture-tests/` into one of:

| Location | Picked up by |
|---|---|
| `<your project>/.claude/skills/architecture-tests/` | Copilot and Claude Code, for that project |
| `<your project>/.github/skills/architecture-tests/` | Copilot, for that project |
| `~/.claude/skills/architecture-tests/` | Copilot and Claude Code, for all your projects |

Then ask the agent to "add architecture tests". It copies the selected rule sources into your project's test
sources, where the copied code is yours to edit. Re-running it later compares your copies with the current
catalog. If you would rather depend on the rules than copy them, they are also published to Maven Central
(they run on Java 17 or newer, and Kotlin 2.0 or newer for the Konsist rules). Add them to the test classpath only:

```xml
<dependency>
  <groupId>ch.barbulescu.archtests</groupId>
  <artifactId>archtests-archunit</artifactId>
  <version>0.2.0</version>
  <scope>test</scope>
</dependency>
<dependency>
  <groupId>ch.barbulescu.archtests</groupId>
  <artifactId>archtests-konsist</artifactId>
  <version>0.2.0</version>
  <scope>test</scope>
</dependency>
```

```kotlin
dependencies {
    testImplementation("ch.barbulescu.archtests:archtests-archunit:0.2.0")
    testImplementation("ch.barbulescu.archtests:archtests-konsist:0.2.0")
}
```

With the dependency, one rule is enough to start. `PresetRules` combines the rules most projects of a kind start
with: layers with the conventional package names, no package cycles, no `System.out`, no java.util.logging, and for
Spring no field injection, no repositories in controllers and `@Transactional` only in `application`. With
ArchUnit's JUnit 5 support (`com.tngtech.archunit:archunit-junit5`, same version as ArchUnit) the whole test is:

```java
@AnalyzeClasses(packages = "com.acme.shop", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    @ArchTest
    static final ArchRule architecture = PresetRules.springLayeredApplication("com.acme.shop");
}
```

On an existing code base, wrap the rule in `BaselineRules.frozen(...)`: the first run records today's violations in
`archunit_store/` (commit it) and passes, and from then on only new violations fail.

The other rules, and when each fits, are in the [catalog](skills/architecture-tests/references/catalog.md).

## Measuring coupling across projects

Rules keep coupling from growing. To see where it already is, `coupling-scanner` reads compiled code (a jar or war
from a Maven repository, a Spring Boot fat jar, or class directories), so projects can be checked without building
them or changing them. For each root package it reports tangles (packages that all depend on each other), the
cheapest set of dependencies to cut to untangle each one with what to change (move, extract or invert which
classes), Martin's and Lakos's coupling metrics, and hub classes, as JSON or a Markdown report:

```kotlin
dependencies {
    implementation("ch.barbulescu.archtests:archtests-coupling-scanner:0.2.0")
}
```

```kotlin
val result = CouplingScanner.scan(listOf(Path.of("billing-1.4.0.jar")), ScanConfig(rootPrefix = "com.acme"))
Files.writeString(Path.of("billing.json"), Json.write(result))
```

It also runs from the command line. See [`coupling-scanner/README.md`](coupling-scanner/README.md) for the
options, what each metric and suggestion means, and what bytecode can't show. To show the JSON in web pages,
[`coupling-scanner/prompts/coupling-report.prompt.md`](coupling-scanner/prompts/coupling-report.prompt.md) is a
Copilot prompt that explains every field and the views to build; it is kept in step with the JSON of each release. A tangle the scanner finds can then be kept from
coming back with the cycle rules from the catalog (`CycleRules`, frozen with `FreezingArchRule`).

## Working on the catalog

Every rule takes a root package and checks only that package and its sub-packages; other package parameters are
relative to it (`"web"` is `<root>.web..`). Each rule's tests include fixtures outside the root that must be ignored.

`./gradlew build` runs every rule against its fixtures, and the scanner's tests (JDK 21+). The libraries compile
for Java 17: `./gradlew test -PtestJavaVersion=17` runs the tests on an installed JDK 17, as CI does. After changing a rule, run
`./gradlew bundleSkill` to refresh the skill's copy in `skills/architecture-tests/rules/`; CI fails if it is stale.
The examples are standalone projects: `cd examples/shop-maven && ./mvnw test`, or `cd examples/shop-gradle && ./gradlew test`.

## Releasing to Maven Central

`archtests-archunit` (from `java-arch-tests`), `archtests-konsist` (from `kotlin-arch-tests`) and
`archtests-coupling-scanner` (from `coupling-scanner`) are released together under the group `ch.barbulescu.archtests`, with the
[vanniktech maven-publish plugin](https://vanniktech.github.io/gradle-maven-publish-plugin/central/) to the
[Central Portal](https://central.sonatype.com). The namespace `ch.barbulescu` is verified there through a DNS TXT
record on `barbulescu.ch`. Central requires sources and javadoc jars, the POM metadata in the root
`build.gradle.kts` and each module's `build.gradle.kts`, and GPG signatures. The build signs only when a key is
given, so CI doesn't need one. To release, push a tag on `main`:

```bash
git tag v0.1.0
git push origin v0.1.0
```

Don't tag a commit whose message contains `[skip ci]`, such as the workflow's own docs commit: GitHub then skips
every workflow for the tag push, and the release never starts. Tag a later commit instead.

`.github/workflows/release.yml` then checks that the tag is `vX.Y.Z` and on `main`, runs the whole build on the
tagged commit, and publishes all three libraries as `X.Y.Z` with `publishAndReleaseToMavenCentral`. The job waits until
Central reports the release as published, so a rejected deployment fails it. A published version can never be
changed or deleted: fix mistakes with a new version.

The build files keep a `-SNAPSHOT` version. A release passes `-PreleaseVersion=X.Y.Z`, which the root
`build.gradle.kts` applies to every module, so releasing needs no version commits. Last, the workflow runs
`scripts/update-doc-versions.py X.Y.Z` on `main` and pushes the result, so the READMEs show the version just
released. The commit says `[skip ci]`, because the build already ran on the tagged commit. The script changes only
version numbers next to the libraries' coordinates, not examples like the `git tag` command above.

The repository secrets are `MAVEN_CENTRAL_USERNAME` and `MAVEN_CENTRAL_PASSWORD` (a Central Portal user token), and
`SIGNING_KEY`, `SIGNING_KEY_ID` and `SIGNING_KEY_PASSWORD` (the armored CI signing subkey, its short id and its
passphrase). The public key must be on `keyserver.ubuntu.com` or `keys.openpgp.org`, where Central looks it up.

To publish from a workstation instead, put the token and key in `~/.gradle/gradle.properties` (never in the
repository):

```properties
mavenCentralUsername=<Central Portal user token name>
mavenCentralPassword=<Central Portal user token password>
signingInMemoryKeyId=<last 8 hex digits of the signing key id>
signingInMemoryKeyPassword=<key passphrase>
```

```bash
export ORG_GRADLE_PROJECT_signingInMemoryKey="$(gpg --export-secret-keys --armor <key id>)"

# Dry run: the .asc signatures, -sources.jar and -javadoc.jar appear next to the jars.
./gradlew publishToMavenLocal -PreleaseVersion=0.1.0
ls ~/.m2/repository/ch/barbulescu/archtests/*/0.1.0/

# Uploads without releasing: click Publish (or Drop) under Deployments in the Portal.
./gradlew publishToMavenCentral -PreleaseVersion=0.1.0
```
