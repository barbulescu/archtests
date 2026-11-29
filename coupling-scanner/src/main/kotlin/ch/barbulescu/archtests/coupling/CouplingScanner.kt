package ch.barbulescu.archtests.coupling

import com.tngtech.archunit.core.domain.Dependency
import com.tngtech.archunit.core.domain.JavaClass
import com.tngtech.archunit.core.domain.JavaClasses
import com.tngtech.archunit.core.domain.JavaModifier
import com.tngtech.archunit.core.importer.ClassFileImporter
import com.tngtech.archunit.core.importer.ImportOption
import com.tngtech.archunit.core.importer.Location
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
     * Multi-release copies under `META-INF/versions` and `module-info` are skipped.
     */
    fun scan(inputs: List<Path>, config: ScanConfig): ScanResult {
        val classes = import(inputs)
        return analyze(classes, config).copy(inputs = inputs.map { it.toString() })
    }

    fun import(inputs: List<Path>): JavaClasses {
        // One import for all inputs, so dependencies between them resolve to imported classes.
        val locations = inputs.map { input ->
            if (Files.isDirectory(input)) Location.of(input) else JarFile(input.toFile()).use { Location.of(it) }
        }
        return ClassFileImporter().withImportOption(SkipNonProjectClasses).importLocations(locations)
    }

    fun analyze(classes: JavaClasses, config: ScanConfig): ScanResult {
        val roots = config.roots.ifEmpty { detectRoots(classes, config) }
        return ScanResult(
            inputs = emptyList(),
            classCount = classes.size,
            roots = roots.sorted().map { analyzeRoot(classes, it, config) },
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

    private fun analyzeRoot(all: JavaClasses, root: String, config: ScanConfig): RootResult {
        val within = { packageName: String, parent: String -> packageName == parent || packageName.startsWith("$parent.") }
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
        return RootResult(
            root = root,
            classCount = classes.size,
            levels = listOf(
                level(Level.TOP_LEVEL, classes, dependencies, topLevel, config),
                level(Level.PACKAGE, classes, dependencies, { it }, config),
            ),
            slices = sliceMetrics(classes, dependencies, topLevel),
            nccd = Graphs.normalizedCumulativeComponentDependency(classGraph(classes, dependencies)),
            hubs = hubs(dependencies, config.maxHubs),
        )
    }

    private class ClassDependency(
        val origin: JavaClass,
        val target: JavaClass,
        val dependency: Dependency,
    )

    private fun level(
        level: Level,
        classes: List<JavaClass>,
        dependencies: List<ClassDependency>,
        sliceOf: (String) -> String?,
        config: ScanConfig,
    ): LevelResult {
        val edges = dependencies
            .mapNotNull { d ->
                val from = sliceOf(d.origin.packageName) ?: return@mapNotNull null
                val to = sliceOf(d.target.packageName) ?: return@mapNotNull null
                if (from == to) null else Triple(from, to, d)
            }
            .groupBy({ (from, to, _) -> from to to }, { it.third })
            .map { (key, deps) ->
                Edge(
                    from = key.first,
                    to = key.second,
                    weight = deps.map { it.origin.name to it.target.name }.distinct().size,
                    evidence = deps.sortedBy { it.dependency.description }.take(config.maxEvidence).map { it.evidence() },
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
                    cut = Graphs.cheapestCut(inside, Edge::from, Edge::to, Edge::weight),
                )
            }
            .sortedWith(compareByDescending<Tangle> { it.slices.size }.thenBy { it.slices.first() })
        val sliceCount = (classes.mapNotNull { sliceOf(it.packageName) } + edges.flatMap { listOf(it.from, it.to) }).toSet().size
        return LevelResult(level, sliceCount, tangles)
    }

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

    private fun classGraph(classes: List<JavaClass>, dependencies: List<ClassDependency>): Map<String, Set<String>> {
        val graph = classes.associate { outer(it) to mutableSetOf<String>() }.toMutableMap()
        for (d in dependencies) {
            val from = outer(d.origin)
            val to = outer(d.target)
            if (from != to) graph.getOrPut(from) { mutableSetOf() } += to
        }
        return graph
    }

    private fun hubs(dependencies: List<ClassDependency>, max: Int): List<Hub> {
        val pairs = dependencies.map { outer(it.origin) to outer(it.target) }.filter { (a, b) -> a != b }.distinct()
        val fanOut = pairs.groupingBy { it.first }.eachCount()
        val fanIn = pairs.groupingBy { it.second }.eachCount()
        return (fanIn.keys intersect fanOut.keys)
            .map { Hub(it, fanIn.getValue(it), fanOut.getValue(it)) }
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
