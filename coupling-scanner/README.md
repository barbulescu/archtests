# coupling-scanner

Finds coupling problems in compiled JVM code, so a project can be checked without building it: a jar or war
downloaded from a Maven repository, a Spring Boot fat jar, or a build's class directories. It reads bytecode
through ArchUnit, so Java and Kotlin alike, from Java 8 to Java 25 class files.

For each root package, e.g. `com.acme.billing`, it reports:

- **Tangles**: groups of slices that all reach each other through their dependencies (strongly connected
  components). Counting tangles is stable where counting cycles is not: a few tangled packages already contain
  dozens of distinct cycles. Each tangle is found at two levels, top-level slices (`<root>.<name>` with their
  sub-packages) and single packages.
- **The cheapest cut** through each tangle: a small set of slice-to-slice edges, light ones preferred, whose
  removal breaks every cycle in it. An edge's weight is the number of distinct pairs of top-level classes behind
  it, and each edge keeps a few class-level dependencies as evidence, with source file and line. A tangle often
  hangs on one wrong-way edge backed by a single class, which is where a fix starts.
- **What to change** for each edge of a cut: the fewest changes that together remove every class pair behind it,
  each with its reason and evidence (see [Suggestions](#suggestions)).
- **Martin's metrics** per top-level slice: afferent and efferent coupling, instability, abstractness and the
  distance from the main sequence.
- **Lakos's NCCD** over top-level classes: one number per root that compares across project sizes. Above 1
  means more coupled than a balanced tree of the same size.
- **Hubs**: classes that many others use and that use many others, with their users per slice, which shows
  where to split them.
- **A summary** per root with the headline numbers, for overviews of many projects.

Only dependencies between classes inside the root count. Classes in nested jars (`BOOT-INF/lib`,
`WEB-INF/lib`) are other projects and are not read, nor are multi-release copies under `META-INF/versions`.
Shaded libraries and generated code inside the root can be left out with an exclude. When all classes of a root sit
in one sub-package (`com.acme.billing.app.*`), the analysis steps down into it, since a single top-level slice
can't be tangled; the result names both `root` and `analyzedRoot`.

Each result records how it was made: the scanner and ArchUnit versions and the settings of the scan. Compare
results only when those match. Inputs are listed by file name with the number of classes read from each; one that
can't be read is listed with its error and left out, and the rest are still scanned. Classes the inputs only refer
to, such as the JDK and libraries, are not looked up on the scanning JVM's classpath, so the result doesn't depend
on what the scanning tool has there.

## Integrating it into a tool

A tool that goes through many projects, downloads their published artifacts and publishes its findings (for example
as JSON read by web pages) calls the scanner once per project and stores the result with its own data.

### Dependency

It needs Java 17 or newer and, from Kotlin, Kotlin 2.0 or newer. It reads class files from Java 8 to Java 25.

```kotlin
dependencies {
    implementation("ch.barbulescu.archtests:archtests-coupling-scanner:0.2.0")
}
```

ArchUnit, which the scanner brings along, logs through SLF4J. Without an SLF4J binding on the tool's classpath it
prints one warning at start-up and logs nothing; add a binding such as `slf4j-simple` to see its warnings about
class files it can't read.

### What to pass

All artifacts of one project, in one call:

- **Every module's jar**, not only the main one: slices can be tangled across the modules of a build even though
  the modules themselves can't be. A war or a Spring Boot fat jar works as it is; its nested `lib/` jars are other
  projects and are not read.
- **Only class jars**: leave out artifacts with the classifiers `sources`, `javadoc`, `tests` and `test-fixtures`.
- **The latest release**, not snapshots, so that results describe what was shipped and compare across runs.
- Class directories of a build (`target/classes`, `build/classes/kotlin/main`) work too, for example in a pipeline.

### Calling it

```kotlin
val result = CouplingScanner.scan(
    listOf(Path.of("billing-1.4.0.jar"), Path.of("billing-api-1.4.0.jar")),
    ScanConfig(rootPrefix = "com.acme"),
)
```

| `ScanConfig` | Default | Meaning |
|---|---|---|
| `roots` | none | Root packages to analyse, e.g. `listOf("com.acme.billing")`. Takes precedence over `rootPrefix` |
| `rootPrefix` | none | Finds the roots itself: every package one segment below the prefix that has classes |
| `rootDepth` | segments of `rootPrefix` + 1 | How many segments a found root has |
| `excludes` | none | Packages, with their sub-packages, that are not the project's code: shaded libraries, generated code |
| `maxEvidence` | 5 | Class-level dependencies kept per edge |
| `maxHubs` | 10 | Most coupled classes listed per root |

When the group id says where the code is (group `com.acme.billing`, packages `com.acme.billing.*`), passing it as
`roots` is the most predictable. `rootPrefix` finds every root the artifacts contain, which also catches code a
project keeps under a second package.

### Reading the result

- `result.inputs`: one entry per path passed, with `name`, `classCount` and `error`. An input that couldn't be read
  (not a zip, missing) has an `error` and is left out; the others are still scanned. An input with `classCount` 0
  was readable but held no classes, which usually means the wrong artifact was passed.
- `result.roots`: one entry per root. Empty means no class matched the roots or the prefix.
- `root.summary`: the headline numbers for an overview of many projects.
- `root.analyzedRoot`: where the analysis ran, when all classes of the root sit in one sub-package.
- `result.scanner`: the scanner and ArchUnit versions and the `ScanConfig`. Results compare only when these match.

Bad input paths don't make `scan` throw. Catch exceptions per project anyway, so that one unusual project can't stop
a run over hundreds.

### Storing the result

```kotlin
Files.writeString(Path.of("billing.json"), Json.write(result))      // a file of its own
projectJson["coupling"] = Json.toMap(result)                         // or inside the tool's own JSON
Files.writeString(Path.of("billing.md"), Markdown.write(result))    // a report for people, e.g. an MR comment
```

`Json.toMap(result)` (or `Json.toMap(root)` for one root) gives the same content as `Json.write`, as nested maps,
lists, strings, numbers, booleans and nulls, which any JSON library writes as it is. The schema is described field by
field in [`prompts/coupling-report.prompt.md`](prompts/coupling-report.prompt.md); `schemaVersion` changes when a
field changes meaning or goes away.

To build the web pages that show it, publish the prompt that matches the scanner next to the results:
`Prompt.visualization()` returns it.

### Example: a Kotlin tool

A tool that writes one JSON file per project, with kotlinx.serialization. It derives the root from the group
(`com.<company>.<project>`), logs inputs that gave nothing, and turns a failed scan into an error entry so the run
goes on. This code is compiled and run by the tests, in
[`ToolIntegrationExample.kt`](src/test/kotlin/ch/barbulescu/archtests/coupling/example/ToolIntegrationExample.kt).

```kotlin
import ch.barbulescu.archtests.coupling.CouplingScanner
import ch.barbulescu.archtests.coupling.Prompt
import ch.barbulescu.archtests.coupling.ScanConfig
import kotlinx.serialization.json.*
import java.nio.file.Files
import java.nio.file.Path
// The scanner's Json and kotlinx's Json share a name.
import ch.barbulescu.archtests.coupling.Json as CouplingJson

data class Project(val name: String, val groupId: String, val jars: List<Path>)

fun scanCoupling(project: Project, excludes: List<String> = emptyList()): JsonObject = try {
    val root = project.groupId.split('.').take(3).joinToString(".")
    val result = CouplingScanner.scan(project.jars, ScanConfig(roots = listOf(root), excludes = excludes))
    result.inputs.filter { it.error != null || it.classCount == 0 }.forEach {
        System.err.println("${project.name}: ${it.name}: ${it.error ?: "no classes"}")
    }
    CouplingJson.toMap(result).toJsonElement() as JsonObject
} catch (e: Exception) {
    buildJsonObject { put("error", "${e::class.java.simpleName}: ${e.message}") }
}

fun withCoupling(projectJson: JsonObject, coupling: JsonObject): JsonObject = JsonObject(projectJson + ("coupling" to coupling))

fun publishPrompt(pagesDir: Path) {
    Files.writeString(pagesDir.resolve("coupling-report.prompt.md"), Prompt.visualization())
}

fun Any?.toJsonElement(): JsonElement = when (this) {
    null -> JsonNull
    is String -> JsonPrimitive(this)
    is Number -> JsonPrimitive(this)
    is Boolean -> JsonPrimitive(this)
    is Map<*, *> -> JsonObject(entries.associate { (key, value) -> key as String to value.toJsonElement() })
    is List<*> -> JsonArray(map { it.toJsonElement() })
    else -> error("Not a JSON value: ${this::class}")
}
```

In the tool's loop:

```kotlin
for (project in projects) {
    val coupling = scanCoupling(project, excludes = listOf("com.acme.${project.name}.generated"))
    val projectJson = withCoupling(readProjectJson(project), coupling)        // the tool's own data
    Files.writeString(pagesDir.resolve("${project.name}.json"), Json.encodeToString(JsonObject.serializer(), projectJson))
}
publishPrompt(pagesDir)
```

With Jackson instead of kotlinx.serialization, no conversion is needed:
`objectMapper.valueToTree<JsonNode>(CouplingJson.toMap(result))`.

### Running many projects

The scanner keeps no state between calls, and the ArchUnit setting it changes applies to the calling thread only.
Each call holds its project's classes in memory while it runs, so memory grows with the size of the largest project.
ArchUnit's own jar, about 3,000 classes, takes about a second. Running projects in parallel is not tested yet.

## On the command line

```bash
java -cp "<scanner jar and its dependencies>" ch.barbulescu.archtests.coupling.Main \
  --root-prefix com.acme --exclude com.acme.billing.generated --out billing.json \
  billing-1.4.0.jar billing-api-1.4.0.jar
```

| Option | Effect |
|---|---|
| `--root <package>` | A root to analyse; repeatable |
| `--root-prefix <package>` | Finds the roots: every package one segment below the prefix |
| `--root-depth <n>` | With `--root-prefix`: how many segments a root has |
| `--exclude <package>` | Leaves out a package and its sub-packages; repeatable |
| `--max-evidence <n>` | Class-level dependencies kept per edge (default 5) |
| `--out <file>` | Writes the JSON there instead of stdout |
| `--markdown <file>` | Also writes a report for people: the tangles with what to change, slice metrics, hubs |

It prints one summary line per root and one per skipped input to stderr. It exits with 0 whenever the scan ran,
whatever it found and even if some inputs were skipped, with 1 when no input could be read, and with 2 on bad
arguments.

## Suggestions

For each edge of a cut, from slice S to slice T, the scanner looks at the class pairs behind it and proposes the
change that removes them with the fewest classes touched:

| Kind | When | Change |
|---|---|---|
| `MOVE_ORIGIN` | The origin class uses T more than its own S, and nothing in S uses it | Move it to T |
| `MOVE_TARGET` | The target class is used only from S and uses nothing else in T | Move it to S |
| `MOVE_INTERFACE` | The target is an interface | Move it to S, the side that uses it; implementations stay in T |
| `EXTRACT` | The target is plain data (enum, record, exception, fields and accessors only) or a static utility | Move it to a package both can depend on |
| `INVERT` | Otherwise: the origin calls behaviour of the target | Define an interface in S, implement it in T, inject it |

When several candidates cover the same pairs, the one that removes the most pairs wins, so moving one misplaced class
beats moving each of its targets. These are heuristics on bytecode: they point at the classes to look at and the
likely fix, and the owner of the code decides.

## Showing the results in a web page

[`prompts/coupling-report.prompt.md`](prompts/coupling-report.prompt.md) is a prompt for GitHub Copilot (or any
coding agent) that builds or updates HTML and JavaScript views of the JSON: it explains every field, how to read it,
and which views to build. It describes the JSON of this version of the scanner (`schemaVersion` in its header), and a
test fails when a field is added without explaining it there, so each release ships a prompt that matches its JSON.
The prompt is also inside the jar: `Prompt.visualization()` returns it, so a tool that publishes the results can
publish the matching prompt next to them.

In VS Code, copy it to `.github/prompts/` of the repository with the templates and run `/coupling-report` in
Copilot Chat.

## Java and Kotlin

Both compile to the same class files, so the scanner treats them alike, and its tests cover both. Kotlin's
generated classes are counted where a developer would look for them: companions (`Cart$Companion`), `when`
mappings and lambdas count with their outer class, top-level functions appear as their file facade (`FormatKt`
for `Format.kt`), and a data class or an `object` used as a utility is plain data or a static utility to extract.

## What bytecode can't show

Constants (`static final` primitives and strings) are copied into the classes that use them, and annotations
with `SOURCE` retention are gone, so those dependencies are missing. So is wiring by name or reflection. In
Kotlin, the bodies of `inline` functions are copied into their callers, and `@JvmInline value class` parameters
become their underlying type, so those dependencies are missing too. The
numbers can therefore be slightly low, which rarely changes which tangles exist.
