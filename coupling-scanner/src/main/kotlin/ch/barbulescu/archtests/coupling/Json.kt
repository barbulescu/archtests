package ch.barbulescu.archtests.coupling

/**
 * Writes a [ScanResult] as JSON. Hand-written, so the scanner has no dependency besides ArchUnit.
 *
 * [toMap] gives the same content as a tree of maps, lists, strings, numbers, booleans and nulls, for a tool
 * that embeds the result in its own JSON with whatever JSON library it uses.
 */
object Json {

    fun write(result: ScanResult): String = StringBuilder().also { value(it, toMap(result), 0) }.append('\n').toString()

    fun toMap(result: ScanResult): Map<String, Any?> = result.toJson()

    /** One root on its own, e.g. to store each root of a multi-root project under its package name. */
    fun toMap(root: RootResult): Map<String, Any?> = root.toJson()

    private fun ScanResult.toJson() = mapOf(
        "schemaVersion" to schemaVersion,
        "scanner" to mapOf(
            "version" to scanner.version,
            "archunitVersion" to scanner.archunitVersion,
            "config" to scanner.config.let {
                mapOf(
                    "roots" to it.roots,
                    "rootPrefix" to it.rootPrefix,
                    "rootDepth" to it.rootDepth,
                    "excludes" to it.excludes,
                    "maxEvidence" to it.maxEvidence,
                    "maxHubs" to it.maxHubs,
                )
            },
        ),
        "inputs" to inputs.map { mapOf("name" to it.name, "classCount" to it.classCount, "error" to it.error) },
        "classCount" to classCount,
        "roots" to roots.map { it.toJson() },
    )

    private fun RootResult.toJson() = mapOf(
        "root" to root,
        "analyzedRoot" to analyzedRoot,
        "classCount" to classCount,
        "nccd" to nccd,
        "summary" to summary.let {
            mapOf(
                "topLevelSlices" to it.topLevelSlices,
                "topLevelTangles" to it.topLevelTangles,
                "topLevelSlicesInTangles" to it.topLevelSlicesInTangles,
                "largestTopLevelTangle" to it.largestTopLevelTangle,
                "packages" to it.packages,
                "packageTangles" to it.packageTangles,
                "packagesInTangles" to it.packagesInTangles,
                "classPairsToCut" to it.classPairsToCut,
            )
        },
        "levels" to levels.map { it.toJson() },
        "slices" to slices.map { it.toJson() },
        "hubs" to hubs.map { mapOf("className" to it.className, "fanIn" to it.fanIn, "fanOut" to it.fanOut, "usedBySlices" to it.usedBySlices) },
    )

    private fun LevelResult.toJson() = mapOf(
        "level" to level.name,
        "sliceCount" to sliceCount,
        "slicesInTangles" to slicesInTangles,
        "tangles" to tangles.map { mapOf("slices" to it.slices, "edges" to it.edges.map { e -> e.toJson() }, "cut" to it.cut.map { e -> e.toJson() }) },
    )

    private fun Edge.toJson() = mapOf(
        "from" to from,
        "to" to to,
        "weight" to weight,
        "evidence" to evidence.map { it.toJson() },
        "suggestions" to suggestions.map {
            mapOf("kind" to it.kind.name, "classes" to it.classes, "removes" to it.removes, "reason" to it.reason, "evidence" to it.evidence.map { e -> e.toJson() })
        },
    )

    private fun Evidence.toJson() = mapOf(
        "originClass" to originClass,
        "targetClass" to targetClass,
        "description" to description,
        "sourceFile" to sourceFile,
        "line" to line,
    )

    private fun SliceMetrics.toJson() = mapOf(
        "slice" to slice,
        "classCount" to classCount,
        "afferent" to afferent,
        "efferent" to efferent,
        "instability" to instability,
        "abstractness" to abstractness,
        "distance" to distance,
    )

    private fun value(out: StringBuilder, v: Any?, indent: Int) {
        when (v) {
            null -> out.append("null")
            is String -> string(out, v)
            is Boolean, is Int, is Long -> out.append(v)
            is Double -> out.append(if (v.isFinite()) "%.4f".format(java.util.Locale.ROOT, v).trimEnd('0').trimEnd('.') else "null")
            is Map<*, *> -> block(out, '{', '}', v.entries.toList(), indent) { e ->
                string(out, e.key as String)
                out.append(": ")
                value(out, e.value, indent + 1)
            }
            is List<*> -> block(out, '[', ']', v, indent) { value(out, it, indent + 1) }
            else -> error("Can't write ${v::class} as JSON")
        }
    }

    private fun <T> block(out: StringBuilder, open: Char, close: Char, items: List<T>, indent: Int, item: (T) -> Unit) {
        if (items.isEmpty()) {
            out.append(open).append(close)
            return
        }
        out.append(open).append('\n')
        items.forEachIndexed { i, it ->
            out.append("  ".repeat(indent + 1))
            item(it)
            if (i < items.lastIndex) out.append(',')
            out.append('\n')
        }
        out.append("  ".repeat(indent)).append(close)
    }

    private fun string(out: StringBuilder, s: String) {
        out.append('"')
        for (c in s) {
            when {
                c == '"' -> out.append("\\\"")
                c == '\\' -> out.append("\\\\")
                c == '\n' -> out.append("\\n")
                c == '\r' -> out.append("\\r")
                c == '\t' -> out.append("\\t")
                c < ' ' -> out.append("\\u%04x".format(c.code))
                else -> out.append(c)
            }
        }
        out.append('"')
    }
}
