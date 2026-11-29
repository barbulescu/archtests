package ch.barbulescu.archtests.coupling

/** Everything one scan found. [schemaVersion] changes only when a field changes meaning or goes away. */
data class ScanResult(
    val inputs: List<String>,
    val classCount: Int,
    val roots: List<RootResult>,
) {
    val schemaVersion: Int get() = 1
}

/** The analysis of one root package, e.g. `com.acme.billing`. Dependencies leaving the root are ignored. */
data class RootResult(
    val root: String,
    val classCount: Int,
    val levels: List<LevelResult>,
    /** Martin's metrics per top-level slice (`<root>.<name>` and its sub-packages). */
    val slices: List<SliceMetrics>,
    /** Lakos's normalized cumulative component dependency over top-level classes; above 1 is more coupled than a tree. */
    val nccd: Double?,
    /** Classes that many others use and that use many others, most coupled first. */
    val hubs: List<Hub>,
) {
    /** The headline numbers, for an overview of many projects. */
    val summary: RootSummary
        get() {
            val top = levels.single { it.level == Level.TOP_LEVEL }
            val packages = levels.single { it.level == Level.PACKAGE }
            return RootSummary(
                topLevelSlices = top.sliceCount,
                topLevelTangles = top.tangles.size,
                topLevelSlicesInTangles = top.slicesInTangles,
                largestTopLevelTangle = top.tangles.maxOfOrNull { it.slices.size } ?: 0,
                packages = packages.sliceCount,
                packageTangles = packages.tangles.size,
                packagesInTangles = packages.slicesInTangles,
                classPairsToCut = top.tangles.sumOf { t -> t.cut.sumOf { it.weight } },
            )
        }
}

/** [classPairsToCut]: class pairs behind the cut edges of all top-level tangles, a rough measure of the work. */
data class RootSummary(
    val topLevelSlices: Int,
    val topLevelTangles: Int,
    val topLevelSlicesInTangles: Int,
    val largestTopLevelTangle: Int,
    val packages: Int,
    val packageTangles: Int,
    val packagesInTangles: Int,
    val classPairsToCut: Int,
)

enum class Level {
    /** Slices are `<root>.<name>` with their sub-packages. Classes directly in the root belong to none. */
    TOP_LEVEL,

    /** Every package is a slice of its own. */
    PACKAGE,
}

data class LevelResult(
    val level: Level,
    val sliceCount: Int,
    val tangles: List<Tangle>,
) {
    val slicesInTangles: Int get() = tangles.sumOf { it.slices.size }
}

/**
 * Slices that all reach each other through their dependencies (a strongly connected component of the slice
 * graph). [cut] is a small set of [edges], light ones preferred, whose removal breaks every cycle in the tangle.
 */
data class Tangle(
    val slices: List<String>,
    val edges: List<Edge>,
    val cut: List<Edge>,
)

/**
 * All dependencies from one slice to another. [weight] counts distinct (origin class, target class) pairs of
 * top-level classes, nested classes counted with theirs.
 */
data class Edge(
    val from: String,
    val to: String,
    val weight: Int,
    /** A sample of the class-level dependencies behind this edge, at most the configured number. */
    val evidence: List<Evidence>,
    /** For edges of a tangle's cut: the fewest changes that together remove every class pair behind the edge. */
    val suggestions: List<Suggestion> = emptyList(),
)

/**
 * A change that removes [removes] of the class pairs behind an edge. [classes] are the classes to change,
 * [evidence] one class-level dependency for each of the first pairs it removes.
 */
data class Suggestion(
    val kind: SuggestionKind,
    val classes: List<String>,
    val removes: Int,
    val reason: String,
    val evidence: List<Evidence> = emptyList(),
)

enum class SuggestionKind {
    /** The origin class is used only by the target slice and uses it more than its own: it belongs there. */
    MOVE_ORIGIN,

    /** The target class is used only by the source slice and doesn't use its own slice: it belongs in the source. */
    MOVE_TARGET,

    /** The target is an interface: it moves to the source slice that uses it, its implementations stay. */
    MOVE_INTERFACE,

    /** The target is plain data or a static utility used by both slices: it moves to a package both can depend on. */
    EXTRACT,

    /** The origin uses behaviour of the target: an interface in the source slice, implemented in the target. */
    INVERT,
}

data class Evidence(
    val originClass: String,
    val targetClass: String,
    val description: String,
    val sourceFile: String?,
    val line: Int,
)

/**
 * Robert C. Martin's package metrics, counted in classes inside the root. [afferent]: classes outside the
 * slice that use it. [efferent]: classes inside it that use other slices. [instability] = Ce / (Ca + Ce),
 * [abstractness] = abstract classes and interfaces / all classes, [distance] = |A + I - 1|.
 */
data class SliceMetrics(
    val slice: String,
    val classCount: Int,
    val afferent: Int,
    val efferent: Int,
    val instability: Double,
    val abstractness: Double,
    val distance: Double,
)

/**
 * A top-level class (nested classes counted with it) and the number of distinct classes it is used by and uses.
 * [usedBySlices] counts its users per top-level slice: callers that cluster by slice show how to split it.
 */
data class Hub(
    val className: String,
    val fanIn: Int,
    val fanOut: Int,
    val usedBySlices: Map<String, Int> = emptyMap(),
)
