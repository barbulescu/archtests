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

/** All dependencies from one slice to another. [weight] counts distinct (origin class, target class) pairs. */
data class Edge(
    val from: String,
    val to: String,
    val weight: Int,
    /** A sample of the class-level dependencies behind this edge, at most the configured number. */
    val evidence: List<Evidence>,
)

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

/** A top-level class (nested classes counted with it) and the number of distinct classes it is used by and uses. */
data class Hub(
    val className: String,
    val fanIn: Int,
    val fanOut: Int,
)
