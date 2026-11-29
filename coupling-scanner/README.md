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
  removal breaks every cycle in it. An edge's weight is the number of distinct class pairs behind it, and each
  edge keeps a few class-level dependencies as evidence, with source file and line. A tangle often hangs on one
  wrong-way edge backed by a single class, which is where a fix starts.
- **Martin's metrics** per top-level slice: afferent and efferent coupling, instability, abstractness and the
  distance from the main sequence.
- **Lakos's NCCD** over top-level classes: one number per root that compares across project sizes. Above 1
  means more coupled than a balanced tree of the same size.
- **Hubs**: classes that many others use and that use many others.

Only dependencies between classes inside the root count. Classes in nested jars (`BOOT-INF/lib`,
`WEB-INF/lib`) are other projects and are not read, nor are multi-release copies under `META-INF/versions`.
Shaded libraries and generated code inside the root can be left out with an exclude.

## As a library

```kotlin
dependencies {
    implementation("ch.barbulescu.archtests:archtests-coupling-scanner:0.2.0")
}
```

```kotlin
val result = CouplingScanner.scan(
    listOf(Path.of("billing-1.4.0.jar"), Path.of("billing-api-1.4.0.jar")),
    ScanConfig(rootPrefix = "com.acme"),     // or roots = listOf("com.acme.billing")
)
Files.writeString(Path.of("billing.json"), Json.write(result))
```

Scan all jars of one project together: slices can be tangled across the modules of a build even though the
modules themselves can't be.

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

It prints one summary line per root to stderr and exits with 0 whenever the scan ran, whatever it found.

## What bytecode can't show

Constants (`static final` primitives and strings) are copied into the classes that use them, and annotations
with `SOURCE` retention are gone, so those dependencies are missing. So is wiring by name or reflection. The
numbers can therefore be slightly low, which rarely changes which tangles exist.
