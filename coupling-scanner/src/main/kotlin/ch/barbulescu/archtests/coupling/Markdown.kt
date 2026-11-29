package ch.barbulescu.archtests.coupling

import java.util.Locale

/**
 * Writes a [ScanResult] as a Markdown report for the people who own the code: per root, the tangles with what to
 * change to break each one, then the slices whose coupling stands out and the most coupled classes.
 */
object Markdown {

    fun write(result: ScanResult, maxTangles: Int = 10): String = buildString {
        if (result.roots.isEmpty()) {
            appendLine("No root package found in ${result.classCount} classes.")
        }
        result.roots.forEach { root(it, maxTangles) }
    }

    private fun StringBuilder.root(root: RootResult, maxTangles: Int) {
        val top = root.levels.single { it.level == Level.TOP_LEVEL }
        val packages = root.levels.single { it.level == Level.PACKAGE }
        appendLine("# Coupling in `${root.root}`")
        appendLine()
        if (root.analyzedRoot != root.root) {
            appendLine("All its classes are in `${root.analyzedRoot}`, so slices are counted from there.")
            appendLine()
        }
        appendLine("${root.classCount} classes. ${summary(top, "top-level slices")} ${summary(packages, "packages")}")
        root.nccd?.let { appendLine("NCCD ${number(it)}: ${if (it > 1) "more coupled" else "less coupled"} than a balanced tree of the same size.") }
        appendLine()

        tangles("Top-level tangles", top, root.analyzedRoot, maxTangles)
        val newAtPackageLevel = packages.copy(
            tangles = packages.tangles.filter { tangle -> top.tangles.none { it.slices.toSet() == tangle.slices.toSet() } },
        )
        tangles("Package tangles", newAtPackageLevel, root.analyzedRoot, maxTangles)
        slices(root)
        hubs(root)
    }

    private fun summary(level: LevelResult, unit: String): String =
        if (level.tangles.isEmpty()) "No tangles between its ${level.sliceCount} $unit."
        else "${level.slicesInTangles} of ${level.sliceCount} $unit are in ${count(level.tangles.size, "tangle")}."

    private fun StringBuilder.tangles(title: String, level: LevelResult, root: String, max: Int) {
        if (level.tangles.isEmpty()) return
        appendLine("## $title")
        appendLine()
        level.tangles.take(max).forEachIndexed { i, tangle ->
            val names = tangle.slices.joinToString { "`${Suggestions.short(it, root)}`" }
            val pairs = tangle.cut.sumOf { it.weight }
            appendLine("### ${i + 1}. $names")
            appendLine()
            appendLine(
                "${tangle.slices.size} slices with ${count(tangle.edges.size, "dependency", "dependencies")} between them. " +
                    "Removing ${if (tangle.cut.size == 1) "this one" else "these ${tangle.cut.size}"} (${count(pairs, "class pair")}) breaks it:",
            )
            appendLine()
            tangle.cut.forEach { edge -> cutEdge(edge, root) }
            appendLine()
        }
        if (level.tangles.size > max) {
            appendLine("${level.tangles.size - max} smaller tangles are in the JSON report.")
            appendLine()
        }
    }

    private fun StringBuilder.cutEdge(edge: Edge, root: String) {
        appendLine("- **`${Suggestions.short(edge.from, root)}` → `${Suggestions.short(edge.to, root)}`** (${count(edge.weight, "class pair")})")
        edge.suggestions.forEach { suggestion ->
            appendLine("  - **${label(suggestion.kind)}**: ${suggestion.reason}")
            suggestion.evidence.forEach { e ->
                // Line 0: a dependency of the class itself (supertype, field type, signature), not of a statement.
                val location = e.sourceFile?.let { if (e.line > 0) "`$it:${e.line}` " else "`$it` " }.orEmpty()
                appendLine("    - $location${shorten(e.description, root)}")
            }
            if (suggestion.removes > suggestion.evidence.size) {
                appendLine("    - and ${count(suggestion.removes - suggestion.evidence.size, "more class pair")}")
            }
        }
    }

    /** ArchUnit ends each description with its location, which the report shows already. */
    private fun shorten(description: String, root: String): String =
        description.replace(Regex(""" in \([^()]*\)$"""), "").replace("$root.", "")

    private fun label(kind: SuggestionKind) = when (kind) {
        SuggestionKind.MOVE_ORIGIN, SuggestionKind.MOVE_TARGET -> "Move"
        SuggestionKind.MOVE_INTERFACE -> "Move the interface"
        SuggestionKind.EXTRACT -> "Extract"
        SuggestionKind.INVERT -> "Invert"
    }

    private fun StringBuilder.slices(root: RootResult) {
        if (root.slices.isEmpty()) return
        appendLine("## Top-level slices")
        appendLine()
        appendLine("Most off the main sequence first. Ca: classes elsewhere that use the slice. Ce: its classes that use other slices.")
        appendLine()
        appendLine("| Slice | Classes | Ca | Ce | Instability | Abstractness | Distance | |")
        appendLine("|---|---:|---:|---:|---:|---:|---:|---|")
        root.slices.sortedWith(compareByDescending<SliceMetrics> { it.distance }.thenBy { it.slice }).forEach {
            val note = when {
                it.afferent > 0 && it.instability < 0.3 && it.abstractness < 0.3 -> "concrete and widely used: changes ripple out"
                it.instability > 0.7 && it.abstractness > 0.7 -> "abstract but barely used"
                else -> ""
            }
            appendLine(
                "| `${Suggestions.short(it.slice, root.analyzedRoot)}` | ${it.classCount} | ${it.afferent} | ${it.efferent} | " +
                    "${number(it.instability)} | ${number(it.abstractness)} | ${number(it.distance)} | $note |",
            )
        }
        appendLine()
    }

    private fun StringBuilder.hubs(root: RootResult) {
        if (root.hubs.isEmpty()) return
        appendLine("## Most coupled classes")
        appendLine()
        appendLine("Used by many classes and using many. Users that cluster by slice show where to split a class.")
        appendLine()
        appendLine("| Class | Used by | Uses | Users by slice |")
        appendLine("|---|---:|---:|---|")
        root.hubs.forEach { hub ->
            val bySlice = hub.usedBySlices.entries.take(4).joinToString { "`${Suggestions.short(it.key, root.analyzedRoot)}` ${it.value}" } +
                if (hub.usedBySlices.size > 4) ", …" else ""
            appendLine("| `${hub.className.removePrefix("${root.analyzedRoot}.")}` | ${hub.fanIn} | ${hub.fanOut} | $bySlice |")
        }
        appendLine()
    }

    private fun count(n: Int, singular: String, plural: String = singular + "s") = "$n ${if (n == 1) singular else plural}"

    private fun number(value: Double) = "%.2f".format(Locale.ROOT, value)
}
