package ch.barbulescu.archtests.coupling

import com.tngtech.archunit.ArchConfiguration
import com.tngtech.archunit.core.domain.Dependency
import com.tngtech.archunit.core.domain.JavaClass
import com.tngtech.archunit.core.domain.JavaClasses
import com.tngtech.archunit.core.domain.JavaModifier
import com.tngtech.archunit.core.importer.ClassFileImporter
import com.tngtech.archunit.core.importer.ImportOption
import com.tngtech.archunit.core.importer.Location
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.util.jar.JarFile
import kotlin.math.abs

/**
 * Which root packages to analyse: the [roots] given, or else every package [rootDepth] segments deep that
 * starts with [rootPrefix]. With prefix `com.acme` and depth 3, classes in `com.acme.billing.api` give the
 * root `com.acme.billing`. A scan without either finds no roots.
 */
data class ScanConfig(
    val roots: List<String> = emptyList(),
    val rootPrefix: String? = null,
    val rootDepth: Int = rootPrefix?.let { it.split('.').size + 1 } ?: 0,
    /** Packages, with their sub-packages, that are not the project's own code: shaded libraries, generated code. */
    val excludes: List<String> = emptyList(),
    /** How many class-level dependencies each edge keeps as evidence. */
    val maxEvidence: Int = 5,
    val maxHubs: Int = 10,
)

object CouplingScanner {

    /**
     * Imports jars, wars, Spring Boot fat jars and class directories, then analyses them together.
     * Classes inside nested jars (`BOOT-INF/lib`, `WEB-INF/lib`) are not read: they are other projects.
     * Multi-release copies under `META-INF/versions` and `module-info` are skipped. An input that can't be
     * read is reported in [ScanResult.inputs] and left out; the others are still scanned.
     */
    fun scan(inputs: List<Path>, config: ScanConfig): ScanResult {
        val located = inputs.map { input -> input to locate(input) }
        val readable = located.mapNotNull { (input, location) -> location.getOrNull()?.let { input to it } }
        val classes = import(readable.map { it.second })
        // Locations write file:/x, class sources file:///x: compare them in one spelling.
        val normalize = { uri: String -> uri.replace("file:///", "file:/") }
        val uris = readable.associate { (input, location) -> input to normalize(location.asURI().toString()) }
        val countByInput = classes.groupingBy { javaClass ->
            val source = normalize(javaClass.source.orElse(null)?.uri?.toString().orEmpty())
            uris.entries.filter { source.startsWith(it.value) }.maxByOrNull { it.value.length }?.key
        }.eachCount()
        return analyze(classes, config).copy(
            inputs = located.map { (input, location) ->
                InputResult(
                    name = input.fileName?.toString() ?: input.toString(),
                    classCount = countByInput[input] ?: 0,
                    error = location.exceptionOrNull()?.let { "${it::class.java.simpleName}: ${it.message}" },
                )
            },
        )
    }

    private fun locate(input: Path): Result<Location> = runCatching {
        when {
            Files.isDirectory(input) -> Location.of(input)
            Files.isRegularFile(input) -> JarFile(input.toFile()).use { Location.of(it) }
            else -> throw IOException("No such file or directory")
        }
    }

    /**
     * One import for all inputs, so dependencies between them resolve to imported classes. Classes the inputs
     * only refer to (the JDK, libraries) are not looked up on this JVM's classpath: that would be slow, and
     * the result would depend on what the scanning tool happens to have on its classpath.
     */
    fun import(locations: List<Location>): JavaClasses = ArchConfiguration.withThreadLocalScope<JavaClasses> { configuration ->
        configuration.setResolveMissingDependenciesFromClassPath(false)
        ClassFileImporter().withImportOption(SkipNonProjectClasses).importLocations(locations)
    }

    fun analyze(classes: JavaClasses, config: ScanConfig): ScanResult {
        val roots = config.roots.ifEmpty { detectRoots(classes, config) }
        return ScanResult(
            inputs = emptyList(),
            classCount = classes.size,
            roots = roots.sorted().map { analyzeRoot(classes, it, config) },
            scanner = ScannerInfo.current(config),
        )
    }

    private fun detectRoots(classes: JavaClasses, config: ScanConfig): List<String> {
        val prefix = config.rootPrefix ?: return emptyList()
        return classes.asSequence()
            .map { it.packageName.split('.') }
            .filter { it.size >= config.rootDepth && it.joinToString(".").let { p -> p == prefix || p.startsWith("$prefix.") } }
            .map { it.take(config.rootDepth).joinToString(".") }
            .distinct()
            .toList()
    }

    private fun within(packageName: String, parent: String) = packageName == parent || packageName.startsWith("$parent.")

    /** Steps into the single sub-package while the classes all sit in one and none in the package itself. */
    private fun analyzedRoot(classes: List<JavaClass>, root: String): String {
        var current = root
        while (classes.isNotEmpty() && classes.none { it.packageName == current }) {
            val children = classes.map { it.packageName.removePrefix("$current.").substringBefore('.') }.toSet()
            current = "$current.${children.singleOrNull() ?: return current}"
        }
        return current
    }

    private fun analyzeRoot(all: JavaClasses, configuredRoot: String, config: ScanConfig): RootResult {
        val inConfiguredRoot = { packageName: String -> within(packageName, configuredRoot) && config.excludes.none { within(packageName, it) } }
        val root = analyzedRoot(all.filter { inConfiguredRoot(it.packageName) }, configuredRoot)
        val inRoot = { packageName: String -> within(packageName, root) && config.excludes.none { within(packageName, it) } }
        val classes = all.filter { inRoot(it.packageName) }
        val dependencies = classes.flatMap { origin ->
            origin.directDependenciesFromSelf
                .filter { inRoot(it.targetClass.baseComponentType.packageName) }
                .map { ClassDependency(origin, it.targetClass.baseComponentType, it) }
        }
        val topLevel = { packageName: String ->
            packageName.removePrefix(root).removePrefix(".").substringBefore('.').takeIf { it.isNotEmpty() }?.let { "$root.$it" }
        }
        val pairs = dependencies.map { outer(it.origin) to outer(it.target) }.filter { (a, b) -> a != b }.toSet()
        val index = ClassIndex(classes, pairs)
        val context = { level: Level, sliceOf: (String) -> String? -> LevelContext(level, root, classes, dependencies, index, sliceOf, config) }
        return RootResult(
            root = configuredRoot,
            analyzedRoot = root,
            classCount = classes.size,
            levels = listOf(
                level(context(Level.TOP_LEVEL, topLevel)),
                level(context(Level.PACKAGE) { it }),
            ),
            slices = sliceMetrics(classes, dependencies, topLevel),
            nccd = Graphs.normalizedCumulativeComponentDependency(classGraph(classes, pairs)),
            hubs = hubs(pairs, config.maxHubs) { topLevel(packageOf(it)) ?: root },
        )
    }

    private class ClassDependency(
        val origin: JavaClass,
        val target: JavaClass,
        val dependency: Dependency,
    )

    /** One level's view of a root: [sliceOf] maps a package name to its slice, or null for none. */
    private class LevelContext(
        val level: Level,
        val root: String,
        val classes: List<JavaClass>,
        val dependencies: List<ClassDependency>,
        val index: ClassIndex,
        val sliceOf: (String) -> String?,
        val config: ScanConfig,
    )

    private fun level(context: LevelContext): LevelResult = with(context) {
        val edges = dependencies
            .mapNotNull { d ->
                val from = sliceOf(d.origin.packageName) ?: return@mapNotNull null
                val to = sliceOf(d.target.packageName) ?: return@mapNotNull null
                if (from == to) null else Triple(from, to, d)
            }
            .groupBy({ (from, to, _) -> from to to }, { it.third })
            .map { (key, deps) ->
                // One dependency per class pair first, so the evidence shows as many different classes as it can.
                val byPair = deps.sortedBy { it.dependency.description }.groupBy { outer(it.origin) to outer(it.target) }
                Edge(
                    from = key.first,
                    to = key.second,
                    weight = byPair.size,
                    evidence = (byPair.values.map { it.first() } + byPair.values.flatMap { it.drop(1) })
                        .take(config.maxEvidence).map { it.evidence() },
                )
            }
        val graph = edges.groupBy { it.from }.mapValues { (_, out) -> out.map { it.to }.toSet() }
        val tangles = Graphs.stronglyConnectedComponents(graph)
            .filter { it.size > 1 }
            .map { members ->
                val inside = edges.filter { it.from in members && it.to in members }.sortedWith(compareBy({ it.from }, { it.to }))
                Tangle(
                    slices = members.sorted(),
                    edges = inside,
                    cut = Graphs.cheapestCut(inside, Edge::from, Edge::to, Edge::weight).map { it.withSuggestions(context) },
                )
            }
            .sortedWith(compareByDescending<Tangle> { it.slices.size }.thenBy { it.slices.first() })
        val sliceCount = (classes.mapNotNull { sliceOf(it.packageName) } + edges.flatMap { listOf(it.from, it.to) }).toSet().size
        LevelResult(level, sliceCount, tangles)
    }

    private fun Edge.withSuggestions(context: LevelContext): Edge = with(context) {
        val classSlice = { className: String -> sliceOf(packageOf(className)) }
        val byPair = dependencies
            .filter { classSlice(outer(it.origin)) == from && classSlice(outer(it.target)) == to }
            .sortedBy { it.dependency.description }
            .groupBy { outer(it.origin) to outer(it.target) }
        copy(suggestions = Suggestions.forEdge(from, to, byPair.keys, index, classSlice, root) { byPair[it]?.first()?.evidence() })
    }

    private fun packageOf(className: String): String = className.substringBeforeLast('.', "")

    private fun ClassDependency.evidence() = Evidence(
        originClass = origin.name,
        targetClass = target.name,
        description = dependency.description,
        sourceFile = dependency.sourceCodeLocation.sourceFileName,
        line = dependency.sourceCodeLocation.lineNumber,
    )

    private fun sliceMetrics(
        classes: List<JavaClass>,
        dependencies: List<ClassDependency>,
        sliceOf: (String) -> String?,
    ): List<SliceMetrics> {
        val crossing = dependencies.mapNotNull { d ->
            val from = sliceOf(d.origin.packageName)
            val to = sliceOf(d.target.packageName)
            if (to == null || from == to) null else Triple(from, to, d)
        }
        return classes.groupBy { sliceOf(it.packageName) }
            .filterKeys { it != null }
            .map { (slice, members) ->
                val afferent = crossing.filter { it.second == slice }.map { it.third.origin.name }.distinct().size
                val efferent = crossing.filter { it.first == slice }.map { it.third.origin.name }.distinct().size
                val abstract = members.count { it.isInterface || JavaModifier.ABSTRACT in it.modifiers }
                val instability = if (afferent + efferent == 0) 0.0 else efferent.toDouble() / (afferent + efferent)
                val abstractness = abstract.toDouble() / members.size
                SliceMetrics(
                    slice = slice!!,
                    classCount = members.size,
                    afferent = afferent,
                    efferent = efferent,
                    instability = instability,
                    abstractness = abstractness,
                    distance = abs(abstractness + instability - 1),
                )
            }
            .sortedBy { it.slice }
    }

    /** Nested classes count with their top-level class, so `Order$Line` adds to `Order`. */
    private fun outer(javaClass: JavaClass): String = javaClass.name.substringBefore('$')

    private fun classGraph(classes: List<JavaClass>, pairs: Set<Pair<String, String>>): Map<String, Set<String>> {
        val graph = classes.associate { outer(it) to mutableSetOf<String>() }.toMutableMap()
        for ((from, to) in pairs) graph.getOrPut(from) { mutableSetOf() } += to
        return graph
    }

    private fun hubs(pairs: Set<Pair<String, String>>, max: Int, sliceOf: (String) -> String): List<Hub> {
        val fanOut = pairs.groupingBy { it.first }.eachCount()
        val fanIn = pairs.groupingBy { it.second }.eachCount()
        val users = pairs.groupBy({ it.second }, { it.first })
        return (fanIn.keys intersect fanOut.keys)
            .map { name ->
                val bySlice = users.getValue(name).groupingBy(sliceOf).eachCount()
                    .entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
                    .associate { it.key to it.value }
                Hub(name, fanIn.getValue(name), fanOut.getValue(name), bySlice)
            }
            .sortedWith(compareByDescending<Hub> { it.fanIn.toLong() * it.fanOut }.thenBy { it.className })
            .take(max)
    }

    /** Classes of nested jars, multi-release duplicates and module descriptors are not the project's own code. */
    private object SkipNonProjectClasses : ImportOption {
        override fun includes(location: Location): Boolean {
            val uri = location.asURI().toString()
            return !uri.contains("/META-INF/versions/") &&
                !uri.endsWith("module-info.class") &&
                // A jar inside a jar: "jar:file:/app.jar!/BOOT-INF/lib/dep.jar!/..."
                uri.indexOf("!/") == uri.lastIndexOf("!/")
        }
    }
}
